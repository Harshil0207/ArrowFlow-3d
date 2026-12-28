package dev.arrowflow.renderer

import dev.arrowflow.feature.*
import dev.arrowflow.domain.*
import kotlin.math.*

data class Pose(val color: V, val vertices: List<V>?, val hidden: Boolean=false)
private fun V.mix(other: V,t: Float) = this*(1-t)+other*t
private fun smooth(t: Float): Float {
    val v=t.coerceIn(0f,1f)
    return v*v*(3-2*v)
}

/** The tail slides along the sampled fillets. The tip runs on the final tangent.
 * Rings behind the tail collapse onto it without changing index topology. */
class ArrowMotion(val board: GameBoard,val part: Part) {
    private val mesh=part.mesh
    private val rings=mesh.rings
    private val ringSize=(mesh.vertices.size-2)/rings.size
    private val neck=rings.size-6
    private val tip=mesh.vertices.last()
    private val axis=mesh.normals.last()
    private val lengths=FloatArray(rings.size).apply {
        for (i in 1 until size) {
            val d=rings[i]-rings[i-1]
            this[i]=this[i-1]+sqrt(d.dot(d))
        }
    }
    fun pose(frame: PlayFrame): Pose {
        val id=requireNotNull(part.id)
        val base=if (id in frame.available) Finish.AVAILABLE.rgb else Finish.BLOCKED.rgb
        if (id in frame.removed) return Pose(base,null,true)
        val action=frame.action
        val t=frame.fraction
        if (action?.id==id) {
            if (action.escape!=null) {
                val travel=(board.world(action.escape.boundary)-tip).dot(axis)+1.3f
                return Pose(Finish.SELECTED.rgb.mix(Finish.ESCAPING.rgb,smooth(t*4)),
                    escape(smooth(t),travel))
            }
            val shake=V(.12f*sin(6*PI.toFloat()*t)*(1-t),0f,0f)
            return Pose(base.mix(V(.94f,.024f,.032f),smooth((1-t)*3)),mesh.vertices.map { it+shake })
        }
        if (action?.blocker==id) return Pose(base.mix(V(.92f,.27f,.035f),sin(PI.toFloat()*t)),null)
        if (frame.pressed==id) return Pose(Finish.SELECTED.rgb,mesh.vertices.map { it+V(0f,0f,.08f) })
        if (frame.hint==id) return Pose(Finish.ESCAPING.rgb,null)
        return Pose(base,null)
    }

    private fun escape(t: Float,travel: Float): List<V> {
        val headAdvance=(lengths[neck]+.51f+travel)*t
        val tailDistance=headAdvance
        var k=0
        while (k<neck && lengths[k+1]<tailDistance) k++
        val tail=if (k==neck) rings[neck]+axis*(tailDistance-lengths[neck])
            else rings[k].mix(rings[k+1],(tailDistance-lengths[k])/(lengths[k+1]-lengths[k]))
        val firstLive=min(k,neck-1)
        val lift=V(0f,0f,.19f*sin(t*PI.toFloat()))
        val scale=1f-.97f*smooth((t-.76f)/.24f)
        val end=tip+axis*headAdvance
        val result=ArrayList<V>(mesh.vertices.size)
        for (i in rings.indices) {
            val center=when {
                i>=neck -> end+(rings[i]-tip)*scale
                lengths[i]<tailDistance -> tail
                else -> rings[i]
            }
            val radius=if (i<firstLive) 0f else scale
            val profile=if (i==firstLive && tailDistance>0f) i+1 else i
            val origin=center+lift
            val ring=rings[profile]
            for (j in 0 until ringSize) {
                val v=mesh.vertices[profile*ringSize+j]
                result.add(V(origin.x+(v.x-ring.x)*radius,origin.y+(v.y-ring.y)*radius,origin.z+(v.z-ring.z)*radius))
            }
        }
        result.add(tail+lift)
        result.add(end+lift)
        return result
    }
}
