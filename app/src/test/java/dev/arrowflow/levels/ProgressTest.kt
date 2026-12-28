package dev.arrowflow.levels

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.arrowflow.data.CampaignStore
import dev.arrowflow.domain.CampaignProgress
import dev.arrowflow.domain.Record
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ProgressTest {
    @get:Rule val directory=TemporaryFolder()
    private val clean=Record(0,0,0)

    @Test fun sequentialAndReplay() {
        var p=CampaignProgress()
        assertThrows(IllegalArgumentException::class.java) { p.clear(2,clean) }
        for (i in 1..100) {
            assertEquals(i,p.unlocked)
            p=p.clear(i,Record(1,0,0))
        }
        p=p.clear(10,Record(0,2,3)).clear(10,Record(0,1,4)).clear(10,clean)
        assertSame(p,p.clear(10,Record(0,0,1)))
        assertEquals(clean,p.records[9])
        assertEquals(101,p.unlocked)
        assertEquals(100,p.records.size)
        assertThrows(IllegalArgumentException::class.java) { p.clear(102,clean) }
    }

    @Test fun reopenAndConcurrentReplay() = runBlocking {
        val file=File(directory.root,"campaign.preferences_pb")
        suspend fun visit(test: suspend (CampaignStore)->Unit) {
            val scope=CoroutineScope(Dispatchers.IO+SupervisorJob())
            try {
                test(CampaignStore(PreferenceDataStoreFactory.create(scope=scope) { file }))
            } finally { scope.coroutineContext.job.cancelAndJoin() }
        }
        visit { store ->
            assertEquals(1,store.progress.first().unlocked)
            coroutineScope { repeat(8) { launch { store.clear(1,Record(0,it,0)) } } }
            store.clear(2,Record(1,2,0))
            coroutineScope {
                repeat(12) {
                    launch { store.update { w -> w.login(100).success(100) } }
                    launch { store.finish(101,clean,100,true) }
                }
            }
            store.finish(101,Record(2,1,0),100,true)
            store.update { it.invalid().spendHint().copy(attempt=dev.arrowflow.domain.Attempt(
                "flow-1",Record(1,1,0),listOf(dev.arrowflow.domain.ClearedPath(2,dev.arrowflow.domain.Piece.Heart)),
                null,true,dev.arrowflow.domain.Piece.Classic)) }
        }
        visit { store ->
            val restored=store.progress.first()
            val w=store.rewards.first()
            assertEquals(12L,w.escapes)
            assertEquals(mapOf(100L to clean),w.dailyBest)
            assertEquals("flow-1",w.attempt?.puzzle)
            assertEquals(2,w.attempt?.history?.single()?.id)
            assertEquals(1L,w.errors)
            assertEquals(2,w.attempt?.lives)
            assertEquals(3,w.hints)
            assertEquals(1,w.ledger.count { it.key=="Login 100" })
            assertEquals(1,w.ledger.count { it.key=="Daily 100" })
            assertEquals(1,w.ledger.count { it.key=="Level 1" })
            assertEquals(3,w.ratings[1])
            assertEquals(3,restored.unlocked)
            assertEquals(listOf(clean,Record(1,2,0)),restored.records)
        }
    }
}
