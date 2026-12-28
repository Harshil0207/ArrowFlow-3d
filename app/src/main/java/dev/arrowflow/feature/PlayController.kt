package dev.arrowflow.feature

import dev.arrowflow.domain.*
import dev.arrowflow.engine.*


enum class Cue { PRESS, COMMITTED, INVALID, ESCAPE, CLEARED, HINT, UNDO, RESTART, ERASE, SHIELD, REVIVE, ARM, TIMEOUT }
fun interface Feedback { fun emit(cue: Cue) }
interface PlayControls {
    fun hint()
    fun pause(value: Boolean)
    fun restart()
    fun undo()
}

class Action(val id: Int, val escape: MoveResult.Escape?, val blocker: Int?, val duration: Long)
data class PlayFrame(
    val removed: Set<Int>, val available: Set<Int>, val lives: Int,
    val pressed: Int?, val hint: Int?, val action: Action?, val fraction: Float,
    val paused: Boolean, val tutorial: Boolean, val remaining: Int, val autoFinishing:Boolean=false,val shielding:Boolean=false,val erasing:Boolean=false,val specials:Specials?=null,val flipped:Set<Int> = emptySet()
) {
    val canFinish get() = !locked && pressed==null && available.size==remaining
    val progress get() = removed.size.toFloat() / (removed.size+remaining).coerceAtLeast(1)
    val locked get() = paused || action!=null || lives==0 || remaining==0
}

/** Confined to the main thread. An Action is a single-use render acknowledgement token. */
class PlayController internal constructor(val level: GameLevel, private val initialLives: Int,
                     private var session: PuzzleSession, private val feedback: Feedback) : PlayControls {
    constructor(level: GameLevel, initialLives: Int, feedback: Feedback = Feedback {}) :
        this(level,initialLives,PuzzleSession(level),feedback)
    init { require(initialLives==LEVEL_LIVES) }
    private var available = session.availableMoves().toSet()
    private var lives = initialLives
    private var action: Action? = null
    private var elapsed = 0L
    private var pressed: Int? = null
    private var hint: Int? = null
    private var paused = false
    private var active = true
    var mode:Mode?=null
    private var shielding=false
    private var erasing=false
    private val erasedIds=mutableSetOf<Int>()
    val erased get()=erasedIds.toSet()
    fun toggleShield() {
        if(active && !frame.locked && !finishing && mode==null) {
            shielding=!shielding
            feedback.emit(Cue.ARM)
        }
    }
    fun toggleEraser() {
        if(active && !frame.locked && !finishing && mode==null) erasing=!erasing
    }
    fun revive() {
        if(active && lives==0 && action==null && mode==null) {
            lives=1
            feedback.emit(Cue.REVIVE)
        }
    }
    fun timeout() {
        if(mode!=Mode.Sprint || lives==0 || session.complete) return
        session.pending?.let { session.cancel(it) }
        action=null
        lives=0
        cancelPress()
        stopFinish()
        feedback.emit(Cue.TIMEOUT)
    }
    private var finishing=false
    fun stopFinish() { finishing=false }

    // Recheck the live solver set before every single escape, including after Undo.
    fun finishStep() {
        if(!active || erasing || !frame.canFinish) return
        val id=available.first()
        if(beginPress(id,manual=false)) {
            finishing=true
            release(id)
        }
    }
    private val tutorial get() = level.number==1 && session.removedIds.isEmpty()
    val board get() = session.board
    val frame get() = PlayFrame(session.removedIds,available,lives,pressed,
        hint ?: if (tutorial && action==null) session.hint() else null, action,
        action?.let { token ->
            // Only expose the terminal pose when presented() can commit it.
            // Adjacent nanosecond timestamps can round to the same Float.
            if (elapsed >= token.duration) 1f
            else (elapsed.toFloat() / token.duration).coerceAtMost(Math.nextDown(1f))
        } ?: 0f,paused,tutorial,session.remaining,finishing,shielding,erasing,session.rules,session.rules?.backwards?.keys?.filterTo(mutableSetOf(),session::flipped).orEmpty())

    /** Replay only confirmed history. Pending escapes roll back on process death. */
    fun restore(history: IntArray, remainingLives: Int, wasPaused: Boolean, paidHint: Int? = null, erased:Set<Int> = emptySet(), shield:Boolean=false): Boolean {
        if (remainingLives !in 0..initialLives || history.size>level.board.arrows.size) return false
        val restored=if (session.removedIds.isEmpty() && session.pending==null) session else PuzzleSession(level,session.rules!=null)
        for (id in history) {
            if(id in restored.removedIds && restored.rules?.pair?.containsKey(id)==true) continue
            if(id in erased) {
                if(!restored.erase(id)) return false
                continue
            }
            val token=restored.select(id) as? MoveResult.Escape ?: run {
                if (restored === session) restored.reset()
                return false
            }
            if (!restored.commit(token)) return false
        }
        if(restored.history!=history.toList()) { restored.reset();return false }
        stopFinish()
        erasedIds.clear()
        erasedIds.addAll(erased)
        shielding=shield
        session=restored
        available=session.availableMoves().toSet()
        lives=remainingLives
        paused=wasPaused
        action=null
        pressed=null
        hint=paidHint?.takeIf { !tutorial && it in available }
        elapsed=0
        return true
    }
    fun press(id: Int)=beginPress(id,manual=true)
    private fun beginPress(id:Int,manual:Boolean):Boolean {
        if (!active || frame.locked || pressed!=null ||
            board.arrows.none { it.id==id && it.state==ArrowState.RESTING }) return false
        pressed=id
        // A double exit is only known on release. Blocked taps get the rejection pulse instead.
        if(manual && (erasing || (id in available && session.rules?.marked?.get(id)!=Special.Double))) {
            feedback.emit(Cue.PRESS)
        }
        return true
    }
    fun cancelPress() { pressed=null }
    fun release(id: Int?,tail:Boolean?=null) {
        val selected = pressed ?: return
        pressed=null
        if (selected!=id || !active || frame.locked) return
        elapsed=0
        hint=null
        if(erasing) {
            erasing=false
            if(session.erase(selected)) {
                erasedIds.add(selected)
                available=session.availableMoves().toSet()
                feedback.emit(Cue.ERASE)
            }
            return
        }
        when (val result=session.choose(selected,tail)) {
            is MoveResult.Escape -> {
                val arrow=board.arrows.first { it.id==selected }
                val length=ArrowGeometry(arrow).length
                action=Action(selected,result,null, (if(finishing) 300L else (680L+length*14L).coerceAtMost(1250L))*1_000_000L)
                if(!finishing && session.rules?.marked?.get(selected)==Special.Double) feedback.emit(Cue.PRESS)
                feedback.emit(Cue.ESCAPE)
            }
            is MoveResult.Blocked -> {
                val protected=shielding
                shielding=false
                if(!protected && mode!=Mode.Zen) lives--
                action=Action(selected,null,result.first,340_000_000L)
                feedback.emit(if(protected) Cue.SHIELD else Cue.INVALID)
            }
            is MoveResult.Rejected -> Unit
        }
    }
    fun advance(token: Action, nanos: Long) {
        if (!active || paused || action!==token) return
        elapsed+=nanos.coerceIn(0L,token.duration-elapsed)
    }
    fun presented(token: Action): Boolean {
        if (!active || paused || action!==token || elapsed<token.duration) return false
        if (token.escape!=null && !session.commit(token.escape)) return false
        action=null
        available=session.availableMoves().toSet()
        if (token.escape != null) feedback.emit(Cue.COMMITTED)
        if (session.complete) { stopFinish(); feedback.emit(Cue.CLEARED) }
        return true
    }
    fun lifecycle(resumed: Boolean) {
        if(!resumed) stopFinish()
        active=resumed
        cancelPress()
    }
    override fun pause(value: Boolean) {
        if(value) stopFinish()
        paused=value
        cancelPress()
    }
    override fun hint() {
        if (!active || frame.locked) return
        if (hint != null || tutorial) return
        hint=session.hint()?.takeIf { it in available } ?: return
        feedback.emit(Cue.HINT)
    }
    override fun undo() {
        val last=session.history.lastOrNull() ?: return
        if (!active || paused || lives==0 || action!=null || !session.undo()) return
        session.rules?.pair?.get(last)?.let { erasedIds.remove(it) }
        erasedIds.remove(last)
        erasing=false
        stopFinish()
        available=session.availableMoves().toSet()
        pressed=null
        hint=null
        feedback.emit(Cue.UNDO)
    }

    override fun restart() {
        stopFinish()
        session.pending?.let { session.cancel(it) }
        session.reset()
        erasedIds.clear()
        shielding=false
        erasing=false
        available=session.availableMoves().toSet()
        if(mode!=Mode.Survival) lives=initialLives
        pressed=null
        hint=null
        action=null
        paused=false
        elapsed=0
        feedback.emit(Cue.RESTART)
    }
}
