package com.euforia.jine.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.euforia.jine.core.assets.JineAssets
import com.euforia.jine.ui.theme.JineText
import com.euforia.jine.ui.theme.PixelDisabledText
import com.euforia.jine.ui.theme.PixelSelectionBox
import com.euforia.jine.ui.theme.ZpixFont
import com.euforia.jine.ui.theme.pixelFontSize

@Composable
fun PixelCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val interactions = remember { MutableInteractionSource() }
    PixelSelectionRow(
        text, checked, enabled, interactions,
        modifier.toggleable(checked, interactions, indication = null, enabled = enabled,
            role = Role.Checkbox, onValueChange = onCheckedChange)
    )
}

@Composable
fun PixelRadioButton(
    selected: Boolean,
    onClick: () -> Unit,
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val interactions = remember { MutableInteractionSource() }
    PixelSelectionRow(
        text, selected, enabled, interactions,
        modifier.selectable(selected, interactions, indication = null, enabled = enabled,
            role = Role.RadioButton, onClick = { if (!selected) onClick() })
    )
}

@Composable
private fun PixelSelectionRow(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    interactions: MutableInteractionSource,
    modifier: Modifier
) {
    val focused by interactions.collectIsFocusedAsState()
    val focusRing = if (enabled && focused) Modifier.border(1.dp, JineText) else Modifier
    Row(
        modifier.heightIn(min = 48.dp).then(focusRing).padding(horizontal = 2.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier.size(24.dp).alpha(if (enabled) 1f else 0.48f),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                PixelImage(JineAssets.Ui.SIMULATOR_ICON, Modifier.size(24.dp))
            } else {
                Box(Modifier.size(16.dp).background(PixelSelectionBox))
            }
        }
        Text(
            text, fontFamily = ZpixFont, fontSize = pixelFontSize(14.sp),
            color = if (enabled) JineText else PixelDisabledText
        )
    }
}
