package com.euforia.jine

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.euforia.jine.core.audio.JineAudioManager
import com.euforia.jine.core.settings.PhoneSettingsState
import com.euforia.jine.core.settings.PhoneSettingsViewModel
import com.euforia.jine.core.settings.SettingsSaveStatus
import com.euforia.jine.ui.screens.ChatViewModel
import com.euforia.jine.ui.screens.SettingsScreen
import com.euforia.jine.ui.screens.SettingsStartupScreen
import com.euforia.jine.ui.theme.JineWindowOuter
import java.time.ZonedDateTime

private enum class PhoneDestination { HOME, JINE, SETTINGS }

internal const val PHONE_JINE_SCREEN_TAG = "phone-jine-screen"

@Composable
internal fun PchanSimulatorApp(
    chat: ChatViewModel,
    settings: PhoneSettingsViewModel,
    audioHost: JineAudioManager.Host? = null,
    now: () -> ZonedDateTime = ZonedDateTime::now
) {
    var destination by rememberSaveable { mutableStateOf(PhoneDestination.HOME) }
    val screens = rememberSaveableStateHolder()
    val state by settings.uiState.collectAsStateWithLifecycle()
    val goHome = { destination = PhoneDestination.HOME }

    Box(
        Modifier.fillMaxSize().background(colorResource(R.color.phone_system_bars)).safeDrawingPadding()
            .semantics { testTagsAsResourceId = true }
    ) {
        Box(Modifier.fillMaxSize().background(JineWindowOuter)) {
            when (val current = state) {
                PhoneSettingsState.Loading -> SettingsStartupScreen()
                PhoneSettingsState.ReadError -> SettingsStartupScreen(onRetry = settings::retryRead)
                is PhoneSettingsState.Ready -> {
                    val preferences = current.settings
                    BackHandler(enabled = destination != PhoneDestination.HOME, onBack = goHome)
                    screens.SaveableStateProvider(destination.name) {
                        when (destination) {
                            PhoneDestination.HOME -> PhoneDesktop(
                                preferences.language, now,
                                onOpenJine = { destination = PhoneDestination.JINE },
                                onOpenSettings = { destination = PhoneDestination.SETTINGS }
                            )
                            PhoneDestination.JINE -> Box(Modifier.fillMaxSize().semantics { testTag = PHONE_JINE_SCREEN_TAG }) {
                                JineApp(chat, audioHost = audioHost, language = preferences.language, onClose = goHome)
                            }
                            PhoneDestination.SETTINGS -> SettingsScreen(
                                settings = preferences,
                                onMasterVolume = settings::setMasterVolume,
                                onMusicVolume = settings::setMusicVolume,
                                onEffectsVolume = settings::setEffectsVolume,
                                onLanguage = settings::setLanguage,
                                onClose = goHome,
                                onRetrySave = (settings::retrySave).takeIf { current.saving == SettingsSaveStatus.ERROR }
                            )
                        }
                    }
                }
            }
        }
    }
}
