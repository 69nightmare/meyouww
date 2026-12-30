package com.meyouww.core.calls

import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.webrtc.*
import java.nio.ByteBuffer

/** One connection per member pair. The lower UUID is always the offerer, even on ICE restarts. */
internal class PeerLink(
    factory:PeerConnectionFactory, servers:List<PeerConnection.IceServer>, private val offers:Boolean,
    audio:AudioTrack, video:VideoTrack, private val scope:CoroutineScope,
    private val emit:(JsonObject)->Unit, private val state:(Boolean)->Unit,
    private val remote:(VideoTrack)->Unit, private val message:(String)->Unit,
    private val ready:()->Unit, private val failure:()->Unit,
) {
    private var closed=false
    private var remoteSet=false
    private var generation=0
    private var pendingOffer=false
    private var repeats=0
    private var voiceKbps=0
    /** The generation our current local description belongs to. */
    private var described=0
    private val queued=mutableListOf<Pair<Int,IceCandidate>>()
    private fun dispatch(block:()->Unit) {
        scope.launch(Dispatchers.Main) { if (!closed) runCatching(block).onFailure { failure() } }
    }

    private fun config(servers:List<PeerConnection.IceServer>)=PeerConnection.RTCConfiguration(servers).apply {
        sdpSemantics=PeerConnection.SdpSemantics.UNIFIED_PLAN
        continualGatheringPolicy=PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        bundlePolicy=PeerConnection.BundlePolicy.MAXBUNDLE
        // Catch up after a stall instead of playing everything late.
        audioJitterBufferFastAccelerate=true
        audioJitterBufferMaxPackets=60
    }

    private val pc=checkNotNull(factory.createPeerConnection(config(servers),object:PeerConnection.Observer {
        override fun onIceCandidate(c:IceCandidate) = dispatch {
            emit(buildJsonObject {
                put("kind","ice");put("gen",generation);put("mid",c.sdpMid);put("line",c.sdpMLineIndex);put("sdp",c.sdp)
            })
        }
        override fun onConnectionChange(s:PeerConnection.PeerConnectionState) = dispatch {
            when(s) {
                PeerConnection.PeerConnectionState.CONNECTED->state(true)
                PeerConnection.PeerConnectionState.FAILED,PeerConnection.PeerConnectionState.DISCONNECTED->state(false)
                else->Unit
            }
        }
        override fun onAddTrack(receiver:RtpReceiver,streams:Array<out MediaStream>) {
            val t=receiver.track() as? VideoTrack ?:return
            dispatch { remote(t) }
        }
        override fun onSignalingChange(s:PeerConnection.SignalingState) {}
        override fun onIceConnectionChange(s:PeerConnection.IceConnectionState) {}
        override fun onIceConnectionReceivingChange(value:Boolean) {}
        override fun onIceGatheringChange(s:PeerConnection.IceGatheringState) {}
        override fun onIceCandidatesRemoved(c:Array<out IceCandidate>) {}
        override fun onAddStream(stream:MediaStream) {}
        override fun onRemoveStream(stream:MediaStream) {}
        override fun onDataChannel(dc:DataChannel) {}
        override fun onRenegotiationNeeded() {}
    }))
    private val sender:RtpSender
    private val voice:RtpSender
    private val channel:DataChannel
    init {
        voice=pc.addTrack(audio,listOf("call"))
        sender=pc.addTrack(video,listOf("call"))
        channel=pc.createDataChannel("meyouww",DataChannel.Init().apply { negotiated=true; id=42 })
        channel.registerObserver(object:DataChannel.Observer {
            override fun onBufferedAmountChange(n:Long) {}
            override fun onStateChange() = dispatch { if(channel.state()==DataChannel.State.OPEN) ready() }
            override fun onMessage(buffer:DataChannel.Buffer) {
                if(buffer.binary||buffer.data.remaining()>128) return
                val text=Charsets.UTF_8.decode(buffer.data).toString()
                dispatch { message(text) }
            }
        })
        // Start where most lines are: WebRTC's cautious default means a blurry first half minute. It steps back within a
        // second on a slower line. Never let an estimate collapse far enough to stop the picture.
        pc.setBitrate(100_000,1_500_000,null)
        if(offers) offer(false)
    }
    fun send(text:String) {
        if(!closed && channel.state()==DataChannel.State.OPEN)
            channel.send(DataChannel.Buffer(ByteBuffer.wrap(text.toByteArray()),false))
    }
    private fun observer(created:(SessionDescription)->Unit={},set:()->Unit={})=object:SdpObserver {
        override fun onCreateSuccess(s:SessionDescription)=dispatch { created(s) }
        override fun onSetSuccess()=dispatch(set)
        override fun onCreateFailure(s:String)=dispatch(failure)
        override fun onSetFailure(s:String)=dispatch(failure)
    }
    private fun local()=observer(created={ s ->
        pc.setLocalDescription(observer(set={
            described=generation
            emit(buildJsonObject { put("kind",s.type.canonicalForm());put("sdp",voiceSdp(s.description));put("gen",generation) })
        }),s)
    })
    private fun offer(restart:Boolean) {
        pendingOffer=true
        repeats=0
        generation++
        remoteSet=false
        pc.createOffer(local(),MediaConstraints().apply {
            if(restart) mandatory.add(MediaConstraints.KeyValuePair("IceRestart","true"))
        })
    }
    fun restart() {
        if(!offers) { emit(buildJsonObject { put("kind","restart") });return }
        // The offer or its answer may have been lost on the way. Repeat it, with every candidate
        // found since, before starting over. Waiting for an answer that never comes ends the call.
        if(pendingOffer && described!=generation) return
        if(pendingOffer && repeats++<2 && repeatLocal()) return
        offer(true)
    }
    private fun repeatLocal():Boolean {
        val s=pc.localDescription?:return false
        emit(buildJsonObject { put("kind",s.type.canonicalForm());put("sdp",voiceSdp(s.description));put("gen",generation) })
        return true
    }
    fun update(servers:List<PeerConnection.IceServer>) { pc.setConfiguration(config(servers)) }
    fun receive(data:JsonObject) {
        val gen=data.str("gen").toIntOrNull()?:0
        val kind=data.str("kind")
        if(kind=="restart") { if(offers) restart(); return }
        if(gen<generation || gen<1 || gen>generation+MAX_SKIPPED) return
        val sdp=data.str("sdp")
        if(kind=="ice") {
            val candidate=IceCandidate(data.str("mid"),data.str("line").toIntOrNull()?:return,sdp)
            if(remoteSet && gen==generation) pc.addIceCandidate(candidate)
            else if(queued.size<160) queued.add(gen to candidate)
            return
        }
        // A repeated offer means our answer never arrived.
        if(kind=="offer" && !offers && gen==generation) { if(remoteSet && described==gen) repeatLocal();return }
        if((kind=="offer" && !offers && gen>generation) || (kind=="answer" && offers && gen==generation && pendingOffer)) {
            generation=gen
            remoteSet=false
            pc.setRemoteDescription(observer(set={
                remoteSet=true
                voiceKbps=0
                pendingOffer=false
                queued.filter { it.first==gen }.forEach { pc.addIceCandidate(it.second) }
                queued.removeAll { it.first<=gen }
                if(!offers) pc.createAnswer(local(),MediaConstraints())
            }),SessionDescription(SessionDescription.Type.fromCanonicalForm(kind),sdp))
        }
    }
    /** [most] and [speech] in kbit/s. */
    fun tune(target:CameraTarget,most:Int,speech:Int,sharing:Boolean):Boolean {
        if(!remoteSet)return false
        if(voiceKbps!=speech) {
            val params=voice.parameters
            params.encodings.forEach { it.maxBitrateBps=speech*1000;it.bitratePriority=2.0 }
            if(voice.setParameters(params)) voiceKbps=speech
        }
        val p=sender.parameters
        p.degradationPreference=if(sharing) RtpParameters.DegradationPreference.MAINTAIN_RESOLUTION
            else RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE
        p.encodings.forEach {
            it.maxBitrateBps=most*1000
            it.maxFramerate=if(sharing)minOf(15,target.fps) else target.fps
        }
        return sender.setParameters(p) && voiceKbps==speech
    }
    fun sample(result:(LinkStats)->Unit) {
        pc.getStats { report ->
            val rows=report.statsMap.values
            val chosen=rows.firstOrNull { it.type=="transport" }?.members?.get("selectedCandidatePairId")
            val pair=rows.firstOrNull { it.id==chosen }?.members ?:return@getStats
            val relay=rows.any { (it.id==pair["localCandidateId"] || it.id==pair["remoteCandidateId"]) && it.members["candidateType"]=="relay" }
            val bps=(pair["availableOutgoingBitrate"] as? Number)?.toDouble()?:0.0
            val loss=rows.filter { it.type=="remote-inbound-rtp" }.maxOfOrNull {
                (it.members["fractionLost"] as? Number)?.toDouble()?:0.0
            }?:0.0
            val level=rows.filter { it.type=="inbound-rtp" }.maxOfOrNull {
                (it.members["audioLevel"] as? Number)?.toDouble()?:0.0
            }?:0.0
            val rtt=(pair["currentRoundTripTime"] as? Number)?.toDouble()?:0.0
            val bytes=listOf("bytesSent","bytesReceived").sumOf { (pair[it] as? Number)?.toLong()?:0L }
            fun stream(type:String,kind:String)=rows.firstOrNull { it.type==type && it.members["kind"]==kind }?.members
            val out=stream("outbound-rtp","video")
            val incoming=stream("inbound-rtp","video")
            val codecId=stream("outbound-rtp","audio")?.get("codecId")
            val codec=rows.firstOrNull { it.id==codecId && it.type=="codec" }?.members
            val opus=codec?.get("mimeType")?.toString().equals("audio/opus",true) &&
                (codec?.get("clockRate") as? Number)?.toInt()==48000
            val sent=(out?.get("framesPerSecond") as? Number)?.toInt()
            val received=(incoming?.get("framesPerSecond") as? Number)?.toInt()
            val height=(out?.get("frameHeight") as? Number)?.toInt()
            val width=(out?.get("frameWidth") as? Number)?.toInt()
            val pixels=if(height!=null && width!=null) minOf(width,height) else null
            val held=out?.get("qualityLimitationReason")?.toString()?:"none"
            dispatch { result(LinkStats(relay,bps,loss,level,bytes,sent,received,pixels,opus,rtt,held)) }
        }
    }
    fun close() {
        closed=true
        channel.unregisterObserver()
        channel.close()
        channel.dispose()
        pc.close()
        pc.dispose()
    }
}
internal data class LinkStats(val relay:Boolean,val bps:Double,val loss:Double,val audio:Double,val bytes:Long,
    val sentFps:Int?,val receivedFps:Int?,val pixels:Int?,val opus:Boolean,val rtt:Double=0.0,
    /** What keeps the picture smaller than asked, by WebRTC's own account: bandwidth, cpu, other or none. */
    val held:String="none")
// A peer that missed several offers may see the number jump.
private const val MAX_SKIPPED=12

// Advertise a receive ceiling, not a fixed rate. Keep the native Opus payload ID
// and every unrelated codec parameter negotiated by this WebRTC build.
internal fun voiceSdp(sdp:String):String {
    val id=Regex("""(?im)^a=rtpmap:(\d+) opus/48000/2\r?$""").find(sdp)?.groupValues?.get(1)?:return sdp
    return Regex("""(?m)^a=fmtp:$id ([^\r\n]+)""").replace(sdp) { line->
        val preserved=line.groupValues[1].split(';').filter {
            it.trim().substringBefore('=').lowercase() !in setOf("maxaveragebitrate","useinbandfec")
        }
        "a=fmtp:$id "+(preserved+listOf("useinbandfec=1","maxaveragebitrate=64000")).joinToString(";")
    }
}
