package dev.arrowflow.engine

import dev.arrowflow.domain.*
import kotlin.math.abs

enum class Special(val start:Int,val tip:String,val tint:Int) {
    Key(15,"Clear solid gold before the ringed lock.",0xffad6200.toInt()),
    Ice(25,"Clear both solid cyan arrows to thaw the ringed one.",0xff00799e.toInt()),
    Double(35,"Tap either end of the green arrow to exit.",0xff00815c.toInt()),
    Link(50,"Both violet paths must be clear to leave together.",0xff7942bc.toInt()),
    Rotate(65,"Pink reverses on alternate moves when its tail is clear.",0xffbf2468.toInt()),
    Portal(80,"Orange jumps through the rings past blockers.",0xffcc4900.toInt())
}

fun Arrow.reverseExit()=copy(path=path.reversed(),direction=requireNotNull(directionOf(path[1],path[0])))

data class Specials(
    val marked:Map<Int,Special>, val gates:Map<Int,List<Int>>, val pair:Map<Int,Int>,
    val backwards:Map<Int,List<Int>>
) {
    // The original topological order remains a witness. Gates only look backwards,
    // and paired exits are consecutive independent steps in that order.
    companion object {
        fun build(level:GameLevel,graph:Dependencies):Specials {
            val order=requireNotNull(graph.order())
            val arrows=level.board.arrows.associateBy { it.id }
            val shapes=arrows.mapValues { ArrowGeometry(it.value) }
            val marks=mutableMapOf<Int,Special>()
            val gates=mutableMapOf<Int,List<Int>>()
            val pair=mutableMapOf<Int,Int>()
            val reverse=mutableMapOf<Int,List<Int>>()
            val unlocked=Special.entries.filter { level.number>=it.start }
            val active=if(level.number>=100) unlocked else unlocked.takeLast(1)
            for(kind in active.sortedBy { if(it==Special.Link) 0 else 1 }) {
                val free=order.filterNot(marks::containsKey)
                when(kind) {
                    Special.Link -> {
                        val (a,b)=order.zipWithNext().firstOrNull { (a,b)->a !in graph.blockers.getValue(b) } ?: continue
                        pair[a]=b; pair[b]=a
                        marks[a]=kind; marks[b]=kind
                    }
                    Special.Key,Special.Ice -> {
                        val count=if(kind==Special.Key) 1 else 2
                        if(free.size<=count) continue
                        val id=free.drop(count).firstOrNull { graph.blockers.getValue(it).isEmpty() } ?: free[count]
                        val path=arrows.getValue(id).path
                        gates[id]=free.takeWhile { it!=id }.sortedBy { prior ->
                            arrows.getValue(prior).path.minOf { p->path.minOf { q->abs(p.x-q.x)+abs(p.y-q.y) } }
                        }.take(count)
                        marks[id]=kind
                        gates.getValue(id).forEach { marks[it]=kind }
                    }
                    Special.Portal -> {
                        val id=free.maxByOrNull { graph.blockers.getValue(it).size } ?: continue
                        marks[id]=kind
                    }
                    else -> {
                        var best:Int?=null
                        for(id in free.asReversed()) {
                            val flipped=ArrowGeometry(arrows.getValue(id).reverseExit())
                            val ray=flipped.head.corridor(level.board)
                            if(flipped.segments.dropLast(1).any { it.bounds.intersects(ray) }) continue
                            val needs=shapes.values.filter { it.id!=id && flipped.contact(it,ray)!=null }.map { it.id }
                            if(needs.size >= (best?.let { reverse.getValue(it).size } ?: Int.MAX_VALUE)) continue
                            best?.let { reverse.remove(it); marks.remove(it) }
                            best=id
                            reverse[id]=needs
                            marks[id]=kind
                            if(needs.isEmpty()) break
                        }
                    }
                }
            }
            return Specials(marks,gates,pair,reverse)
        }
    }
}