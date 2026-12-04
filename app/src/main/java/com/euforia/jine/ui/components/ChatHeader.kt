package com.euforia.jine.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.euforia.jine.R
import com.euforia.jine.core.assets.JineAssets
import com.euforia.jine.core.localization.localizedStringResource
import com.euforia.jine.ui.theme.JineText
import com.euforia.jine.ui.theme.ZpixFont
import com.euforia.jine.ui.theme.pixelFontSize

@Composable
fun ChatHeader(
    modifier: Modifier = Modifier,
    closeActionAvailable: Boolean = false
) {
    val iconSize = 20.dp * JINE_UI_SCALE

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 2.dp * JINE_UI_SCALE),
        verticalAlignment = Alignment.CenterVertically
    ) {

        PixelImage(
            path = JineAssets.Ui.WINDOW_ICON,
            modifier = Modifier.size(iconSize),
            contentDescription = localizedStringResource(R.string.chat_window_icon)
        )

        Spacer(
            modifier = Modifier.width(4.dp * JINE_UI_SCALE)
        )

        Text(
            text = localizedStringResource(R.string.jine_name),
            fontFamily = ZpixFont,
            fontSize = pixelFontSize(12.sp * JINE_UI_SCALE),
            letterSpacing = 0.sp,
            color = JineText
        )

        Spacer(
            modifier = Modifier.weight(1f)
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(
                2.dp * JINE_UI_SCALE
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PixelImage(
                path = JineAssets.Ui.BUTTON_MINIMIZE,
                modifier = Modifier.size(iconSize),
                contentDescription = localizedStringResource(R.string.chat_window_minimize)
            )

            PixelImage(
                path = JineAssets.Ui.BUTTON_MAXIMIZE,
                modifier = Modifier.size(iconSize),
                contentDescription = localizedStringResource(R.string.chat_window_maximize)
            )

            PixelImage(
                path = JineAssets.Ui.BUTTON_CLOSE,
                // Keep the adjacent decorative control outside the close button's 48 dp target.
                modifier = Modifier
                    .padding(start = if (closeActionAvailable) 6.dp * JINE_UI_SCALE else 0.dp)
                    .size(iconSize),
                contentDescription = if (closeActionAvailable) null else localizedStringResource(R.string.chat_window_close)
            )
        }
    }
}
