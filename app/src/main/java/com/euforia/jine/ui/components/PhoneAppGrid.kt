package com.euforia.jine.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.euforia.jine.core.localization.localizedStringResource
import com.euforia.jine.ui.theme.JineText
import com.euforia.jine.ui.theme.ZpixFont
import com.euforia.jine.ui.theme.pixelFontSize

internal data class PhoneAppShortcut(
    val tag: String,
    val iconPath: String,
    @param:StringRes val labelRes: Int,
    val onOpen: () -> Unit
)

private const val PHONE_APP_COLUMNS = 3

@Composable
internal fun PhoneAppGrid(apps: List<PhoneAppShortcut>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        apps.chunked(PHONE_APP_COLUMNS).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { app ->
                    key(app.tag) {
                        PhoneAppIcon(app, Modifier.weight(1f))
                    }
                }
                repeat(PHONE_APP_COLUMNS - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PhoneAppIcon(app: PhoneAppShortcut, modifier: Modifier) {
    Column(
        modifier.testTag(app.tag)
            .clickable(role = Role.Button, onClick = app.onOpen)
            .heightIn(min = 48.dp)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        PixelImage(app.iconPath, Modifier.widthIn(max = 64.dp).fillMaxWidth().aspectRatio(1f))
        Spacer(Modifier.height(6.dp))
        Text(
            localizedStringResource(app.labelRes),
            color = JineText, fontFamily = ZpixFont,
            fontSize = pixelFontSize(12.sp), textAlign = TextAlign.Center
        )
    }
}
