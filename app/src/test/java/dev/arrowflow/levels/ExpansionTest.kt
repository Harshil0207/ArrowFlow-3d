package dev.arrowflow.levels

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import dev.arrowflow.data.*
import dev.arrowflow.domain.*
import dev.arrowflow.domain.Record
import dev.arrowflow.engine.*
import dev.arrowflow.input.BoardPicker
import dev.arrowflow.renderer.*
import dev.arrowflow.feature.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ExpansionTest {
    @get:Rule val folder=TemporaryFolder()
    private val clean=Record(0,0,0)

    @Test fun beyondTheBook() {
        val c=Campaign()
        val seen=mutableSetOf<GameBoard>()
        var progress=CampaignProgress(List(99){clean})
        var last=48
        for(n in 100..400) {
            assertEquals(n,progress.unlocked)
            val def=requireNotNull(c.find(n))
            assertEquals(def,Campaign().byId("flow-$n"))
            val r=LevelAnalysis.verify(def).rating
            assertTrue(r.count>=last)
            last=r.count
            assertTrue(seen.add(def.level.board))
            assertEquals(def.solution,ArrowEngine.solve(def.level.board))
            if(n%100==1) println("Chapter ${chapterOf(n)} $r")
            progress=progress.clear(n,clean)
        }
        assertEquals(401,progress.unlocked)
        LevelAnalysis.verify(requireNotNull(c.find(10001)))
    }

    @Test fun tenDailyBoards() {
        for(day in 20400L..20765L) {
            val boards=mutableSetOf<GameBoard>()
            var score=0.0
            for(goal in challenges) {
                val d=DailyPuzzle.create(day,goal.slot)
                assertTrue(boards.add(d.level.board))
                assertEquals(d,DailyPuzzle.create(day,goal.slot))
                val rating=LevelAnalysis.verify(d).rating
                val target=DifficultyTarget.daily(goal)
                assertEquals(goal.arrows,rating.count)
                assertEquals(target.depth,rating.depth)
                assertEquals(target.starts,rating.choices)
                assertTrue("day $day slot ${goal.slot}",rating.score>score)
                score=rating.score
                assertEquals(d.solution,ArrowEngine.solve(d.level.board))
            }
            assertEquals(10,boards.size)
        }
        assertNotEquals(DailyPuzzle.create(0).level.board,DailyPuzzle.create(1).level.board)
    }

    @Test fun isolationAndPersistence()=runBlocking {
        val file=folder.newFile("test.preferences_pb")
        suspend fun visit(block:suspend(CampaignStore)->Unit) {
            val scope=CoroutineScope(Dispatchers.IO+SupervisorJob())
            try { block(CampaignStore(PreferenceDataStoreFactory.create(scope=scope){file})) }
            finally { scope.coroutineContext.job.cancelAndJoin() }
        }
        visit { s ->
            assertEquals(Piece.Classic,Wallet().choose(Piece.Star).piece)
            for(i in 1..101) s.finish(i,clean,42,false)
            s.update { it.choose(Piece.Star) }
            for(bad in listOf(Record(1,0,0),Record(0,1,0),Record(0,0,1))) s.finish(110,bad,42,true)
            assertNull(s.rewards.first().best(42,challenges.last()))
            coroutineScope {
                repeat(4) { for(n in 101..110) launch { s.finish(n,clean,42,true) } }
            }
        }
        visit { s ->
            val w=s.rewards.first()
            assertEquals(102,s.progress.first().unlocked)
            assertEquals(101,w.ratings.size)
            assertEquals(Piece.Classic,w.piece)
            assertEquals(10,w.ledger.count { it.key.startsWith("Daily ") })
            for(goal in challenges) {
                assertEquals(clean,w.best(42,goal))
                assertNull(w.best(43,goal))
                assertEquals(goal.coins(),w.ledger.single { it.key==goal.key(42) }.coins)
            }
            s.finish(110,clean,43,true)
            assertEquals(w.balance+challenges.last().coins(),s.rewards.first().balance)
        }
    }

    @Test fun sculptedPiecesRemainPlayable() {
        val level=requireNotNull(Campaign().load(101))
        val b=level.board
        val solution=ArrowEngine.solve(b)!!
        val shapes=mutableSetOf<List<V>>()
        for(piece in Piece.entries.filter { it.clears>0 || it==Piece.Classic || it==Piece.Heart }) {
            val scene=SceneAdapter(piece).snapshot(b)
            val picker=BoardPicker(scene,720,1200,18f)
            val game=PlayController(level,3)
            val id=solution.first()
            for(a in b.arrows) {
                val tip=picker.screen(b.world(a.path.last()))
                assertEquals("$piece ${a.id}",a.id,picker.pick(tip.x,tip.y)?.id)
            }
            val part=scene.parts.first { it.id==id }
            val mesh=part.mesh
            assertEquals(12*mesh.rings.size+2,mesh.vertices.size)
            assertTrue(mesh.vertices.size<arrowMesh(b.copy(arrows=listOf(b.arrows.first { it.id==id })),
                b.arrows.first { it.id==id },piece).vertices.size)
            assertTrue(shapes.add(mesh.vertices))
            assertTrue(mesh.indices.all { it in mesh.vertices.indices })
            val blocked=b.arrows.first { it.id !in game.frame.available }
            assertTrue(game.press(blocked.id))
            game.release(blocked.id)
            assertNotNull(game.frame.action?.blocker)
            val token=game.frame.action!!
            game.advance(token,token.duration)
            game.presented(token)
            assertTrue(game.press(id))
            game.release(id)
            val motion=ArrowMotion(b,part)
            for(i in 0..10) {
                val vertices=motion.pose(game.frame.copy(fraction=i/10f)).vertices!!
                assertEquals(mesh.vertices.size,vertices.size)
                assertTrue(vertices.all { it.x.isFinite() && it.y.isFinite() && it.z.isFinite() })
            }
            assertEquals(solution,ArrowEngine.solve(b))
        }
    }
}
