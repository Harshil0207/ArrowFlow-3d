package dev.arrowflow.levels

import dev.arrowflow.data.Campaign
import dev.arrowflow.domain.*
import dev.arrowflow.engine.*
import org.junit.Assert.*
import org.junit.Test

class FreePathsTest {
    @Test fun fullRoutesAreDistinctAndTouchable() {
        val source=Campaign(woven=false).load(301)!!
        val shapes=mutableSetOf<List<Cell>>()
        for(piece in Piece.entries) {
            val board=FreePaths.design(source,piece)
            assertTrue(shapes.add(FreePaths.preview(piece).arrows.single().path))
            assertEquals(board,FreePaths.design(source,piece))
            for((w,h) in listOf(320 to 404,720 to 1120,1280 to 632)) {
                val map=dev.arrowflow.input.LineMap(board,w,h,1f,piece)
                for(a in board.arrows) {
                    val points=map.routes.getValue(a.id)
                    for(i in listOf(0,points.size/4*2,points.size-2)) {
                        assertEquals("$piece ${a.id}",a.id,map.hit(points[i],points[i+1],emptySet())?.id)
                        assertNotEquals(a.id,map.hit(points[i],points[i+1],setOf(a.id))?.id)
                    }
                }
            }
        }
    }
    @Test fun equivalentExits() {
        val campaign=Campaign(woven=false)
        val fallback=mutableSetOf<Int>()
        val sources=(1..105).map { campaign.load(it)!! }+listOf(201,301).map { campaign.load(it)!! }+
            challenges.map { DailyPuzzle.create(20401,it.slot).level }
        for(level in sources) {
            val graph=ArrowEngine.dependencies(level.board).blockers
            for(piece in Piece.entries) {
                val board=FreePaths.design(level,piece)
                if(level.number==8 && piece==Piece.Classic) {
                    assertEquals(25,board.width)
                    assertEquals(13,board.arrows.size)
                }
                if(board===level.board && piece!=Piece.Classic) fallback.add(level.number)
                assertEquals(graph,LevelAnalysis.evaluate(level.copy(board=board)).graph.blockers)
                assertEquals(ArrowEngine.solve(level.board),ArrowEngine.solve(board))
            }
        }
        assertTrue(fallback.toString(),fallback.isEmpty())
    }
}
