package com.euforia.jine.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.euforia.jine.R
import com.euforia.jine.core.localization.JineLanguageManager
import com.euforia.jine.core.localization.ProvideLocalizedResources
import com.euforia.jine.core.localization.localizedStringResource
import com.euforia.jine.core.settings.PhoneSettings
import com.euforia.jine.ui.components.PixelButton
import com.euforia.jine.ui.components.PixelDivider
import com.euforia.jine.ui.components.PixelRadioButton
import com.euforia.jine.ui.components.PixelSlider
import com.euforia.jine.ui.components.PixelWindow
import com.euforia.jine.ui.components.PixelWindowHeader
import com.euforia.jine.ui.theme.JineText
import com.euforia.jine.ui.theme.PixelControlSurface
import com.euforia.jine.ui.theme.ZpixFont
import com.euforia.jine.ui.theme.pixelFontSize
import java.util.Locale
import kotlin.math.roundToInt

internal const val SETTINGS_SCREEN_TAG = "phone-settings-screen"
internal const val SETTINGS_CLOSE_TAG = "settings-close"
internal const val SETTINGS_MASTER_TAG = "settings-master-slider"
internal const val SETTINGS_MUSIC_TAG = "settings-music-slider"
internal const val SETTINGS_SFX_TAG = "settings-sfx-slider"
internal const val SETTINGS_ES_TAG = "settings-language-es"
internal const val SETTINGS_EN_TAG = "settings-language-en"
internal const val SETTINGS_STARTUP_TAG = "phone-settings-startup"

@Composable
internal fun SettingsScreen(
    settings: PhoneSettings,
    onMasterVolume: (Float) -> Unit,
    onMusicVolume: (Float) -> Unit,
    onEffectsVolume: (Float) -> Unit,
    onLanguage: (String) -> Unit,
    onClose: () -> Unit,
    onRetrySave: (() -> Unit)? = null
) {
    val locale = Locale.forLanguageTag(settings.language)
    ProvideLocalizedResources(settings.language) {
        PixelWindow(
            header = { PixelWindowHeader(localizedStringResource(R.string.settings_title)) },
            modifier = Modifier.testTag(SETTINGS_SCREEN_TAG),
            onClose = onClose,
            closeDescription = localizedStringResource(R.string.settings_close_action),
            closeTag = SETTINGS_CLOSE_TAG
        ) {
            Column(Modifier.fillMaxSize().background(PixelControlSurface)) {
                if (onRetrySave != null) {
                    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
                        SettingsLabel(
                            localizedStringResource(R.string.settings_write_error),
                            Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        )
                        PixelButton(localizedStringResource(R.string.settings_retry), onRetrySave)
                        PixelDivider()
                    }
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SettingsLabel(localizedStringResource(R.string.settings_audio_section), Modifier.semantics { heading() }, 16)
                    VolumeSetting(
                        localizedStringResource(R.string.settings_master_volume), settings.volumes.master,
                        SETTINGS_MASTER_TAG, locale, onMasterVolume
                    )
                    VolumeSetting(
                        localizedStringResource(R.string.settings_music_volume), settings.volumes.bgm,
                        SETTINGS_MUSIC_TAG, locale, onMusicVolume
                    )
                    VolumeSetting(
                        localizedStringResource(R.string.settings_sfx_volume), settings.volumes.sfx,
                        SETTINGS_SFX_TAG, locale, onEffectsVolume
                    )
                    PixelDivider()

                    SettingsLabel(localizedStringResource(R.string.settings_language_section), Modifier.semantics { heading() }, 16)
                    Column(Modifier.selectableGroup()) {
                        PixelRadioButton(
                            settings.language == JineLanguageManager.DEFAULT_LANGUAGE,
                            { onLanguage(JineLanguageManager.DEFAULT_LANGUAGE) },
                            localizedStringResource(R.string.settings_language_es),
                            Modifier.fillMaxWidth().testTag(SETTINGS_ES_TAG)
                        )
                        PixelRadioButton(
                            settings.language == JineLanguageManager.ENGLISH,
                            { onLanguage(JineLanguageManager.ENGLISH) },
                            localizedStringResource(R.string.settings_language_en),
                            Modifier.fillMaxWidth().testTag(SETTINGS_EN_TAG)
                        )
                    }
                    PixelDivider()
                    SettingsLabel(localizedStringResource(R.string.app_name), fontSize = 12)
                }
            }
        }
    }
}

@Composable
internal fun SettingsStartupScreen(onRetry: (() -> Unit)? = null) {
    ProvideLocalizedResources(JineLanguageManager.DEFAULT_LANGUAGE) {
        Column(
            Modifier.fillMaxSize().testTag(SETTINGS_STARTUP_TAG).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                localizedStringResource(if (onRetry == null) R.string.settings_loading else R.string.settings_read_error),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = JineText,
                textAlign = TextAlign.Center,
                fontFamily = ZpixFont,
                fontSize = pixelFontSize(14.sp)
            )
            if (onRetry != null) PixelButton(localizedStringResource(R.string.settings_retry), onRetry)
        }
    }
}

@Composable
private fun VolumeSetting(label: String, value: Float, tag: String, locale: Locale, onValueChange: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsLabel(label, Modifier.weight(1f))
            SettingsLabel(
                localizedStringResource(R.string.settings_volume_percent).format(locale, (value * 100).roundToInt()),
                Modifier.testTag("$tag-value")
            )
        }
        PixelSlider(
            value, onValueChange,
            Modifier.testTag(tag).semantics(mergeDescendants = true) { contentDescription = label }
        )
    }
}

@Composable
private fun SettingsLabel(text: String, modifier: Modifier = Modifier, fontSize: Int = 14) {
    Text(text, modifier, color = JineText, fontFamily = ZpixFont, fontSize = pixelFontSize(fontSize.sp))
}
