package dev.arrowflow.levels

import dev.arrowflow.domain.*
import org.junit.Assert.*
import org.junit.Test

class VideoTest {
    @Test fun completedRewardIsIdempotent() {
        val ticket=VideoTicket(AdBonus.Revive,"one")
        var wallet=Wallet()
        var calls=0
        repeat(2){ticket.reward { bonus,id ->calls++;wallet=wallet.earnVideo(bonus,id,100) }}
        ticket.close()
        assertEquals(1,calls)
        assertEquals(1,wallet.revives)
        assertEquals(wallet,wallet.earnVideo(AdBonus.Revive,"one",101))
        assertEquals(wallet,wallet.earnVideo(AdBonus.Hint,"one",100))
        assertEquals(0L,wallet.balance)
    }

    @Test fun dismissalWithoutReward() {
        val ticket=VideoTicket(AdBonus.Hint)
        ticket.close()
        ticket.reward { _,_-> fail("dismissed ad paid a reward") }
        assertFalse(ticket.earned)
    }

    @Test fun separateDailyLimitsAndRollback() {
        var wallet=Wallet(hints=0)
        repeat(5){wallet=wallet.earnVideo(AdBonus.Hint,"test-$it",100)}
        assertEquals(5,wallet.hints)
        assertFalse(wallet.adAvailable(AdBonus.Hint,100))
        assertTrue(wallet.adAvailable(AdBonus.Revive,100))
        assertTrue(wallet.adAvailable(AdBonus.Hint,101))
        assertFalse(wallet.adAvailable(AdBonus.Hint,99))
    }
}