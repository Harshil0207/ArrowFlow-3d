package dev.arrowflow.engine

import dev.arrowflow.domain.*

interface PuzzleEngine {
    fun canExit(board: GameBoard, arrow: Arrow): Boolean
    fun isSolved(board: GameBoard): Boolean
}