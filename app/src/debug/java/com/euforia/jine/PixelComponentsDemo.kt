package com.euforia.jine

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.euforia.jine.core.assets.JineAssets
import com.euforia.jine.core.localization.ProvideLocalizedResources
import com.euforia.jine.core.localization.localizedStringResource
import com.euforia.jine.ui.components.PixelButton
import com.euforia.jine.ui.components.PixelCheckbox
import com.euforia.jine.ui.components.PixelDivider
import com.euforia.jine.ui.components.PixelImage
import com.euforia.jine.ui.components.PixelRadioButton
import com.euforia.jine.ui.components.PixelSlider
import com.euforia.jine.ui.components.PixelWindow
import com.euforia.jine.ui.components.PixelWindowHeader
import com.euforia.jine.ui.screens.PhoneHomeScreen
import com.euforia.jine.ui.theme.JineText
import com.euforia.jine.ui.theme.PixelControlSurface
import com.euforia.jine.ui.theme.ZpixFont
import com.euforia.jine.ui.theme.pixelFontSize
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.math.roundToInt

internal const val PIXEL_DEMO_ENTRY_TAG = "debug-pixel-components"
internal const val PIXEL_DEMO_TAG = "pixel-components-demo"
internal const val PIXEL_DEMO_CLOSE_TAG = "pixel-components-close"

@Composable
internal fun PhoneDesktop(
    language: String,
    now: () -> ZonedDateTime,
    onOpenJine: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var showDemo by rememberSaveable { mutableStateOf(false) }
    val screens = rememberSaveableStateHolder()
    if (showDemo) {
        val close = { showDemo = false }
        BackHandler(onBack = close)
        PixelComponentsDemo(language, onClose = close)
    } else {
        screens.SaveableStateProvider("desktop") {
            PhoneHomeScreen(
                language, now,
                extraContent = {
                    Spacer(Modifier.height(16.dp))
                    PixelButton(
                        text = localizedStringResource(R.string.pixel_demo_entry),
                        onClick = { showDemo = true },
                        modifier = Modifier.testTag(PIXEL_DEMO_ENTRY_TAG)
                    )
                },
                onOpenJine = onOpenJine,
                onOpenSettings = onOpenSettings
            )
        }
    }
}

@Composable
private fun PixelComponentsDemo(language: String, onClose: () -> Unit) {
    var presses by rememberSaveable { mutableIntStateOf(0) }
    var slider by rememberSaveable { mutableFloatStateOf(0.6f) }
    var firstChecked by rememberSaveable { mutableStateOf(false) }
    var secondChecked by rememberSaveable { mutableStateOf(true) }
    var english by rememberSaveable { mutableStateOf(false) }

    ProvideLocalizedResources(language) {
        PixelWindow(
            header = { PixelWindowHeader(localizedStringResource(R.string.pixel_demo_title)) },
            modifier = Modifier.testTag(PIXEL_DEMO_TAG),
            onClose = onClose,
            closeDescription = localizedStringResource(R.string.pixel_demo_close),
            closeTag = PIXEL_DEMO_CLOSE_TAG
        ) {
            Column(
                Modifier.fillMaxSize().background(PixelControlSurface)
                    .verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val buttonLabel = localizedStringResource(R.string.pixel_demo_count).format(Locale.ROOT, presses)
                PixelButton(buttonLabel, { presses++ }, Modifier.fillMaxWidth().testTag("demo-button"))
                PixelButton(
                    localizedStringResource(R.string.pixel_demo_long_button), { presses++ },
                    Modifier.widthIn(max = 168.dp).fillMaxWidth()
                )
                PixelButton(
                    localizedStringResource(R.string.pixel_demo_disabled), {},
                    Modifier.testTag("demo-button-disabled"), enabled = false
                )
                DemoLabel(localizedStringResource(R.string.pixel_demo_button_help))
                PixelDivider()

                val sliderLabel = localizedStringResource(R.string.pixel_demo_slider)
                DemoLabel("$sliderLabel ${(slider * 100).roundToInt()}%", Modifier.testTag("demo-slider-label"))
                PixelSlider(
                    slider, { slider = it },
                    Modifier.testTag("demo-slider").semantics { contentDescription = sliderLabel }
                )
                val disabled = localizedStringResource(R.string.pixel_demo_disabled)
                DemoLabel("$disabled 35%")
                PixelSlider(
                    0.35f, {}, Modifier.testTag("demo-slider-disabled").semantics { contentDescription = disabled },
                    enabled = false
                )
                PixelDivider()

                PixelCheckbox(
                    firstChecked, { firstChecked = it }, localizedStringResource(R.string.pixel_demo_check_first),
                    Modifier.fillMaxWidth().testTag("demo-check-first")
                )
                PixelCheckbox(
                    secondChecked, { secondChecked = it }, localizedStringResource(R.string.pixel_demo_check_second),
                    Modifier.fillMaxWidth().testTag("demo-check-second")
                )
                PixelCheckbox(true, {}, disabled, Modifier.fillMaxWidth().testTag("demo-check-disabled"), enabled = false)
                PixelDivider()

                DemoLabel(localizedStringResource(R.string.pixel_demo_radio))
                Column(Modifier.selectableGroup()) {
                    PixelRadioButton(!english, { english = false }, "Español", Modifier.fillMaxWidth().testTag("demo-radio-es"))
                    PixelRadioButton(english, { english = true }, "English", Modifier.fillMaxWidth().testTag("demo-radio-en"))
                }
                PixelDivider()
                val settings = localizedStringResource(R.string.pixel_demo_settings)
                DemoLabel(settings)
                PixelImage(JineAssets.Ui.SETTINGS_ICON, Modifier.size(64.dp).testTag("demo-settings"))
            }
        }
    }
}

@Composable
private fun DemoLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, color = JineText, fontFamily = ZpixFont, fontSize = pixelFontSize(14.sp))
}
