package dev.arrowflow.data

import dev.arrowflow.domain.*
import dev.arrowflow.engine.*

/** Versioned UTF-8 interchange. No Android or reflection requirements. */
object LevelCodec {
    fun encode(definition: LevelDefinition): String = with(definition) {
        val b=level.board
        buildString {
            appendLine("AF$version|$id|${level.number}|$title|${level.difficulty}|$objective|${seed ?: ""}")
            appendLine("${b.width},${b.height},${b.depth}")
            appendLine(solution.joinToString(","))
            for (a in b.arrows) {
                require(a.state==ArrowState.RESTING)
                appendLine("${a.id}|${a.direction}|"+a.path.joinToString(";") { "${it.x},${it.y},${it.z}" })
            }
        }
    }

    fun decode(text: String, rules: LevelRules = LevelRules()): LevelDefinition {
        val rows=text.trimEnd().lines()
        require(rows.size>=4)
        val h=rows[0].split('|')
        require(h.size==7 && h[0]=="AF1")
        fun triple(value: String): Cell {
            val p=value.split(',').map(String::toInt)
            require(p.size==3)
            return Cell(p[0],p[1],p[2])
        }
        val size=triple(rows[1])
        val arrows=rows.drop(3).map {
            val fields=it.split('|')
            require(fields.size==3)
            Arrow(fields[0].toInt(),fields[2].split(';').map(::triple),Direction.valueOf(fields[1]))
        }
        val level=GameLevel(h[2].toInt(),GameBoard(size.x,size.y,size.z,arrows),Difficulty.valueOf(h[4]))
        val result=LevelDefinition(h[1],level,h[3],rows[2].split(',').map(String::toInt),
            Objective.valueOf(h[5]),h[6].takeIf { it.isNotEmpty() }?.toLong())
        LevelAnalysis.verify(result,rules)
        return result
    }
}