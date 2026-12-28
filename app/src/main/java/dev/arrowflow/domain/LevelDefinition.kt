package dev.arrowflow.domain

enum class Objective { CLEAR_ALL }

data class LevelDefinition(
    val id: String,
    val level: GameLevel,
    val title: String,
    val solution: List<Int>,
    val objective: Objective = Objective.CLEAR_ALL,
    val seed: Long? = null,
    val version: Int = 1
) {
    init {
        require(version==1 && level.number>0 && id.matches(Regex("[A-Za-z0-9_-]{1,96}")))
        require(title.isNotBlank() && title.none { it=='|' || it.isISOControl() })
    }
}

interface LevelRepository {
    val count: Int
    fun find(number: Int): LevelDefinition?
    fun byId(id: String): LevelDefinition?
}

fun campaignBand(number: Int): Difficulty = when(number) {
    in 1..10 -> Difficulty.BEGINNER
    in 11..20 -> Difficulty.EASY
    in 21..35 -> Difficulty.NORMAL
    in 36..50 -> Difficulty.INTERMEDIATE
    in 51..70 -> Difficulty.HARD
    in 71..90 -> Difficulty.EXPERT
    in 91..100 -> Difficulty.MASTER
    else -> throw IllegalArgumentException("Not a campaign slot: $number")
}