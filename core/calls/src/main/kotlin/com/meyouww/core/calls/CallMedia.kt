package com.meyouww.core.calls

import androidx.compose.runtime.*
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.Looper
import org.webrtc.*
import org.webrtc.audio.JavaAudioDeviceModule

/** Sink outlives attached views when moving between PiP, the call activity and the chat. */
internal class Feed: VideoSink {
    private val outputs=mutableSetOf<VideoSink>()
    /** Width by height of the picture as it is seen, so it turns when their phone does. 0 until the first one. */
    var shape by mutableFloatStateOf(0f)
        private set
    @Synchronized fun add(view:VideoSink) { outputs+=view }
    @Synchronized fun remove(view:VideoSink) { outputs-=view }
    @Synchronized override fun onFrame(frame:VideoFrame) {
        if(frame.rotatedHeight>0) {
            val now=frame.rotatedWidth.toFloat()/frame.rotatedHeight
            if(kotlin.math.abs(now-shape)>.01f) shape=now
        }
        outputs.forEach { it.onFrame(frame) }
    }
}

internal class CallMedia(private val app:Context, private val options:Options,
    private val lostCamera:(String)->Unit,private val cameraRuns:()->Unit,private val finishShare:()->Unit,private val facing:(Boolean)->Unit,
    private val leftHalf:Boolean=true,private val happening:(Happening)->Unit={}) {
    companion object {
        val egl by lazy { EglBase.create() }
        private var started=false
    }
    private val handler=Handler(Looper.getMainLooper())
    private var capturer:VideoCapturer?=null
    private var helper:SurfaceTextureHelper?=null
    private var target=CameraTarget(Quality.Balanced,30)
    private val quality get()=target.quality
    var fastFormats:Set<Quality> = emptySet()
        private set
    private var cameraId:String?=null
    private var captureFps=0
    private var sharing=false
    /** The lens they chose. It stays, also when the camera has to be opened again. */
    private var wantFront=true
    private var flipping=false
    private val cameras=app.getSystemService(android.hardware.camera2.CameraManager::class.java)
    /** Cameras the phone says are in use, by us or by another app. */
    private val inUse=java.util.Collections.synchronizedSet(HashSet<String>())
    private val watch=object:android.hardware.camera2.CameraManager.AvailabilityCallback() {
        override fun onCameraAvailable(id:String) { inUse.remove(id) }
        override fun onCameraUnavailable(id:String) { inUse.add(id) }
    }
    /** Ask only while ours is closed. */
    val taken get()=inUse.isNotEmpty()
    /** Read for every frame on the camera's thread, so a change shows at once. */
    @Volatile var look=options.look
    private var tuner:ColourTuner?=null
    private val night get()=java.time.LocalTime.now().hour.let { it>=19 || it<6 }
    val stage=WhityStage(app,{ f-> WhityScene(f,leftHalf,java.time.LocalTime.now().hour,kotlin.random.Random.Default) { handler.post { if(!closed) happening(it) } } },
        android.os.SystemClock::elapsedRealtime,{ night },{ WhityArt.phase(System.currentTimeMillis()) })
    private var size=0 to 0
    private var cooling=false
    private var closed=false
    val factory:PeerConnectionFactory
    private val mic:AudioSource
    private val source:VideoSource
    val audio:AudioTrack
    val video:VideoTrack
    val preview=Feed()
    init {
        if(!started) {
            PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(app)
                .setEnableInternalTracer(false).createInitializationOptions())
            started=true
        }
        val device=JavaAudioDeviceModule.builder(app)
            .setUseHardwareAcousticEchoCanceler(options.enabled("echo") && JavaAudioDeviceModule.isBuiltInAcousticEchoCancelerSupported())
            .setUseHardwareNoiseSuppressor(options.enabled("noise") && JavaAudioDeviceModule.isBuiltInNoiseSuppressorSupported())
            .createAudioDeviceModule()
        factory=try {
            PeerConnectionFactory.builder().setAudioDeviceModule(device)
                .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext,true,true))
                .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext)).createPeerConnectionFactory()
        } finally { device.release() }
        mic=factory.createAudioSource(MediaConstraints().apply {
            optional.add(MediaConstraints.KeyValuePair("googEchoCancellation",options.enabled("echo").toString()))
            optional.add(MediaConstraints.KeyValuePair("googNoiseSuppression",options.enabled("noise").toString()))
            optional.add(MediaConstraints.KeyValuePair("googAutoGainControl","true"))
        })
        audio=factory.createAudioTrack("voice",mic)
        source=factory.createVideoSource(false)
        video=factory.createVideoTrack("picture",source)
        video.setEnabled(false)
        video.addSink(preview)
        runCatching { cameras?.registerAvailabilityCallback(watch,handler) }
    }
    fun mute(muted:Boolean) { audio.setEnabled(!muted) }
    fun stopCapture() {
        val old=capturer
        cameraId=null
        flipping=false
        fastFormats=emptySet()
        capturer=null
        video.setEnabled(false)
        runCatching { old?.stopCapture() }
        runCatching { old?.dispose() }
        val camera=helper
        val last=tuner
        if(last==null || camera==null || runCatching { ThreadUtils.invokeAtFrontUninterruptibly(camera.handler) { last.close { camera.dispose() } } }.isFailure) camera?.dispose()
        tuner=null
        helper=null
        sharing=false
    }
    /** [plain]: leave the camera's settings to WebRTC. */
    fun capture(screen:Intent?=null,plain:Boolean=false) {
        stopCapture()
        sharing=screen!=null
        lateinit var next:VideoCapturer
        if(screen!=null) {
            next=ScreenCapturerAndroid(screen,object:MediaProjection.Callback(){
                override fun onStop() { handler.post { if(!closed && capturer===next) finishShare() } }
            })
        } else {
            val cameras=Camera2Enumerator(app)
            val id=cameras.deviceNames.firstOrNull { cameras.isFrontFacing(it)==wantFront }?:cameras.deviceNames.first()
            selectFormats(cameras,id)
            facing(cameras.isFrontFacing(id))
            next=SteadyCapturer(app,id,if(plain) { _,_->null } else ::steadyRange,object:CameraVideoCapturer.CameraEventsHandler {
                fun fail(why:String) { handler.post { if(!closed && capturer===next) lostCamera(why) } }
                override fun onCameraError(s:String)=fail(s)
                override fun onCameraDisconnected()=fail("disconnected")
                override fun onCameraFreezed(s:String)=fail("no picture for 4 seconds")
                override fun onCameraOpening(name:String) {}
                override fun onFirstFrameAvailable() { handler.post { if(!closed && capturer===next) cameraRuns() } }
                override fun onCameraClosed() {}
            })
        }
        capturer=next
        size=0 to 0
        captureFps=0
        helper=SurfaceTextureHelper.create("CallCapture",egl.eglBaseContext)
        val camera=checkNotNull(helper)
        // A shared screen keeps its true colours.
        if(!sharing) tuner=ColourTuner(source.capturerObserver,camera.handler,stage) { look.amount }
        next.initialize(camera,app,tuner?:source.capturerObserver)
        size=bounds()
        captureFps=fps()
        adapt()
        next.startCapture(size.first,size.second,captureFps)
        video.setEnabled(true)
    }
    private fun selectFormats(cameras:Camera2Enumerator,id:String) {
        cameraId=id
        fastFormats=runCatching {
            val service=checkNotNull(app.getSystemService(android.hardware.camera2.CameraManager::class.java))
            val ranges=service.getCameraCharacteristics(id)
                .get(android.hardware.camera2.CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
            // High-speed-only modes cannot be used by a normal WebRTC capture session.
            if(ranges?.none { it.upper==60 || it.upper==60000 }!=false) return@runCatching emptySet<Quality>()
            val formats=cameras.getSupportedFormats(id).orEmpty()
            setOf(Quality.Balanced, Quality.HD).filterTo(mutableSetOf()) { q->
                formats.any { it.width==q.width && it.height==q.height && it.framerate.max>=59000 }
            }
        }.getOrDefault(emptySet())
    }
    fun flip() {
        val cameras=Camera2Enumerator(app)
        val previous=cameraId?:return
        // A tap while the last one is still turning is no failure.
        if(flipping) return
        val id=cameras.deviceNames.firstOrNull { cameras.isFrontFacing(it)!=cameras.isFrontFacing(previous) }?:return
        val turning=capturer as? CameraVideoCapturer?:return
        flipping=true
        turning.switchCamera(object:CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(front:Boolean) { handler.post { if(!closed && capturer===turning && cameraId==previous) {
                flipping=false
                wantFront=front
                selectFormats(cameras,id)
                facing(front)
                // The other lens opened with the same size and speed already. Opening it a second time only costs a second.
                resize(target,cooling)
                cameraRuns()
            } } }
            override fun onCameraSwitchError(s:String) { handler.post { if(!closed && capturer===turning) { flipping=false;lostCamera("switch: "+s) } } }
        },id)
    }
    private fun fps()=when {
        sharing -> minOf(15,target.fps)
        target.fps<30 -> 30
        quality !in fastFormats -> minOf(30,target.fps)
        else -> target.fps
    }
    private fun bounds():Pair<Int,Int> {
        // Keep the same camera session across weak network tiers.
        if(!sharing) {
            val native=maxOf(Quality.Medium,quality)
            // Reopening the camera at each step down freezes the picture. Only do it to cool a hot phone.
            if(!cooling && size.first>native.width && size.second>native.height) return size
            return native.width to native.height
        }
        val d=app.resources.displayMetrics
        val scale=minOf(1f,quality.width.toFloat()/maxOf(d.widthPixels,d.heightPixels))
        return (d.widthPixels*scale).toInt()/2*2 to (d.heightPixels*scale).toInt()/2*2
    }
    private fun adapt() {
        // Native Camera2 sizes are approximate. Constrain the source without closing the track.
        if(sharing) source.adaptOutputFormat(size.first,size.second,captureFps)
        else source.adaptOutputFormat(quality.width,quality.height,minOf(captureFps,target.fps))
    }
    fun resize(next:CameraTarget,hot:Boolean=false) {
        target=next
        cooling=hot
        val dimensions=bounds()
        val rate=if(sharing || cooling) fps() else maxOf(fps(),captureFps)
        if(capturer!=null && (size!=dimensions || captureFps!=rate)) {
            size=dimensions
            captureFps=rate
            adapt()
            capturer?.changeCaptureFormat(size.first,size.second,rate)
        } else if(capturer!=null) adapt()
    }
    fun close() {
        closed=true
        runCatching { cameras?.unregisterAvailabilityCallback(watch) }
        stopCapture()
        video.removeSink(preview)
        video.dispose()
        audio.dispose()
        source.dispose()
        mic.dispose()
        factory.dispose()
    }
}
