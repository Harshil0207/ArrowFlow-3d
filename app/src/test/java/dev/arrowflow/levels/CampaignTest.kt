package dev.arrowflow.levels

import dev.arrowflow.data.*
import dev.arrowflow.domain.*
import dev.arrowflow.engine.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CampaignTest {
    @Test fun campaign() {
        val campaign=Campaign()
        val diagrams=mutableSetOf<GameBoard>()
        val issues=mutableListOf<String>()
        val report=File("build/campaign-report.tsv")
        report.printWriter().use { out ->
            out.println("id\tname\tband\tscore\testimate\tarrows\tchoices\tedges\tdepth\tturns\tsolution")
            for (n in 1..100) {
                try {
                    val def=campaign.find(n)!!
                    val level=def.level
                    val exports=File("build/verified").apply { mkdirs() }
                    File(exports,"${def.id}.af1").writeText(LevelCodec.encode(def))
                    val test=LevelAnalysis.verify(def)
                    val r=test.rating
                    assertTrue("Duplicate board",diagrams.add(level.board))
                    assertSame(def,campaign.byId(def.id))
                    assertEquals(def,LevelCodec.decode(LevelCodec.encode(def)))
                    assertEquals(def.solution,ArrowEngine.solve(level.board))
                    assertEquals(campaignBand(n),level.difficulty)
                    val session=PuzzleSession(level)
                    for (id in def.solution) assertTrue(session.commit(session.select(id) as MoveResult.Escape))
                    assertTrue(session.complete)
                    out.println(listOf(n,def.title,level.difficulty,"%.2f".format(java.util.Locale.ROOT,r.score),r.estimated,r.count,
                        r.choices,r.edges,r.depth,r.turns,def.solution.joinToString(",")).joinToString("\t"))
                } catch (e: Throwable) { issues.add("$n $e") }
            }
        }
        println(issues.joinToString("\n"))
        assertTrue(issues.toString(),issues.isEmpty())
    }
}