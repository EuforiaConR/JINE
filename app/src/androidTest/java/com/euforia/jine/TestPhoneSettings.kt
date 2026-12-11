package com.euforia.jine

import com.euforia.jine.core.settings.PhoneSettings
import com.euforia.jine.core.settings.PhoneSettingsRepository
import com.euforia.jine.core.settings.PhoneSettingsStore
import com.euforia.jine.core.settings.PhoneSettingsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.Closeable

/** One isolated settings scope per UI fixture, kept across Activity recreation. */
internal class TestPhoneSettings(initial: PhoneSettings = PhoneSettings()) : PhoneSettingsStore, Closeable {
    private val job = SupervisorJob()
    val factory by lazy {
        PhoneSettingsViewModel.factory(PhoneSettingsRepository(this, CoroutineScope(job + Dispatchers.Main.immediate)))
    }

    var stored = initial
        private set
    var reads = 0
        private set
    val writes = mutableListOf<PhoneSettings>()
    var beforeRead: suspend () -> Unit = {}
    var beforeWrite: suspend () -> Unit = {}

    override suspend fun read(): PhoneSettings {
        reads++
        beforeRead()
        return stored
    }

    override suspend fun write(settings: PhoneSettings) {
        writes.add(settings)
        beforeWrite()
        stored = settings
    }

    override fun close() = job.cancel()
}
