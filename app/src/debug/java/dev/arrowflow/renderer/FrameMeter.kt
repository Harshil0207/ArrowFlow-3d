package dev.arrowflow.renderer

import android.util.Log
import androidx.compose.runtime.staticCompositionLocalOf

internal val LocalMeter = staticCompositionLocalOf<FrameMeter?> { null }

/** Debug-only submission counters. */
internal class FrameMeter {
    private val samples = LongArray(180)
    private var previous = 0L
    private var count = -30
    @Synchronized fun submitted(backend: String): Boolean {
        if (count >= samples.size) return false
        val now = System.nanoTime()
        if (count >= 0) samples[count] = now - previous
        previous = now
        count++
        if (count < samples.size) return true
        samples.sort()
        Log.i("ArrowMetric","$backend frames=$count fps=${1e9/samples.average()} p95ms=${samples[170]/1e6}")
        return false
    }
}
