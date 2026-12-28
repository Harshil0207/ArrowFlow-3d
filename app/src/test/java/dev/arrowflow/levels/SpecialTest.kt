package dev.arrowflow.levels

import dev.arrowflow.data.Campaign
import dev.arrowflow.domain.*
import dev.arrowflow.engine.*
import org.junit.Assert.*
import org.junit.Test

class SpecialTest {
    private val book=Campaign()
    @Test fun campaignSolves() {
        for(n in 15..300) {
            val session=PuzzleSession(book.load(n)!!,true)
            val rules=session.rules!!
            val expected=Special.entries.filter { n>=it.start }
            assertEquals("Level $n",if(n>=100) expected.toSet() else setOf(expected.last()),rules.marked.values.toSet())
            while(!session.complete) {
                val id=checkNotNull(session.hint()) { "Stalled $n" }
                assertTrue(session.commit(session.select(id) as MoveResult.Escape))
            }
        }
    }
    @Test fun lockedAndFrozen() {
        for(n in listOf(15,25)) {
            val s=PuzzleSession(book.load(n)!!,true)
            val (id,keys)=s.rules!!.gates.entries.single()
            assertTrue(s.select(id) is MoveResult.Blocked)
            assertTrue(s.blockers(id).containsAll(keys))
            keys.forEach { assertTrue(s.erase(it)) }
            assertTrue(s.blockers(id).none { it in keys })
        }
    }
    @Test fun atomicPair() {
        val s=PuzzleSession(book.load(50)!!,true)
        val id=s.rules!!.pair.keys.first()
        while(id !in s.availableMoves()) s.commit(s.select(s.hint()!!) as MoveResult.Escape)
        val before=s.history
        val move=s.select(id) as MoveResult.Escape
        assertTrue(s.commit(move))
        assertFalse(s.commit(move))
        assertEquals(before.size+2,s.history.size)
        val level=book.load(50)!!
        val game=dev.arrowflow.feature.PlayController(level,3,PuzzleSession(level,true),dev.arrowflow.feature.Feedback {})
        val saved=Attempt("flow-50",dev.arrowflow.domain.Record(0,0,0),s.history.map { ClearedPath(it,Piece.Classic) },
            null,false,Piece.Classic,advanced=true)
        assertEquals(saved,Attempt.decode(saved.encode()))
        assertTrue(game.restore(s.history.toIntArray(),2,false))
        game.undo()
        assertEquals(before.toSet(),game.frame.removed)
        assertTrue(s.undo())
        assertEquals(before,s.history)
        assertTrue(s.erase(id))
        assertTrue(s.undo())
        assertEquals(before,s.history)
    }
    @Test fun alternateExits() {
        for(n in listOf(35,65,80)) {
            val s=PuzzleSession(book.load(n)!!,true)
            val id=s.rules!!.marked.keys.single()
            if(n==65) {
                s.board.arrows.filter { it.id!=id }.forEach { s.erase(it.id) }
                assertEquals(s.history.size%2==1,s.flipped(id))
            }
            if(n==35) s.rules!!.backwards.getValue(id).forEach { s.erase(it) }
            val event=s.choose(id,true) as MoveResult.Escape
            assertEquals(n==35 || s.flipped(id),event.reversed)
            assertTrue(s.cancel(event))
        }
    }
}