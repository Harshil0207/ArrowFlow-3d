package dev.arrowflow.renderer

import dev.arrowflow.domain.*
import kotlin.math.*

data class V(val x: Float, val y: Float, val z: Float) {
    operator fun plus(b: V) = V(x+b.x, y+b.y, z+b.z)
    operator fun minus(b: V) = V(x-b.x, y-b.y, z-b.z)
    operator fun times(k: Float) = V(x*k, y*k, z*k)
    fun dot(b: V) = x*b.x + y*b.y + z*b.z
    fun cross(b: V) = V(y*b.z-z*b.y, z*b.x-x*b.z, x*b.y-y*b.x)
    fun unit() = this * (1f / sqrt(dot(this)))
    fun values() = floatArrayOf(x,y,z)
}

private val up = V(0f,0f,1f)
private val north = V(0f,1f,0f)
fun GameBoard.world(c: Cell) = V(c.x-(width-1)*.5f, (height-1)*.5f-c.y, c.z+.17f)

data class Mesh(val vertices: List<V>, val normals: List<V>, val indices: IntArray, val rings: List<V> = emptyList())

/** CCW cross sections viewed along the outgoing normal. */
private class Loft(private val bevelSteps:Int=4) {
    val ringSize get()=count
    val points = mutableListOf<V>()
    val centers = mutableListOf<V>()
    val normals = mutableListOf<V>()
    val triangles = mutableListOf<Int>()
    private var count = 0
    private var lastRing = 0

    fun ring(center: V, a: V, b: V, width: Float, height: Float, radius: Float, tilt: Float = 0f) {
        centers.add(center)
        val start = points.size
        val steps = if (width > 1f) 10 else bevelSteps
        for (q in 0..3) for (i in 0..steps) {
            val theta = (q+i.toFloat()/steps)*PI/2
            val nx = cos(theta).toFloat()
            val ny = sin(theta).toFloat()
            val x = (if (q==0 || q==3) width-radius else radius-width) + nx*radius
            val y = (if (q<2) height-radius else radius-height) + ny*radius
            points.add(center + a*x + b*y)
            normals.add(((a*nx + b*ny)*cos(tilt) + a.cross(b)*sin(tilt)).unit())
        }
        lastRing = start
        count = points.size-start
        if (start == 0) return
        for (i in 0 until count) {
            val j = start+i
            val k = start+(i+1)%count
            triangles.addAll(listOf(j-count,k-count,k, j-count,k,j))
        }
    }

    fun cap(center: V, normal: V, first: Boolean) {
        val base = if (first) 0 else lastRing
        val index = points.size
        points.add(center)
        normals.add(normal)
        for (i in 0 until count) {
            val j = base+i
            val k = base+(i+1)%count
            triangles.addAll(if (first) listOf(index,k,j) else listOf(index,j,k))
        }
    }
    fun mesh() = Mesh(points,normals,triangles.toIntArray(),centers)
}

fun boardMesh(board: GameBoard): Mesh {
    val loft = Loft()
    val x = V(1f,0f,0f)
    fun ring(z: Float, inset: Float, angle: Float) {
        loft.ring(up*z,x,north,board.width*.5f+.32f-inset,board.height*.5f+.32f-inset,
            .58f-inset,angle)
    }
    ring(-.46f,.09f,-1.57f)
    ring(-.43f,.025f,-.65f)
    ring(-.38f,0f,0f)
    ring(-.09f,0f,0f)
    ring(-.035f,.018f,.65f)
    ring(-.008f,.055f,1.18f)
    ring(0f,.095f,1.5707963f)
    loft.cap(up*(-.46f),up*(-1f),true)
    loft.cap(up*0f,up,false)
    return loft.mesh()
}

fun arrowMesh(board: GameBoard, arrow: Arrow, piece:Piece=Piece.Classic): Mesh {
    val p = arrow.path.map(board::world)
    // Small on-screen fillets need fewer sections. Both picking and animation
    // consume this exact topology, independent of device graphics settings.
    val dense=board.arrows.size>=40
    val loft = Loft(if(dense) 2 else 4)
    val arcSteps=if(dense) 5 else 10
    val initial = (p[1]-p[0]).unit()
    var axis = initial
    var side = (if (abs(axis.z)>.9f) north else up).cross(axis).unit()
    // Parallel transport keeps the profile continuous through turns in any plane.
    fun section(at: V, tangent: V, w: Float=.145f, h: Float=.105f, r: Float=.049f,
                slope: Float=0f) {
        val rotation = axis.cross(tangent)
        side = (side + rotation.cross(side) +
            rotation.cross(rotation.cross(side))*(1f/(1f+axis.dot(tangent)))).unit()
        axis = tangent
        loft.ring(at,side,axis.cross(side),w,h,r,slope)
    }
    section(p.first(),axis,.096f,.056f,.026f,-1.57f)
    section(p.first()+axis*.015f,axis,.13f,.09f,.04f,-.7f)
    section(p.first()+axis*.05f,axis)
    // Sculpt the longest straight run. Keep the same ring topology and original
    // six neck/head rings so ArrowMotion can retract every profile along its path.
    val run=(1..p.lastIndex).maxBy { i -> (p[i]-p[i-1]).let { it.dot(it) } }
    fun body(i:Int) {
        if(i!=run || piece==Piece.Classic) return
        val delta=p[i]-p[i-1]
        val direction=delta.unit()
        val start=if(i==1) .07f else .34f
        val room=sqrt(delta.dot(delta))-start-(if(i==p.lastIndex) .53f else .34f)
        val span=minOf(room,if(piece==Piece.Curve || piece==Piece.Bolt) 2.6f else 1.22f)
        val origin=p[i-1]+direction*(start+(room-span)*.38f)
        // On large boards leave more air between adjacent turns.
        val scale=when { board.width>=30 -> .91f; board.width>=20 -> .96f; else -> 1f }
        fun profile(t:Float,width:Float,offset:Float=0f) {
            section(origin+direction*(t*span)+side*(offset*scale),direction,width*scale,.115f,.033f)
        }
        // A pair of outline points defines each cross-section. Sweep the upper
        // and lower edges independently for concave silhouettes such as the star.
        fun outline(x:Float,top:Float,bottom:Float,outerX:Float=x) {
            profile(x,(top-bottom)*.5f,(top+bottom)*.5f)
            if(outerX==x) return
            val base=loft.points.size-loft.ringSize
            for(j in base until loft.points.size) {
                val v=loft.points[j]
                val fraction=abs((v-origin).dot(side))/(maxOf(top,-bottom)*scale)
                loft.points[j]=v+direction*((outerX-x)*span*fraction)
            }
        }
        profile(0f,.14f)
        when(piece) {
            Piece.Diamond -> { profile(.49f,.46f); profile(.51f,.46f) }
            Piece.Circle -> for(k in 1..13) {
                val a=k*PI/14
                profile(.5f-.39f*cos(a).toFloat(),maxOf(.12f,.45f*sin(a).toFloat()))
            }
            Piece.Heart -> {
                outline(.06f,.22f,-.13f)
                outline(.12f,.36f,-.19f)
                outline(.22f,.43f,-.26f)
                outline(.31f,.43f,-.33f)
                outline(.41f,.37f,-.4f)
                outline(.5f,.18f,-.48f)
                outline(.59f,.37f,-.4f)
                outline(.69f,.43f,-.33f)
                outline(.78f,.43f,-.26f)
                outline(.88f,.36f,-.19f)
                outline(.94f,.22f,-.13f)
            }
            Piece.Star -> {
                outline(.08f,.16f,-.09f)
                outline(.29f,.16f,-.12f)
                outline(.35f,.16f,-.42f,.27f)
                outline(.39f,.17f,-.33f)
                outline(.5f,.48f,-.22f)
                outline(.61f,.17f,-.33f)
                outline(.65f,.16f,-.42f,.73f)
                outline(.71f,.16f,-.12f)
                outline(.92f,.16f,-.09f)
            }
            Piece.Curve -> for(k in 1..15) {
                val t=k/16f
                profile(t,.135f,.29f*sin(t*2*PI).toFloat())
            }
            Piece.Bolt -> {
                profile(.38f,.105f,.29f); profile(.41f,.24f,.15f)
                profile(.59f,.24f,-.15f); profile(.62f,.105f,-.29f)
            }
            Piece.Comet -> {
                profile(.27f,.24f); profile(.31f,.105f); profile(.48f,.34f)
                profile(.52f,.11f); profile(.69f,.43f); profile(.73f,.42f)
            }
            Piece.Classic,Piece.Spiral,Piece.Zigzag,Piece.Art -> Unit
        }
        profile(1f,.14f)
    }
    for (i in 1 until p.lastIndex) {
        body(i)
        val a = (p[i]-p[i-1]).unit()
        val b = (p[i+1]-p[i]).unit()
        if (a.dot(b)>.99f) continue
        val center = p[i]-a*.32f+b*.32f
        for (k in 0..arcSteps) {
            val angle = k*PI/(2*arcSteps)
            val s = sin(angle).toFloat()
            val c = cos(angle).toFloat()
            section(center+(a*s-b*c)*.32f,a*c+b*s)
        }
    }
    body(p.lastIndex)
    val tip = p.last()
    val d = (tip-p[p.lastIndex-1]).unit()
    section(tip-d*.51f,d)
    section(tip-d*.49f,d,.19f,.11f,.048f,-.65f)
    section(tip-d*.465f,d,.375f,.117f,.052f,-.6f)
    section(tip-d*.42f,d,.39f,.12f,.052f,.3f)
    section(tip-d*.06f,d,.065f,.065f,.04f,.65f)
    section(tip-d*.018f,d,.021f,.021f,.014f,.8f)
    loft.cap(p.first(),initial*(-1f),true)
    loft.cap(tip,d,false)
    return loft.mesh()
}

data class CameraFit(val eye: V, val right: V, val vertical: V, val halfW: Float, val halfH: Float) {
    fun project(p: V) = V(right.dot(p)/halfW,vertical.dot(p)/halfH,-eye.dot(p)/100f)
}

fun GameBoard.fit(aspect: Float, tilt: Float = if (depth > 1) .62f else .19f): CameraFit {
    require(aspect > 0f && aspect.isFinite())
    val eye = V(if (depth>1) -.48f else 0f,-tilt,1f).unit()
    val right = north.cross(eye).unit()
    val vertical = eye.cross(right)
    fun extent(v: V) = abs(v.x)*(width*.5f+.32f) + abs(v.y)*(height*.5f+.32f) + abs(v.z)*depth
    val h = max(extent(vertical),extent(right)/aspect)*1.09f
    return CameraFit(eye,right,vertical,h*aspect,h)
}
