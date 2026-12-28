package dev.arrowflow.levels

import dev.arrowflow.domain.*
import dev.arrowflow.domain.Record
import dev.arrowflow.engine.*
import dev.arrowflow.feature.*
import org.junit.Assert.*
import org.junit.Test

class RewardsTest {
    @Test fun calendarUsesUtcAndCapsAtSeven() {
        assertEquals(-1L, utcDay(-1))
        assertEquals(0L, utcDay(86_399_999))
        assertEquals(1L, utcDay(86_400_000))
        val w = (1L..8L).fold(Wallet()) { old,d -> old.login(d) }
        assertEquals(350L,w.balance)
        assertEquals(8,w.nextStreak(8))
        assertEquals(1,w.nextStreak(10))
    }

    @Test fun configurableEconomyAndAdIdempotence() {
        val p = RewardRules(adHints=2,twoStarLimit=3)

        assertEquals(2,p.stars(Record(2,1,0)))
        val w=Wallet().creditAd("receipt,with;delimiters",5,p)
        assertEquals(5,w.hints)
        assertEquals(w,w.creditAd("receipt,with;delimiters",6,p))
        assertEquals(0L,w.balance)
    }

    @Test fun restoredHintMustStillBeSafeAndIsNeverChargedTwice() {
        val level = DailyPuzzle.create(1).level
        val id = requireNotNull(PuzzleSession(level).hint())
        val game = PlayController(level,3) { fail("unexpected event $it") }
        assertTrue(game.restore(intArrayOf(),2,false,id))
        game.hint()
        assertEquals(id,game.frame.hint)
        assertTrue(game.restore(intArrayOf(id),2,false,id))
        assertNull(game.frame.hint)
        assertNotNull(SeededGenerator.generate(GenerationSpec(8,depth=1..12)))
    }

    @Test fun bookAwardsOnlyOnce() {
        val w = (1..100).fold(Wallet()) { old,n -> old.finish(n,Record(0,0,0),1,false) }
        assertTrue(milestones(w.ratings).keys.all { w.has(it) })
        assertEquals(100L*(20+15+10)+20*25+200+5*15,w.balance)
        assertEquals(w,w.finish(100,Record(0,0,0),2,false))
    }
    @Test fun threeMistakesEndOnlyThisAttempt() {
        val campaign=dev.arrowflow.data.Campaign()
        val board=campaign.load(1)!!
        val game=PlayController(board,LEVEL_LIVES)
        repeat(3) { index ->
            assertTrue(game.press(1))
            game.release(1)
            val token=game.frame.action!!
            game.advance(token,token.duration)
            assertTrue(game.presented(token))
            assertFalse(game.presented(token))
            assertEquals(2-index,game.frame.lives)
        }
        assertTrue(game.frame.locked)
        assertEquals(3,PlayController(campaign.load(2)!!,LEVEL_LIVES).frame.lives)
        game.restart()
        assertEquals(3,game.frame.lives)
        assertFalse(game.frame.locked)
    }

    @Test fun streaksAndClockRollback() {
        val w = Wallet().login(100).login(101)
        assertEquals(50L,w.balance)
        assertEquals(2,w.streak)
        assertEquals(w,w.login(101).login(99))
        assertEquals(1,w.login(103).streak)
        assertEquals(3,w.hints)
        assertEquals(0,Wallet(hints=0).spendHint().hints)
    }

    @Test fun scoresAndOneTimeRewards() {
        val poor = Wallet().finish(51,Record(1,1,0),4,false)
        assertEquals(1,poor.ratings[51])
        assertEquals(2,rules.stars(Record(0,1,3)))
        val perfect = poor.finish(51,Record(0,0,0),5,false)
        assertTrue(perfect.has("Hard puzzle"))
        assertTrue(perfect.has("Perfect puzzle"))
        assertEquals(3,perfect.ratings[51])
        assertEquals(1,perfect.ledger.count { it.key=="Level 51" })
        assertEquals(perfect,perfect.finish(51,Record(2,2,0),6,false))
        val run = (1..12).fold(perfect) { w,_ -> w.success(6) }
        assertTrue(run.has("Ten in a row"))
        assertEquals(0,run.invalid().run)
        assertEquals(1L,run.invalid().errors)
    }

    @Test fun dailyBoardsHaveSafeHintsAndRepeatableSolutions() {
        for (day in 20000L..20004L) {
            val daily = DailyPuzzle.create(day)
            assertEquals(daily,DailyPuzzle.create(day))
            val session = PuzzleSession(daily.level)
            while (!session.complete) {
                val hint = requireNotNull(session.hint())
                assertTrue(hint in session.availableMoves())
                assertTrue(session.commit(session.select(hint) as MoveResult.Escape))
            }
            assertNull(session.hint())
        }
    }

    @Test fun hintAndCommitEventsOnlyFireOnce() {
        val events = mutableListOf<Cue>()
        val game = PlayController(DailyPuzzle.create(1).level,3) { events.add(it) }
        game.hint()
        game.hint()
        val id = requireNotNull(game.frame.hint)
        assertTrue(game.press(id))
        game.release(id)
        val token = requireNotNull(game.frame.action)
        game.advance(token,token.duration)
        assertTrue(game.presented(token))
        assertFalse(game.presented(token))
        assertEquals(3,game.frame.lives)
        assertEquals(1,events.count { it==Cue.HINT })
        assertEquals(1,events.count { it==Cue.COMMITTED })
    }
}
