package dev.arrowflow.renderer

import androidx.compose.runtime.staticCompositionLocalOf

// The release renderer has no sampler, logging or continuous benchmark loop.
internal fun interface FrameMeter { fun submitted(backend: String): Boolean }
internal val LocalMeter = staticCompositionLocalOf<FrameMeter?> { null }
