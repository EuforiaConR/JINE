package com.euforia.jine

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.euforia.jine.core.audio.ChatAudioVolumes
import com.euforia.jine.core.settings.PhoneSettings
import com.euforia.jine.core.settings.PhoneSettingsRepository
import com.euforia.jine.core.settings.PhoneSettingsState
import com.euforia.jine.core.settings.PhoneSettingsState.Ready
import com.euforia.jine.core.settings.PhoneSettingsStore
import com.euforia.jine.core.settings.PhoneSettingsViewModel
import com.euforia.jine.core.settings.SettingsSaveStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneSettingsViewModelTest {
    private val store = TestStore()

    @Test
    fun initialValuesAreTheSessionDefaults() = runTest {
        val viewModel = startedViewModel()
        val state = viewModel.ready.settings
        assertEquals("es", state.language)
        assertEquals(ChatAudioVolumes(master = 1f, sfx = 1f, bgm = 0.5f), state.volumes)
        assertEquals(SettingsSaveStatus.SAVED, viewModel.ready.saving)
        assertTrue(store.writes.isEmpty())
    }

    @Test
    fun changesOnlyTheSelectedChannelAndRestoresEffectiveVolumesAfterMute() = runTest {
        val viewModel = startedViewModel()
        fun volumes() = viewModel.ready.settings.volumes
        viewModel.setMasterVolume(0.5f)
        assertEquals(ChatAudioVolumes(master = 0.5f), volumes())
        assertEquals(0.25f, volumes().effectiveBgm, 0f)
        assertEquals(0.5f, volumes().effectiveSfx, 0f)

        viewModel.setMasterVolume(0f)
        viewModel.setEffectsVolume(0.4f)
        viewModel.setMusicVolume(0.625f)
        assertEquals(ChatAudioVolumes(master = 0f, sfx = 0.4f, bgm = 0.625f), volumes())
        assertEquals(0f, volumes().effectiveBgm, 0f)
        assertEquals(0f, volumes().effectiveSfx, 0f)
        viewModel.setMasterVolume(0.8f)
        assertEquals(0.5f, volumes().effectiveBgm, 0.0001f)
        assertEquals(0.32f, volumes().effectiveSfx, 0.0001f)
    }

    @Test
    fun clampsFiniteInputAndIgnoresNonFiniteValuesAndRedundantUpdates() = runTest {
        val viewModel = startedViewModel()
        viewModel.setMasterVolume(-0.6f)
        viewModel.setMusicVolume(1.6f)
        viewModel.setEffectsVolume(0.234f)
        runCurrent()
        val current = viewModel.ready
        val previousWrites = store.writes.toList()
        assertEquals(ChatAudioVolumes(master = 0f, sfx = 0.234f, bgm = 1f), current.settings.volumes)
        assertEquals(current.settings, store.disk)
        viewModel.setMasterVolume(Float.NaN)
        viewModel.setMusicVolume(Float.POSITIVE_INFINITY)
        viewModel.setEffectsVolume(Float.NEGATIVE_INFINITY)
        viewModel.setEffectsVolume(0.234f)
        viewModel.setLanguage("en-US")
        viewModel.setLanguage("es")
        runCurrent()
        assertSame(current, viewModel.ready)
        assertEquals(previousWrites, store.writes)
    }

    @Test
    fun appliesOnlySupportedLanguagesAndDoesNotTouchVolumes() = runTest {
        val viewModel = startedViewModel()
        viewModel.setMusicVolume(0.3f)
        val volumes = viewModel.ready.settings.volumes
        viewModel.setLanguage("en")
        assertEquals(PhoneSettings("en", volumes), viewModel.ready.settings)
        viewModel.setLanguage("en-US")
        assertEquals(PhoneSettings("en", volumes), viewModel.ready.settings)
        viewModel.setLanguage("es")
        assertEquals(PhoneSettings("es", volumes), viewModel.ready.settings)
    }

    @Test
    fun settingsAppearTogetherAfterReadAndLoadingRejectsEdits() = runTest {
        val loaded = PhoneSettings("en", ChatAudioVolumes(master = 0f, sfx = 0.35f, bgm = 0.754f))
        val reading = CompletableDeferred<PhoneSettings>()
        store.onRead = { reading.await() }
        val viewModel = PhoneSettingsViewModel(PhoneSettingsRepository(store, backgroundScope))
        val states = mutableListOf<PhoneSettingsState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect(states::add) }
        viewModel.setLanguage("en")
        viewModel.setMusicVolume(0.2f)
        runCurrent()
        assertEquals(listOf(PhoneSettingsState.Loading), states)
        reading.complete(loaded)
        runCurrent()
        assertEquals(listOf(PhoneSettingsState.Loading, Ready(loaded)), states)
        assertEquals(1, store.reads)
        assertTrue(store.writes.isEmpty())
    }

    @Test
    fun editsAreImmediateAndConflatedAcrossChannelsWhileOneWriteIsInFlight() = runTest {
        val saved = PhoneSettings(volumes = ChatAudioVolumes(master = 0.7f))
        store.disk = saved
        val firstWrite = CompletableDeferred<Unit>()
        val lastWrite = CompletableDeferred<Unit>()
        store.onWrite = { if (store.writes.size == 1) firstWrite.await() else lastWrite.await() }
        val viewModel = startedViewModel()
        viewModel.setMusicVolume(0.2f)
        runCurrent()
        val first = viewModel.ready.settings
        assertEquals(listOf(first), store.writes)
        assertEquals(saved, store.disk)

        viewModel.setMusicVolume(0.9f)
        viewModel.setLanguage("en")
        viewModel.setEffectsVolume(0.4f)
        val latest = PhoneSettings("en", ChatAudioVolumes(master = 0.7f, sfx = 0.4f, bgm = 0.9f))
        assertEquals(Ready(latest, SettingsSaveStatus.SAVING), viewModel.uiState.value)
        assertEquals(listOf(first), store.writes)
        firstWrite.complete(Unit)
        runCurrent()
        assertEquals(first, store.disk)
        assertEquals(listOf(first, latest), store.writes)
        assertEquals(Ready(latest, SettingsSaveStatus.SAVING), viewModel.uiState.value)

        lastWrite.complete(Unit)
        runCurrent()
        assertEquals(Ready(latest), viewModel.uiState.value)
        assertEquals(latest, store.disk)
    }

    @Test
    fun anObserverThatEditsImmediatelyCannotEnqueueAnOlderSnapshotOverTheNewOne() = runTest {
        val viewModel = startedViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect { state ->
                if (state is Ready && state.settings.volumes.bgm == 0.9f && state.settings.language == "es") {
                    viewModel.setLanguage("en")
                }
            }
        }
        viewModel.setMusicVolume(0.9f)
        runCurrent()
        assertEquals(listOf(PhoneSettings("en", ChatAudioVolumes(bgm = 0.9f))), store.writes)
        assertEquals(Ready(store.disk), viewModel.uiState.value)
    }

    @Test
    fun clearingAndCreatingAnOwnerDoesNotCancelOrDuplicatePendingWrites() = runTest {
        val repository = PhoneSettingsRepository(store, backgroundScope)
        val firstOwner = ViewModelStore()
        val secondOwner = ViewModelStore()
        val factory = PhoneSettingsViewModel.factory(repository)
        val write = CompletableDeferred<Unit>()
        store.onWrite = { write.await() }
        try {
            val first = ViewModelProvider(firstOwner, factory)[PhoneSettingsViewModel::class.java]
            runCurrent()
            first.setEffectsVolume(0.35f)
            runCurrent()
            val pending = first.ready
            firstOwner.clear()
            val second = ViewModelProvider(secondOwner, factory)[PhoneSettingsViewModel::class.java]
            assertNotSame(first, second)
            assertEquals(pending, second.ready)
            write.complete(Unit)
            runCurrent()
            assertEquals(1, store.reads)
            assertEquals(listOf(pending.settings), store.writes)
            assertEquals(Ready(pending.settings), second.ready)
            assertEquals(pending.settings, store.disk)
        } finally {
            firstOwner.clear()
            secondOwner.clear()
        }
    }

    @Test
    fun readingFailureBlocksWritesAndRetryRecoversTheOriginalSettings() = runTest {
        val saved = PhoneSettings("en", ChatAudioVolumes(master = 0f, bgm = 0.754f))
        store.disk = saved
        store.onRead = { throw IOException("Unreadable") }
        val viewModel = PhoneSettingsViewModel(PhoneSettingsRepository(store, backgroundScope))
        runCurrent()
        assertEquals(PhoneSettingsState.ReadError, viewModel.uiState.value)
        viewModel.setLanguage("es")
        viewModel.setMasterVolume(1f)
        viewModel.retrySave()
        store.onRead = { store.disk }
        viewModel.retryRead()
        viewModel.retryRead()
        assertEquals(PhoneSettingsState.Loading, viewModel.uiState.value)
        runCurrent()
        assertEquals(Ready(saved), viewModel.uiState.value)
        assertEquals(2, store.reads)
        assertTrue(store.writes.isEmpty())
        assertEquals(saved, store.disk)
    }

    @Test
    fun writeFailureKeepsTheLatestEditAndRetriesThatSnapshot() = runTest {
        val older = CompletableDeferred<Unit>()
        store.onWrite = {
            if (store.writes.size == 1) older.await() else throw IOException("Disk unavailable")
        }
        val viewModel = startedViewModel()
        viewModel.setMusicVolume(0.2f)
        runCurrent()
        viewModel.setLanguage("en")
        viewModel.setMusicVolume(0.754f)
        older.complete(Unit)
        runCurrent()
        val latest = PhoneSettings("en", ChatAudioVolumes(bgm = 0.754f))
        assertEquals(Ready(latest, SettingsSaveStatus.ERROR), viewModel.ready)
        assertEquals(PhoneSettings(volumes = ChatAudioVolumes(bgm = 0.2f)), store.disk)
        assertEquals(latest, store.writes.last())
        runCurrent()
        assertEquals(2, store.writes.size)
        store.onWrite = {}
        viewModel.retrySave()
        viewModel.retrySave()
        assertEquals(Ready(latest, SettingsSaveStatus.SAVING), viewModel.ready)
        runCurrent()
        assertEquals(3, store.writes.size)
        assertEquals(latest, store.writes.last())
        assertEquals(Ready(latest), viewModel.ready)
        assertEquals(latest, store.disk)
    }

    @Test
    fun anEditAfterErrorRetriesWithAllCurrentValues() = runTest {
        store.onWrite = { throw IOException("Disk unavailable") }
        val viewModel = startedViewModel()
        viewModel.setLanguage("en")
        runCurrent()
        assertEquals(SettingsSaveStatus.ERROR, viewModel.ready.saving)
        store.onWrite = {}
        viewModel.setEffectsVolume(0.35f)
        runCurrent()
        assertEquals(Ready(PhoneSettings("en", ChatAudioVolumes(sfx = 0.35f))), viewModel.ready)
        assertEquals(viewModel.ready.settings, store.disk)
    }

    @Test
    fun scopeCancellationDoesNotReportReadError() = runTest {
        val job = SupervisorJob()
        try {
            store.onRead = { awaitCancellation() }
            val viewModel = PhoneSettingsViewModel(PhoneSettingsRepository(store, CoroutineScope(job + StandardTestDispatcher(testScheduler))))
            runCurrent()
            job.cancelAndJoin()
            assertEquals(PhoneSettingsState.Loading, viewModel.uiState.value)
            assertTrue(store.writes.isEmpty())
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun scopeCancellationDoesNotConfirmOrReportFailureForAnUnfinishedWrite() = runTest {
        val job = SupervisorJob()
        try {
            store.onWrite = { awaitCancellation() }
            val viewModel = PhoneSettingsViewModel(PhoneSettingsRepository(store, CoroutineScope(job + StandardTestDispatcher(testScheduler))))
            runCurrent()
            viewModel.setLanguage("en")
            runCurrent()
            assertEquals(1, store.writes.size)
            job.cancelAndJoin()
            assertEquals(Ready(PhoneSettings("en"), SettingsSaveStatus.SAVING), viewModel.ready)
            assertEquals(PhoneSettings(), store.disk)
        } finally {
            job.cancelAndJoin()
        }
    }

    private fun TestScope.startedViewModel(): PhoneSettingsViewModel =
        PhoneSettingsViewModel(PhoneSettingsRepository(store, backgroundScope)).also { runCurrent() }

    private val PhoneSettingsViewModel.ready get() = uiState.value as Ready

    private class TestStore : PhoneSettingsStore {
        var disk = PhoneSettings()
        var reads = 0
        val writes = mutableListOf<PhoneSettings>()
        var onRead: suspend () -> PhoneSettings = { disk }
        var onWrite: suspend () -> Unit = {}

        override suspend fun read(): PhoneSettings {
            reads++
            return onRead()
        }

        override suspend fun write(settings: PhoneSettings) {
            writes.add(settings)
            onWrite()
            disk = settings
        }
    }
}
