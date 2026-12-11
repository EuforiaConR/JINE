package com.euforia.jine.core.settings

import androidx.annotation.MainThread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.logging.Logger

internal sealed interface PhoneSettingsState {
    data object Loading : PhoneSettingsState
    data object ReadError : PhoneSettingsState
    data class Ready(
        val settings: PhoneSettings,
        val saving: SettingsSaveStatus = SettingsSaveStatus.SAVED
    ) : PhoneSettingsState
}

internal enum class SettingsSaveStatus { SAVED, SAVING, ERROR }

internal interface PhoneSettingsStore {
    suspend fun read(): PhoneSettings
    suspend fun write(settings: PhoneSettings)
}

/** Owns the editable settings and the writer for one process. The scope and callers share Main. */
@MainThread
internal class PhoneSettingsRepository(
    private val store: PhoneSettingsStore,
    private val scope: CoroutineScope
) {
    private data class PendingWrite(val revision: Long, val settings: PhoneSettings)

    private val current = MutableStateFlow<PhoneSettingsState>(PhoneSettingsState.Loading)
    val state = current.asStateFlow()

    private val writes = Channel<PendingWrite>(Channel.CONFLATED)
    private var revision = 0L

    init {
        readSettings()
        scope.launch {
            for (pending in writes) {
                val status = try {
                    store.write(pending.settings)
                    SettingsSaveStatus.SAVED
                } catch (_: IOException) {
                    ensureActive()
                    logger.warning("Could not write phone settings")
                    SettingsSaveStatus.ERROR
                }
                ensureActive()
                // A finished write only confirms its own revision. The UI always shows the newest edit.
                if (pending.revision == revision) {
                    current.value = PhoneSettingsState.Ready(pending.settings, status)
                }
            }
        }
    }

    fun update(change: (PhoneSettings) -> PhoneSettings) {
        val ready = current.value as? PhoneSettingsState.Ready ?: return
        val updated = change(ready.settings)
        if (updated != ready.settings) enqueue(updated)
    }

    fun retryRead() {
        if (current.value != PhoneSettingsState.ReadError) return
        current.value = PhoneSettingsState.Loading
        readSettings()
    }

    fun retrySave() {
        val ready = current.value as? PhoneSettingsState.Ready ?: return
        if (ready.saving == SettingsSaveStatus.ERROR) enqueue(ready.settings)
    }

    private fun enqueue(settings: PhoneSettings) {
        val pending = PendingWrite(++revision, settings)
        current.value = PhoneSettingsState.Ready(settings, SettingsSaveStatus.SAVING)
        if (pending.revision == revision) writes.trySend(pending)
    }

    private fun readSettings() {
        scope.launch {
            val loaded = try {
                PhoneSettingsState.Ready(store.read())
            } catch (_: IOException) {
                ensureActive()
                logger.warning("Could not read phone settings")
                PhoneSettingsState.ReadError
            }
            ensureActive()
            current.value = loaded
        }
    }

    private companion object {
        val logger: Logger = Logger.getLogger(PhoneSettingsRepository::class.java.name)
    }
}
