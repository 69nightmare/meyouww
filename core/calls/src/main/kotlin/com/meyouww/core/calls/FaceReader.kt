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
    /** When the picture of the newest outline was taken. */
    @Volatile var maskAt=0L
        private set
    private var next:Crop?=null
    /** Where the head was last, how fast it moves in pixels a millisecond, and how often it wasn't found since. */
    private var lastEyes:Pt?=null
    private var lastAt=0L
    private var pace=Pt(0f,0f)
    private var missed=0
    private val edge=FloatArray(256*256)
    private val sureness=FloatArray(256*256)
    private var turn=false

    /** Around where the face will be by now, or everywhere when there is none. The picture is [w] by [h], taken at [now]. */
    fun look(w:Float,h:Float,needs:Needs,now:Long):Look {
        val all=Crop(Pt(w/2,h/2),maxOf(w,h),0f)
        turn=!turn
        if(needs==Needs.Person || (needs==Needs.Both && turn)) return Look(all,256,2)
        val near=next?:return Look(all,FaceMath.FIND,0)
        // A head that turns quickly has left the spot where it was. After a miss, look a little wider.
        val most=near.side*.3f
        val ahead=pace*(now-lastAt).coerceIn(0,250).toFloat()
        return Look(near.copy(centre=near.centre+Pt(ahead.x.coerceIn(-most,most),ahead.y.coerceIn(-most,most)),side=near.side*(1f+.25f*missed)),FaceMath.POINTS,1)
    }
    /** [pixels]: red, green, blue and alpha, row by row from the top. Comes back at once; the answer follows. */
    fun read(look:Look,pixels:ByteBuffer,now:Long) {
        idle=false
        work.execute {
            try { when(look.kind) { 0->find(look,pixels);1->points(look,pixels,now);else->person(pixels,now) } }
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
        lastEyes=null
        pace=Pt(0f,0f)
        missed=0
    }
    private fun points(look:Look,pixels:ByteBuffer,now:Long) {
        val m=model("face_points")
        val raw=ByteBuffer.allocateDirect(1434*4).order(ByteOrder.nativeOrder())
        val sure=ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
        m.runForMultipleInputsOutputs(arrayOf(input(pixels,FaceMath.POINTS,false)),mapOf(0 to raw,1 to sure))
        raw.rewind()
        sure.rewind()
        // One blurred or dark picture is no reason to start all over. What sits on the head waits for the next reading: FaceTrack.
        if(sure.float<0f) { if(++missed>2) next=null;return }
        val all=FloatArray(1434).also { raw.asFloatBuffer().get(it) }
        val p=FaceMath.points(all,look.crop)
        next=FaceMath.follow(p)
        missed=0
        val face=FaceMath.face(p,rest,FaceMath.spread(all,look.crop))
        pace=lastEyes?.takeIf { now-lastAt in 1..260 }?.let { (face.eyes-it)*(1f/(now-lastAt)) }?:Pt(0f,0f)
        lastEyes=face.eyes
        lastAt=now
        fun spot(i:Int)=Pt(all[i*3],all[i*3+1])
        reading=Reading(face,now,RoomLight.of(pixels,FaceMath.POINTS,spot(50),spot(280),spot(234).to(spot(454))*.16f))
    }
    private fun person(pixels:ByteBuffer,now:Long) {
        val out=ByteBuffer.allocateDirect(256*256*4).order(ByteOrder.nativeOrder())
        model("person").run(input(pixels,256,false),out)
        out.rewind()
        val f=out.asFloatBuffer()
        // A little of the one before: edges that flicker look worse than edges that lag. Where it changed a lot, someone moved.
        for(i in sureness.indices) { val d=f.get(i).coerceIn(0f,1f)-sureness[i];sureness[i]+=d*(.5f+.5f*kotlin.math.abs(d)) }
        // Nearly nobody is nobody, and nearly surely a person is one: walls and shirts don't shimmer.
        for(i in edge.indices) edge[i]=((sureness[i]-.06f)/.88f).coerceIn(0f,1f)
        synchronized(lines) { matte.solve(pixels,edge,lines,mean) }
        maskAt=now
        masks++
    }
    fun close() {
        work.execute { models.values.forEach { it.close() };models.clear() }
        work.shutdown()
        runCatching { work.awaitTermination(300,TimeUnit.MILLISECONDS) }
    }
}
