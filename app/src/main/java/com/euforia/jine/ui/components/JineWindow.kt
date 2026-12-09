package com.euforia.jine.ui.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.euforia.jine.R
import com.euforia.jine.core.localization.localizedStringResource

internal const val JINE_UI_SCALE = PIXEL_WINDOW_SCALE
internal const val JINE_CLOSE_TAG = "jine-close"

@Composable
fun JineWindow(
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
    onClose: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    PixelWindow(
        header = header,
        modifier = modifier,
        onClose = onClose,
        closeDescription = localizedStringResource(R.string.chat_close_action),
        closeTag = JINE_CLOSE_TAG,
        content = content
    )
}
