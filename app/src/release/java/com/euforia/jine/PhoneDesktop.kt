package com.euforia.jine

import androidx.compose.runtime.Composable
import com.euforia.jine.ui.screens.PhoneHomeScreen
import java.time.ZonedDateTime

@Composable
internal fun PhoneDesktop(
    language: String,
    now: () -> ZonedDateTime,
    onOpenJine: () -> Unit,
    onOpenSettings: () -> Unit
) {
    PhoneHomeScreen(language, now, onOpenJine = onOpenJine, onOpenSettings = onOpenSettings)
}
