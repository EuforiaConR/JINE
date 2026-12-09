package com.euforia.jine.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.euforia.jine.core.assets.JineAssets
import com.euforia.jine.ui.theme.JineText
import com.euforia.jine.ui.theme.PixelDisabledText
import com.euforia.jine.ui.theme.ZpixFont
import com.euforia.jine.ui.theme.pixelFontSize

internal val PixelButtonInsets = NineSliceInsets(5)
internal const val PIXEL_BUTTON_FOCUS_PERIOD = 4

@Composable
fun PixelButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val texture = when {
        !enabled -> JineAssets.Ui.BUTTON_DISABLED
        pressed -> JineAssets.Ui.BUTTON_PRESSED
        hovered || focused -> JineAssets.Ui.BUTTON_HOVERED
        else -> JineAssets.Ui.BUTTON_NORMAL
    }
    Box(
        modifier.heightIn(min = 48.dp)
            .clickable(interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 4.dp),
        propagateMinConstraints = true
    ) {
        Box(Modifier.heightIn(min = 40.dp), contentAlignment = Alignment.Center) {
            NineSliceImage(
                texture, PixelButtonInsets, Modifier.matchParentSize(),
                edgePeriod = PIXEL_BUTTON_FOCUS_PERIOD.takeIf { texture == JineAssets.Ui.BUTTON_HOVERED }
            )
            Text(
                text = text,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                fontFamily = ZpixFont,
                fontSize = pixelFontSize(14.sp),
                color = if (enabled) JineText else PixelDisabledText,
                textAlign = TextAlign.Center
            )
        }
    }
}
