package com.meyouww.core.calls

import android.content.Context
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Finds the face, or the person, with small open models (MediaPipe's, Apache 2.0) that run here on the phone. Pictures come
 * in as small squares, are read once and forgotten. Nothing is stored, and this library sends nothing.
 */
internal class FaceReader(private val app:Context) {
    /** The next thing to look at: a square of the picture, as wide as [pixels], for [read]. */
    class Look(val crop:Crop,val pixels:Int,internal val kind:Int)
    private val work=Executors.newSingleThreadExecutor { Thread(it,"WhityFilters").apply { priority=Thread.NORM_PRIORITY-1 } }
    private val models=HashMap<String,Interpreter>()
    private val rest=FaceMath.Rest()
    @Volatile var idle=true
        private set
    /** The models didn't load on this phone. */
    @Volatile var broken=false
        private set
    /** A face, when the picture it was in was taken, and the light on it. */
    class Reading(val face:Face,val at:Long,val light:RoomLight)
    @Volatile var reading:Reading?=null
        private set
    /** The person's outline ([Matte]), to be read under its own lock, and a number that goes up with every new one. */
    val lines:ByteBuffer=ByteBuffer.allocateDirect(256*256*4).order(ByteOrder.nativeOrder())
    val mean:ByteBuffer=ByteBuffer.allocateDirect(256*256*4).order(ByteOrder.nativeOrder())
    private val matte by lazy { Matte() }
    @Volatile var masks=0
        private set
    private var next:Crop?=null
    private val sureness=FloatArray(256*256)
    private var turn=false

    /** Around the last face, or everywhere when there is none. The picture is [w] by [h]. */
    fun look(w:Float,h:Float,needs:Needs):Look {
        val all=Crop(Pt(w/2,h/2),maxOf(w,h),0f)
        turn=!turn
        if(needs==Needs.Person || (needs==Needs.Both && turn)) return Look(all,256,2)
        return next?.let { Look(it,FaceMath.POINTS,1) }?:Look(all,FaceMath.FIND,0)
    }
    /** [pixels]: red, green, blue and alpha, row by row from the top. Comes back at once; the answer follows. */
    fun read(look:Look,pixels:ByteBuffer,now:Long) {
        idle=false
        work.execute {
            try { when(look.kind) { 0->find(look,pixels);1->points(look,pixels,now);else->person(pixels) } }
            catch(_:Throwable) { broken=true;reading=null }
            idle=true
        }
    }
    private fun model(name:String)=models.getOrPut(name) {
        val bytes=app.assets.open("fx/$name.tflite").use { it.readBytes() }
        Interpreter(ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes),Interpreter.Options().setNumThreads(2))
    }
    private val inputs=HashMap<Int,ByteBuffer>()
    private fun input(pixels:ByteBuffer,side:Int,signed:Boolean):ByteBuffer {
        val out=inputs.getOrPut(side) { ByteBuffer.allocateDirect(side*side*12).order(ByteOrder.nativeOrder()) }
        out.rewind()
        val f=out.asFloatBuffer()
        for(i in 0 until side*side) for(c in 0..2) {
            val v=(pixels.get(i*4+c).toInt() and 255)/255f
            f.put(if(signed) v*2-1 else v)
        }
        return out
    }
    private fun find(look:Look,pixels:ByteBuffer) {
        val boxes=arrayOf(Array(896) { FloatArray(16) })
        val scores=arrayOf(Array(896) { FloatArray(1) })
        model("face_find").runForMultipleInputsOutputs(arrayOf(input(pixels,FaceMath.FIND,true)),mapOf(0 to boxes,1 to scores))
        next=FaceMath.find(boxes[0],scores[0],look.crop)
        if(next==null) reading=null
    }
    private fun points(look:Look,pixels:ByteBuffer,now:Long) {
        val m=model("face_points")
        val raw=ByteBuffer.allocateDirect(1434*4).order(ByteOrder.nativeOrder())
        val sure=ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
        m.runForMultipleInputsOutputs(arrayOf(input(pixels,FaceMath.POINTS,false)),mapOf(0 to raw,1 to sure))
        raw.rewind()
        sure.rewind()
        if(sure.float<0f) { next=null;reading=null;return }
        val all=FloatArray(1434).also { raw.asFloatBuffer().get(it) }
        val p=FaceMath.points(all,look.crop)
        next=FaceMath.follow(p)
        fun spot(i:Int)=Pt(all[i*3],all[i*3+1])
        reading=Reading(FaceMath.face(p,rest),now,RoomLight.of(pixels,FaceMath.POINTS,spot(50),spot(280),spot(234).to(spot(454))*.16f))
    }
    private fun person(pixels:ByteBuffer) {
        val out=ByteBuffer.allocateDirect(256*256*4).order(ByteOrder.nativeOrder())
        model("person").run(input(pixels,256,false),out)
        out.rewind()
        val f=out.asFloatBuffer()
        // A little of the one before: edges that flicker look worse than edges that lag. Where it changed a lot, someone moved.
        for(i in sureness.indices) { val d=f.get(i).coerceIn(0f,1f)-sureness[i];sureness[i]+=d*(.5f+.5f*kotlin.math.abs(d)) }
        synchronized(lines) { matte.solve(pixels,sureness,lines,mean) }
        masks++
    }
    fun close() {
        work.execute { models.values.forEach { it.close() };models.clear() }
        work.shutdown()
        runCatching { work.awaitTermination(300,TimeUnit.MILLISECONDS) }
    }
}
