package com.euforia.jine.core.settings

import android.content.Context
import android.util.Log
import androidx.annotation.MainThread
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.euforia.jine.core.localization.JineLanguageManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first

internal val phoneSettingsCorruptionHandler = ReplaceFileCorruptionHandler {
    Log.w("PhoneSettings", "Recovering corrupted phone settings")
    emptyPreferences()
}

private val Context.phoneSettingsDataStore by preferencesDataStore(
    name = "phone_settings",
    corruptionHandler = phoneSettingsCorruptionHandler
)

private var processRepository: PhoneSettingsRepository? = null

@MainThread
internal fun phoneSettingsRepository(context: Context): PhoneSettingsRepository =
    processRepository ?: PhoneSettingsRepository(
        DataStorePhoneSettingsStore(context.applicationContext.phoneSettingsDataStore),
        CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    ).also { processRepository = it }

internal class DataStorePhoneSettingsStore(private val dataStore: DataStore<Preferences>) : PhoneSettingsStore {
    override suspend fun read(): PhoneSettings = decodePhoneSettings(dataStore.data.first())

    override suspend fun write(settings: PhoneSettings) {
        dataStore.edit { preferences ->
            preferences[languageKey] = settings.language
            preferences[masterKey] = settings.volumes.master
            preferences[musicKey] = settings.volumes.bgm
            preferences[effectsKey] = settings.volumes.sfx
        }
    }
}

private val languageKey = stringPreferencesKey("language")
private val masterKey = floatPreferencesKey("master_volume")
private val musicKey = floatPreferencesKey("music_volume")
private val effectsKey = floatPreferencesKey("effects_volume")

internal fun decodePhoneSettings(preferences: Preferences): PhoneSettings {
    val defaults = PhoneSettings()
    val values = preferences.asMap()
    // Inspect the raw types so one invalid key cannot discard the others.
    val language = (values[languageKey] as? String)?.takeIf { it == JineLanguageManager.ENGLISH }
    fun volume(key: Preferences.Key<Float>, default: Float): Float =
        (values[key] as? Float)?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: default

    return PhoneSettings(
        language = language ?: defaults.language,
        volumes = defaults.volumes.copy(
            master = volume(masterKey, defaults.volumes.master),
            bgm = volume(musicKey, defaults.volumes.bgm),
            sfx = volume(effectsKey, defaults.volumes.sfx)
        )
    )
}
