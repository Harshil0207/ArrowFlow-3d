package dev.arrowflow.engine

import dev.arrowflow.data.Campaign
import dev.arrowflow.domain.*
import dev.arrowflow.feature.PlayController
import dev.arrowflow.renderer.*
import org.junit.Assert.*
import org.junit.Test

/** Work-count and identity checks are independent of host speed. */
class PerformanceTest {
    @Test fun unsignedContactDistancesAndSignedIds() {
        fun arrow(id: Int,x: Int)=Arrow(id,listOf(Cell(x,0),Cell(x+1,0)),Direction.RIGHT)
        val b=GameBoard(Int.MAX_VALUE,1,1,listOf(arrow(-1,0),
            arrow(Int.MIN_VALUE,Int.MAX_VALUE-3),arrow(Int.MAX_VALUE,8)))
        assertEquals(listOf(Int.MAX_VALUE,Int.MIN_VALUE),ArrowEngine.dependencies(b).blockers[-1])
        assertEquals(listOf(Int.MIN_VALUE,Int.MAX_VALUE,-1),ArrowEngine.solve(b))
    }

    @Test fun indexedContactsMatchExhaustiveScan() {
        val arrows = List(2000) { i ->
            val y = i*3
            Arrow(i,listOf(Cell(0,y),Cell(2,y)),Direction.RIGHT)
        }
        val board = GameBoard(10,6000,1,arrows)
        val shapes = arrows.map(::ArrowGeometry)
        val bands = Bands()
        shapes.forEach(bands::add)
        val visits = shapes.sumOf { bands.candidates(it.head.corridor(board),shapes).size }
        assertTrue("Broad phase examined $visits candidates",visits < shapes.size*3)
        val campaign = Campaign()
        for (number in 80..100) {
            val b = requireNotNull(campaign.load(number)).board
            val geometry = b.arrows.map(::ArrowGeometry)
            val index = Bands()
            geometry.forEach(index::add)
            assertEquals(buildGraph(b,geometry).blockers,buildGraph(b,geometry,index).blockers)
        }
    }

    @Test(timeout=30000) fun repeatedCampaignReplaysKeepImmutableSnapshots() {
        val campaign=Campaign()
        val level=requireNotNull(campaign.find(100))
        assertSame(level,campaign.find(100))
        val game=PlayController(level.level,3)
        val session=PuzzleSession(level.level)
        val moves=session.availableMoves()
        repeat(10000) { assertSame(moves,session.availableMoves()) }
        repeat(100) {
            game.restart()
            for (id in level.solution) {
                val before=game.frame
                assertTrue(game.press(id))
                game.release(id)
                val token=requireNotNull(game.frame.action)
                assertFalse(game.press(id))
                repeat(5) {
                    game.advance(token,token.duration/5)
                    assertSame(before.removed,game.frame.removed)
                }
                game.advance(token,token.duration)
                assertTrue(game.presented(token))
                assertFalse(game.presented(token))
                assertFalse(id in before.removed)
            }
            assertEquals(0,game.frame.remaining)
            assertEquals(3,game.frame.lives)
        }
    }

    @Test fun qualityLimitsAndGeometryBudget() {
        for (choice in GraphicsQuality.entries) {
            assertEquals(GraphicsQuality.Economy,chooseQuality(choice,true,false,8))
        }
        assertEquals(GraphicsQuality.High,chooseQuality(GraphicsQuality.Auto,false,false,8))
        assertEquals(GraphicsQuality.Balanced,chooseQuality(GraphicsQuality.Auto,false,false,6))
        assertEquals(GraphicsQuality.Economy,chooseQuality(GraphicsQuality.Auto,false,true,8))
        val board=requireNotNull(Campaign().load(100)).board
        val scene=SceneAdapter().snapshot(board)
        val batches=scene.batches()
        assertTrue(batches.size < scene.parts.size)
        assertEquals(scene.parts.sumOf { it.mesh.indices.size },batches.sumOf { it.mesh.indices.size })
        println("Level 100 parts=${scene.parts.size} batches=${batches.size} png=${porcelain.size}")
    }
}
