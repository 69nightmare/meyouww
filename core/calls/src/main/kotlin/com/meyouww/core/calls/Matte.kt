package com.meyouww.core.calls

import java.nio.ByteBuffer
import kotlin.math.*

/**
 * Turns the model's rough outline of a person (256 by 256 spots) into one that follows single hairs.
 *
 * A guided filter: around every spot of the edge it looks for the colours that tell the person from what is behind, as
 * alpha = a · (colour − average colour) + average alpha. These few numbers are smooth, so they can be stretched over the
 * full picture, and there each pixel's own colour decides (WhityStage's REFINE). Away from the edge there is nothing to do.
 */
internal class Matte(private val side:Int=256,private val reach:Int=5,private val eps:Float=.0009f) {
    private val n=side*side
    private val r=FloatArray(n);private val g=FloatArray(n);private val b=FloatArray(n)
    private val mr=FloatArray(n);private val mg=FloatArray(n);private val mb=FloatArray(n);private val mp=FloatArray(n)
    private val rr=FloatArray(n);private val rg=FloatArray(n);private val rb=FloatArray(n)
    private val gg=FloatArray(n);private val gb=FloatArray(n);private val bb=FloatArray(n)
    private val rp=FloatArray(n);private val gp=FloatArray(n);private val bp=FloatArray(n)
    private val a0=FloatArray(n);private val a1=FloatArray(n);private val a2=FloatArray(n);private val b0=FloatArray(n)
    private val work=FloatArray(n)

    /** [rgba]: the picture. [p]: the rough outline, 0 to 1. [lines] gets a (three colours) and the average alpha, [mean] the average colour. */
    fun solve(rgba:ByteBuffer,p:FloatArray,lines:ByteBuffer,mean:ByteBuffer) {
        for(i in 0 until n) {
            r[i]=(rgba.get(i*4).toInt() and 255)/255f
            g[i]=(rgba.get(i*4+1).toInt() and 255)/255f
            b[i]=(rgba.get(i*4+2).toInt() and 255)/255f
        }
        average(r,mr);average(g,mg);average(b,mb);average(p,mp)
        product(r,r,rr);product(r,g,rg);product(r,b,rb);product(g,g,gg);product(g,b,gb);product(b,b,bb)
        product(r,p,rp);product(g,p,gp);product(b,p,bp)
        for(i in 0 until n) {
            val m=mp[i]
            if(m<.004f || m>.996f) { a0[i]=0f;a1[i]=0f;a2[i]=0f;b0[i]=m;continue }
            val xr=mr[i];val xg=mg[i];val xb=mb[i]
            val s11=rr[i]-xr*xr+eps;val s12=rg[i]-xr*xg;val s13=rb[i]-xr*xb
            val s22=gg[i]-xg*xg+eps;val s23=gb[i]-xg*xb;val s33=bb[i]-xb*xb+eps
            val c1=rp[i]-xr*m;val c2=gp[i]-xg*m;val c3=bp[i]-xb*m
            val i11=s22*s33-s23*s23;val i12=s13*s23-s12*s33;val i13=s12*s23-s13*s22
            val i22=s11*s33-s13*s13;val i23=s12*s13-s11*s23;val i33=s11*s22-s12*s12
            val det=s11*i11+s12*i12+s13*i13
            if(det<1e-12f) { a0[i]=0f;a1[i]=0f;a2[i]=0f;b0[i]=m;continue }
            val x=(i11*c1+i12*c2+i13*c3)/det
            val y=(i12*c1+i22*c2+i23*c3)/det
            val z=(i13*c1+i23*c2+i33*c3)/det
            a0[i]=x;a1[i]=y;a2[i]=z
            b0[i]=m-x*xr-y*xg-z*xb
        }
        average(a0,rr);average(a1,gg);average(a2,bb);average(b0,rg)
        for(i in 0 until n) {
            // Around the average colour, so that eight bits are enough for each number.
            val middle=rr[i]*mr[i]+gg[i]*mg[i]+bb[i]*mb[i]+rg[i]
            lines.put(i*4,slope(rr[i]));lines.put(i*4+1,slope(gg[i]));lines.put(i*4+2,slope(bb[i]));lines.put(i*4+3,byte(middle))
            mean.put(i*4,byte(mr[i]));mean.put(i*4+1,byte(mg[i]));mean.put(i*4+2,byte(mb[i]));mean.put(i*4+3,byte(p[i]))
        }
    }
    private fun byte(v:Float)=(v.coerceIn(0f,1f)*255f+.5f).toInt().toByte()
    private fun slope(v:Float)=byte(v/STEEP+128f/255f)
    private fun product(x:FloatArray,y:FloatArray,out:FloatArray) { for(i in 0 until n) work2[i]=x[i]*y[i];average(work2,out) }
    private val work2=FloatArray(n)
    /** The average over a square, whatever its size, with running sums: along the rows, then down the columns. */
    private fun average(from:FloatArray,to:FloatArray) {
        for(y in 0 until side) {
            val o=y*side
            var s=0f
            for(k in 0..reach) s+=from[o+k]
            for(x in 0 until side) {
                val lo=max(0,x-reach)
                val hi=min(side-1,x+reach)
                work[o+x]=s/(hi-lo+1)
                if(x+reach+1<side) s+=from[o+x+reach+1]
                if(x-reach>=0) s-=from[o+x-reach]
            }
        }
        val sum=column
        sum.fill(0f)
        for(k in 0..reach) for(x in 0 until side) sum[x]+=work[k*side+x]
        for(y in 0 until side) {
            val o=y*side
            val part=1f/(min(side-1,y+reach)-max(0,y-reach)+1)
            for(x in 0 until side) to[o+x]=sum[x]*part
            if(y+reach+1<side) { val q=(y+reach+1)*side;for(x in 0 until side) sum[x]+=work[q+x] }
            if(y-reach>=0) { val q=(y-reach)*side;for(x in 0 until side) sum[x]-=work[q+x] }
        }
    }
    private val column=FloatArray(side)
    companion object { const val STEEP=16f }
}

/** The light in the room, for what is laid over the picture: how bright, which colour, and from which side. */
internal data class RoomLight(val r:Float=1f,val g:Float=1f,val b:Float=1f,val side:Float=0f) {
    fun towards(o:RoomLight,k:Float)=RoomLight(r+(o.r-r)*k,g+(o.g-g)*k,b+(o.b-b)*k,side+(o.side-side)*k)
    companion object {
        /**
         * From a small picture. How bright comes from its brightest parts, and the side from comparing the two cheeks with
         * each other, never from how light or dark somebody's skin is. [left] and [right]: spots in the small picture.
         */
        fun of(rgba:ByteBuffer,side:Int,left:Pt?=null,right:Pt?=null,wide:Float=0f):RoomLight {
            val count=IntArray(64)
            var sr=0.0;var sg=0.0;var sb=0.0;var n=0
            for(y in 0 until side step 3) for(x in 0 until side step 3) {
                val i=(y*side+x)*4
                val r=rgba.get(i).toInt() and 255;val g=rgba.get(i+1).toInt() and 255;val b=rgba.get(i+2).toInt() and 255
                // The black outside the picture.
                if(r+g+b==0) continue
                n++;count[(r*77+g*150+b*29 shr 8) shr 2]++
                sr+=r;sg+=g;sb+=b
            }
            if(n<200) return RoomLight()
            var bright=63
            var over=0
            while(bright>0) { over+=count[bright];if(over>n*.08) break;bright-- }
            val level=.34f+.70f*(bright/54f).coerceAtMost(1.02f)
            // Half of what the room's average colour is away from grey: walls have colours of their own.
            val grey=((sr+sg+sb)/3).coerceAtLeast(1.0)
            fun tone(v:Double)=(1+(v/grey-1)*.45).toFloat().coerceIn(.84f,1.16f)
            var lean=0f
            if(left!=null && right!=null) {
                val a=spot(rgba,side,left,wide)
                val b=spot(rgba,side,right,wide)
                if(a>4 && b>4) lean=((b-a)/(a+b)*1.5f).coerceIn(-.38f,.38f)
            }
            return RoomLight(level*tone(sr),level*tone(sg),level*tone(sb),lean)
        }
        private fun spot(rgba:ByteBuffer,side:Int,at:Pt,wide:Float):Float {
            var s=0f
            var n=0
            val d=max(1,(wide/4).toInt())
            for(j in -4..4) for(i in -4..4) {
                val x=(at.x+i*d/2f).toInt()
                val y=(at.y+j*d/2f).toInt()
                if(x !in 0 until side || y !in 0 until side) continue
                val k=(y*side+x)*4
                s+=(rgba.get(k).toInt() and 255)*.3f+(rgba.get(k+1).toInt() and 255)*.59f+(rgba.get(k+2).toInt() and 255)*.11f
                n++
            }
            return if(n==0) 0f else s/n
        }
    }
}
