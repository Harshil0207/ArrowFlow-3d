package dev.arrowflow.domain

import kotlinx.coroutines.flow.Flow

data class Cell(val x: Int, val y: Int, val z: Int = 0)
enum class Direction { UP, DOWN, LEFT, RIGHT, FRONT, BACK }
enum class ArrowState { RESTING, MOVING, REMOVED }
data class Arrow(val id: Int, val path: List<Cell>, val direction: Direction,
                 val state: ArrowState = ArrowState.RESTING)
data class GameBoard(val width: Int, val height: Int, val depth: Int, val arrows: List<Arrow>)
enum class Difficulty { BEGINNER, EASY, NORMAL, INTERMEDIATE, HARD, EXPERT, MASTER, MEDIUM }
data class GameLevel(val number: Int, val board: GameBoard, val difficulty: Difficulty = Difficulty.EASY)
data class PlayerProgress(val level: Int = 1) {
    init { require(level > 0) }
}
enum class GraphicsQuality { Auto, Economy, Balanced, High }
interface ProgressRepository {
    val progress: Flow<PlayerProgress>
    suspend fun save(progress: PlayerProgress)
}
data class Effects(val sound:Boolean=true,val haptics:Boolean=true,val reduced:Boolean=false)
interface Preferences {
    val effects: Flow<Effects>
    suspend fun effects(value:Effects)
    val graphics: Flow<GraphicsQuality>
    suspend fun graphics(value: GraphicsQuality)
    val introSeen: Flow<Boolean>
    suspend fun finishIntro()
}
