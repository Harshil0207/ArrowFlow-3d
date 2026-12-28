package dev.arrowflow.engine

import dev.arrowflow.domain.*
import java.util.PriorityQueue

fun interface LevelLoader { fun load(number: Int): GameLevel? }
fun interface LevelValidator { fun validate(level: GameLevel): List<Issue> }
fun interface PuzzleSolver { fun solve(board: GameBoard): List<Int>? }
fun interface HintSelector { fun hint(board: GameBoard): Int? }

enum class Fault {
    DIMENSIONS, EMPTY, LEVEL_NUMBER, DUPLICATE_ID, INITIAL_STATE, SHORT_PATH,
    OUTSIDE, INVALID_SEGMENT, WRONG_DIRECTION, SELF_CONTACT, OVERLAP, UNSOLVABLE
}
data class Issue(val fault: Fault, val id: Int? = null, val other: Int? = null)

/** Edges point from the waiting arrow to each blocker in order of first contact. */
class Dependencies internal constructor(val blockers: Map<Int, List<Int>>) {
    val available get() = blockers.filterValues { it.isEmpty() }.keys.sorted()

    private val sorted by lazy { computeOrder() }
    internal fun order(): List<Int>? = sorted
    private fun computeOrder(): List<Int>? {
        // Compress arbitrary signed arrow IDs to ascending slots. Heap order
        // is unchanged and edge visits no longer box a new counter each time.
        val ids = blockers.keys.sorted()
        val slots = ids.withIndex().associate { it.value to it.index }
        val counts = IntArray(ids.size)
        val waiting = Array(ids.size) { ArrayList<Int>() }
        val ready = PriorityQueue<Int>()
        for (slot in ids.indices) {
            val needs = blockers.getValue(ids[slot])
            counts[slot] = needs.size
            if (needs.isEmpty()) ready.add(slot)
            for (blocker in needs) waiting[slots.getValue(blocker)].add(slot)
        }
        val result = ArrayList<Int>(blockers.size)
        while (ready.isNotEmpty()) {
            val next = ready.remove()
            result.add(ids[next])
            for (slot in waiting[next]) {
                if (--counts[slot] == 0) ready.add(slot)
            }
        }
        return result.takeIf { it.size == blockers.size }
    }
}

/** Closed Y bands in half-cell units. Long spans bypass indexing, never truncate. */
internal class Bands {
    private val rows = HashMap<Long,MutableList<ArrowGeometry>>()
    private val wide = ArrayList<ArrowGeometry>()
    fun add(shape: ArrowGeometry) {
        val first = (shape.bounds.y0+1) shr 3
        val last = (shape.bounds.y1+1) shr 3
        if (last-first > 16) wide.add(shape)
        else for (i in first..last) rows.getOrPut(i) { ArrayList() }.add(shape)
    }
    fun candidates(box: Bounds, all: List<ArrowGeometry>): List<ArrowGeometry> {
        val band = (box.y0+1) shr 3
        val last = (box.y1+1) shr 3
        if (wide.isNotEmpty() || last-band>16) return all
        if (band==last) return rows[band].orEmpty()
        // A head crossing a bucket edge must visit both buckets. Keep each
        // candidate only in its first overlapping bucket.
        return buildList {
            for (i in band..last) {
                for (shape in rows[i].orEmpty()) {
                    if (i==band || ((shape.bounds.y0+1) shr 3)==i) add(shape)
                }
            }
        }
    }
}

internal fun buildGraph(board: GameBoard, shapes: List<ArrowGeometry>, bands: Bands? = null): Dependencies {
    // Distances fit unsigned 32 bits (twice an Int-sized dimension).
    // Bias both fields so signed Long sorting preserves distance then signed ID.
    val hits = LongArray(shapes.size)
    val edges = shapes.associate { shape ->
        val corridor = shape.head.corridor(board)
        var size = 0
        for (other in bands?.candidates(corridor,shapes) ?: shapes) {
            if (other.id == shape.id) continue
            val distance = shape.contact(other, corridor) ?: continue
            val rank = other.id.toLong() - Int.MIN_VALUE
            hits[size++] = ((distance shl 32) xor Long.MIN_VALUE) or rank
        }
        if (size>1) hits.sort(0,size)
        shape.id to List(size) { hits[it].toInt() xor Int.MIN_VALUE }
    }
    return Dependencies(edges)
}

private fun ArrowGeometry.selfContact(): Boolean {
    for ((i, segment) in segments.withIndex()) {
        if (i < segments.lastIndex && segment.bounds.intersects(head.bounds)) return true
        for (j in 0 until i) {
            val prior = segments[j]
            if (j == i - 1) {
                // Adjacent segments may share exactly their common endpoint.
                if (segment.direction != prior.direction &&
                    (prior.start == segment.end || directionOf(prior.start, segment.end) != null)) return true
            } else if (segment.intersects(prior)) return true
        }
    }
    return false
}

internal class Inspection(board: GameBoard) {
    val issues = mutableListOf<Issue>()
    val shapes = mutableListOf<ArrowGeometry>()
    private val bands = if (board.arrows.size >= 64) Bands() else null
    val graph by lazy { buildGraph(board, shapes, bands) }

    init {
        if (board.width <= 0 || board.height <= 0 || board.depth <= 0) issues.add(Issue(Fault.DIMENSIONS))
        val seen = mutableSetOf<Int>()
        for (arrow in board.arrows) {
            val id = arrow.id
            if (!seen.add(id)) issues.add(Issue(Fault.DUPLICATE_ID, id))
            if (arrow.state == ArrowState.REMOVED) continue
            val path = arrow.path
            val fault = when {
                path.size < 2 -> Fault.SHORT_PATH
                path.any { !board.contains(it) } -> Fault.OUTSIDE
                (1 until path.size).any { directionOf(path[it - 1], path[it]) == null } -> Fault.INVALID_SEGMENT
                directionOf(path[path.lastIndex - 1], path.last()) != arrow.direction -> Fault.WRONG_DIRECTION
                else -> null
            }
            if (fault != null) {
                issues.add(Issue(fault, id))
                continue
            }
            val shape = ArrowGeometry(arrow)
            if (shape.selfContact()) issues.add(Issue(Fault.SELF_CONTACT, id))
            for (prior in bands?.candidates(shape.bounds,shapes) ?: shapes) {
                if (shape.overlaps(prior)) issues.add(Issue(Fault.OVERLAP, prior.id, id))
            }
            shapes.add(shape)
            bands?.add(shape)
        }
    }
}

object ArrowEngine : PuzzleEngine, LevelValidator, PuzzleSolver, HintSelector {
    override fun validate(level: GameLevel): List<Issue> = inspect(level).issues

    internal fun inspect(level: GameLevel): Inspection {
        val analysis = Inspection(level.board)
        val errors = analysis.issues
        if (level.number < 1) errors.add(Issue(Fault.LEVEL_NUMBER))
        if (level.board.arrows.isEmpty()) errors.add(Issue(Fault.EMPTY))
        for (arrow in level.board.arrows) {
            if (arrow.state != ArrowState.RESTING) errors.add(Issue(Fault.INITIAL_STATE, arrow.id))
        }
        if (errors.isEmpty() && analysis.graph.order() == null) errors.add(Issue(Fault.UNSOLVABLE))
        return analysis
    }

    fun dependencies(board: GameBoard): Dependencies {
        val analysis = Inspection(board)
        require(analysis.issues.isEmpty()) { analysis.issues.toString() }
        return analysis.graph
    }

    fun availableMoves(board: GameBoard): List<Int> =
        if (board.arrows.any { it.state == ArrowState.MOVING }) emptyList()
        else dependencies(board).available

    override fun canExit(board: GameBoard, arrow: Arrow) =
        arrow.state == ArrowState.RESTING && arrow in board.arrows && arrow.id in availableMoves(board)

    override fun isSolved(board: GameBoard) = board.arrows.all { it.state == ArrowState.REMOVED }

    override fun solve(board: GameBoard): List<Int>? {
        if (board.arrows.any { it.state == ArrowState.MOVING }) return null
        val analysis = Inspection(board)
        return if (analysis.issues.isEmpty()) analysis.graph.order() else null
    }

    override fun hint(board: GameBoard) = solve(board)?.firstOrNull()
}
