package com.euforia.jine.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.euforia.jine.core.assets.JineAssets
import com.euforia.jine.ui.theme.JineText
import com.euforia.jine.ui.theme.ZpixFont
import com.euforia.jine.ui.theme.pixelFontSize

@Composable
fun PixelWindowHeader(
    title: String,
    modifier: Modifier = Modifier,
    iconPath: String? = JineAssets.Ui.WINDOW_ICON,
    iconDescription: String? = null,
    showClose: Boolean = true,
    closeImageDescription: String? = null
) {
    val iconSize = 20.dp
    Row(
        modifier = modifier.fillMaxSize().padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (iconPath != null) {
            PixelImage(iconPath, Modifier.size(iconSize), contentDescription = iconDescription)
            Spacer(Modifier.width(4.dp))
        }
        Box(Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = ZpixFont,
                fontSize = pixelFontSize(12.sp),
                letterSpacing = 0.sp,
                color = JineText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (showClose) {
            PixelImage(JineAssets.Ui.BUTTON_CLOSE, Modifier.size(iconSize), contentDescription = closeImageDescription)
        }
    }
}
