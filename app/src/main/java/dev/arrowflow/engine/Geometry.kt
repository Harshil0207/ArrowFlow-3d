package dev.arrowflow.engine

import dev.arrowflow.domain.*

/** Closed intervals in half-cell units. Long promotion precedes every scale operation. */
class Bounds internal constructor(
    val x0: Long, val x1: Long, val y0: Long, val y1: Long, val z0: Long, val z1: Long
) {
    fun intersects(b: Bounds) = x0 <= b.x1 && x1 >= b.x0 &&
        y0 <= b.y1 && y1 >= b.y0 && z0 <= b.z1 && z1 >= b.z0

    internal fun union(b: Bounds) = Bounds(
        minOf(x0, b.x0), maxOf(x1, b.x1), minOf(y0, b.y0), maxOf(y1, b.y1),
        minOf(z0, b.z0), maxOf(z1, b.z1)
    )
}

private fun Cell.box(radius: Long = 0) = Bounds(
    x * 2L - radius, x * 2L + radius, y * 2L - radius, y * 2L + radius,
    z * 2L - radius, z * 2L + radius
)

fun GameBoard.contains(point: Cell) =
    point.x in 0 until width && point.y in 0 until height && point.z in 0 until depth

internal fun directionOf(a: Cell, b: Cell): Direction? = when {
    a.y == b.y && a.z == b.z && a.x != b.x -> if (a.x < b.x) Direction.RIGHT else Direction.LEFT
    a.x == b.x && a.z == b.z && a.y != b.y -> if (a.y < b.y) Direction.DOWN else Direction.UP
    a.x == b.x && a.y == b.y && a.z != b.z -> if (a.z < b.z) Direction.FRONT else Direction.BACK
    else -> null
}

data class Segment(val start: Cell, val end: Cell) {
    val direction = requireNotNull(directionOf(start, end)) { "Expected a nonzero axial segment" }
    val bounds = start.box().union(end.box())
    val length = (bounds.x1 - bounds.x0 + bounds.y1 - bounds.y0 + bounds.z1 - bounds.z0) / 2
    fun intersects(other: Segment) = bounds.intersects(other.bounds)
}

data class Arrowhead(val tip: Cell, val direction: Direction) {
    val bounds = tip.box(1)

    fun boundary(board: GameBoard): Cell = when (direction) {
        Direction.LEFT -> tip.copy(x = 0)
        Direction.RIGHT -> tip.copy(x = board.width - 1)
        Direction.UP -> tip.copy(y = 0)
        Direction.DOWN -> tip.copy(y = board.height - 1)
        Direction.BACK -> tip.copy(z = 0)
        Direction.FRONT -> tip.copy(z = board.depth - 1)
    }

    fun corridor(board: GameBoard) = bounds.union(boundary(board).box(1))

    /** Distance to first contact, in half cells, for a box intersecting the corridor. */
    internal fun distance(box: Bounds): Long = when (direction) {
        Direction.RIGHT -> box.x0 - bounds.x1
        Direction.LEFT -> bounds.x0 - box.x1
        Direction.DOWN -> box.y0 - bounds.y1
        Direction.UP -> bounds.y0 - box.y1
        Direction.FRONT -> box.z0 - bounds.z1
        Direction.BACK -> bounds.z0 - box.z1
    }.coerceAtLeast(0)
}

class ArrowGeometry(arrow: Arrow) {
    val id = arrow.id
    val segments = arrow.path.zipWithNext(::Segment)
    val head = Arrowhead(arrow.path.last(), arrow.direction)
    val length = segments.sumOf { it.length }
    val turns = (1 until segments.size).count { segments[it-1].direction != segments[it].direction }
    val parts = segments.map { it.bounds } + head.bounds
    val bounds = parts.reduce(Bounds::union)

    fun overlaps(other: ArrowGeometry) = bounds.intersects(other.bounds) &&
        parts.any { part -> other.parts.any(part::intersects) }

    internal fun contact(other: ArrowGeometry, corridor: Bounds): Long? {
        if (!corridor.intersects(other.bounds)) return null
        var nearest = Long.MAX_VALUE
        for (part in other.parts) {
            if (corridor.intersects(part)) nearest = minOf(nearest, head.distance(part))
        }
        return nearest.takeUnless { it == Long.MAX_VALUE }
    }
}
