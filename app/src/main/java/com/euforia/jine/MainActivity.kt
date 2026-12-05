package com.euforia.jine

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import com.euforia.jine.core.audio.AudioSessionViewModel
import com.euforia.jine.ui.screens.ChatViewModel

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // The Compose root paints the background for both transparent system bars.
        val lightSystemBars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = lightSystemBars, navigationBarStyle = lightSystemBars)

        val chat = ViewModelProvider(this)[ChatViewModel::class.java]
        val audioProvider = ViewModelProvider(this, AudioSessionViewModel.factory(applicationContext))
        val audio = audioProvider[AudioSessionViewModel::class.java]
        val audioHost = audio.bindHost(lifecycle)
        setContent { PchanSimulatorApp(chat, audioHost = audioHost) }
    }
}
