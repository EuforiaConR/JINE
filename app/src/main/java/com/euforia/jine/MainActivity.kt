package com.euforia.jine

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.euforia.jine.core.audio.AudioSessionViewModel
import com.euforia.jine.core.settings.PhoneSettingsViewModel
import com.euforia.jine.core.settings.bindPhoneAudio
import com.euforia.jine.core.settings.phoneSettingsRepository
import com.euforia.jine.ui.screens.ChatViewModel

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The Compose root paints the background for both transparent system bars.
        val lightSystemBars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = lightSystemBars, navigationBarStyle = lightSystemBars)

        val chatProvider = ViewModelProvider(this, ChatViewModel.factory(applicationContext))
        val chat = chatProvider[ChatViewModel::class.java]
        val settingsFactory = PhoneSettingsViewModel.factory(phoneSettingsRepository(applicationContext))
        val settings = ViewModelProvider(this, settingsFactory)[PhoneSettingsViewModel::class.java]
        val audioProvider = ViewModelProvider(this, AudioSessionViewModel.factory(applicationContext))
        val audio = audioProvider[AudioSessionViewModel::class.java]
        val audioHost = bindPhoneAudio(audio, settings)
        setContent { PchanSimulatorApp(chat, settings, audioHost = audioHost) }
    }
}
