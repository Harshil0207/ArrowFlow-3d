package dev.arrowflow.renderer

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.staticCompositionLocalOf
import dev.arrowflow.feature.*

internal val LocalPlayback = staticCompositionLocalOf<Playback?> { null }
internal val LocalPlayFrame = androidx.compose.runtime.compositionLocalOf<PlayFrame?> { null }

/** Only an actually submitted terminal pose can unlock input. */
internal class Playback(val onPresented: (Action)->Unit) {
    private val main=Handler(Looper.getMainLooper())
    @Volatile private var queued: Action? = null
    fun submitted(frame: PlayFrame?) {
        val action=frame?.action ?: return
        if (frame.fraction>=1f && !frame.paused && queued !== action) {
            queued=action
            main.post { queued=null; onPresented(action) }
        }
    }
}
