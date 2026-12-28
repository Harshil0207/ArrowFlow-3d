package dev.arrowflow.renderer

import dev.arrowflow.data.SampleLevels
import dev.arrowflow.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.system.measureNanoTime

class SceneTest {
    @Test fun allLayoutsFitWithClosedGeometry() {
        val adapter = SceneAdapter()
        for (level in SampleLevels.levels) {
            val board = level.board
            val scene = adapter.snapshot(board)
            val cameras = listOf(.35f,1f,2.6f).flatMap { listOf(board.fit(it), board.fit(it,0f), board.fit(it,.85f)) }
            for (part in scene.parts) {
                val mesh = part.mesh
                val edges = mutableMapOf<Pair<Int,Int>,Int>()
                for (triangle in mesh.indices.asList().chunked(3)) {
                    val (a,b,c) = triangle.map { mesh.vertices[it] }
                    val cross = (b-a).cross(c-a)
                    assertTrue(cross.dot(cross)>0f)
                    repeat(3) { j ->
                        val i = triangle[j]
                        val k = triangle[(j+1)%3]
                        val e = minOf(i,k) to maxOf(i,k)
                        edges[e] = (edges[e] ?: 0)+1
                    }
                }
                assertTrue(edges.values.all { it==2 })
                mesh.normals.forEach { assertEquals(1f,it.dot(it),.0001f) }
                for (camera in cameras) for (v in mesh.vertices) {
                    val p = camera.project(v)
                    assertTrue(p.x in -1f..1f && p.y in -1f..1f && p.z in -1f..1f)
                }
                if (part.id != null) {
                    val arrow = board.arrows.single { it.id == part.id }
                    assertEquals(board.world(arrow.path.last()),mesh.vertices.last())
                    assertEquals(board.world(arrow.path.first()),mesh.vertices[mesh.vertices.lastIndex-1])
                    val last = board.world(arrow.path[arrow.path.lastIndex-1])
                    assertEquals((mesh.vertices.last()-last).unit(),mesh.normals.last())
                    for (cell in arrow.path.drop(1).dropLast(1)) {
                        val delta = mesh.vertices.minOf { val d=it-board.world(cell); d.dot(d) }
                        assertTrue(delta<.25f)
                    }
                }
            }
        }
    }

    @Test fun transitionsReuseGeometryAndRemoveCommittedParts() {
        val adapter = SceneAdapter()
        val board = SampleLevels.levels.first().board
        val first = adapter.snapshot(board)
        assertEquals(listOf(Finish.PORCELAIN,Finish.BLOCKED,Finish.AVAILABLE), first.parts.map { it.finish })
        val selected = adapter.snapshot(board,2).parts.last()
        assertSame(first.parts.last().mesh,selected.mesh)
        assertEquals(Finish.SELECTED,selected.finish)
        fun change(state: ArrowState) = adapter.snapshot(board.copy(arrows = listOf(
            board.arrows.first(),board.arrows.last().copy(state=state))))
        assertEquals(Finish.ESCAPING,change(ArrowState.MOVING).parts.last().finish)
        val final = change(ArrowState.REMOVED)
        assertEquals(2,final.parts.size)
        assertEquals(Finish.AVAILABLE,final.parts.last().finish)
    }

    @Test fun inspectionGallery() {
        val output = File("build/inspection").apply { mkdirs() }
        for (id in listOf(1,2,3,15)) {
            val board = SampleLevels.load(id)!!.board
            val adapter = SceneAdapter()
            val scene = adapter.snapshot(board)
            val glb = scene.glb()
            assertEquals(0x46546c67,glb.getInt(0))
            assertEquals(glb.remaining(),glb.getInt(8))
            File(output,"level-$id.glb").writeBytes(ByteArray(glb.remaining()).also { glb.get(it) })
            val times = List(12) { measureNanoTime { SceneAdapter().snapshot(board).glb() } }.sorted()
            println("level=$id triangles=${scene.parts.sumOf { it.mesh.indices.size/3 }} medianMs=${times[6]/1e6}")
        }
    }
}
