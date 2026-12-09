package com.euforia.jine.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.euforia.jine.R
import com.euforia.jine.core.localization.localizedStringResource

@Composable
fun ChatHeader(
    modifier: Modifier = Modifier,
    closeActionAvailable: Boolean = false
) {
    PixelWindowHeader(
        title = localizedStringResource(R.string.jine_name),
        modifier = modifier,
        iconDescription = localizedStringResource(R.string.chat_window_icon),
        closeImageDescription = if (closeActionAvailable) null else localizedStringResource(R.string.chat_window_close)
    )
}
