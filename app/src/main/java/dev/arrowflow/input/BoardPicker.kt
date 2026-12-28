package dev.arrowflow.input

import dev.arrowflow.domain.*
import dev.arrowflow.renderer.*
import kotlin.math.*

/** Project the actual triangles with the same orthographic basis as both renderers. */
class BoardPicker(scene: BoardScene, width: Int, height: Int, private val padding: Float,
                  tilt: Float = if (scene.board.depth>1) .62f else .19f) : Picking {
    private val fit = scene.board.fit(width.toFloat()/height,tilt)
    private val midX = width*.5f
    private val midY = height*.5f
    private val scale = midY/fit.halfH
    fun screen(v: V) = V(midX+v.dot(fit.right)*scale,midY-v.dot(fit.vertical)*scale,v.dot(fit.eye))

    private class Target(val arrow: Arrow, val points: List<V>, val indices: IntArray) {
        val left = points.minOf { it.x }
        val right = points.maxOf { it.x }
        val top = points.minOf { it.y }
        val bottom = points.maxOf { it.y }
    }
    private val byId = scene.board.arrows.associateBy { it.id }
    private val targets = scene.parts.mapNotNull { part ->
        val arrow = byId[part.id] ?: return@mapNotNull null
        Target(arrow,part.mesh.vertices.map(::screen),part.mesh.indices)
    }
    override fun pick(xPixels: Float, yPixels: Float) = hit(xPixels,yPixels,emptySet())

    fun hit(x: Float, y: Float, removed: Set<Int>): Arrow? {
        if (x !in 0f..2*midX || y !in 0f..2*midY) return null
        var direct: Arrow? = null
        var depth = Float.NEGATIVE_INFINITY
        var nearest: Arrow? = null
        var best = padding
        var next = Float.POSITIVE_INFINITY
        for (t in targets) {
            if (t.arrow.id in removed || x<t.left-padding || x>t.right+padding ||
                y<t.top-padding || y>t.bottom+padding) continue
            var distance = Float.POSITIVE_INFINITY
            for (i in t.indices.indices step 3) {
                val a = t.points[t.indices[i]]
                val b = t.points[t.indices[i+1]]
                val c = t.points[t.indices[i+2]]
                val dx = x-a.x
                val dy = y-a.y
                val bx = b.x-a.x
                val by = b.y-a.y
                val cx = c.x-a.x
                val cy = c.y-a.y
                val det = bx*cy-by*cx
                if (abs(det)>.00001f) {
                    val s = (dx*cy-dy*cx)/det
                    val u = (bx*dy-by*dx)/det
                    if (s>=-.0001f && u>=-.0001f && s+u<=1.0001f) {
                        val z = a.z+s*(b.z-a.z)+u*(c.z-a.z)
                        if (z>depth) { direct=t.arrow; depth=z }
                    }
                }
                if (direct==null) {
                    distance = minOf(distance,edge(x,y,a,b),edge(x,y,b,c),edge(x,y,c,a))
                }
            }
            if (distance<best) {
                next=best.takeIf { nearest!=null } ?: next
                nearest=t.arrow
                best=distance
            } else next=minOf(next,distance)
        }
        return direct ?: nearest?.takeIf { next-best>padding*.12f }
    }

    private fun edge(x: Float,y: Float,a: V,b: V): Float {
        val dx=b.x-a.x
        val dy=b.y-a.y
        val f=(((x-a.x)*dx+(y-a.y)*dy)/max(.00001f,dx*dx+dy*dy)).coerceIn(0f,1f)
        return hypot(x-a.x-f*dx,y-a.y-f*dy)
    }
}
