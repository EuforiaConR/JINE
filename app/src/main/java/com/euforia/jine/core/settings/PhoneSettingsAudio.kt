package com.euforia.jine.core.settings

import androidx.annotation.MainThread
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.euforia.jine.core.audio.AudioSessionViewModel
import com.euforia.jine.core.audio.ChatAudioVolumes
import com.euforia.jine.core.audio.JineAudioManager
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@MainThread
internal fun LifecycleOwner.bindPhoneAudio(
    audio: AudioSessionViewModel,
    settings: PhoneSettingsViewModel
): JineAudioManager.Host {
    audio.setVolumes(settings.uiState.value.playbackVolumes())
    val host = audio.bindHost(lifecycle)
    lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) {
            settings.uiState.map { it.playbackVolumes() }.distinctUntilChanged().collect(audio::setVolumes)
        }
    }
    return host
}

private val startupMute = ChatAudioVolumes(master = 0f)

private fun PhoneSettingsState.playbackVolumes(): ChatAudioVolumes =
    (this as? PhoneSettingsState.Ready)?.settings?.volumes ?: startupMute
