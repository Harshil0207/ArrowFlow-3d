package dev.arrowflow.levels

import dev.arrowflow.data.*
import dev.arrowflow.domain.*
import dev.arrowflow.engine.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class AuthoringTest {
    @Test fun reproduceAndSolve() {
        val boards=mutableSetOf<GameBoard>()
        for (seed in 0L..9L) {
            val spec=GenerationSpec(seed)
            val def=requireNotNull(SeededGenerator.generate(spec)) { "Seed $seed" }
            assertEquals(def,SeededGenerator.generate(spec))
            assertEquals(def,LevelCodec.decode(LevelCodec.encode(def)))
            assertEquals(def.solution,ArrowEngine.solve(def.level.board))
            assertTrue(boards.add(def.level.board))
            assertTrue(LevelAnalysis.verify(def).rating.depth in spec.depth)
            assertEquals(listOf(3,3,3,3),def.level.board.arrows.groupingBy { it.direction }.eachCount().values.toList())
        }
    }

    @Test fun quotasAndRanges() {
        val spec=GenerationSpec(63,width=22,height=18,count=8,weights=mapOf(Direction.LEFT to 3,
            Direction.UP to 1),length=4..7,turns=1..2,depth=2..6)
        val d=requireNotNull(SeededGenerator.generate(spec))
        assertEquals(6,d.level.board.arrows.count { it.direction==Direction.LEFT })
        assertTrue(d.level.board.arrows.all {
            val g=ArrowGeometry(it)
            g.length in 4L..7L && g.turns in 1..2
        })
        assertTrue(LevelAnalysis.verify(d).rating.depth in spec.depth)
    }

    @Test fun rejectBadInput() {
        assertThrows(IllegalArgumentException::class.java) { GenerationSpec(0,width=0) }
        assertThrows(IllegalArgumentException::class.java) { GenerationSpec(0,weights=emptyMap()) }
        assertThrows(IllegalArgumentException::class.java) { GenerationSpec(0,length=1..2,turns=2..3) }
        assertNull(SeededGenerator.generate(GenerationSpec(0,weights=mapOf(Direction.FRONT to 1))))
        assertNull(SeededGenerator.generate(GenerationSpec(1,attempts=1,length=300..400,turns=0..0)))
        val c=Campaign()
        assertEquals("flow-101",c.find(101)?.id)
        assertNull(c.byId("flow-01"))
        assertThrows(IllegalArgumentException::class.java) { Campaign { "1|Title|7|ll" }.find(1) }
        val d=c.find(1)!!
        for (invalid in listOf(d.solution.reversed(), listOf(2), listOf(2,2),listOf(44,1))) {
            assertThrows(IllegalArgumentException::class.java) { LevelAnalysis.verify(d.copy(solution=invalid)) }
        }
        val encoded=LevelCodec.encode(d)
        for (text in listOf(encoded.replace("AF1","AF2"),encoded+"1|LEFT|0,0,0;1,0,0",encoded.take(16))) {
            assertThrows(IllegalArgumentException::class.java) { LevelCodec.decode(text) }
        }
        for (drawing in listOf("rl","lr","rr?")) {
            assertThrows(IllegalArgumentException::class.java) { LevelAnalysis.evaluate(GameLevel(1,Layout.board(5,drawing))) }
        }
    }

    @Test fun curve() {
        val c=Campaign()
        val all=(1..100).map { LevelAnalysis.evaluate(c.load(it)!!).rating }
        val averages=(1..100).groupBy(::campaignBand).values.map { ids -> ids.map { all[it-1].score }.average() }
        assertEquals(7,averages.size)
        assertTrue(averages.zipWithNext().all { (a,b) -> a<b })
        assertEquals(Difficulty.BEGINNER,all.first().estimated)
        assertEquals(Difficulty.MASTER,all.last().estimated)
        assertEquals(7,all.map { it.estimated }.distinct().size)
    }

    @Test fun longChain() {
        val level=GameLevel(101,Layout.board(5,"r".repeat(256)))
        val samples=List(7) {
            measureNanoTime {
                val r=LevelAnalysis.evaluate(level).rating
                assertEquals(256,r.depth)
                assertEquals(32640,r.edges)
                assertEquals(1,r.choices)
            }
        }
        println("256-arrow validation median ms "+samples.sorted()[3]/1e6)
    }
}