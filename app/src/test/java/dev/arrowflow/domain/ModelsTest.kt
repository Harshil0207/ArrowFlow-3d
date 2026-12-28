package dev.arrowflow.domain

import org.junit.Test
import org.junit.Assert.assertEquals

class ModelsTest {
    @Test fun newPlayerStartsAtOne() = assertEquals(1, PlayerProgress().level)
    @Test(expected = IllegalArgumentException::class)
    fun rejectInvalidLevel() { PlayerProgress(0) }
}