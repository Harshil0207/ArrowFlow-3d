package dev.arrowflow.engine

import dev.arrowflow.data.SampleLevels
import dev.arrowflow.domain.*
import dev.arrowflow.domain.Direction.*
import org.junit.Assert.*
import org.junit.Test

/** Independent exhaustive search on short rows. Only the two outside arrows can escape. */
class SolverOracleTest {
    private fun search(row: List<Arrow>): List<Int>? {
        if (row.isEmpty()) return emptyList()
        if (row.first().direction == LEFT) {
            search(row.drop(1))?.let { return listOf(row.first().id) + it }
        }
        if (row.last().direction == RIGHT) {
            search(row.dropLast(1))?.let { return listOf(row.last().id) + it }
        }
        return null
    }

    @Test fun allEightArrowRowOrientationsMatchBacktracking() {
        for (mask in 0 until 256) {
            val row = List(8) { i ->
                val left = Cell(4 * i, 0)
                val right = Cell(4 * i + 2, 0)
                if (mask and (1 shl i) == 0) Arrow(i, listOf(left, right), RIGHT)
                else Arrow(i, listOf(right, left), LEFT)
            }
            val board = GameBoard(32, 1, 1, row)
            assertEquals("mask=$mask", search(row), ArrowEngine.solve(board))
        }
    }
}