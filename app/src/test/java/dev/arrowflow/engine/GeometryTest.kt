package dev.arrowflow.engine

import dev.arrowflow.data.SampleLevels
import dev.arrowflow.domain.*
import dev.arrowflow.domain.Direction.*
import org.junit.Assert.*
import org.junit.Test

class GeometryTest {
    private fun errors(vararg arrows: Arrow) = ArrowEngine.validate(
        GameLevel(1, GameBoard(12, 12, 2, arrows.toList()))
    ).map { it.fault }

    private fun path(vararg points: Cell) = Arrow(1, points.toList(), RIGHT)
    private val horizontal = path(Cell(1, 3), Cell(5, 3))

    @Test fun intersectionsAreClosedAndLayerAware() {
        val base = Segment(Cell(2, 3), Cell(8, 3))
        assertTrue(base.intersects(Segment(Cell(4, 1), Cell(4, 6))))
        assertTrue(base.intersects(Segment(Cell(8, 3), Cell(10, 3))))
        assertTrue(base.intersects(Segment(Cell(9, 3), Cell(4, 3))))
        assertFalse(base.intersects(Segment(Cell(9, 3), Cell(10, 3))))
        assertFalse(base.intersects(Segment(Cell(5, 2, 1), Cell(5, 6, 1))))
    }

    @Test fun rejectCrossingTouchingAndOverlapping() {
        for (other in listOf(
            Arrow(2, listOf(Cell(3, 0), Cell(3, 7)), DOWN),
            Arrow(2, listOf(Cell(1, 3), Cell(1, 7)), DOWN),
            Arrow(2, listOf(Cell(2, 3), Cell(7, 3)), RIGHT)
        )) assertTrue(Fault.OVERLAP in errors(horizontal, other))
    }

    @Test fun touchingHeadBoxesConflictWithoutShaftContact() {
        val other = Arrow(2, listOf(Cell(9, 4), Cell(6, 4)), LEFT)
        assertTrue(Fault.OVERLAP in errors(horizontal, other))
        assertTrue(errors(horizontal, other.copy(path = listOf(Cell(9, 5), Cell(6, 5)))).isEmpty())
    }

    @Test fun malformedPaths() {
        assertTrue(Fault.SHORT_PATH in errors(path()))
        assertTrue(Fault.SHORT_PATH in errors(path(Cell(1, 1))))
        assertTrue(Fault.INVALID_SEGMENT in errors(path(Cell(1, 1), Cell(1, 1))))
        assertTrue(Fault.INVALID_SEGMENT in errors(path(Cell(1, 1), Cell(2, 2))))
        assertTrue(Fault.OUTSIDE in errors(path(Cell(-1, 0), Cell(3, 0))))
        assertTrue(Fault.OUTSIDE in errors(path(Cell(0, 0, 2), Cell(2, 0, 2))))
        assertTrue(Fault.WRONG_DIRECTION in errors(horizontal.copy(direction = DOWN)))
        assertTrue(Fault.DUPLICATE_ID in errors(horizontal, horizontal))
        assertTrue(Fault.INITIAL_STATE in errors(horizontal.copy(state = ArrowState.REMOVED)))
    }

    @Test fun rejectsInvalidLevelHeader() {
        val issues = ArrowEngine.validate(GameLevel(0, GameBoard(0, 2, 1, emptyList())))
        assertEquals(setOf(Fault.DIMENSIONS, Fault.LEVEL_NUMBER, Fault.EMPTY), issues.map { it.fault }.toSet())
    }

    @Test fun rejectsReversalAndSelfCrossingButAllowsRedundantVertices() {
        assertTrue(Fault.SELF_CONTACT in errors(path(Cell(3, 1), Cell(0, 1), Cell(2, 1))))
        assertTrue(Fault.SELF_CONTACT in errors(path(Cell(3, 0), Cell(3, 5), Cell(0, 5),
            Cell(0, 2), Cell(5, 2))))
        assertTrue(errors(path(Cell(0, 1), Cell(1, 1), Cell(4, 1))).isEmpty())
    }

    @Test fun windingGeometry() {
        val shape = ArrowGeometry(SampleLevels.load(2)!!.board.arrows.first())
        assertEquals(12L, shape.length)
        assertEquals(4, shape.turns)
        assertEquals(Cell(4, 4), shape.head.tip)
    }

    @Test fun extremeCoordinatesStayExact() {
        val n = Int.MAX_VALUE
        val arrow = path(Cell(0, 0), Cell(n - 6, 0))
        val board = GameBoard(n, 4, 1, listOf(arrow,
            Arrow(2, listOf(Cell(n - 1, 0), Cell(n - 1, 3)), DOWN)))
        assertEquals(n - 6L, ArrowGeometry(arrow).length)
        assertEquals(2L * n - 1, ArrowGeometry(arrow).head.corridor(board).x1)
        assertFalse(ArrowEngine.canExit(board, arrow))
    }

    @Test fun allSixDirectionsBlockAtLastCellThenClear() {
        for (direction in Direction.entries) {
            fun cell(step: Int, offset: Int = 0) = when (direction) {
                RIGHT -> Cell(step, offset, 0)
                LEFT -> Cell(8 - step, offset, 0)
                DOWN -> Cell(offset, step, 0)
                UP -> Cell(offset, 8 - step, 0)
                FRONT -> Cell(offset, 0, step)
                BACK -> Cell(offset, 0, 8 - step)
            }
            val arrow = Arrow(1, listOf(cell(0), cell(3)), direction)
            val blocker = Arrow(2, listOf(cell(8), cell(8, 3)),
                if (direction == RIGHT || direction == LEFT) DOWN else RIGHT)
            val board = GameBoard(9, 9, 9, listOf(arrow, blocker))
            assertEquals(cell(8), ArrowGeometry(arrow).head.boundary(board))
            assertFalse(ArrowEngine.canExit(board, arrow))
            val edge = arrow.copy(path = listOf(cell(0), cell(8)))
            assertTrue(ArrowEngine.canExit(board.copy(arrows = listOf(edge)), edge))
        }
    }
}