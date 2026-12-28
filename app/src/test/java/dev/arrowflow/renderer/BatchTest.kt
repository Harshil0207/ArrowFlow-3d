package dev.arrowflow.renderer

import dev.arrowflow.data.SampleLevels
import org.junit.Assert.*
import org.junit.Test

class BatchTest {
    @Test fun denseLayoutPreservesTrianglesAndReducesDraws() {
        val scene = SceneAdapter().snapshot(SampleLevels.levels.last().board)
        val batches = scene.batches()
        assertEquals(Finish.PORCELAIN,batches.first().finish)
        assertEquals(3,batches.size)
        for (b in batches) {
            val original = scene.parts.filter { it.finish == b.finish }
            assertEquals(original.sumOf { it.mesh.indices.size }, b.mesh.indices.size)
            var n = 0
            for (p in original) for (i in p.mesh.indices) {
                assertEquals(p.mesh.vertices[i],b.mesh.vertices[b.mesh.indices[n++]])
            }
        }
    }

    @Test fun largeBatchesSplitAtTriangleBoundaries() {
        val source = SceneAdapter().snapshot(SampleLevels.levels[1].board)
        val part = source.parts[1]
        val batches = BoardScene(source.board,List(100) { part }).batches()
        assertTrue(batches.size>1)
        assertEquals(100*part.mesh.indices.size,batches.sumOf { it.mesh.indices.size })
        assertTrue(batches.all { it.mesh.vertices.size<=65535 && it.mesh.indices.size%3==0 })
    }
}