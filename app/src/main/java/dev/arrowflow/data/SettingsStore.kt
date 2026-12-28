package dev.arrowflow.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import dev.arrowflow.domain.*
import kotlinx.coroutines.flow.map

private val Context.settings by preferencesDataStore("appearance")

class SettingsStore(context: Context) : dev.arrowflow.domain.Preferences {
    private val store = context.applicationContext.settings
    private val sound=booleanPreferencesKey("sound")
    private val haptics=booleanPreferencesKey("haptics")
    private val reduced=booleanPreferencesKey("reduce_motion")
    override val effects=store.data.map { Effects(it[sound] ?: true,it[haptics] ?: true,it[reduced] ?: false) }
    override suspend fun effects(value:Effects) {
        store.edit {
            it[sound]=value.sound
            it[haptics]=value.haptics
            it[reduced]=value.reduced
        }
    }
    private val seen = booleanPreferencesKey("intro_seen")
    private val quality = stringPreferencesKey("graphics")
    override val graphics = store.data.map { values ->
        GraphicsQuality.entries.find { it.name == values[quality] } ?: GraphicsQuality.Auto
    }
    override suspend fun graphics(value: GraphicsQuality) {
        store.edit { it[quality] = value.name }
    }
    override val introSeen = store.data.map { it[seen] == true }
    override suspend fun finishIntro() {
        store.edit { it[seen] = true }
    }
}
