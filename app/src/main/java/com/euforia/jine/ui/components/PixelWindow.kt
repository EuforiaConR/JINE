package com.euforia.jine.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.euforia.jine.R
import com.euforia.jine.core.assets.JineAssets
import com.euforia.jine.core.localization.localizedStringResource
import com.euforia.jine.ui.theme.JineWindowOuter

internal const val PIXEL_WINDOW_SCALE = 1f

@Composable
fun PixelWindow(
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    outerColor: Color = JineWindowOuter,
    onClose: (() -> Unit)? = null,
    closeDescription: String = localizedStringResource(R.string.chat_window_close),
    closeTag: String? = null,
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier.fillMaxSize().background(outerColor).safeDrawingPadding()) {
        Box(Modifier.fillMaxSize().padding(8.dp)) {
            NineSliceImage(
                path = JineAssets.Ui.WINDOW_BASE,
                slices = NineSliceInsets(left = 8, top = 42, right = 12, bottom = 22),
                modifier = Modifier.matchParentSize(),
                scale = PIXEL_WINDOW_SCALE
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(start = 8.dp, top = 8.dp, end = 12.dp)
                    .height(26.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                header()
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(start = 8.dp, top = 42.dp, end = 12.dp, bottom = 22.dp)
                    .clipToBounds(),
                content = content
            )
        }
        if (onClose != null) {
            // The window inset accommodates the touch target above the content at 50 dp.
            Box(
                Modifier.align(Alignment.TopEnd).size(48.dp)
                    .clickable(role = Role.Button, onClick = onClose)
                    .semantics {
                        contentDescription = closeDescription
                        if (closeTag != null) {
                            testTagsAsResourceId = true
                            testTag = closeTag
                        }
                    }
            )
        }
    }
}
