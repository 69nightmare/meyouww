package com.meyouww.core.calls

import com.meyouww.core.designsystem.R as Sky
import kotlin.math.*
import kotlin.random.Random

/** What a filter looks for in the picture. */
/** Both: also the person's outline, for what sits behind them. */
internal enum class Needs { Nothing, Face, Person, Both }
internal enum class Filter(val label:String,val art:Int,val needs:Needs) {
    None("None",0,Needs.Nothing),
    Whity("Be Whity",R.drawable.fx_ear_left,Needs.Face),
    Shoulder("Shoulder Whity",R.drawable.fx_laugh,Needs.Both),
    Nap("Sleepy head",R.drawable.fx_nap,Needs.Face),
    Kiss("Special delivery",R.drawable.fx_fly,Needs.Face),
    Hearts("Two halves",Art.HEART,Needs.Face),
    Treats("Catch the treat",Sky.drawable.whity_treat_cookie,Needs.Face),
    Shades("Shades",R.drawable.fx_shades,Needs.Face),
    Beanie("Beanie",R.drawable.fx_beanie,Needs.Face),
    Crown("Flowers",R.drawable.fx_flower_crown,Needs.Face),
    Bow("Bow",R.drawable.fx_bow,Needs.Face),
    Party("Party",R.drawable.fx_party_hat,Needs.Face),
    Santa("Santa",R.drawable.fx_santa_hat,Needs.Face),
    Garden("Whity’s garden",Art.MOON,Needs.Person),
    Blur("Soft room",Art.DOT,Needs.Person);

    /** Snow falls behind and in front of people, and lies on their heads: for that both have to be found. */
    fun needs(snow:Boolean)=if(snow) Needs.Both else needs
    /** Another place behind the person. */
    val room get()=this==Blur || this==Garden
}
/** Pictures drawn by the app itself, next to the ones in the resources. */
internal object Art { const val HEART=-1;const val LEFT=-2;const val RIGHT=-3;const val DOT=-4;const val FLAKE=-5;const val Z=-6;const val MOON=-7;const val GRASS=-9;const val GRASS_NIGHT=-10;const val FIREFLY=-11;const val PETAL=-12
    /** How high a picture is for its width (scripts/call_wardrobe.py and call_filter_art.py say). */
    val shapes=mapOf(R.drawable.fx_shades to .237f,R.drawable.fx_beanie to .897f,R.drawable.fx_flower_crown to .272f,R.drawable.fx_bow to .793f,R.drawable.fx_party_hat to 1.462f,R.drawable.fx_santa_hat to .628f,
        R.drawable.fx_nap to .658f,R.drawable.fx_startled to .954f,R.drawable.fx_calm to .734f,R.drawable.fx_laugh to .858f,R.drawable.fx_sleepy to .53f,R.drawable.fx_fly to .619f,
        R.drawable.fx_ear_left to 1.008f,R.drawable.fx_ear_right to 1.167f,R.drawable.fx_snow_cap to .56f,R.drawable.fx_snow_drift to .467f,R.drawable.fx_nose to .793f,R.drawable.fx_tongue to 1.413f)
}

/** One picture on the frame: its middle, size and turn (radians), in pixels of the upright picture. */
internal data class Sprite(val art:Int,val x:Float,val y:Float,val w:Float,val h:Float,val angle:Float=0f,val alpha:Float=1f,
    /** How dark its shadow is on what it lies on. */
    val shadow:Float=0f,
    /** Behind the person, not in front. */
    val behind:Boolean=false) {
    /** Things in the room take on its light. Hearts and lights have their own. */
    val lit get()=art>0 || art==Art.PETAL
}
/** Things the call has to know: a kiss left, leaning in or back, a treat caught. */
internal sealed interface Happening {
    data object Kissed:Happening
    data class Leaning(val near:Boolean):Happening
    data class Caught(val score:Int):Happening
}

/**
 * What a filter does, frame by frame: a list of pictures to draw, from where the face is. No graphics here, so every
 * behaviour can be tested without a camera. Times are in milliseconds.
 */
internal class WhityScene(val filter:Filter,private val leftHalf:Boolean=true,private val hour:Int=12,private val dice:Random=Random(1),private val tell:(Happening)->Unit={}) {
    /** Snow, on top of whatever else is on. */
    @Volatile var snowing=false
    /** The other person leans in too. */
    @Volatile var theyLean=false
    private var began=-1L
    private var last=0L
    private var step=0f
    private var before:Face?=null
    private val out=ArrayList<Sprite>()
    private fun put(art:Int,p:Pt,w:Float,h:Float,angle:Float=0f,alpha:Float=1f,shadow:Float=0f,behind:Boolean=false) { if(alpha*veil>.01f && abs(w)>1f) out+=Sprite(art,p.x,p.y,w,h,angle,alpha.coerceAtMost(1f)*veil,shadow,behind) }
    /** A picture in its own shape. */
    private fun lay(art:Int,p:Pt,w:Float,angle:Float=0f,shadow:Float=.34f,behind:Boolean=false,alpha:Float=1f)=put(art,p,w,w*Art.shapes.getValue(art),angle,alpha,shadow,behind)

    /** How well the face is seen, for what sits on it: that fades instead of popping off and on. */
    private var veil=1f
    fun frame(now:Long,f:Face?,w:Float,h:Float,seen:Float=1f):List<Sprite> {
        out.clear()
        veil=1f
        if(began<0) { began=now;last=now }
        step=((now-last).coerceIn(0,100))/1000f
        last=now
        when(filter) {
            Filter.None,Filter.Blur -> Unit
            Filter.Garden -> garden(now,w,h)
            Filter.Treats -> treats(now,f,w,h)
            Filter.Kiss -> kiss(now,f,w,h)
            Filter.Hearts -> hearts(now,f,w,h)
            else -> if(f!=null) { veil=seen;when(filter) {
                Filter.Shades -> lay(filter.art,f.at(-f.turn*.10f,-.035f),f.size*1.13f,f.angle,.30f)
                // The cuff sits on the forehead, the rest over the hair.
                Filter.Beanie -> lay(filter.art,f.at(-f.turn*.08f,.32f+.5f*1.36f*.897f),f.size*1.36f,f.angle,.42f)
                Filter.Crown -> lay(filter.art,f.at(-f.turn*.08f,.47f),f.size*1.38f,f.angle,.40f)
                Filter.Bow -> lay(filter.art,f.at(.35f-f.turn*.2f,.66f),f.size*.50f,f.angle+.2f,.40f)
                Filter.Party -> lay(filter.art,f.at(.03f-f.turn*.1f,.58f+.5f*.66f*1.462f),f.size*.66f,f.angle+.05f,.34f)
                Filter.Santa -> lay(filter.art,f.at(.13f-f.turn*.08f,.27f+.5f*1.74f*.628f),f.size*1.74f,f.angle,.42f)
                Filter.Whity -> whity(f)
                Filter.Nap -> nap(now,f,w,h)
                Filter.Shoulder -> shoulder(now,f)
                else -> Unit
            } }
        }
        veil=1f
        if(snowing) snow(now,f,w,h,seen) else if(flakes.isNotEmpty() || pile>0f) { flakes.clear();pile=0f }
        before=f
        return out
    }

    // ---------------------------------------------------------------- become Whity
    private var flop=0f
    private var flopSpeed=0f
    private fun whity(f:Face) {
        // The ears hang behind when the head tilts, and swing back.
        val swing=before?.let { (f.angle-it.angle)/step.coerceAtLeast(.016f) }?.let { if(abs(it)<.15f) 0f else it-.15f*sign(it) }?:0f
        flopSpeed+=(-flop*90f-flopSpeed*9f-swing.coerceIn(-6f,6f)*5f)*step
        flop=(flop+flopSpeed*step).coerceIn(-.6f,.6f)
        val e=f.size*.62f
        lay(R.drawable.fx_ear_left,f.at(-.45f-f.turn*.25f,.70f),e*1.08f,f.angle+flop,.30f)
        lay(R.drawable.fx_ear_right,f.at(.45f-f.turn*.25f,.70f),e*1.03f,f.angle+flop,.30f)
        val n=f.size*.45f
        if(f.open>.3f) {
            val long=((f.open-.3f)/.5f).coerceIn(.25f,1f)
            val t=f.size*.25f
            val down=Pt(-sin(f.angle),cos(f.angle))*(t*1.29f*long*.5f+f.size*.03f)
            put(R.drawable.fx_tongue,f.lips+down,t,t*1.413f*long,f.angle,1f,.35f)
        }
        lay(R.drawable.fx_nose,f.nose+Pt(-sin(f.angle),cos(f.angle))*(f.size*.015f),n,f.angle,.26f)
    }

    // ---------------------------------------------------------------- asleep on your head
    private var slidAt=-1L
    private var slideWay=1f
    private var still=0f
    private fun nap(now:Long,f:Face,w:Float,h:Float) {
        val moved=before?.let { it.eyes.to(f.eyes)/f.size/step.coerceAtLeast(.016f)+abs(it.angle-f.angle)/step.coerceAtLeast(.016f) }?:0f
        still+=(moved-still)*min(1f,step*8f)
        val b=f.size*1.18f
        val home=f.at(0f,.60f+.658f*b/f.size/2-.06f)
        if(slidAt<0 && still>2.6f && now-began>1500) { slidAt=now;slideWay=if(f.angle>=0) 1f else -1f }
        if(slidAt>=0) {
            // Woken: slides off to the side it tilts to, and climbs back when things are calm.
            val t=(now-slidAt)/1000f
            if(t<1.1f) {
                val p=home+Pt(slideWay*f.size*(1.1f*t),f.size*(2.4f*t*t))
                lay(R.drawable.fx_startled,p,b*.74f,f.angle+slideWay*t*1.3f,.22f)
            } else if(t>2.6f && still<1.2f) {
                val up=((t-2.6f)/.8f).coerceIn(0f,1f)
                put(R.drawable.fx_nap,home+Pt(0f,-(1-up)*(home.y+b)),b,b*.658f,f.angle,1f,.36f)
                if(up>=1f) slidAt=-1
            }
            return
        }
        val breath=1f+.018f*sin(now/620f)
        put(R.drawable.fx_nap,home,b,b*.658f*breath,f.angle,1f,.40f)
        for(i in 0..2) {
            val t=((now-began)/1000f/2.6f+i/3f)%1f
            put(Art.Z,home+Pt(b*(.30f+.22f*t),-b*(.30f+.45f*t)),f.size*(.10f+.10f*t),f.size*(.10f+.10f*t),.2f,sin(t*PI.toFloat())*.9f)
        }
    }

    // ---------------------------------------------------------------- on your shoulder
    private var rise=0f
    private var glad=0f
    private fun shoulder(now:Long,f:Face) {
        rise+=(1f-rise)*min(1f,step*3f)
        glad+=((if(f.smile>.45f || f.open>.6f) 1f else 0f)-glad)*min(1f,step*5f)
        val late=(hour>=23 || hour<5) && (now-began)/1000%24 in 14..19
        val art=when { glad>.5f -> R.drawable.fx_laugh;late -> R.drawable.fx_sleepy;else -> R.drawable.fx_calm }
        val b=f.size*(if(art==R.drawable.fx_laugh) 1.0f else 1.16f)
        val hop=if(glad>.5f) abs(sin(now/130f))*.05f else 0f
        // Paws on the shoulder: the person's own outline hides the rest of him.
        val shape=Art.shapes.getValue(art)
        put(art,Pt(f.chin.x+f.size*.96f,f.chin.y+f.size*(.42f-hop)-b*shape*.36f)+Pt(0f,(1-rise)*b*1.4f),b,b*shape*(1+.012f*sin(now/520f)),f.angle*.25f,1f,.20f,true)
    }

    // ---------------------------------------------------------------- a kiss, delivered
    private var puckered=0f
    private var kissAt=-1L
    private var from=Pt(0f,0f)
    private var told=false
    /** Also from a button, for who can't or doesn't want to make the face. */
    @Volatile var kissNow=false
    private fun kiss(now:Long,f:Face?,w:Float,h:Float) {
        puckered=if(f!=null && f.kiss>.55f) puckered+step else 0f
        if((puckered>.3f || kissNow) && (kissAt<0 || now-kissAt>3200)) { kissNow=false;puckered=0f;kissAt=now;told=false;from=f?.lips?:Pt(w/2,h*.6f) }
        if(kissAt<0) return
        val size=f?.size?:(w*.4f)
        val t=(now-kissAt)/1000f
        when {
            t<.6f -> put(Art.HEART,from+Pt(0f,-size*.25f*t),size*.62f*(t/.6f),size*.56f*(t/.6f),.12f*sin(t*14f))
            t<2.3f -> {
                // In from the left below, past the lips, and out at the top right with the heart in front.
                val k=(t-.6f)/1.7f
                val a=Pt(-size,h*.92f)
                val z=Pt(w+size*1.2f,h*.06f)
                val c=from*2f-(a+z)*.5f
                val p=a*((1-k)*(1-k))+c*(2*k*(1-k))+z*(k*k)
                val big=size*1.25f
                val has=k>.42f
                if(!has) put(Art.HEART,from+Pt(0f,-size*.15f),size*.62f,size*.56f)
                lay(R.drawable.fx_fly,p,big,-.12f,.18f)
                if(has) {
                    put(Art.HEART,p+Pt(big*.56f,-big*.16f),size*.56f,size*.5f,.1f*sin(t*16f))
                    for(i in 1..3) put(Art.HEART,p+Pt(-big*(.45f+.18f*i),big*.04f*i),size*.17f/i.toFloat().pow(.5f),size*.15f/i.toFloat().pow(.5f),0f,.8f-.2f*i)
                }
            }
            !told -> { told=true;tell(Happening.Kissed) }
        }
    }

    // ---------------------------------------------------------------- two halves of a heart
    private var usualSize=0f
    private var lean=0f
    private var near=false
    private var whole=0f
    private class Spark(var p:Pt,var v:Pt,val art:Int,val size:Float,var life:Float)
    private val sparks=ArrayList<Spark>()
    private fun hearts(now:Long,f:Face?,w:Float,h:Float) {
        if(f!=null) {
            // Nearer than they usually sit, or simply close to the camera.
            if(usualSize==0f) usualSize=f.size
            if(!near) usualSize+=(f.size-usualSize)*min(1f,step*.35f)
            val want=max((f.size/usualSize-1.08f)/.16f,(f.size/w-.40f)/.10f).coerceIn(0f,1f)
            lean+=(want-lean)*min(1f,step*6f)
        } else lean+=(0f-lean)*min(1f,step*3f)
        val now2=if(near) lean>.35f else lean>.7f
        if(now2!=near) { near=now2;tell(Happening.Leaning(near)) }
        val both=near && theyLean
        val was=whole
        whole+=((if(both) 1f else 0f)-whole)*min(1f,step*4f)
        if(was<.6f && whole>=.6f) repeat(22) {
            val a=dice.nextFloat()*2*PI.toFloat()
            sparks+=Spark(Pt(w/2,h*.15f),Pt(cos(a),sin(a)-.4f)*(w*(.25f+dice.nextFloat()*.5f)),Art.HEART,w*(.03f+dice.nextFloat()*.05f),1f+dice.nextFloat())
        }
        val s=w*.44f
        val beat=1f+.05f*sin(now/(if(both) 170f else 420f))
        if(whole<.97f) {
            // Each has one half at the edge their pictures meet; it comes in as they do.
            val edge=if(leftHalf) w-s*.25f else s*.25f
            val x=edge+(w/2-edge)*max(lean*.55f,whole)
            put(if(leftHalf) Art.LEFT else Art.RIGHT,Pt(x,h*.15f),s*beat,s*.9f*beat,(if(leftHalf) -.1f else .1f)*(1-lean),1f-whole)
        }
        put(Art.HEART,Pt(w/2,h*.15f),s*beat*(.6f+.4f*whole),s*.9f*beat*(.6f+.4f*whole),0f,whole)
        burst(w*.9f)
    }
    private fun burst(gravity:Float) {
        sparks.forEach {
            it.life-=step
            it.v=it.v+Pt(0f,gravity*step)
            it.p=it.p+it.v*step
            put(it.art,it.p,it.size,it.size*(if(it.art==Art.HEART) .9f else 1f),it.v.x*.002f,it.life.coerceIn(0f,1f))
        }
        sparks.removeAll { it.life<=0 }
    }

    // ---------------------------------------------------------------- snow that settles
    private val flakes=ArrayList<Spark>()
    var pile=0f
        private set
    private var shaken=0
    private var shakeWay=0
    private var shakeFrom=0L
    private fun snow(now:Long,f:Face?,w:Float,h:Float,seen:Float) {
        // Three depths: far ones are small and fall behind the person, a few are so near that they are only a soft glow.
        while(flakes.count { it.art==Art.DOT }<4) flakes+=Spark(Pt(dice.nextFloat()*w,-h*(.05f+.6f*dice.nextFloat())),Pt((dice.nextFloat()-.5f)*w*.10f,h*(.26f+dice.nextFloat()*.10f)),Art.DOT,w*(.07f+dice.nextFloat()*.06f),1f)
        while(flakes.size<50) flakes+=Spark(Pt(dice.nextFloat()*w,if(now-began<200) dice.nextFloat()*h else -h*.04f*dice.nextFloat()),Pt((dice.nextFloat()-.5f)*w*.05f,h*(.08f+dice.nextFloat()*.12f)),Art.FLAKE,w*(.012f+dice.nextFloat()*.026f),1f)
        flakes.forEach {
            it.p=it.p+Pt(it.v.x+sin(now/900f+it.size*40)*w*.02f,it.v.y)*step
            // What meets the head stays on it.
            if(f!=null && it.art==Art.FLAKE && it.p.y in f.at(0f,.75f).y..f.at(0f,.35f).y && abs(it.p.x-f.eyes.x)<f.size*.5f) it.life=0f
            // Small ones are far away: they fall behind the person.
            if(it.art==Art.DOT) put(Art.DOT,it.p,it.size,it.size,0f,.30f) else put(Art.FLAKE,it.p,it.size,it.size,0f,.92f,0f,it.size<w*.024f)
        }
        flakes.removeAll { it.p.y>h*1.08f || it.life<=0 }
        // It lies on the grass, too.
        if(filter==Filter.Garden) { ground=min(1f,ground+step/12f);for(i in 0..2) put(R.drawable.fx_snow_drift,Pt(w*(.12f+.38f*i),h*1.005f-h*.045f*ground),w*.56f*(if(i%2==0) 1f else -1f),w*.56f*.467f*(.35f+.65f*ground),0f,min(1f,ground*3)) }
        if(f==null) { burst(h);return }
        pile=min(1f,pile+step/16f)
        // Three quick turns of the head shake it off.
        val speed=before?.let { (f.turn-it.turn)/step.coerceAtLeast(.016f)+(f.eyes.x-it.eyes.x)/f.size/step.coerceAtLeast(.016f)*.6f }?:0f
        val way=if(speed>1.1f) 1 else if(speed<-1.1f) -1 else 0
        if(way!=0 && way!=shakeWay) {
            if(now-shakeFrom>1600) { shaken=0;shakeFrom=now }
            shakeWay=way
            if(++shaken>=3 && pile>.12f) {
                repeat((10+34*pile).toInt()) {
                    val a=f.brow[dice.nextInt(f.brow.size)]
                    sparks+=Spark(a+Pt(0f,-f.size*.2f),Pt((dice.nextFloat()-.5f)*f.size*4f,-f.size*(.6f+dice.nextFloat()*1.6f)),Art.DOT,f.size*(.05f+dice.nextFloat()*.09f),1.1f+dice.nextFloat()*.5f)
                }
                pile=0f
                shaken=0
            }
        }
        veil=seen
        if(pile>.04f) {
            // It gets higher as it falls: the cap's lower edge stays on the hair.
            val high=.30f+.70f*pile
            for(p in lies()) {
                val wide=f.size*p.wide
                val tall=wide*.56f*high*p.deep
                put(R.drawable.fx_snow_cap,f.at(p.right-f.turn*.06f,p.up+tall/f.size*.5f),wide,tall,f.angle+p.lean,min(1f,pile*4),.22f*pile)
                // Beneath what was put in the hair after it.
                if(p.under) out.add(0,out.removeAt(out.size-1))
            }
            for(side in listOf(-1f,1f)) {
                val across=f.size*.92f
                // Mirrored for the left shoulder: a picture turned over is one with less than no width.
                put(R.drawable.fx_snow_drift,Pt(f.chin.x+side*f.size*.80f,f.chin.y+f.size*.30f),across*side,across*.467f*high,0f,min(1f,pile*3),.18f*pile)
            }
        }
        veil=1f
        burst(h*1.6f)
    }

    private var ground=0f
    /** Where the snow's lower edge lies, in face widths from between the eyes, and how wide it is: on the hair, or on what is worn over it. */
    private class Lie(val right:Float,val up:Float,val wide:Float,val deep:Float=1f,val lean:Float=0f,val under:Boolean=false)
    private fun lies()=when(filter) {
        Filter.Beanie -> listOf(Lie(0f,1.02f,.98f,.62f),Lie(0f,1.44f,.30f,.8f))
        Filter.Santa -> listOf(Lie(.10f,1.07f,.92f,.55f,.10f),Lie(0f,.42f,1.40f,.16f))
        Filter.Party -> listOf(Lie(0f,.40f,1.36f,.8f),Lie(.03f,1.48f,.24f,.8f,.05f))
        Filter.Crown -> listOf(Lie(0f,.62f,1.16f,.75f))
        Filter.Bow -> listOf(Lie(.35f,.76f,.42f,.5f,.2f),Lie(0f,.40f,1.36f,1f,0f,true))
        Filter.Whity -> listOf(Lie(0f,.44f,.98f,.95f))
        Filter.Nap -> if(slidAt>=0) listOf(Lie(0f,.40f,1.36f)) else listOf(Lie(-.30f,.80f,.44f,.62f,-.22f),Lie(0f,.40f,1.36f,.34f,0f,true))
        else -> listOf(Lie(0f,.40f,1.36f))
    }

    // ---------------------------------------------------------------- catch the treat
    private val treats=ArrayList<Spark>()
    private var nextTreat=0L
    var score=0
        private set
    private var munch=0f
    private fun treats(now:Long,f:Face?,w:Float,h:Float) {
        munch=max(0f,munch-step*3)
        if(f!=null && now>=nextTreat && treats.size<3) {
            // Within reach: nobody has to leave the picture for a biscuit.
            val x=(f.eyes.x+(dice.nextFloat()-.5f)*f.size*3.2f).coerceIn(w*.12f,w*.88f)
            treats+=Spark(Pt(x,-w*.08f),Pt(0f,h*(.26f+min(score,20)*.012f)),TREATS[dice.nextInt(TREATS.size)],f.size*.42f,1f)
            nextTreat=now+900+dice.nextInt(700)
        }
        treats.forEach {
            it.p=it.p+it.v*step
            if(f!=null && f.open>.3f && it.p.to(f.lips)<f.size*.34f) {
                it.life=0f
                munch=1f
                score++
                tell(Happening.Caught(score))
                repeat(9) { _-> val a=dice.nextFloat()*2*PI.toFloat();sparks+=Spark(f.lips,Pt(cos(a),sin(a)-.5f)*(f.size*(.7f+dice.nextFloat())),Art.HEART,f.size*(.05f+dice.nextFloat()*.06f),.5f+dice.nextFloat()*.3f) }
            } else put(it.art,it.p,it.size,it.size,sin(it.p.y/h*7)*.35f,1f,.16f)
        }
        treats.removeAll { it.life<=0 || it.p.y>h*1.1f }
        // Whity cheers from the corner.
        val b=w*.30f
        val art=if(munch>0) R.drawable.fx_laugh else R.drawable.fx_calm
        lay(art,Pt(w-b*.52f,h-b*Art.shapes.getValue(art)*.47f-munch*b*.10f),b,0f,.24f)
        burst(h)
    }
    // ---------------------------------------------------------------- in the garden
    private val floats=ArrayList<Spark>()
    private fun garden(now:Long,w:Float,h:Float) {
        val night=hour>=19 || hour<6
        while(floats.size<(if(night) 9 else 7)) floats+=Spark(Pt(dice.nextFloat()*w,h*(.35f+.55f*dice.nextFloat())),Pt(w*(.015f+.03f*dice.nextFloat()),0f),if(night) Art.FIREFLY else Art.PETAL,w*(.018f+.022f*dice.nextFloat()),dice.nextFloat()*6)
        floats.forEachIndexed { i,it->
            it.p=Pt((it.p.x+it.v.x*step)%w,it.p.y+sin(now/900f+it.life)*h*.02f*step+if(night) 0f else h*.018f*step)
            if(it.p.y>h) it.p=Pt(dice.nextFloat()*w,h*.3f)
            if(night) put(Art.FIREFLY,it.p,it.size*2.4f,it.size*2.4f,0f,(.5f+.5f*sin(now/430f+it.life*3)).pow(2),0f,i%2==0)
            else put(Art.PETAL,it.p,it.size,it.size*.7f,now/1100f+it.life,.9f,0f,i%2==0)
        }
        // The nearest grass and flowers grow in front of the person.
        val sway=sin(now/1500f)*w*.006f
        val tall=max(h*.17f,w*.20f)
        put(if(night) Art.GRASS_NIGHT else Art.GRASS,Pt(w/2+sway,h-tall*.44f),w*1.06f,tall)
    }
    companion object {
        val TREATS=intArrayOf(Sky.drawable.whity_treat_cookie,Sky.drawable.whity_treat_bone,Sky.drawable.whity_treat_cupcake,Sky.drawable.whity_treat_laddoo,
            Sky.drawable.whity_treat_gujiya,Sky.drawable.whity_treat_ice_cream,Sky.drawable.whity_treat_momo)
    }
}
