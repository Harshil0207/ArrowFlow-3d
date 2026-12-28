package dev.arrowflow.engine

import dev.arrowflow.data.SampleLevels
import dev.arrowflow.domain.*
import dev.arrowflow.domain.Direction.*
import org.junit.Assert.*
import org.junit.Test

import kotlin.system.measureNanoTime

class ScaleTest {
    @Test fun sparseAndDenseBoards() {
        for ((rows, cols) in listOf(2000 to 1, 1 to 600)) {
            val board = GameBoard(cols * 4, rows * 3, 1, List(rows * cols) { id ->
                val x = id % cols * 4
                val y = id / cols * 3
                Arrow(id, listOf(Cell(x, y), Cell(x + 2, y)), RIGHT)
            })
            val expected = board.arrows.indices.toList().let { if (rows == 1) it.reversed() else it }
            val times = List(4) {
                measureNanoTime { assertEquals(expected, ArrowEngine.solve(board)) } / 1_000_000.0
            }
            println("rows=$rows cols=$cols solveMs=$times")
        }
    }
}