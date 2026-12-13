package com.meyouww.core.calls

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
    @Synchronized fun add(view:VideoSink) { outputs+=view }
    @Synchronized fun remove(view:VideoSink) { outputs-=view }
    @Synchronized override fun onFrame(frame:VideoFrame) { outputs.forEach { it.onFrame(frame) } }
}

internal class CallMedia(private val app:Context, private val options:Options,
    private val lostCamera:()->Unit,private val finishShare:()->Unit,private val facing:(Boolean)->Unit) {
    companion object {
        val egl by lazy { EglBase.create() }
        private var started=false
    }
    private val handler=Handler(Looper.getMainLooper())
    private var capturer:VideoCapturer?=null
    private var helper:SurfaceTextureHelper?=null
    private var quality=Quality.Balanced
    private var sharing=false
    private var size=0 to 0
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
    }
    fun mute(muted:Boolean) { audio.setEnabled(!muted) }
    fun stopCapture() {
        val old=capturer
        capturer=null
        video.setEnabled(false)
        runCatching { old?.stopCapture() }
        runCatching { old?.dispose() }
        helper?.dispose()
        helper=null
        sharing=false
    }
    fun capture(screen:Intent?=null) {
        stopCapture()
        sharing=screen!=null
        lateinit var next:VideoCapturer
        if(screen!=null) {
            next=ScreenCapturerAndroid(screen,object:MediaProjection.Callback(){
                override fun onStop() { handler.post { if(!closed && capturer===next) finishShare() } }
            })
        } else {
            val cameras=Camera2Enumerator(app)
            val id=cameras.deviceNames.firstOrNull { cameras.isFrontFacing(it) }?:cameras.deviceNames.first()
            facing(cameras.isFrontFacing(id))
            next=checkNotNull(cameras.createCapturer(id,object:CameraVideoCapturer.CameraEventsHandler {
                fun fail() { handler.post { if(!closed && capturer===next) lostCamera() } }
                override fun onCameraError(s:String)=fail()
                override fun onCameraDisconnected()=fail()
                override fun onCameraFreezed(s:String)=fail()
                override fun onCameraOpening(name:String) {}
                override fun onFirstFrameAvailable() {}
                override fun onCameraClosed() {}
            }))
        }
        capturer=next
        helper=SurfaceTextureHelper.create("CallCapture",egl.eglBaseContext)
        next.initialize(checkNotNull(helper),app,source.capturerObserver)
        size=bounds()
        next.startCapture(size.first,size.second,fps())
        video.setEnabled(true)
    }
    fun flip() {
        (capturer as? CameraVideoCapturer)?.switchCamera(object:CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(front:Boolean) { handler.post { if(!closed) facing(front) } }
            override fun onCameraSwitchError(s:String) { handler.post { if(!closed) lostCamera() } }
        })
    }
    private fun fps()=if(sharing || quality<=Quality.Low) 15 else 30
    private fun bounds():Pair<Int,Int> {
        if(!sharing) return quality.width to quality.width*9/16
        val d=app.resources.displayMetrics
        val scale=minOf(1f,quality.width.toFloat()/maxOf(d.widthPixels,d.heightPixels))
        return (d.widthPixels*scale).toInt()/2*2 to (d.heightPixels*scale).toInt()/2*2
    }
    fun resize(q:Quality) {
        quality=q
        val target=bounds()
        if(capturer!=null && size!=target) {
            size=target
            capturer?.changeCaptureFormat(size.first,size.second,fps())
        }
    }
    fun close() {
        closed=true
        stopCapture()
        video.removeSink(preview)
        video.dispose()
        audio.dispose()
        source.dispose()
        mic.dispose()
        factory.dispose()
    }
}
