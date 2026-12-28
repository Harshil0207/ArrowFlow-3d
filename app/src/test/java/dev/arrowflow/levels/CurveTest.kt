package dev.arrowflow.levels

import dev.arrowflow.data.*
import dev.arrowflow.domain.*
import dev.arrowflow.engine.*
import java.io.File
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class CurveTest {
    @Test fun silhouetteCampaign() {
        val book=Campaign()
        val titles=mutableSetOf<String>()
        File("build/silhouette-report.tsv").printWriter().use { report ->
            report.println("level\tname\tarrows\toldDepth\tdepth\topenings\toldScore\tscore")
            for(n in 15..295 step 10) {
                val prior=requireNotNull(LegacyLayouts.layout6.find(n))
                val current=requireNotNull(book.find(n))
                val old=LevelAnalysis.verify(prior).rating
                val r=LevelAnalysis.verify(current).rating
                report.println(listOf(n,current.title,r.count,old.depth,r.depth,r.choices,old.score,r.score).joinToString("\t"))
                assertEquals(prior.id,current.id)
                assertEquals(old.count,r.count)
                assertTrue("Level $n",r.score>old.score && r.depth>old.depth && r.choices<=old.choices)
                assertTrue(titles.add(current.title))
                assertEquals(prior.solution,ArrowEngine.solve(FreePaths.campaign(prior.level)))
                assertEquals(current,Campaign().find(n))
                assertEquals(8,Attempt.decode(Attempt(current.id,dev.arrowflow.domain.Record(0,0,0),emptyList(),null,false,Piece.Classic).encode()).layoutVersion)
                val board=FreePaths.campaign(current.level)
                assertEquals(current.level.board,board)
                assertEquals(current.solution,ArrowEngine.solve(board))
                val mask=Woven.mask(n)
                val map=dev.arrowflow.input.LineMap(board,300,390,1f,silhouette=mask)
                for(a in board.arrows) for(p in a.path) {
                    assertEquals('#',mask[p.y*mask.size/(board.height+1)][p.x*mask.first().length/(board.width+1)])
                }
                for(a in board.arrows) {
                    val tip=a.path.last()
                    assertEquals("Level $n",a.id,map.hit(map.x(tip),map.y(tip),emptySet())?.id)
                }
            }
        }
        assertEquals(29,titles.size)
    }

    @Test fun wovenRoutesAreSolvableAndTouchable() {
        val campaign=Campaign()
        val examples=mapOf(1 to 9,2 to 12,3 to 14,5 to 36,6 to 40,7 to 28,9 to 54,29 to 56)
        for(n in 1..99) {
            val def=requireNotNull(campaign.find(n))
            val rating=LevelAnalysis.verify(def).rating
            examples[n]?.let { assertEquals(it,rating.count) }
            assertTrue(rating.depth>=minOf(n+4,8) && rating.choices in 1..4)
            val board=FreePaths.campaign(def.level)
            assertEquals(def.level.board,board)
            assertEquals(def.solution,ArrowEngine.solve(board))
            assertEquals(def,Campaign().find(n))
            assertNotEquals(board,LegacyLayouts.layout5.load(n)!!.board)
            for((w,h) in listOf(300 to 390,540 to 240)) {
                val map=dev.arrowflow.input.LineMap(board,w,h,1f)
                for(a in board.arrows) {
                    val tip=a.path.last()
                    assertEquals("Level $n",a.id,map.hit(map.x(tip),map.y(tip),emptySet())?.id)
                }
            }
        }
    }

    // Layout 5 remains playable when resuming older checkpoints.
    private fun metrics(r:Rating)=listOf(r.count,r.depth,r.choices,r.edges,r.length,r.turns,
        "%.2f".format(Locale.ROOT,100*r.utilisation),"%.2f".format(Locale.ROOT,r.score)).joinToString("\t")

    @Test fun harderAfterTutorial() {
        val campaign = Campaign(woven=false)
        for (n in 1..20) {
            val old = LevelAnalysis.verify(LegacyLayouts.phase13(n)).rating
            val current = LevelAnalysis.verify(requireNotNull(campaign.find(n))).rating
            if (n <= 3) assertEquals(old, current)
            else {
                assertEquals(2, current.choices)
                assertTrue("Level $n", current.depth > old.depth && current.score > old.score)
            }
        }
    }

    @Test fun crosswindAndLegacyMilestones() {
        val campaign = Campaign(woven=false)
        for ((n,count) in mapOf(29 to 24,30 to 24,40 to 30,50 to 36,60 to 42)) {
            val prior = LevelAnalysis.verify(LegacyLayouts.layout4(n)).rating
            assertEquals(count, prior.count)
            val current = LevelAnalysis.verify(requireNotNull(campaign.find(n))).rating
            assertTrue(current.count > prior.count && current.depth > prior.depth)
            assertTrue(current.choices < prior.choices)
        }
        val current = LevelAnalysis.verify(requireNotNull(campaign.find(29))).rating
        assertEquals(34, current.count)
        assertEquals(19, current.depth)
        assertEquals(1, current.choices)
    }

    @Test fun progression() {
        val campaign=Campaign(woven=false)
        val rows=mutableListOf<Rating>()
        File("build/difficulty.tsv").printWriter().use { out ->
            val keys=listOf("count","depth","starts","edges","length","turns","occupiedPct","score")
            out.println((listOf("id")+keys.map { "old_$it" }+keys).joinToString("\t"))
            for(n in 1..600) {
                val current=LevelAnalysis.verify(requireNotNull(campaign.find(n))).rating
                val previous=LevelAnalysis.verify(LegacyLayouts.load(n)).rating
                out.println("$n\t${metrics(previous)}\t${metrics(current)}")
                rows.add(current)
            }
            for(goal in challenges) {
                val day=20401L
                val r=LevelAnalysis.verify(DailyPuzzle.create(day,goal.slot)).rating
                out.println("D${goal.slot}\t${metrics(LevelAnalysis.verify(LegacyLayouts.load(100+goal.slot,day,goal.slot)).rating)}\t${metrics(r)}")
            }
        }
        rows.forEachIndexed { index,r ->
            val t=DifficultyTarget.campaign(index+1)
            assertEquals("count ${index+1}",t.count,r.count)
            assertEquals("openings ${index+1}",t.starts,r.choices)
            assertTrue("depth ${index+1} $r",r.depth == t.depth)
            assertTrue(r.utilisation in 0.0..1.0)
        }
        for((a,b) in rows.zipWithNext()) {
            assertTrue(b.count-a.count in 0..3)
            assertTrue("spike $a -> $b",b.score-a.score in -10.0..14.0)
        }
        val chapters=rows.chunked(100)
        for((a,b) in chapters.zipWithNext()) {
            for(metric in listOf<(Rating)->Double>({it.score},{it.depth.toDouble()},{it.utilisation},
                    {it.length.toDouble()/it.count},{it.turns.toDouble()/it.count},{it.edges.toDouble()/it.count})) {
                assertTrue(a.map(metric).average()<b.map(metric).average())
            }
        }
    }

    @Test fun denseTipsOnCompactPhones() {
        val campaign=Campaign(woven=false)
        for(n in listOf(100,201,400,600,10001)) {
            val level=campaign.load(n)!!
            for(piece in listOf(Piece.Classic,Piece.Heart,Piece.Star)) {
                val board=FreePaths.design(level,piece)
                for((w,h) in listOf(300 to 390,540 to 240)) {
                    val map=dev.arrowflow.input.LineMap(board,w,h,1f,piece)
                    assertTrue(map.pen<map.step*.5f)
                    assertTrue(map.maxZoom*map.step>=10f)
                    for(a in board.arrows) {
                        val tip=a.path.last()
                        assertEquals(a.id,map.hit(map.x(tip),map.y(tip),emptySet())?.id)
                    }
                }
            }
        }
    }
    @Test fun milestoneAndClassicRoutes() {
        val campaign=Campaign(woven=false)
        val masks=mutableSetOf<String>()
        for(n in (1..600).toList()+(610..700 step 10)+listOf(1000,10000)) {
            val def=requireNotNull(campaign.find(n))
            val board=FreePaths.campaign(def.level)
            val validation=LevelAnalysis.evaluate(def.level.copy(board=board))
            assertEquals(def.solution,validation.solution)
            assertEquals(ArrowEngine.dependencies(def.level.board).blockers,validation.graph.blockers)
            if(n%10==0) {
                assertEquals(def,Campaign(woven=false).find(n))
                val cells=board.arrows.map { it.path.last().let { p -> p.x/5 to p.y/5 } }.toSet()
                assertEquals(board.arrows.size,cells.size)
                assertTrue(cells.size<board.width*board.height/25)
                if(n<=600) assertTrue(masks.add(cells.toString()))
                val map=dev.arrowflow.input.LineMap(board,300,410,1f,masked=true)
                for(a in board.arrows) {
                    val p=a.path.last()
                    assertEquals(a.id,map.hit(map.x(p),map.y(p),emptySet())?.id)
                }
            }
        }
        assertEquals(60,masks.size)
        assertNotEquals(LegacyLayouts.previous(20).level.board,campaign.load(20)!!.board)
        val saved=Attempt.decode("flow-20|1|0|0||false|Classic||2")
        assertEquals(2,saved.layoutVersion)
    }
    @Test fun oldCheckpointKeepsItsOwnGeometry() {
        val old=LegacyLayouts.load(13)
        assertEquals(11,old.solution.size)
        val id=old.solution.first()
        val saved=Attempt.decode("flow-13|1|0|0||false|Circle|$id:Circle")
        assertEquals(Piece.Classic,saved.design)
        assertEquals(Piece.Classic,saved.history.single().design)
        assertEquals(1,saved.layoutVersion)
        assertEquals(saved,Attempt.decode(saved.encode()))
        assertEquals(2,saved.lives)
        val session=PuzzleSession(old.level)
        assertTrue(session.commit(session.select(id) as MoveResult.Escape))
        assertEquals(16,LegacyLayouts.phase13(13).solution.size)
        assertEquals(17,Campaign(woven=false).find(13)!!.solution.size)
    }
}