package dev.arrowflow.data

import dev.arrowflow.domain.*
import dev.arrowflow.domain.Direction.*
import dev.arrowflow.engine.LevelLoader

/** Authored fixtures, independent of saved player progress. */
object SampleLevels : LevelLoader {
    val levels by lazy { (1..15).map { requireNotNull(load(it)) } }

    override fun load(number: Int): GameLevel? = when (number) {
        1 -> GameLevel(1,tutorialBoard())
        2 -> GameLevel(2, GameBoard(14, 10, 1, listOf(
            Arrow(1, listOf(Cell(0, 8), Cell(3, 8), Cell(3, 6), Cell(1, 6),
                Cell(1, 4), Cell(4, 4)), RIGHT),
            Arrow(2, listOf(Cell(6, 9), Cell(6, 2)), UP),
            Arrow(3, listOf(Cell(10, 7), Cell(10, 3)), UP),
            Arrow(4, listOf(Cell(5, 0), Cell(12, 0)), RIGHT)
        )), Difficulty.MEDIUM)
        3 -> GameLevel(3, GameBoard(12, 10, 8, listOf(
            Arrow(1, listOf(Cell(0, 8), Cell(0, 4), Cell(2, 4)), RIGHT),
            Arrow(2, listOf(Cell(5, 4), Cell(5, 4, 2)), FRONT),
            Arrow(3, listOf(Cell(5, 8, 5), Cell(5, 2, 5)), UP),
            Arrow(4, listOf(Cell(2, 0, 5), Cell(8, 0, 5)), RIGHT),
            Arrow(5, listOf(Cell(10, 0, 7), Cell(10, 0, 2)), BACK)
        )), Difficulty.HARD)
        in 4..15 -> gates(number)
        else -> null
    }

    // Each row exits through the vertical gates. The top rail releases the gates.
    private fun gates(number: Int): GameLevel {
        val rows = 2 + (number - 4) / 3
        val gates = 1 + (number - 4) % 3
        val width = 12 + gates * 3
        val height = rows * 7 + 4
        fun point(x: Int, y: Int) = Cell(if (number % 2 == 0) x else width - 1 - x, y)
        val out = if (number % 2 == 0) RIGHT else LEFT
        val arrows = buildList {
            repeat(rows) { row ->
                val y = 4 + row * 7
                add(Arrow(size + 1, listOf(point(0, y + 4), point(5, y + 4),
                    point(5, y + 2), point(2, y + 2), point(2, y), point(7, y)), out))
            }
            repeat(gates) { gate ->
                val x = 10 + gate * 3
                add(Arrow(size + 1, listOf(point(x, height - 1), point(x, 2)), UP))
            }
            add(Arrow(size + 1, listOf(point(4, 0), point(width - 1, 0)), out))
        }
        return GameLevel(number, GameBoard(width, height, 1, arrows))
    }
}
