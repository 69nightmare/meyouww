package com.meyouww.core.calls

import kotlin.math.*

internal data class Pt(val x:Float,val y:Float) {
    operator fun plus(o:Pt)=Pt(x+o.x,y+o.y)
    operator fun minus(o:Pt)=Pt(x-o.x,y-o.y)
    operator fun times(k:Float)=Pt(x*k,y*k)
    fun to(o:Pt)=hypot(o.x-x,o.y-y)
}
/** A square to look at, turned with the head. In pixels of the upright picture. */
internal data class Crop(val centre:Pt,val side:Float,val angle:Float)

/**
 * One face, in pixels of the picture as people see it. [size] is how wide the face is, and everything a filter puts on it
 * is measured in that. Only shapes: there is nothing here that could tell who it is.
 */
internal data class Face(
    val eyes:Pt,val angle:Float,val size:Float,val nose:Pt,val lips:Pt,val chin:Pt,
    /** From one temple over the forehead to the other. */
    val brow:List<Pt>,
    /** From 0 to 1: mouth open, smiling, blowing a kiss. */
    val open:Float,val smile:Float,val kiss:Float,
    /** Left and right, from about -0.5 to 0.5. */
    val turn:Float,
) {
    /** A spot measured from between the eyes, in face widths: to the right, and up along the head. */
    fun at(right:Float,up:Float)=Pt(eyes.x+(cos(angle)*right+sin(angle)*up)*size,eyes.y+(sin(angle)*right-cos(angle)*up)*size)
    /** The other way round: how far to the right and up a spot lies, in face widths from between the eyes. */
    fun on(p:Pt):Pt { val d=p-eyes;return Pt((cos(angle)*d.x+sin(angle)*d.y)/size,(sin(angle)*d.x-cos(angle)*d.y)/size) }
    fun moved(by:Pt)=copy(eyes=eyes+by,nose=nose+by,lips=lips+by,chin=chin+by,brow=brow.map { it+by })
    /** Between this one and the next, so nothing jumps. */
    fun towards(n:Face,k:Float):Face {
        fun m(a:Float,b:Float)=a+(b-a)*k
        fun m(a:Pt,b:Pt)=Pt(m(a.x,b.x),m(a.y,b.y))
        return Face(m(eyes,n.eyes),m(angle,n.angle),m(size,n.size),m(nose,n.nose),m(lips,n.lips),m(chin,n.chin),brow.zip(n.brow) { a,b-> m(a,b) },m(open,n.open),m(smile,n.smile),m(kiss,n.kiss),m(turn,n.turn))
    }
}

/** What the open MediaPipe face models say, in numbers a filter can use. */
internal object FaceMath {
    const val FIND=128
    const val POINTS=256
    private const val ANCHORS=896
    /** The width from temple to temple for one [spread], on MediaPipe's average face. */
    private const val KEYRATIO=2.337f

    /** Where the finder looks: a grid of 16 by 16 with two boxes each, then one of 8 by 8 with six. */
    private val anchors:Array<Pt> by lazy {
        buildList { for((grid,each) in listOf(16 to 2,8 to 6)) for(y in 0 until grid) for(x in 0 until grid) repeat(each) { add(Pt((x+.5f)/grid,(y+.5f)/grid)) } }.toTypedArray()
    }
    /** The surest face, as the square to look at closely, or null. [box] is what the finder saw: the whole picture, centred. */
    fun find(boxes:Array<FloatArray>,scores:Array<FloatArray>,box:Crop):Crop? {
        val best=(0 until ANCHORS).maxBy { scores[it][0] }
        if(1/(1+exp(-scores[best][0].coerceIn(-80f,80f)))<0.55f) return null
        val b=boxes[best]
        fun spot(i:Int)=Pt((b[i]/FIND+anchors[best].x-.5f)*box.side+box.centre.x,(b[i+1]/FIND+anchors[best].y-.5f)*box.side+box.centre.y)
        val a=spot(4)
        val c=spot(6)
        val side=max(b[2],b[3])/FIND*box.side*1.5f
        return Crop(spot(0),side,atan2(c.y-a.y,c.x-a.x)).takeIf { side>8 }
    }
    /** The 478 points of a face from the square that was looked at. */
    fun points(raw:FloatArray,crop:Crop):List<Pt> {
        val c=cos(crop.angle)
        val s=sin(crop.angle)
        return List(478) { i->
            val x=(raw[i*3]/POINTS-.5f)*crop.side
            val y=(raw[i*3+1]/POINTS-.5f)*crop.side
            Pt(crop.centre.x+x*c-y*s,crop.centre.y+x*s+y*c)
        }
    }
    /** Where to look next time: around the same face, a little wider. */
    fun follow(p:List<Pt>):Crop {
        val angle=atan2(p[263].y-p[33].y,p[263].x-p[33].x)
        val c=cos(-angle)
        val s=sin(-angle)
        var left=Float.MAX_VALUE;var right=-Float.MAX_VALUE;var top=Float.MAX_VALUE;var bottom=-Float.MAX_VALUE
        for(q in p) {
            val x=q.x*c-q.y*s
            val y=q.x*s+q.y*c
            left=min(left,x);right=max(right,x);top=min(top,y);bottom=max(bottom,y)
        }
        val x=(left+right)/2
        val y=(top+bottom)/2
        return Crop(Pt(x*cos(angle)-y*sin(angle),x*sin(angle)+y*cos(angle)),max(right-left,bottom-top)*1.5f,angle)
    }
    /** Eyes, brows, forehead, temples, cheekbones and the bridge of the nose: they keep their distances whatever the mouth does. */
    private val FIRM=intArrayOf(33,133,159,145,263,362,386,374,70,105,107,300,334,336,10,109,338,67,297,103,332,54,284,21,251,162,389,127,356,234,454,93,323,116,345,123,352,168,6,197,195,5,4)
    /**
     * How big the head is, from how far those spread, with their depth: turning the head doesn't make it smaller. One
     * distance alone, such as from temple to temple, jumps by a tenth when the head moves.
     */
    fun spread(raw:FloatArray,crop:Crop):Float {
        var sum=0.0
        for(axis in 0..2) {
            var m=0.0
            var q=0.0
            for(i in FIRM) { val v=raw[i*3+axis].toDouble()*(if(axis==2) .9 else 1.0);m+=v;q+=v*v }
            m/=FIRM.size
            sum+=q/FIRM.size-m*m
        }
        return (sqrt(max(sum,0.0))*crop.side/POINTS).toFloat()
    }
    private val BROW=intArrayOf(127,162,21,54,103,67,109,10,338,297,332,284,251,389,356)

    /** [rest]: what this person's face is usually like, see [Rest]. [spread]: see there; without it the width is taken as it is. */
    fun face(p:List<Pt>,rest:Rest,spread:Float=0f):Face {
        val eyes=(p[33]+p[133]+p[362]+p[263])*.25f
        val apart=p[33].to(p[263]).coerceAtLeast(1f)
        val wideness=p[234].to(p[454]).coerceAtLeast(1f)
        val tall=p[10].to(p[152]).coerceAtLeast(1f)
        val gap=p[13].to(p[14])/tall
        val wide=p[61].to(p[291])/apart/rest.next(p[61].to(p[291])/apart,gap)
        val open=((gap-.035f)/.13f).coerceIn(0f,1f)
        val middle=(p[234]+p[454])*.5f
        val turn=(p[4].x-middle.x)/wideness
        val size=if(spread>0) rest.size(spread,wideness,turn) else wideness
        return Face(eyes,atan2(p[263].y-p[33].y,p[263].x-p[33].x),size,p[4],(p[13]+p[14])*.5f,p[152],BROW.map(p::get),open,
            ((wide-1.08f)/.2f).coerceIn(0f,1f),if(open>.5f) 0f else ((.87f-wide)/.13f).coerceIn(0f,1f),turn)
    }
    /** People's mouths differ. The usual width is learned slowly from quiet moments. */
    class Rest {
        private var usual=.56f
        fun next(width:Float,gap:Float):Float {
            if(gap<.04f && width in usual*.88f..usual*1.12f) usual+=(width-usual)*.02f
            return usual.coerceIn(.42f,.72f)
        }
        private var ratio=KEYRATIO
        /** Faces are wider or narrower for their size: learned slowly, while they look into the camera. */
        fun size(spread:Float,wide:Float,turn:Float):Float {
            if(kotlin.math.abs(turn)<.07f && wide/spread in ratio*.85f..ratio*1.15f) ratio+=(wide/spread-ratio)*.02f
            return spread*ratio
        }
    }
}
