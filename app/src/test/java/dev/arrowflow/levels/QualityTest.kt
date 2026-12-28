package dev.arrowflow.levels

import androidx.datastore.preferences.core.*
import dev.arrowflow.data.*
import dev.arrowflow.domain.*
import dev.arrowflow.domain.Record
import dev.arrowflow.engine.*
import dev.arrowflow.feature.*
import java.io.File
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class QualityTest {
    @Test fun finishOnlyClearsSafeArrowsAndCommitsOnce() {
        val level=requireNotNull(Campaign().load(1))
        var commits=0
        val game=PlayController(level,3) { if(it==Cue.COMMITTED) commits++ }
        fun commit() {
            val token=requireNotNull(game.frame.action)
            game.advance(token,token.duration)
            assertEquals(commits/9f,game.frame.progress,0f)
            assertTrue(game.presented(token))
            assertFalse(game.presented(token))
        }
        game.finishStep()
        assertNull(game.frame.action)
        while(!game.frame.canFinish) {
            val id=game.frame.available.first()
            assertTrue(game.press(id))
            game.release(id)
            commit()
        }
        game.finishStep()
        assertTrue(game.frame.autoFinishing)
        game.pause(true)
        assertFalse(game.frame.autoFinishing)
        game.pause(false)
        game.lifecycle(false)
        game.finishStep()
        assertFalse(game.frame.autoFinishing)
        game.lifecycle(true)
        commit()
        while(game.frame.remaining>0) {
            assertTrue(game.frame.canFinish)
            game.finishStep()
            game.stopFinish()
            assertFalse(game.frame.autoFinishing)
            commit()
        }
        assertEquals(9,commits)
        assertEquals(1f,game.frame.progress,0f)
        assertFalse(game.frame.canFinish)
        game.restart()
        assertEquals(0f,game.frame.progress,0f)
        assertEquals(3,game.frame.lives)
    }

    @get:Rule val folder=TemporaryFolder()

    @Test fun publishedExportsMatchRuntime() {
        val exports=File("../levels").listFiles { f -> f.extension=="af1" }!!
        assertEquals(100,exports.size)
        val campaign=Campaign()
        for (file in exports) {
            val definition=LevelCodec.decode(file.readText())
            assertEquals(file.nameWithoutExtension,definition.id)
            assertEquals(campaign.find(definition.level.number),definition)
            assertEquals(definition.solution,ArrowEngine.solve(definition.level.board))
        }
    }

    @Test fun yearOfDailyChallenges() {
        val start=java.time.LocalDate.of(2028,1,1).toEpochDay()
        File("build/daily-qa.tsv").printWriter().use { report ->
            report.println("day\tseed\tsolution")
            for (day in start until start+366) {
                val daily=DailyPuzzle.create(day)
                assertEquals("day $day",daily,DailyPuzzle.create(day))
                assertEquals(daily.solution,ArrowEngine.solve(daily.level.board))
                val session=PuzzleSession(daily.level)
                for (id in daily.solution) {
                    assertEquals(id,session.hint())
                    assertTrue(session.commit(session.select(id) as MoveResult.Escape))
                }
                assertTrue(session.complete)
                report.println("$day\t${daily.seed}\t${daily.solution.joinToString()}")
            }
        }
    }

    @Test fun blockedMovesAndFrameTokensCannotFarmRewards() {
        var wallet=Wallet()
        val game=PlayController(requireNotNull(Campaign().load(1)),3) {
            wallet=when(it) {
                Cue.INVALID -> wallet.invalid()
                Cue.COMMITTED -> wallet.success(1)
                Cue.HINT -> wallet.spendHint()
                else -> wallet
            }
        }
        game.hint()
        assertTrue(game.press(1))
        game.release(1)
        val blocked=requireNotNull(game.frame.action)
        repeat(20) { assertFalse(game.press(2)); game.release(2) }
        assertEquals(1L,wallet.errors)
        assertEquals(2,game.frame.lives)
        game.advance(blocked,blocked.duration)
        assertTrue(game.presented(blocked))
        game.press(2)
        game.release(2)
        val token=requireNotNull(game.frame.action)
        game.lifecycle(false)
        game.advance(token,token.duration)
        assertFalse(game.presented(token))
        game.lifecycle(true)
        game.advance(token,token.duration)
        assertTrue(game.presented(token))
        assertFalse(game.presented(token))
        game.undo()
        game.restart()
        assertEquals(9,game.frame.remaining)
        assertEquals(1L,wallet.escapes)
        assertEquals(0L,wallet.balance)
        assertEquals(3,wallet.hints)
    }

    @Test fun corruptedInventoryIsRejectedWithoutOverwritingSave() = runBlocking {
        val scope=CoroutineScope(Dispatchers.IO+SupervisorJob())
        try {
            val prefs=PreferenceDataStoreFactory.create(scope=scope) { File(folder.root,"bad.preferences_pb") }
            val store=CampaignStore(prefs)
            val valid="3,0,3,${Long.MIN_VALUE},0,0,0,0,0,0,0"
            for ((key,value) in listOf("records_v1" to "-1,2,0","wallet_v1" to "x",
                "wallet_v1" to "-1"+valid.drop(1), "wallet_v1" to "4294967299"+valid.drop(1),
                "awards_v1" to "Bad,1,-10,0","awards_v1" to "A,1,1,0;A,1,1,0",
                "awards_v1" to "A,${Long.MAX_VALUE},1,0","daily_records_v1" to "x",
                "stars_v1" to "1:4")) {
                prefs.edit { it.clear(); it[stringPreferencesKey("wallet_v1")]=valid; it[stringPreferencesKey(key)]=value }
                val before=prefs.data.first()
                try { store.update { it.login(1) }; fail("Corrupt $key accepted: $value") }
                catch (_: IOException) {}
                assertEquals(before,prefs.data.first())
            }
        } finally { scope.coroutineContext.job.cancelAndJoin() }
    }

    @Test fun simultaneousAdAndLoginClaimsCreditOnce() = runBlocking {
        val scope=CoroutineScope(Dispatchers.IO+SupervisorJob())
        try {
            val store=CampaignStore(PreferenceDataStoreFactory.create(scope=scope) { File(folder.root,"ad.preferences_pb") })
            val provider=object: RewardedAd {
                override val available=true
                override suspend fun show()="receipt"
            }
            val claim=CollectAdReward(store,provider)
            coroutineScope { repeat(24) { launch { claim(); store.update { it.login(100) } } } }
            val wallet=store.rewards.first()
            assertEquals(4,wallet.hints)
            assertEquals(20L,wallet.balance)
            assertEquals(2,wallet.ledger.size)
            CollectAdReward(store,null)()
            assertEquals(wallet,store.rewards.first())
        } finally { scope.coroutineContext.job.cancelAndJoin() }
    }
}
