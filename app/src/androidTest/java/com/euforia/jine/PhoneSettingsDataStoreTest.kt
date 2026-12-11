package com.euforia.jine

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.euforia.jine.core.audio.ChatAudioVolumes
import com.euforia.jine.core.settings.DataStorePhoneSettingsStore
import com.euforia.jine.core.settings.PhoneSettings
import com.euforia.jine.core.settings.PhoneSettingsRepository
import com.euforia.jine.core.settings.PhoneSettingsState.Ready
import com.euforia.jine.core.settings.phoneSettingsCorruptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PhoneSettingsDataStoreTest {
    @get:Rule
    val temp = TemporaryFolder(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir)

    @Test
    fun savedSnapshotIsAtomicAndSurvivesAStoreAndRepositoryRecreation() = runBlocking {
        val file = File(temp.root, "phone_settings.preferences_pb")
        val extraKey = stringPreferencesKey("future_preference")
        val saved = PhoneSettings("en", ChatAudioVolumes(master = 0f, sfx = 0.35f, bgm = 0.754f))

        withStore(file) { dataStore ->
            withRepository(dataStore) { repository ->
                assertEquals(Ready(PhoneSettings()), repository.state.awaitValue { it is Ready })
                assertFalse(file.exists())
                dataStore.edit { it[extraKey] = "keep me" }
                repository.update { saved }
                repository.state.awaitValue { it == Ready(saved) }
                assertEquals(
                    mapOf(
                        "language" to "en", "master_volume" to 0f, "music_volume" to 0.754f,
                        "effects_volume" to 0.35f, "future_preference" to "keep me"
                    ),
                    dataStore.data.first().asMap().mapKeys { it.key.name }
                )
            }
        }

        withStore(file) { dataStore ->
            withRepository(dataStore) { repository ->
                assertEquals(Ready(saved), repository.state.awaitValue { it is Ready })
                assertEquals("keep me", dataStore.data.first()[extraKey])
            }
        }
    }

    @Test
    fun corruptFileRecoversOnlyThePreferencesAndCanBeSavedAgain() = runBlocking {
        val file = File(temp.root, "phone_settings.preferences_pb").apply { writeBytes(byteArrayOf(0x0a, 0x7f)) }
        val other = File(temp.root, "other.txt").apply { writeText("other data") }
        val saved = PhoneSettings("en", ChatAudioVolumes(bgm = 0.754f))
        withStore(file) { dataStore ->
            withRepository(dataStore) { repository ->
                assertEquals(Ready(PhoneSettings()), repository.state.awaitValue { it is Ready })
                assertEquals(emptyMap<Preferences.Key<*>, Any>(), dataStore.data.first().asMap())
                assertEquals("other data", other.readText())
                repository.update { saved }
                repository.state.awaitValue { it == Ready(saved) }
            }
        }
        withStore(file) { dataStore ->
            assertEquals(saved, DataStorePhoneSettingsStore(dataStore).read())
            assertEquals("other data", other.readText())
        }
    }

    private suspend fun withStore(file: File, action: suspend (DataStore<Preferences>) -> Unit) {
        val job = SupervisorJob()
        try {
            val store = PreferenceDataStoreFactory.create(
                corruptionHandler = phoneSettingsCorruptionHandler,
                scope = CoroutineScope(job + Dispatchers.IO),
                produceFile = { file }
            )
            action(store)
        } finally {
            job.cancelAndJoin()
        }
    }

    private suspend fun withRepository(
        store: DataStore<Preferences>,
        action: suspend (PhoneSettingsRepository) -> Unit
    ) = withContext(Dispatchers.Main.immediate) {
        val job = SupervisorJob()
        try {
            action(PhoneSettingsRepository(DataStorePhoneSettingsStore(store), CoroutineScope(job + Dispatchers.Main.immediate)))
        } finally {
            job.cancelAndJoin()
        }
    }

    private suspend fun <T> kotlinx.coroutines.flow.Flow<T>.awaitValue(predicate: (T) -> Boolean): T =
        withTimeout(10_000) { first { predicate(it) } }
}
