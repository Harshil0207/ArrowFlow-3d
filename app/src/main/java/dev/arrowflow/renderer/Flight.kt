package dev.arrowflow.renderer

import dev.arrowflow.domain.Direction
import kotlin.math.max

/** Convert the actual window edge back into the zoomed board's coordinate space. */
internal data class FlightBounds(val left:Float,val top:Float,val scale:Float,val width:Float,val height:Float) {
    fun exit(direction:Direction,x:Float,y:Float,margin:Float):Float {
        val distance=when(direction) {
            Direction.LEFT -> x+left/scale
            Direction.RIGHT -> (width-left)/scale-x
            Direction.UP -> y+top/scale
            Direction.DOWN -> (height-top)/scale-y
            else -> error("Only planar exits are supported")
        }
        return max(0f,distance)+margin
    }
}

internal fun travel(fraction:Float,length:Float,exit:Float):Float {
    val t=fraction.coerceIn(0f,1f)
    return t*t*(3f-2f*t)*(length+exit)
}
