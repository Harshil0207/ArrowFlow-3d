package dev.arrowflow.engine

import dev.arrowflow.domain.*
import java.util.Collections

sealed interface MoveResult {
    /** Identity is the commit token. Replaying an old callback cannot commit a new move. */
    class Escape internal constructor(val id: Int, val boundary: Cell,val reversed:Boolean=false,val partner:Int?=null) : MoveResult
    data class Blocked(val id: Int, val blockers: List<Int>) : MoveResult {
        val first get() = blockers.first()
    }
    enum class Rejected : MoveResult { BUSY, UNKNOWN, REMOVED }
}

interface MoveExecutor {
    fun select(id: Int): MoveResult
    fun commit(event: MoveResult.Escape): Boolean
    fun cancel(event: MoveResult.Escape): Boolean
    fun undo(): Boolean
}

private fun <T> List<T>.snapshot(): List<T> = Collections.unmodifiableList(toList())

/** Single-writer controller. Publish board snapshots from a ViewModel after each transition. */
class PuzzleSession(level: GameLevel,advanced:Boolean=false) : MoveExecutor {
    var board = level.board.copy(arrows = level.board.arrows.map {
        it.copy(path = it.path.snapshot())
    }.snapshot())
        private set
    val rules:Specials?
    private val graph: Dependencies
    private val indices = board.arrows.withIndex().associate { it.value.id to it.index }
    private val removed = linkedSetOf<Int>()
    private val original = board
    private val orderedIds = indices.keys.sorted()
    private var moves: List<Int>? = null
    internal var removedIds: Set<Int> = emptySet()
        private set
    private fun invalidate() {
        removedIds = Collections.unmodifiableSet(LinkedHashSet(removed))
        moves = null
    }
    internal fun reset() {
        board = original
        pending = null
        removed.clear()
        invalidate()
    }
    val history get() = removed.toList()
    val remaining get() = board.arrows.size - removed.size
    val complete get() = remaining == 0
    var pending: MoveResult.Escape? = null
        private set

    init {
        val analysis = ArrowEngine.inspect(level.copy(board = board))
        require(analysis.issues.isEmpty()) { analysis.issues.toString() }
        graph = analysis.graph
        rules=if(advanced && level.number>=15) Specials.build(level,graph) else null
    }

    fun flipped(id:Int):Boolean {
        val need=rules?.backwards?.get(id) ?: return false
        if(need.any { it !in removed }) return false
        return if(rules.marked[id]==Special.Rotate) removed.size%2==1
            else graph.blockers.getValue(id).any { it !in removed }
    }
    fun blockers(id:Int,reverse:Boolean=flipped(id)):List<Int> {
        if(id in removed || rules?.marked?.get(id)==Special.Portal) return emptyList()
        val base=if(reverse) rules?.backwards?.get(id) else null
        val other=rules?.pair?.get(id)
        return ((base ?: graph.blockers.getValue(id)) + rules?.gates?.get(id).orEmpty() +
            (if(other!=null && other !in removed) graph.blockers.getValue(other) else emptyList())).filterNot(removed::contains)
    }

    fun availableMoves(): List<Int> = if (pending != null) emptyList() else moves ?: Collections.unmodifiableList(orderedIds.filter {
        it !in removed && (if(rules==null) graph.blockers.getValue(it).all(removed::contains) else blockers(it).isEmpty())
    }).also { moves = it }

    fun hint() = availableMoves().firstOrNull()

    override fun select(id: Int)=choose(id,null)
    fun choose(id:Int,tail:Boolean?): MoveResult {
        val index = indices[id] ?: return MoveResult.Rejected.UNKNOWN
        if (id in removed) return MoveResult.Rejected.REMOVED
        val reverse=if(tail!=null && rules?.marked?.get(id)==Special.Double) tail else flipped(id)
        val needs = blockers(id,reverse)
        if (needs.isNotEmpty()) return MoveResult.Blocked(id, needs)
        if (pending != null) return MoveResult.Rejected.BUSY
        val arrow = board.arrows[index].let { if(reverse) it.reverseExit() else it }
        val event = MoveResult.Escape(id, Arrowhead(arrow.path.last(), arrow.direction).boundary(board),reverse,rules?.pair?.get(id)?.takeUnless(removed::contains))
        update(id, ArrowState.MOVING)
        pending = event
        return event
    }

    override fun commit(event: MoveResult.Escape): Boolean {
        if (event !== pending) return false
        update(event.id, ArrowState.REMOVED)
        removed.add(event.id)
        event.partner?.let { removed.add(it); update(it,ArrowState.REMOVED) }
        invalidate()
        pending = null
        return true
    }

    override fun cancel(event: MoveResult.Escape): Boolean {
        if (event !== pending) return false
        update(event.id, ArrowState.RESTING)
        pending = null
        return true
    }

    internal fun erase(id:Int):Boolean {
        if(pending!=null || id !in indices || id in removed) return false
        removed.add(id)
        rules?.pair?.get(id)?.let { removed.add(it); update(it,ArrowState.REMOVED) }
        update(id,ArrowState.REMOVED)
        invalidate()
        return true
    }

    override fun undo(): Boolean {
        if (pending != null) return false
        val id = removed.lastOrNull() ?: return false
        rules?.pair?.get(id)?.let { removed.remove(it); update(it,ArrowState.RESTING) }
        removed.remove(id)
        invalidate()
        update(id, ArrowState.RESTING)
        return true
    }

    private fun update(id: Int, state: ArrowState) {
        val index = indices.getValue(id)
        val arrows = board.arrows.toMutableList()
        arrows[index] = arrows[index].copy(state = state)
        board = board.copy(arrows = Collections.unmodifiableList(arrows))
    }
}
