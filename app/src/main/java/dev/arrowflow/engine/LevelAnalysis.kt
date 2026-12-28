package dev.arrowflow.engine

import dev.arrowflow.domain.*

data class LevelRules(
    val count: IntRange = 2..4096,
    val depth: IntRange = 2..4096,
    val length: IntRange = 1..Int.MAX_VALUE,
    val bends: IntRange = 0..4096,
    val minBlocked: Int = 1,
    val maxChoices: Int = Int.MAX_VALUE
) {
    init {
        require(listOf(count,depth,length,bends).all { !it.isEmpty() })
        require(count.first>0 && depth.first>0 && length.first>0 && bends.first>=0)
        require(minBlocked>=0 && maxChoices>0)
    }
}

data class Rating(val count: Int, val edges: Int, val density: Double, val depth: Int,
                  val minimumMoves: Int, val choices: Int, val turns: Int, val length: Long,
                  val score: Double, val estimated: Difficulty, val utilisation: Double)

data class Evaluation(val solution: List<Int>, val rating: Rating, val graph: Dependencies)

object LevelAnalysis {
    fun evaluate(level: GameLevel, rules: LevelRules = LevelRules()): Evaluation {
        val board=level.board
        val count=board.arrows.size
        require(count in rules.count) { "Arrow count outside authoring limits" }
        val inspection=ArrowEngine.inspect(level)
        require(inspection.issues.isEmpty()) { "Level ${level.number}: ${inspection.issues}" }
        val graph=inspection.graph
        val order=requireNotNull(graph.order())
        val depths=mutableMapOf<Int,Int>()
        for (id in order) {
            depths[id]=1+(graph.blockers.getValue(id).maxOfOrNull { depths.getValue(it) } ?: 0)
        }
        val depth=depths.values.max()
        val choices=graph.available.size
        require(depth in rules.depth && count-choices>=rules.minBlocked && choices<=rules.maxChoices) {
            "Depth $depth, $choices initial choices"
        }
        val geometry=inspection.shapes
        require(geometry.all { it.length in rules.length.first.toLong()..rules.length.last.toLong() &&
            it.turns in rules.bends }) { "Path length or turns outside authoring limits" }
        val length=geometry.sumOf { it.length }
        val turns=geometry.sumOf { it.turns }
        val edges=graph.blockers.values.sumOf { it.size }
        val density=edges.toDouble()/(count.toDouble()*(count-1)).coerceAtLeast(1.0)
        // Every accepted escape removes exactly one arrow, so this lower bound is attained.
        val utilisation=(length+count).toDouble() / (board.width.toDouble()*board.height*board.depth)
        // Direct dependencies per arrow remain comparable as boards grow.
        val score=count*1.35 + depth*1.7 + turns*.22 + length*.036 +
            9*utilisation + 2.2*edges/count + 8*(1.0-choices.toDouble()/count)
        val band=when {
            score<48 -> Difficulty.BEGINNER
            score<67 -> Difficulty.EASY
            score<98 -> Difficulty.NORMAL
            score<133 -> Difficulty.INTERMEDIATE
            score<180 -> Difficulty.HARD
            score<240 -> Difficulty.EXPERT
            else -> Difficulty.MASTER
        }
        return Evaluation(order,Rating(count,edges,density,depth,order.size,choices,turns,length,score,band,utilisation),graph)
    }

    fun verify(definition: LevelDefinition, rules: LevelRules = LevelRules()): Evaluation {
        val result=evaluate(definition.level,rules)
        val seen=mutableSetOf<Int>()
        for (id in definition.solution) {
            val blockers=requireNotNull(result.graph.blockers[id]) { "Unknown solution ID" }
            require(seen.containsAll(blockers) && seen.add(id)) { "Illegal solution at $id" }
        }
        require(seen.size==result.rating.count) { "Incomplete solution" }
        return result
    }
}
