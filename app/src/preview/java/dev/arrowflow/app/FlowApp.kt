package dev.arrowflow.app

import android.app.Application
import dev.arrowflow.data.SettingsStore
import dev.arrowflow.domain.PlayerProgress
import kotlinx.coroutines.flow.flowOf

class FlowApp : Application() {
    val preferences by lazy { SettingsStore(this) }
    val repository: dev.arrowflow.domain.ProgressRepository? = null
    val progress = flowOf(PlayerProgress())
}
