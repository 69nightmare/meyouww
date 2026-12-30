// In WebRTC's own package, because its drawing helpers are not public.
package org.webrtc

import android.graphics.Matrix
import android.opengl.GLES20
import android.os.Handler

/** Draws on top of a finished picture. [turn]: degrees clockwise until it is upright. */
internal interface PictureArtist {
    val wanted:Boolean
    fun paint(frameBuffer:Int,texture:Int,width:Int,height:Int,turn:Int,atNs:Long)
    fun close()
}

/**
 * Colours the camera's picture on the graphics chip before anything else sees it, so the preview, the other side and every
 * device they use show the same. [strength] is asked for each frame; at 0 frames pass untouched. Everything here runs on
 * the camera's thread, where [SurfaceTextureHelper] keeps its graphics context.
 */
internal class ColourTuner(private val next:CapturerObserver,private val thread:Handler,private val artist:PictureArtist?=null,private val strength:()->Float):CapturerObserver {
    private class Slot(val picture:GlTextureFrameBuffer) { @Volatile var busy=false }
    private val slots=ArrayList<Slot>()
    private var drawer:GlGenericDrawer?=null
    private var converter:YuvConverter?=null
    private var amount=0f
    private var broken=false
    private var closed=false
    private var after:(()->Unit)?=null

    override fun onCapturerStarted(ok:Boolean)=next.onCapturerStarted(ok)
    override fun onCapturerStopped()=next.onCapturerStopped()
    override fun onFrameCaptured(frame:VideoFrame) {
        val buffer=frame.buffer
        amount=strength()
        if((amount<=0f && artist?.wanted!=true) || broken || closed || buffer !is VideoFrame.TextureBuffer) return next.onFrameCaptured(frame)
        val tuned=try { draw(buffer,frame) } catch(_:RuntimeException) {
            // This phone's graphics can't do it. The call matters more than its colours.
            broken=true
            return next.onFrameCaptured(frame)
        }
        // All pictures are still being sent: one frame less, rather than one in other colours.
        if(tuned==null) return
        next.onFrameCaptured(tuned)
        tuned.release()
    }
    private fun draw(buffer:VideoFrame.TextureBuffer,frame:VideoFrame):VideoFrame? {
        val slot=slots.firstOrNull { !it.busy }?:if(slots.size<MOST) Slot(GlTextureFrameBuffer(GLES20.GL_RGBA)).also(slots::add) else return null
        val brush=drawer?:GlGenericDrawer(SHADER,object:GlGenericDrawer.ShaderCallbacks {
            override fun onNewShader(shader:GlShader) {}
            override fun onPrepareShader(shader:GlShader,m:FloatArray,w:Int,h:Int,vw:Int,vh:Int) { GLES20.glUniform1f(shader.getUniformLocation("amount"),amount) }
        }).also { drawer=it }
        val yuv=converter?:YuvConverter().also { converter=it }
        val width=buffer.width
        val height=buffer.height
        slot.picture.setSize(width,height)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,slot.picture.frameBufferId)
        val matrix=RendererCommon.convertMatrixFromAndroidGraphicsMatrix(buffer.transformMatrix)
        if(buffer.type==VideoFrame.TextureBuffer.Type.OES) brush.drawOes(buffer.textureId,matrix,width,height,0,0,width,height)
        else brush.drawRgb(buffer.textureId,matrix,width,height,0,0,width,height)
        if(artist?.wanted==true) artist.paint(slot.picture.frameBufferId,slot.picture.textureId,width,height,frame.rotation,frame.timestampNs)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER,0)
        // The encoder and the screen read it from other graphics contexts: it has to be finished, not only on its way.
        GLES20.glFinish()
        GlUtil.checkNoGLES2Error("ColourTuner")
        slot.busy=true
        val picture=TextureBufferImpl(width,height,VideoFrame.TextureBuffer.Type.RGB,slot.picture.textureId,Matrix(),thread,yuv,Runnable { done(slot) })
        return VideoFrame(picture,frame.rotation,frame.timestampNs)
    }
    private fun done(slot:Slot) {
        slot.busy=false
        if(closed) thread.post(::tidy)
    }
    /**
     * On the camera's thread. Pictures may still be in use by the screen or an encoder, and turning one into bytes needs
     * this thread: it must not end before the last one is back, or whoever holds that one waits forever. Then comes [last].
     */
    fun close(last:()->Unit) {
        closed=true
        after=last
        artist?.close()
        drawer?.release()
        drawer=null
        tidy()
    }
    private fun tidy() {
        slots.removeAll { if(!it.busy) it.picture.release();!it.busy }
        if(!closed || slots.isNotEmpty()) return
        converter?.release()
        converter=null
        after?.also { after=null }?.invoke()
    }
    private companion object {
        const val MOST=6
        /**
         * Warmer light, a little lift in the shadows, a soft curve and fuller colours, with less of it on what is already
         * strongly coloured. White stays nearly white: what makes a phone's picture look warm is mostly skin and lamplight.
         */
        // GlGenericDrawer puts the precision, "varying vec2 tc" and sample() in front: said twice, phones refuse it.
        const val SHADER="""
uniform float amount;
void main() {
  vec3 c = sample(tc).rgb;
  float light = dot(c, vec3(0.299, 0.587, 0.114));
  // Bright whites keep their colour: only what is below them turns warm.
  float warm = amount * (1.0 - 0.65 * smoothstep(0.78, 1.0, light));
  c = c * mix(vec3(1.0), vec3(1.070, 1.000, 0.935), warm);
  c = pow(clamp(c, 0.0, 1.0), vec3(1.0 - 0.10 * amount));
  c = mix(c, c * c * (3.0 - 2.0 * c), 0.20 * amount);
  float grey = dot(c, vec3(0.299, 0.587, 0.114));
  float full = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
  c = mix(vec3(grey), c, 1.0 + 0.16 * amount * (1.0 - full));
  gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
"""
    }
}
