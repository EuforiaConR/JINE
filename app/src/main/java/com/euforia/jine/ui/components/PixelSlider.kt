package com.euforia.jine.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.euforia.jine.core.assets.JineAssets
import com.euforia.jine.ui.theme.JineText
import com.euforia.jine.ui.theme.PixelDividerColor
import com.euforia.jine.ui.theme.PixelSliderProgress
import com.euforia.jine.ui.theme.PixelSliderTrack

internal fun normalizedPixelSliderValue(value: Float): Float = if (value.isFinite()) value.coerceIn(0f, 1f) else 0f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PixelSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    Slider(
        value = normalizedPixelSliderValue(value),
        onValueChange = { onValueChange(normalizedPixelSliderValue(it)) },
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        interactionSource = interactions,
        thumb = {
            val focusRing = if (enabled && focused) Modifier.border(1.dp, JineText) else Modifier
            // Slider measures its input surface from the slots. Reserve 48 dp without scaling the sprite.
            Box(Modifier.height(48.dp), contentAlignment = Alignment.Center) {
                PixelImage(
                    JineAssets.Ui.SLIDER_THUMB,
                    Modifier.width(20.dp).aspectRatio(40f / 38f)
                        .alpha(if (enabled) 1f else 0.48f).then(focusRing)
                )
            }
        },
        track = { state ->
            Canvas(Modifier.fillMaxWidth().height(12.dp)) {
                val lineHeight = 3.dp.toPx().coerceAtMost(size.height)
                val progress = size.width * normalizedPixelSliderValue(state.value)
                drawRect(
                    PixelSliderTrack,
                    topLeft = Offset(0f, (size.height - lineHeight) / 2f),
                    size = Size(size.width, lineHeight)
                )
                if (progress > 0f) {
                    drawRect(
                        if (enabled) PixelSliderProgress else PixelDividerColor,
                        topLeft = Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - progress else 0f, 0f),
                        size = Size(progress, size.height)
                    )
                }
            }
        }
    )
}
