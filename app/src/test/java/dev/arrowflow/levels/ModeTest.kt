package dev.arrowflow.levels

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.arrowflow.data.*
import dev.arrowflow.domain.*
import dev.arrowflow.domain.Record
import dev.arrowflow.feature.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import java.io.File

class ModeTest {
    @get:Rule val dir=TemporaryFolder()
    private val first=Campaign().find(1)!!
    private fun sample(kind:Mode,lives:Int=3)=Attempt("${kind.name}-1",Record(3-lives,0,0),
        first.solution.map { ClearedPath(it,Piece.Classic) },null,false,Piece.Classic,7,lives=lives,elapsed=12000)
    @Test fun survivalOpeningCurve() {
        val levels=Campaign()
        val scores=(1..100).map {
            dev.arrowflow.engine.LevelAnalysis.verify(requireNotNull(levels.find(SurvivalOrder.level(it)))).rating.score
        }
        assertTrue(scores.zipWithNext().all { (a,b)->b>=a })
        assertEquals(101,SurvivalOrder.level(101))
    }
    @Test fun calendarAndEconomy() {
        val earned=(1L..7).fold(Wallet()) { w,d->w.login(d) }
        assertEquals(330L,earned.balance)
        assertEquals(8,earned.hints)
        assertEquals(1,earned.shields)
        assertEquals(1,earned.erasers)
        assertEquals(earned,earned.login(7))
        assertEquals(350L,earned.login(8).balance)
        assertEquals(1,earned.login(9).streak)
        var w=earned
        for(item in Item.entries) {
            val after=w.buy(item,w.ledger.size,8)
            assertEquals(w.balance-item.price,after.balance)
            assertEquals(w.stock(item)+1,after.stock(item))
            assertEquals(after,after.buy(item,w.ledger.size,8))
            w=after
        }
        assertEquals(w,w.buy(Item.Revive,w.ledger.size,8))
        val solo=Wallet().finish(15,Record(0,0,0),1,false)
        assertEquals(70L+30,solo.balance)
        assertEquals(solo,solo.finish(15,Record(0,0,0),2,false))
    }
    @Test fun modesDoNotUnlockClassicOrPayTwice() {
        val timed=sample(Mode.Sprint)
        val fast=Wallet().modeMove(Mode.Sprint,timed,9,1,escape=true)
        assertEquals(15L,fast.balance)
        assertEquals(fast,fast.modeMove(Mode.Sprint,timed,9,2,escape=true))
        assertEquals(12000L,fast.stats(Mode.Sprint).times[1])
        assertTrue(fast.ratings.isEmpty())
        val replay=fast.modeMove(Mode.Sprint,timed.copy(history=emptyList(),elapsed=0),9,1,reset=true)
        val improved=replay.modeMove(Mode.Sprint,timed.copy(elapsed=9000L),9,1,escape=true)
        assertEquals(9000L,improved.stats(Mode.Sprint).times[1])
        assertEquals(1,improved.stats(Mode.Sprint).clears)
        assertEquals(15L,improved.balance)
        assertEquals(1,fast.stats(Mode.Zen).stage)
        val survival=fast.modeMove(Mode.Survival,sample(Mode.Survival,1),9,1,escape=true)
        assertEquals(1,survival.stats(Mode.Survival).hearts)
        val defeat=sample(Mode.Survival,0).copy(puzzle="Survival-2",history=emptyList())
        val reset=survival.modeMove(Mode.Survival,defeat,12,1,invalid=true).newSurvival()
        assertEquals(1,reset.stats(Mode.Survival).stage)
        assertEquals(3,reset.stats(Mode.Survival).hearts)
        assertEquals(1,reset.stats(Mode.Survival).bestRun)
        assertEquals(fast.stats(Mode.Sprint),reset.stats(Mode.Sprint))
    }
    private fun PlayController.tap(id:Int) {
        assertTrue(press(id))
        release(id)
        frame.action?.let { advance(it,it.duration); assertTrue(presented(it)) }
    }
    @Test fun shieldReviveEraserAndUnlimitedLives() {
        val game=PlayController(first.level,3)
        game.toggleShield()
        game.tap(1)
        assertFalse(game.frame.shielding)
        assertEquals(3,game.frame.lives)
        repeat(3){game.tap(1)}
        game.revive()
        game.revive()
        assertEquals(1,game.frame.lives)
        game.toggleEraser()
        game.tap(1)
        assertEquals(setOf(1),game.erased)
        val fresh=PlayController(first.level,3)
        assertTrue(fresh.restore(intArrayOf(1),1,false,erased=game.erased))
        assertEquals(8,fresh.frame.remaining)
        fresh.undo()
        assertTrue(fresh.erased.isEmpty())
        fresh.mode=Mode.Zen
        repeat(7){fresh.tap(1)}
        assertEquals(1,fresh.frame.lives)
        fresh.mode=Mode.Survival
        fresh.restart()
        assertEquals(1,fresh.frame.lives)
    }
    @Test fun concurrentWalletAndModeReopen()=runBlocking {
        val file=File(dir.root,"inventory.preferences_pb")
        suspend fun visit(block:suspend (CampaignStore)->Unit) {
            val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
            try { block(CampaignStore(PreferenceDataStoreFactory.create(scope=scope){file})) }
            finally { scope.coroutineContext.job.cancelAndJoin() }
        }
        val attempt=sample(Mode.Sprint).copy(history=emptyList(),bonus=3000,chain=5)
        visit { store ->
            store.update { (1L..7).fold(it){ w,d->w.login(d) } }
            coroutineScope {
                repeat(12) { launch { store.update { it.buy(Item.Shield,7,7) } } }
            }
            store.update { it.modeMove(Mode.Sprint,attempt,9,7) }
        }
        visit { store ->
            val w=store.rewards.first()
            assertEquals(270L,w.balance)
            assertEquals(2,w.shields)
            assertEquals(1,w.erasers)
            assertEquals(attempt,w.stats(Mode.Sprint).attempt)
            assertNull(w.attempt)
        }
    }
}