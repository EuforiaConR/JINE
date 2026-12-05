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
import com.euforia.jine.core.audio.JineAudioManager
import com.euforia.jine.core.localization.JineLanguageManager
import com.euforia.jine.ui.screens.ChatViewModel
import com.euforia.jine.ui.screens.PhoneHomeScreen
import com.euforia.jine.ui.theme.JineWindowOuter
import java.time.ZonedDateTime

private enum class PhoneDestination { HOME, JINE }

internal const val PHONE_JINE_SCREEN_TAG = "phone-jine-screen"

@Composable
internal fun PchanSimulatorApp(
    chat: ChatViewModel,
    audioHost: JineAudioManager.Host? = null,
    language: String = JineLanguageManager.DEFAULT_LANGUAGE,
    now: () -> ZonedDateTime = ZonedDateTime::now
) {
    var destination by rememberSaveable { mutableStateOf(PhoneDestination.HOME) }
    val screens = rememberSaveableStateHolder()
    val goHome = { destination = PhoneDestination.HOME }
    BackHandler(enabled = destination == PhoneDestination.JINE, onBack = goHome)

    Box(
        Modifier.fillMaxSize().background(colorResource(R.color.phone_system_bars)).safeDrawingPadding()
            .semantics { testTagsAsResourceId = true }
    ) {
        Box(Modifier.fillMaxSize().background(JineWindowOuter)) {
            screens.SaveableStateProvider(destination.name) {
                when (destination) {
                    PhoneDestination.HOME -> PhoneHomeScreen(language, now) { destination = PhoneDestination.JINE }
                    PhoneDestination.JINE -> Box(Modifier.fillMaxSize().semantics { testTag = PHONE_JINE_SCREEN_TAG }) {
                        JineApp(chat, audioHost = audioHost, language = language, onClose = goHome)
                    }
                }
            }
        }
    }
}
