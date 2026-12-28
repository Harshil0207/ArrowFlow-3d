package dev.arrowflow.engine

import dev.arrowflow.domain.*
import java.util.Random
import kotlin.math.min

data class GenerationSpec(
    val seed: Long,
    val width: Int=20,
    val height: Int=26,
    val count: Int=12,
    val length: IntRange=3..10,
    val turns: IntRange=0..3,
    val depth: IntRange=3..12,
    val weights: Map<Direction,Int> = mapOf(Direction.UP to 1,Direction.DOWN to 1,
        Direction.LEFT to 1,Direction.RIGHT to 1),
    val attempts: Int=10,
    val number: Int=101,
    val layers: Int=1,
    val rules: LevelRules=LevelRules()
) {
    init {
        require(width in 1..4096 && height in 1..4096 && layers in 1..64)
        require(count in 1..256 && count in rules.count && number>0 && attempts in 1..100)
        require(length.first>=1 && length.last<=8192 && !length.isEmpty())
        require(turns.first>=0 && turns.last<=64 && !turns.isEmpty() && turns.first<length.last)
        require(depth.first in 1..count && !depth.isEmpty())
        require(weights.isNotEmpty() && weights.values.all { it in 0..100000 } && weights.values.sum()>0)
        require(count*2L<=width.toLong()*height*layers)
    }
}

fun interface PuzzleGenerator { fun generate(spec: GenerationSpec): LevelDefinition? }

/** Offline authoring. Null means no verified layout was found within the stated budget. */
object SeededGenerator : PuzzleGenerator {
    private val axes=mapOf(Direction.UP to Cell(0,-1),Direction.DOWN to Cell(0,1),
        Direction.LEFT to Cell(-1,0),Direction.RIGHT to Cell(1,0),
        Direction.FRONT to Cell(0,0,1),Direction.BACK to Cell(0,0,-1))

    private fun quota(spec: GenerationSpec): List<Direction> {
        val sum=spec.weights.values.sum()
        val sorted=Direction.entries.sortedByDescending { spec.count*spec.weights.getOrDefault(it,0)%sum }
        val result=mutableListOf<Direction>()
        for (d in sorted) repeat(spec.count*spec.weights.getOrDefault(d,0)/sum) { result.add(d) }
        return result+sorted.take(spec.count-result.size)
    }

    override fun generate(spec: GenerationSpec): LevelDefinition? {
        val random=Random(spec.seed)
        val quotas=quota(spec)
        val blank=GameBoard(spec.width,spec.height,spec.layers,emptyList())
        val options=axes.values.filter { (it.z==0 || spec.layers>1) &&
            (it.x==0 || spec.width>1) && (it.y==0 || spec.height>1) }
        if (quotas.any { axes.getValue(it) !in options }) return null
        val turnsByAxis = options.associateWith { axis ->
            options.filter { it.x*axis.x+it.y*axis.y+it.z*axis.z==0 }
        }
        val partial=LevelRules(count=1..spec.count,depth=1..min(spec.depth.last,spec.rules.depth.last),minBlocked=0)
        val finalRules=spec.rules.copy(
            length=maxOf(spec.rules.length.first,spec.length.first)..min(spec.rules.length.last,spec.length.last),
            bends=maxOf(spec.rules.bends.first,spec.turns.first)..min(spec.rules.bends.last,spec.turns.last),
            depth=maxOf(spec.rules.depth.first,spec.depth.first)..min(spec.rules.depth.last,spec.depth.last))
        repeat(spec.attempts) {
            val arrows=mutableListOf<Arrow>()
            val directions=quotas.toMutableList()
            java.util.Collections.shuffle(directions,random)
            for (direction in directions) {
                var best: Arrow?=null
                var bestScore=Double.NEGATIVE_INFINITY
                var accepted=0
                for (trial in 1..120) {
                    val candidate=trace(random,spec,blank,turnsByAxis,direction,arrows.size+1) ?: continue
                    val level=GameLevel(spec.number,blank.copy(arrows=arrows+candidate))
                    val r=try { LevelAnalysis.evaluate(level,partial).rating }
                        catch (_: IllegalArgumentException) { continue }
                    val score=r.score+random.nextDouble()
                    if (score>bestScore) {
                        best=candidate
                        bestScore=score
                    }
                    if (++accepted==5) break
                }
                arrows.add(best ?: break)
            }
            if (arrows.size==spec.count) {
                val level=GameLevel(spec.number,blank.copy(arrows=arrows.toList()))
                val checked=try { LevelAnalysis.evaluate(level,finalRules) }
                    catch (_: IllegalArgumentException) { return@repeat }
                val content="${blank.width},${blank.height},${blank.depth}|"+level.board.arrows
                    .joinToString(";") { "${it.id}:${it.direction.name}:${it.path}" }
                val id="seed-${spec.seed}-${spec.number}-"+java.util.UUID.nameUUIDFromBytes(content.toByteArray())
                return LevelDefinition(id,level.copy(difficulty=checked.rating.estimated),
                    "Study ${spec.seed}",checked.solution,seed=spec.seed)
            }
        }
        return null
    }

    private fun trace(rng: Random, s: GenerationSpec, board: GameBoard, options: Map<Cell,List<Cell>>,
                      direction: Direction, id: Int): Arrow? {
        fun pick(range: IntRange)=range.first+rng.nextInt(range.last-range.first+1)
        val turns=pick(s.turns)
        var left=pick(s.length)
        if (turns>=left) return null
        var axis=axes.getValue(direction)
        var cell=Cell(rng.nextInt(s.width),rng.nextInt(s.height),rng.nextInt(s.layers))
        val path=mutableListOf(cell)
        for (remaining in turns downTo 0) {
            val step=if (remaining==0) left else pick(1..left-remaining)
            cell=Cell(cell.x-step*axis.x,cell.y-step*axis.y,cell.z-step*axis.z)
            if (!board.contains(cell)) return null
            path.add(cell)
            left-=step
            if (remaining>0) {
                val next=options.getValue(axis)
                if (next.isEmpty()) return null
                axis=next[rng.nextInt(next.size)]
            }
        }
        return Arrow(id,path.reversed(),direction)
    }
}
