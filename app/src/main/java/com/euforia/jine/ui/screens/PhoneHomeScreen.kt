package com.euforia.jine.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.euforia.jine.R
import com.euforia.jine.core.assets.JineAssets
import com.euforia.jine.core.localization.ProvideLocalizedResources
import com.euforia.jine.core.time.formatPhoneClock
import com.euforia.jine.core.time.millisUntilNextMinute
import com.euforia.jine.ui.components.PhoneAppGrid
import com.euforia.jine.ui.components.PhoneAppShortcut
import com.euforia.jine.ui.components.PixelTiledImage
import com.euforia.jine.ui.theme.JineText
import com.euforia.jine.ui.theme.ZpixFont
import com.euforia.jine.ui.theme.pixelFontSize
import kotlinx.coroutines.delay
import java.time.ZonedDateTime

internal const val PHONE_HOME_TAG = "phone-home"
internal const val PHONE_CLOCK_TAG = "phone-clock"
internal const val PHONE_DATE_TAG = "phone-date"
internal const val PHONE_JINE_ICON_TAG = "phone-app-jine"
internal const val PHONE_SETTINGS_ICON_TAG = "phone-app-settings"

@Composable
internal fun PhoneHomeScreen(
    language: String,
    now: () -> ZonedDateTime,
    extraContent: @Composable () -> Unit = {},
    onOpenJine: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val currentTime = rememberPhoneTime(now)
    val clock = remember(currentTime, language) { formatPhoneClock(currentTime, language) }
    ProvideLocalizedResources(language) {
        Box(Modifier.fillMaxSize().testTag(PHONE_HOME_TAG)) {
            PixelTiledImage(
                path = JineAssets.Backgrounds.PHONE,
                modifier = Modifier.matchParentSize(),
                scale = 1f
            )
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                Spacer(Modifier.height(36.dp))
                Text(
                    clock.time, Modifier.fillMaxWidth().testTag(PHONE_CLOCK_TAG),
                    color = JineText, fontFamily = ZpixFont,
                    fontSize = pixelFontSize(46.sp), textAlign = TextAlign.Center
                )
                Text(
                    clock.date, Modifier.fillMaxWidth().testTag(PHONE_DATE_TAG),
                    color = JineText, fontFamily = ZpixFont,
                    fontSize = pixelFontSize(15.sp), textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(32.dp))
                PhoneAppGrid(
                    listOf(
                        PhoneAppShortcut(PHONE_JINE_ICON_TAG, JineAssets.Ui.APP_ICON, R.string.jine_name, onOpenJine),
                        PhoneAppShortcut(
                            PHONE_SETTINGS_ICON_TAG, JineAssets.Ui.SETTINGS_ICON, R.string.settings_app_name, onOpenSettings
                        )
                    )
                )
                extraContent()
            }
        }
    }
}

@Composable
private fun rememberPhoneTime(now: () -> ZonedDateTime): ZonedDateTime {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val readTime by rememberUpdatedState(now)
    var time by remember { mutableStateOf(now()) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                val sample = readTime()
                time = sample
                delay(millisUntilNextMinute(sample))
            }
        }
    }
    return time
}
