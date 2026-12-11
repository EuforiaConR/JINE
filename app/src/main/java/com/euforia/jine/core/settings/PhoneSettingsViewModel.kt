package com.euforia.jine.core.settings

import androidx.annotation.MainThread
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.euforia.jine.core.audio.ChatAudioVolumes
import com.euforia.jine.core.localization.JineLanguageManager

@MainThread
internal class PhoneSettingsViewModel(private val repository: PhoneSettingsRepository) : ViewModel() {
    val uiState = repository.state

    fun setLanguage(language: String) {
        if (language == JineLanguageManager.DEFAULT_LANGUAGE || language == JineLanguageManager.ENGLISH) {
            repository.update { it.copy(language = language) }
        }
    }

    fun setMasterVolume(value: Float) = updateVolume(value) { copy(master = it) }

    fun setMusicVolume(value: Float) = updateVolume(value) { copy(bgm = it) }

    fun setEffectsVolume(value: Float) = updateVolume(value) { copy(sfx = it) }

    private fun updateVolume(value: Float, change: ChatAudioVolumes.(Float) -> ChatAudioVolumes) {
        if (!value.isFinite()) return
        val volume = value.coerceIn(0f, 1f)
        repository.update { it.copy(volumes = it.volumes.change(volume)) }
    }

    fun retryRead() = repository.retryRead()

    fun retrySave() = repository.retrySave()

    companion object {
        fun factory(repository: PhoneSettingsRepository) = viewModelFactory {
            initializer { PhoneSettingsViewModel(repository) }
        }
    }
}
