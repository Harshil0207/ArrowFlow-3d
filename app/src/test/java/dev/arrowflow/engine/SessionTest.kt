package dev.arrowflow.engine

import dev.arrowflow.data.SampleLevels
import dev.arrowflow.domain.*
import dev.arrowflow.domain.Direction.*
import org.junit.Assert.*
import org.junit.Test

class SessionTest {
    private val level = SampleLevels.load(1)!!
    private val session = PuzzleSession(level)

    @Test fun blockedMoveHasNoSideEffects() {
        val result = session.select(1) as MoveResult.Blocked
        assertEquals(2, result.first)
        assertEquals(level.board, session.board)
        assertTrue(session.history.isEmpty())
        assertEquals(MoveResult.Rejected.UNKNOWN, session.select(99))
    }

    @Test fun movingIsStillSolidUntilCommit() {
        val before = session.board
        val event = session.select(2) as MoveResult.Escape
        assertEquals(Cell(5, 0), event.boundary)
        assertEquals(ArrowState.MOVING, session.board.arrows.last().state)
        assertEquals(2, session.remaining)
        assertEquals(listOf(2), ArrowEngine.dependencies(session.board).blockers[1])
        assertEquals(2, (session.select(1) as MoveResult.Blocked).first)
        assertEquals(MoveResult.Rejected.BUSY, session.select(2))
        assertFalse(session.undo())
        assertNull(session.hint())
        assertNull(ArrowEngine.solve(session.board))
        assertTrue(session.commit(event))
        assertFalse(session.commit(event))
        assertEquals(1, session.remaining)
        assertEquals(listOf(1), session.availableMoves())
        assertEquals(MoveResult.Rejected.REMOVED, session.select(2))
        assertEquals(level.board, before)
    }

    @Test fun cancellationAndUndoInvalidateTokens() {
        val original = session.select(2) as MoveResult.Escape
        assertTrue(session.cancel(original))
        assertEquals(level.board, session.board)
        val second = session.select(2) as MoveResult.Escape
        assertFalse(session.commit(original))
        assertFalse(session.cancel(original))
        assertTrue(session.commit(second))
        assertTrue(session.undo())
        val third = session.select(2) as MoveResult.Escape
        assertFalse(session.commit(second))
        assertTrue(session.cancel(third))
        assertFalse(session.undo())
        assertEquals(level.board, session.board)
    }

    @Test fun multipleBlockersSortedByDistanceNotId() {
        val board = SampleLevels.load(2)!!.board
        val reversed = board.copy(arrows = board.arrows.reversed().map {
            if (it.id == 2) it.copy(id = 20) else it
        })
        val game = PuzzleSession(GameLevel(2, reversed))
        assertEquals(listOf(20, 3), (game.select(1) as MoveResult.Blocked).blockers)
        assertEquals(listOf(4), game.availableMoves())
        for (id in listOf(4, 20)) assertTrue(game.commit(game.select(id) as MoveResult.Escape))
        assertEquals(listOf(3), game.blockers(1))
        assertTrue(game.undo())
        assertEquals(listOf(20, 3), game.blockers(1))
    }

    @Test fun headAloneCanBlockSweptCorridor() {
        val board = GameBoard(10, 8, 1, listOf(
            Arrow(1, listOf(Cell(0, 2), Cell(2, 2)), RIGHT),
            Arrow(2, listOf(Cell(6, 6), Cell(6, 3)), UP)
        ))
        assertEquals(listOf(2), ArrowEngine.dependencies(board).blockers[1])
        assertEquals(listOf(2, 1), ArrowEngine.solve(board))
    }

    @Test fun cycleRemainsImpossibleEvenWithAnIndependentExit() {
        val board = GameBoard(12, 6, 1, listOf(
            Arrow(1, listOf(Cell(0, 2), Cell(2, 2)), RIGHT),
            Arrow(2, listOf(Cell(9, 2), Cell(6, 2)), LEFT),
            Arrow(3, listOf(Cell(0, 5), Cell(2, 5)), RIGHT)
        ))
        assertEquals(listOf(3), ArrowEngine.availableMoves(board))
        assertNull(ArrowEngine.solve(board))
        assertNull(ArrowEngine.hint(board))
        assertEquals(listOf(Issue(Fault.UNSOLVABLE)), ArrowEngine.validate(GameLevel(1, board)))
        assertThrows(IllegalArgumentException::class.java) { PuzzleSession(GameLevel(1, board)) }
    }

    @Test fun replayAllFixturesAndUndoToInitialBoard() {
        assertNull(SampleLevels.load(999))
        for (number in 1..SampleLevels.levels.size) {
            val fixture = SampleLevels.load(number)!!
            assertTrue(ArrowEngine.validate(fixture).isEmpty())
            val game = PuzzleSession(fixture)
            val solution = ArrowEngine.solve(game.board)!!
            assertEquals(solution, ArrowEngine.solve(game.board.copy(arrows = game.board.arrows.reversed())))
            for (id in solution) {
                assertFalse(game.complete)
                assertEquals(id, game.hint())
                assertEquals(id, ArrowEngine.hint(game.board))
                val event = game.select(id) as MoveResult.Escape
                assertFalse(ArrowEngine.isSolved(game.board))
                assertTrue(game.commit(event))
            }
            assertTrue(game.complete)
            assertEquals(solution, game.history)
            assertTrue(ArrowEngine.isSolved(game.board))
            assertEquals(emptyList<Int>(), ArrowEngine.solve(game.board))
            assertNull(game.hint())
            repeat(solution.size) { assertTrue(game.undo()) }
            assertEquals(fixture.board, game.board)
        }
    }

    @Test fun sessionOwnsItsInput() {
        val path = level.board.arrows[0].path.toMutableList()
        val arrows = level.board.arrows.toMutableList()
        arrows[0] = arrows[0].copy(path = path)
        val game = PuzzleSession(level.copy(board = level.board.copy(arrows = arrows)))
        arrows.clear()
        path.clear()
        assertEquals(level.board, game.board)
    }
}