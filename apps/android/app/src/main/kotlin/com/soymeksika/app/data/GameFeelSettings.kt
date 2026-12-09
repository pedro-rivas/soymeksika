package com.soymeksika.app.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Perfil → Sonido y vibración. Stored on the phone. */
data class GameFeel(
    val music: Boolean = true,
    val soundEffects: Boolean = true,
    val vibration: Boolean = true,
    val floatingNumbers: Boolean = true,
    /** Small shake of the field on each miss. Off by default (motion sensitivity). */
    val shakeOnMiss: Boolean = false,
    /** 0..1 */
    val musicVolume: Float = 0.7f,
)

class GameFeelSettings(context: Context) {
    private val prefs = context.getSharedPreferences("game_feel", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<GameFeel> = _state.asStateFlow()

    fun update(transform: (GameFeel) -> GameFeel) {
        val next = transform(_state.value)
        _state.value = next
        prefs.edit {
            putBoolean("music", next.music)
            putBoolean("sfx", next.soundEffects)
            putBoolean("vibration", next.vibration)
            putBoolean("floating", next.floatingNumbers)
            putBoolean("shake", next.shakeOnMiss)
            putFloat("music_volume", next.musicVolume)
        }
    }

    private fun load(): GameFeel {
        val d = GameFeel()
        return GameFeel(
            music = prefs.getBoolean("music", d.music),
            soundEffects = prefs.getBoolean("sfx", d.soundEffects),
            vibration = prefs.getBoolean("vibration", d.vibration),
            floatingNumbers = prefs.getBoolean("floating", d.floatingNumbers),
            shakeOnMiss = prefs.getBoolean("shake", d.shakeOnMiss),
            musicVolume = prefs.getFloat("music_volume", d.musicVolume),
        )
    }
}
