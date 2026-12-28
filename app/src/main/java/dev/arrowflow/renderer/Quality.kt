package dev.arrowflow.renderer

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.res.Configuration
import android.os.Build
import android.os.PowerManager
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.arrowflow.domain.GraphicsQuality

val LocalQuality = compositionLocalOf { GraphicsQuality.Auto }

internal fun chooseQuality(request: GraphicsQuality, constrained: Boolean, lowRam: Boolean, cores: Int) = when {
    constrained -> GraphicsQuality.Economy
    request != GraphicsQuality.Auto -> request
    lowRam || cores <= 4 -> GraphicsQuality.Economy
    cores <= 6 -> GraphicsQuality.Balanced
    else -> GraphicsQuality.High
}

@Suppress("DEPRECATION")
@Composable internal fun effectiveQuality(): GraphicsQuality {
    val context = LocalContext.current.applicationContext
    val power = remember { context.getSystemService(PowerManager::class.java) }
    val manager = remember { context.getSystemService(ActivityManager::class.java) }
    var hot by remember { mutableStateOf(false) }
    var pressure by remember { mutableStateOf(false) }
    var saver by remember { mutableStateOf(power.isPowerSaveMode) }
    LifecycleResumeEffect(context) {
        saver = power.isPowerSaveMode
        pressure = ActivityManager.MemoryInfo().also(manager::getMemoryInfo).lowMemory
        onPauseOrDispose {}
    }
    DisposableEffect(context) {
        val callback = object : ComponentCallbacks2 {
            override fun onConfigurationChanged(config: Configuration) = Unit
            override fun onLowMemory() { pressure = true }
            override fun onTrimMemory(level: Int) {
                if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW && level != ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
                    pressure = true
            }
        }
        context.registerComponentCallbacks(callback)
        val unregister: () -> Unit = if (Build.VERSION.SDK_INT >= 29) {
            val listener = PowerManager.OnThermalStatusChangedListener { hot = it >= PowerManager.THERMAL_STATUS_SEVERE }
            power.addThermalStatusListener(listener)
            val remove: () -> Unit = { power.removeThermalStatusListener(listener) }
            remove
        } else ({})
        onDispose {
            unregister()
            context.unregisterComponentCallbacks(callback)
        }
    }
    val cores = remember { Runtime.getRuntime().availableProcessors() }
    val low = remember { manager.isLowRamDevice }
    return chooseQuality(LocalQuality.current,hot || pressure || saver,low,cores)
}
