package dev.arrowflow.feature

import dev.arrowflow.data.SampleLevels
import dev.arrowflow.domain.*
import dev.arrowflow.engine.ArrowEngine
import dev.arrowflow.input.BoardPicker
import dev.arrowflow.renderer.*
import org.junit.Assert.*
import org.junit.Test

class InteractionTest {
    private val cues = mutableListOf<Cue>()
    private val game=PlayController(SampleLevels.levels.first(),3) { cues.add(it) }
    private fun tap(id: Int) {
        if (game.press(id)) game.release(id)
    }
    private fun finish() {
        val a=requireNotNull(game.frame.action)
        game.advance(a,Long.MAX_VALUE)
        assertTrue(game.presented(a))
    }

    @Test fun levelTenLastNanosecondsDoNotLockTheNextTap() {
        val level=requireNotNull(dev.arrowflow.data.Campaign().find(10))
        val controller=PlayController(level.level,3)
        for(id in level.solution) {
            assertTrue(controller.press(id))
            controller.release(id)
            val token=requireNotNull(controller.frame.action)
            controller.advance(token,token.duration-1)
            assertFalse(controller.presented(token))
            assertTrue(controller.frame.fraction<1f)
            controller.advance(token,1)
            assertEquals(1f,controller.frame.fraction,0f)
            assertTrue(controller.presented(token))
        }
        assertEquals(0,controller.frame.remaining)
        assertEquals(3,controller.frame.lives)
    }
    @Test fun tutorialAndCommitHandshake() {
        assertTrue(game.frame.tutorial)
        assertEquals(2,game.frame.hint)
        tap(2)
        val a=game.frame.action!!
        assertEquals(ArrowState.MOVING,game.board.arrows.last().state)
        assertFalse(game.presented(a))
        game.advance(a,a.duration)
        assertEquals(2,game.frame.remaining)
        assertEquals(listOf(2),ArrowEngine.dependencies(game.board).blockers[1])
        assertTrue(game.presented(a))
        assertFalse(game.presented(a))
        assertFalse(game.frame.tutorial)
        assertEquals(setOf(1),game.frame.available)
        game.hint()
        assertEquals(1,game.frame.hint)
        tap(1)
        finish()
        assertEquals(Cue.CLEARED,cues.last())
        assertEquals(0,game.frame.remaining)
        assertFalse(game.press(1))
        game.undo()
        assertEquals(1,game.frame.remaining)
        assertFalse(game.press(2))
    }

    @Test fun blockedRapidTapsAndLives() {
        val before=game.board
        repeat(3) { n ->
            repeat(20) { tap(1); tap(2) }
            assertEquals(2,game.frame.action!!.blocker)
            assertEquals(2-n,game.frame.lives)
            assertEquals(before,game.board)
            finish()
        }
        assertEquals(3,cues.count { it==Cue.INVALID })
        assertFalse(game.press(2))
        game.restart()
        assertEquals(3,game.frame.lives)
        assertEquals(before,game.board)
    }

    @Test fun interruptedMoveAndStaleFrame() {
        tap(2)
        val token=game.frame.action!!
        game.advance(token,token.duration/4)
        game.lifecycle(false)
        game.advance(token,token.duration)
        assertEquals(.25f,game.frame.fraction,.001f)
        assertFalse(game.presented(token))
        game.lifecycle(true)
        game.pause(true)
        game.advance(token,token.duration)
        assertEquals(.25f,game.frame.fraction,.001f)
        game.pause(false)
        repeat(10) { tap(2); game.undo() }
        assertSame(token,game.frame.action)
        game.restart()
        tap(2)
        game.advance(token,token.duration)
        assertFalse(game.presented(token))
        assertEquals(0f,game.frame.fraction,0f)
        finish()
        assertEquals(1,game.frame.remaining)
    }

    @Test fun cancelledAndMismatchedReleasesAreFree() {
        assertFalse(game.press(999))
        assertTrue(game.press(1))
        game.release(2)
        assertTrue(game.press(2))
        game.cancelPress()
        game.release(2)
        assertTrue(game.press(1))
        game.lifecycle(false)
        game.release(1)
        assertFalse(game.press(1))
        assertNull(game.frame.action)
        assertEquals(3,game.frame.lives)
    }

    @Test fun windingShaftAndArrowheadAtMultipleResolutions() {
        val board=SampleLevels.levels[1].board
        val scene=SceneAdapter().snapshot(board)
        val winding=board.arrows.first()
        for ((w,h) in listOf(320 to 460,1080 to 2100,2200 to 970,900 to 1200)) {
            val picker=BoardPicker(scene,w,h,12f)
            assertNull(picker.pick(-1f,0f))
            assertNull(picker.pick(0f,0f))
            for ((a,b) in winding.path.zipWithNext()) for (i in 0..8) {
                val start=board.world(a)
                val point=picker.screen(start+(board.world(b)-start)*(i/8f))
                assertEquals("w=$w at $point",winding.id,picker.pick(point.x,point.y)?.id)
                assertNotEquals(1,picker.hit(point.x,point.y,setOf(1))?.id)
            }
        }
    }

    @Test fun rejectEquidistantNearMissBetweenAdjacentShafts() {
        val board=GameBoard(12,6,1,listOf(
            Arrow(1,listOf(Cell(1,2),Cell(8,2)),Direction.RIGHT),
            Arrow(2,listOf(Cell(1,3),Cell(10,3)),Direction.RIGHT)))
        val picker=BoardPicker(SceneAdapter().snapshot(board),300,600,20f)
        val first=picker.screen(board.world(Cell(4,2)))
        val second=picker.screen(board.world(Cell(4,3)))
        assertEquals(1,picker.pick(first.x,first.y)?.id)
        assertEquals(2,picker.pick(second.x,second.y)?.id)
        assertNull(picker.pick(first.x,(first.y+second.y)/2))
    }

    @Test fun nearerLayerWinsAtProjectedOverlap() {
        val board=GameBoard(12,10,3,listOf(
            Arrow(1,listOf(Cell(1,4),Cell(10,4)),Direction.RIGHT),
            Arrow(2,listOf(Cell(5,8,2),Cell(5,1,2)),Direction.UP)))
        val picker=BoardPicker(SceneAdapter().snapshot(board),600,900,4f,0f)
        val p=picker.screen(board.world(Cell(5,4,2)))
        assertEquals(2,picker.pick(p.x,p.y)?.id)
        assertEquals(1,picker.hit(p.x,p.y,setOf(2))?.id)
    }

    @Test fun replayAllLevelsThroughVisibleGeometry() {
        for (level in SampleLevels.levels) {
            val board=level.board
            val scene=SceneAdapter().snapshot(board)
            val controller=PlayController(level,3)
            val picker=BoardPicker(scene,720,1180,24f)
            for (id in ArrowEngine.solve(board)!!) {
                val part=scene.parts.single { it.id==id }
                val motion=ArrowMotion(board,part)
                val points=part.mesh.rings.map(picker::screen)
                assertTrue(points.any { picker.hit(it.x,it.y,controller.frame.removed)?.id==id })
                assertTrue(controller.press(id))
                controller.release(id)
                val token=controller.frame.action!!
                val escape=token.escape!!
                val start=part.mesh.vertices.last()
                val axis=part.mesh.normals.last()
                var distance=-1f
                for (i in 0..16) {
                    val vertices=motion.pose(controller.frame).vertices!!
                    val along=(vertices.last()-start).dot(axis)
                    assertTrue(along.isFinite() && along>=distance-.001f)
                    distance=along
                    assertEquals(part.mesh.vertices.size,vertices.size)
                    controller.advance(token,token.duration/16)
                }
                assertTrue(distance>(board.world(escape.boundary)-start).dot(axis))
                assertFalse(motion.pose(controller.frame).hidden)
                assertTrue(controller.presented(token))
                assertTrue(motion.pose(controller.frame).hidden)
            }
            assertEquals(0,controller.frame.remaining)
        }
    }
    @Test fun restoredHistoryIsOrderedAndDoesNotCommitPendingMoves() {
        tap(1)
        finish()
        tap(2)
        finish()
        tap(1)
        val token=game.frame.action!!
        assertTrue(game.restore(game.frame.removed.toIntArray(),game.frame.lives,true))
        assertEquals(1,game.frame.remaining)
        assertEquals(2,game.frame.lives)
        assertNull(game.frame.action)
        assertFalse(game.presented(token))
        assertTrue(game.frame.paused)
        game.pause(false)
        assertTrue(game.press(1))
        game.cancelPress()
        assertFalse(game.restore(intArrayOf(1,2),3,false))
        assertEquals(setOf(2),game.frame.removed)
        game.undo()
        assertEquals(2,game.frame.remaining)
    }

    @Test fun motionKeepsTailOnWindingPathAndFeedbackClears() {
        val level=SampleLevels.levels[1]
        val g=PlayController(level,3)
        val part=SceneAdapter().snapshot(level.board).parts.first { it.id==1 }
        val motion=ArrowMotion(level.board,part)
        for (id in ArrowEngine.solve(level.board)!!) {
            g.press(id)
            g.release(id)
            val token=g.frame.action!!
            if (id==1) {
                val path=level.board.arrows.first().path.map(level.board::world)
                repeat(99) {
                    g.advance(token,token.duration/100)
                    val points=motion.pose(g.frame).vertices!!
                    val tail=points[points.lastIndex-1]
                    if (tail.x<path.last().x) {
                        assertTrue(path.zipWithNext().any { (a,b) ->
                            val d=b-a
                            val q=a+d*((tail-a).dot(d)/d.dot(d)).coerceIn(0f,1f)
                            val delta=q-tail
                            delta.dot(delta)<.25f*.25f
                        })
                    }
                }
            }
            g.advance(token,token.duration)
            assertTrue(g.presented(token))
        }
    }
}
