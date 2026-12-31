// In WebRTC's own package, because a camera session there is not public.
package org.webrtc

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.util.Log
import android.util.Range
import android.view.Surface

/**
 * WebRTC's camera, except for one thing: how slow it may get in the dark. WebRTC always takes the camera's widest range,
 * such as 7 to 30 frames a second, and phones then go down to 7 in an ordinary room at night. This one asks [choose] for
 * a range that stays smooth. Where there is none, or anything goes wrong, WebRTC's own session does it as before.
 */
internal class SteadyCapturer(
    private val app:Context,private val first:String,
    private val choose:(List<Pair<Int,Int>>,Int)->Pair<Int,Int>?,
    events:CameraVideoCapturer.CameraEventsHandler,
):Camera2Capturer(app,first,events) {
    override fun createCameraSession(
        created:CameraSession.CreateSessionCallback,events:CameraSession.Events,context:Context,helper:SurfaceTextureHelper,
        name:String,width:Int,height:Int,fps:Int,
    ) {
        fun usual()=super.createCameraSession(created,events,context,helper,name,width,height,fps)
        val steady=runCatching {
            val manager=checkNotNull(app.getSystemService(CameraManager::class.java))
            val facts=manager.getCameraCharacteristics(name)
            val ranges=facts.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES).orEmpty()
            // Some old phones count in thousandths.
            val unit=if((ranges.firstOrNull()?.upper?:0)>=1000) 1000 else 1
            val range=choose(ranges.map { it.lower/unit to it.upper/unit },fps)?.let { Range(it.first*unit,it.second*unit) }?:return@runCatching null
            val size=CameraEnumerationAndroid.getClosestSupportedSize(Camera2Enumerator.getSupportedSizes(facts),width,height)
            SteadySession(manager,facts,name,size,range,helper,app,created,events,::usual)
        }.getOrNull()
        if(steady==null) usual() else steady.open()
    }
}

/** Everything here runs on the camera's own thread, as in WebRTC. */
private class SteadySession(
    private val manager:CameraManager,facts:CameraCharacteristics,private val name:String,
    private val size:Size,private val range:Range<Int>,private val helper:SurfaceTextureHelper,private val app:Context,
    private val created:CameraSession.CreateSessionCallback,private val events:CameraSession.Events,private val usual:()->Unit,
):CameraSession {
    private val turned=facts.get(CameraCharacteristics.SENSOR_ORIENTATION)?:0
    private val front=facts.get(CameraCharacteristics.LENS_FACING)==CameraCharacteristics.LENS_FACING_FRONT
    private val steadies=facts.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES)?.contains(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON)==true
    private val focuses=facts.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES)?.contains(CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)==true
    private var device:CameraDevice?=null
    private var session:CameraCaptureSession?=null
    private var surface:Surface?=null
    private var running=false
    private var over=false

    @SuppressLint("MissingPermission") // asked for before a call opens the camera
    fun open() {
        events.onCameraOpening()
        try {
            manager.openCamera(name,object:CameraDevice.StateCallback() {
                override fun onOpened(camera:CameraDevice) { device=camera;if(over) close() else start(camera) }
                override fun onDisconnected(camera:CameraDevice) {
                    val was=running
                    // Already stopped: a late word about an old session must not open a new one beside it.
                    val stopped=over
                    close()
                    if(was) events.onCameraDisconnected(this@SteadySession)
                    else if(!stopped) created.onFailure(CameraSession.FailureType.DISCONNECTED,"Camera disconnected / evicted.")
                }
                override fun onError(camera:CameraDevice,code:Int)=fail("Camera error $code")
                override fun onClosed(camera:CameraDevice)=events.onCameraClosed(this@SteadySession)
            },helper.handler)
        } catch(e:Exception) { fallBack(e) }
    }
    private fun start(camera:CameraDevice) {
        try {
            helper.setTextureSize(size.width,size.height)
            val target=Surface(helper.surfaceTexture).also { surface=it }
            @Suppress("DEPRECATION") // the replacement needs Android 9 and does the same
            camera.createCaptureSession(listOf(target),object:CameraCaptureSession.StateCallback() {
                override fun onConfigureFailed(s:CameraCaptureSession)=fail("Failed to configure capture session.")
                override fun onConfigured(s:CameraCaptureSession) {
                    if(over) return
                    session=s
                    try {
                        val wanted=camera.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                            set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,range)
                            set(CaptureRequest.CONTROL_AE_MODE,CaptureRequest.CONTROL_AE_MODE_ON)
                            set(CaptureRequest.CONTROL_AE_LOCK,false)
                            if(steadies) set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON)
                            if(focuses) set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                            addTarget(target)
                        }
                        s.setRepeatingRequest(wanted.build(),null,helper.handler)
                    } catch(e:Exception) { fail("Failed to start capture request.");return }
                    helper.startListening { frame->
                        if(over) return@startListening
                        val picture=CameraSession.createTextureBufferWithModifiedTransformMatrix(frame.buffer as TextureBufferImpl,front,-turned)
                        val shown=VideoFrame(picture,rotation(),frame.timestampNs)
                        events.onFrameCaptured(this@SteadySession,shown)
                        shown.release()
                    }
                    running=true
                    created.onDone(this@SteadySession)
                }
            },helper.handler)
        } catch(e:Exception) { fail("Failed to create capture session.") }
    }
    private fun rotation():Int {
        val held=CameraSession.getDeviceOrientation(app)
        return (turned+if(front) held else 360-held)%360
    }
    /** Not even opened: let WebRTC's own session try. */
    private fun fallBack(e:Exception) {
        Log.w("SteadyCapturer","Using the usual camera session: ${e.javaClass.simpleName}")
        over=true
        usual()
    }
    private fun fail(why:String) {
        if(over) return
        val was=running
        close()
        if(was) events.onCameraError(this,why) else created.onFailure(CameraSession.FailureType.ERROR,why)
    }
    override fun stop() { if(!over || device!=null) close() }
    private fun close() {
        over=true
        running=false
        helper.stopListening()
        runCatching { session?.close() }
        session=null
        surface?.release()
        surface=null
        runCatching { device?.close() }
        device=null
    }
}
