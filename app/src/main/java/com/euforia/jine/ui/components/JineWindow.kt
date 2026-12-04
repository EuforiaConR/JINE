package com.euforia.jine.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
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

internal const val JINE_UI_SCALE = 1f
internal const val JINE_CLOSE_TAG = "jine-close"

@Composable
fun JineWindow(
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
    onClose: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(JineWindowOuter)
            .safeDrawingPadding()
    ) {
        Box(Modifier.fillMaxSize().padding(8.dp)) {
            NineSliceImage(
                path = JineAssets.Ui.WINDOW_BASE,
                slices = NineSliceInsets(left = 8, top = 42, right = 12, bottom = 22),
                modifier = Modifier.matchParentSize(),
                scale = JINE_UI_SCALE
            )

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(
                        start = 8.dp * JINE_UI_SCALE,
                        top = 8.dp * JINE_UI_SCALE,
                        end = 12.dp * JINE_UI_SCALE
                    )
                    .height(26.dp * JINE_UI_SCALE),
                contentAlignment = Alignment.CenterStart
            ) {
                header()
            }

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(
                        start = 8.dp * JINE_UI_SCALE,
                        top = 42.dp * JINE_UI_SCALE,
                        end = 12.dp * JINE_UI_SCALE,
                        bottom = 22.dp * JINE_UI_SCALE
                    )
                    .clipToBounds(),
                content = content
            )
        }
        if (onClose != null) {
            // Use the window inset as part of the target and leave the chat area below it untouched.
            val label = localizedStringResource(R.string.chat_close_action)
            Box(
                Modifier.align(Alignment.TopEnd).size(48.dp)
                    .clickable(role = Role.Button, onClick = onClose)
                    .semantics {
                        testTagsAsResourceId = true
                        testTag = JINE_CLOSE_TAG
                        contentDescription = label
                    }
            )
        }
    }
}
