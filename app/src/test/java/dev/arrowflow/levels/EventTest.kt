package dev.arrowflow.levels

import dev.arrowflow.domain.*
import dev.arrowflow.domain.Record
import dev.arrowflow.engine.PuzzleSession
import dev.arrowflow.engine.MoveResult
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class EventTest {
    private val day=LocalDate.of(2028,12,31).toEpochDay()
    private val clean=Record(0,0,0)

    @Test fun weekendAndYearBoundary() {
        val weekend=events(day).last()
        assertTrue(weekend.weekend)
        assertEquals(weekend,events(day-1).last())
        assertEquals(3,events(day-2).size)
        assertEquals(3,events(day+1).size)
        assertTrue(events(day+1).none { it in events(day) })
        assertEquals(Wallet(),Wallet().finishEvent(weekend,clean,day+1))
        assertEquals(Wallet(),Wallet().finishEvent(weekend,Record(1,0,0),day))
        assertEquals(120L,Wallet().finishEvent(weekend,clean,day).balance)
    }
    @Test fun leapDayAndWeekendAcrossMonths() {
        val leap=LocalDate.of(2028,2,29).toEpochDay()
        assertEquals(events(leap-1).first(),events(leap).first())
        assertNotEquals(events(leap+1).first(),events(leap).first())
        val sunday=LocalDate.of(2026,2,1).toEpochDay()
        assertEquals(events(sunday-1).last(),events(sunday).last())
    }
    @Test fun bonusOnlyOnce() {
        var wallet=Wallet()
        repeat(2) {
            for(stage in events(day).take(3).reversed()) wallet=wallet.finishEvent(stage,clean,day)
        }
        assertEquals(255L,wallet.balance)
        assertEquals(4,wallet.ledger.size)
        assertEquals(Wallet().hints+2,wallet.hints)
        assertTrue(wallet.ratings.isEmpty() && wallet.dailyBest.isEmpty())
    }
    @Test fun allSeasonsSolve() {
        for(month in 1..12) {
            val date=LocalDate.of(2028,month,1).toEpochDay()
            val stages=events(date)+events(monday(date)+5).last()
            assertEquals(4,stages.map { it.puzzle().level.board }.distinct().size)
            stages.forEach { stage ->
                val def=stage.puzzle()
                assertEquals(def,stage.puzzle())
                val session=PuzzleSession(def.level)
                def.solution.forEach { assertTrue(session.commit(session.select(it) as MoveResult.Escape)) }
                assertTrue(session.complete)
            }
        }
    }
}