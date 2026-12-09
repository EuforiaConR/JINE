package com.euforia.jine.core.settings

import androidx.annotation.MainThread
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.euforia.jine.core.audio.AudioSessionViewModel
import com.euforia.jine.core.audio.JineAudioManager
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@MainThread
internal fun LifecycleOwner.bindPhoneAudio(
    audio: AudioSessionViewModel,
    settings: PhoneSettingsViewModel
): JineAudioManager.Host {
    audio.setVolumes(settings.uiState.value.volumes)
    val host = audio.bindHost(lifecycle)
    lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) {
            settings.uiState.map { it.volumes }.distinctUntilChanged().collect(audio::setVolumes)
        }
    }
    return host
}
