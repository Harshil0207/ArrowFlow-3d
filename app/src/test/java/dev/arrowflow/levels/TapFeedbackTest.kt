package dev.arrowflow.levels

import dev.arrowflow.data.Campaign
import dev.arrowflow.feature.*
import org.junit.Assert.*
import org.junit.Test

class TapFeedbackTest {
    @Test fun oneTouchCuePerManualMove() {
        val cues=mutableListOf<Cue>()
        val game=PlayController(Campaign().load(1)!!,3) { cues.add(it) }
        fun settle() {
            val action=game.frame.action!!
            game.advance(action,action.duration)
            assertTrue(game.presented(action))
        }
        val blocked=game.board.arrows.first { it.id !in game.frame.available }.id
        assertTrue(game.press(blocked))
        game.release(blocked)
        settle()
        assertEquals(1,cues.count { it==Cue.INVALID })
        assertFalse(Cue.PRESS in cues)
        while(!game.frame.canFinish) {
            val id=game.frame.available.first()
            cues.clear()
            assertTrue(game.press(id))
            assertEquals(listOf(Cue.PRESS),cues)
            assertFalse(game.press(id))
            game.release(id)
            settle()
            assertEquals(1,cues.count { it==Cue.PRESS })
        }
        cues.clear()
        game.finishStep()
        settle()
        assertFalse(Cue.PRESS in cues)
    }
}