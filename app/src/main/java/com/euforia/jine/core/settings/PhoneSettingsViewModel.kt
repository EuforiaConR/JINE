package com.euforia.jine.core.settings

import androidx.annotation.MainThread
import androidx.lifecycle.ViewModel
import com.euforia.jine.core.audio.ChatAudioVolumes
import com.euforia.jine.core.localization.JineLanguageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@MainThread
internal class PhoneSettingsViewModel : ViewModel() {
    private val settings = MutableStateFlow(PhoneSettings())
    val uiState = settings.asStateFlow()

    fun setLanguage(language: String) {
        if (language == JineLanguageManager.DEFAULT_LANGUAGE || language == JineLanguageManager.ENGLISH) {
            settings.update { it.copy(language = language) }
        }
    }

    fun setMasterVolume(value: Float) = updateVolume(value) { copy(master = it) }

    fun setMusicVolume(value: Float) = updateVolume(value) { copy(bgm = it) }

    fun setEffectsVolume(value: Float) = updateVolume(value) { copy(sfx = it) }

    private fun updateVolume(value: Float, change: ChatAudioVolumes.(Float) -> ChatAudioVolumes) {
        if (!value.isFinite()) return
        val volume = value.coerceIn(0f, 1f)
        settings.update { it.copy(volumes = it.volumes.change(volume)) }
    }
}
