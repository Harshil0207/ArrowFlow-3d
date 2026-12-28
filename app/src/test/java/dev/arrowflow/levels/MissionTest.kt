package dev.arrowflow.levels

import dev.arrowflow.domain.*
import dev.arrowflow.domain.Record
import org.junit.Assert.*
import org.junit.Test

class MissionTest {
    @Test fun boundariesAndClaims() {
        assertEquals(-3L,monday(0))
        assertEquals(4L,monday(10))
        val w=(7L..10L).fold(Wallet()){ a,d -> a.login(d) }
        assertTrue(Goal.Return.ready(w,10))
        assertEquals(w,w.collect(Goal.Return,10,11))
        val paid=w.collect(Goal.Return,10,10)
        assertEquals(w.balance+40,paid.balance)
        assertEquals(paid,paid.collect(Goal.Return,10,10))
        assertEquals(0,Goal.Return.progress(paid,11))
        assertFalse(Goal.Return.ready(w.login(11),10))
    }
    @Test fun distinctClearsAndPermanentBadges() {
        val perfect=Record(0,0,0)
        val w=(1..5).fold(Wallet()){ a,n -> a.finish(n,perfect,5,false) }
        assertTrue(Goal.Trail.ready(w,5))
        assertEquals(0,Goal.Trail.progress(w.finish(1,perfect,12,false),12))
        val daily=(101..107).fold(w){ a,n -> a.finish(n,perfect,5,true) }
        assertTrue(Goal.Daily.ready(daily,5))
        val zen=daily.copy(modes=mapOf(Mode.Zen to ModeStats(clears=10)))
        val paid=zen.collect(Goal.Calm,5,5)
        assertEquals(zen.balance+50,paid.balance)
        assertEquals(paid,paid.collect(Goal.Calm,12,12))
    }
}