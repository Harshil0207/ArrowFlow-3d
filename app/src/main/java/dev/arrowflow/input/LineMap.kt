package dev.arrowflow.input

import dev.arrowflow.domain.*
import kotlin.math.*

/** One uniform projection for painting, touch and motion. */
class LineMap(val board:GameBoard,val width:Int,val height:Int,val density:Float,private val piece:Piece=Piece.Classic,
              val heartGrid:Boolean=false,val masked:Boolean=false,val silhouette:List<String>?=null) {
    val gridStride = if(heartGrid || board.arrows.all { a -> a.path.all { it.x%2==0 && it.y%2==0 } }) 2 else 1
    private val inset=if(gridStride==2 && board.arrows.size>=16) 3.6f else 1.2f
    val step=min(width/(board.width+inset),height/(board.height+inset))
    // Keep gaps open on low-density phones and let pinch zoom expand fine routes.
    val maxZoom=(14f*density/step).coerceIn(4f,14f)
    val pen=(step*gridStride*.205f).coerceIn(min(1.25f,step*.34f),4.2f*density)
    val head=(step*gridStride*.66f).coerceIn(pen*2.65f,14f*density)
    fun x(p:Cell)=width*.5f+(p.x-(board.width-1)*.5f)*step
    fun y(p:Cell)=height*.5f+(p.y-(board.height-1)*.5f)*step

    // Sample the same rounded centreline for both rendering and picking.
    val routes=board.arrows.associate { it.id to project(it.path) }
    private fun project(points:List<Cell>):FloatArray {
        val radius=when(piece) {
            Piece.Curve,Piece.Circle -> 3f
            Piece.Heart,Piece.Diamond -> .49f
            else -> .14f
        }
        val samples=when { radius>1f -> 10;radius>.2f -> 5;else -> 2 }
        val route=FloatArray(4+2*(1+samples)*(points.size-2))
        var index=0
        fun add(x:Float,y:Float) { route[index++]=x;route[index++]=y }
        add(x(points.first()),y(points.first()))
        for(i in 1 until points.lastIndex) {
            val a=points[i-1]
            val b=points[i]
            val c=points[i+1]
            val r=step*min(radius,.49f*min(abs(b.x-a.x)+abs(b.y-a.y),abs(b.x-c.x)+abs(b.y-c.y)))
            for(j in 0..samples) {
                val t=j.toFloat()/samples
                val u=1-t
                add(x(b)+r*(u*u*(a.x-b.x).sign+t*t*(c.x-b.x).sign),
                    y(b)+r*(u*u*(a.y-b.y).sign+t*t*(c.y-b.y).sign))
            }
        }
        add(x(points.last()),y(points.last()))
        return route
    }

    fun hit(px:Float,py:Float,removed:Set<Int>):Arrow? {
        var winner:Arrow?=null
        var best=min(18f*density,max(step*.76f,6f*density))
        var second=Float.MAX_VALUE
        for(a in board.arrows) {
            if(a.id in removed) continue
            var distance=Float.MAX_VALUE
            val route=routes.getValue(a.id)
            for(i in 2 until route.size step 2) {
                val ax=route[i-2]
                val ay=route[i-1]
                val bx=route[i]-ax
                val by=route[i+1]-ay
                val t=(((px-ax)*bx+(py-ay)*by)/(bx*bx+by*by).coerceAtLeast(.000001f)).coerceIn(0f,1f)
                val dx=px-ax-t*bx
                val dy=py-ay-t*by
                distance=min(distance,dx*dx+dy*dy)
            }
            distance=sqrt(distance)
            if(distance<best) {
                if(winner!=null) second=best
                best=distance
                winner=a
            } else second=min(second,distance)
        }
        return winner?.takeIf { best<=pen || second-best>min(density,step*.13f) }
    }
}
