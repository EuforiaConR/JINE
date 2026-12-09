package com.euforia.jine.core.settings

import com.euforia.jine.core.audio.ChatAudioVolumes
import com.euforia.jine.core.localization.JineLanguageManager

internal data class PhoneSettings(
    val language: String = JineLanguageManager.DEFAULT_LANGUAGE,
    val volumes: ChatAudioVolumes = ChatAudioVolumes()
)
