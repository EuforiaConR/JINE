package com.euforia.jine

import com.euforia.jine.core.audio.ChatAudioVolumes
import com.euforia.jine.core.settings.PhoneSettings
import com.euforia.jine.core.settings.PhoneSettingsViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PhoneSettingsViewModelTest {
    private val viewModel = PhoneSettingsViewModel()
    private val state get() = viewModel.uiState.value

    @Test
    fun initialValuesAreTheSessionDefaults() {
        assertEquals("es", state.language)
        assertEquals(ChatAudioVolumes(master = 1f, sfx = 1f, bgm = 0.5f), state.volumes)
    }

    @Test
    fun changesOnlyTheSelectedChannelAndRestoresEffectiveVolumesAfterMute() {
        viewModel.setMasterVolume(0.5f)
        assertEquals(ChatAudioVolumes(master = 0.5f), state.volumes)
        assertEquals(0.25f, state.volumes.effectiveBgm, 0f)
        assertEquals(0.5f, state.volumes.effectiveSfx, 0f)

        viewModel.setMasterVolume(0f)
        viewModel.setEffectsVolume(0.4f)
        viewModel.setMusicVolume(0.625f)
        assertEquals(ChatAudioVolumes(master = 0f, sfx = 0.4f, bgm = 0.625f), state.volumes)
        assertEquals(0f, state.volumes.effectiveBgm, 0f)
        assertEquals(0f, state.volumes.effectiveSfx, 0f)
        viewModel.setMasterVolume(0.8f)
        assertEquals(0.5f, state.volumes.effectiveBgm, 0.0001f)
        assertEquals(0.32f, state.volumes.effectiveSfx, 0.0001f)
    }

    @Test
    fun clampsFiniteInputAndIgnoresNonFiniteValuesAndRedundantUpdates() {
        viewModel.setMasterVolume(-0.6f)
        viewModel.setMusicVolume(1.6f)
        viewModel.setEffectsVolume(0.234f)
        val current = state
        assertEquals(ChatAudioVolumes(master = 0f, sfx = 0.234f, bgm = 1f), current.volumes)
        viewModel.setMasterVolume(Float.NaN)
        viewModel.setMusicVolume(Float.POSITIVE_INFINITY)
        viewModel.setEffectsVolume(Float.NEGATIVE_INFINITY)
        viewModel.setEffectsVolume(0.234f)
        assertSame(current, state)
    }

    @Test
    fun appliesOnlySupportedLanguagesAndDoesNotTouchVolumes() {
        viewModel.setMusicVolume(0.3f)
        val volumes = state.volumes
        viewModel.setLanguage("en")
        assertEquals(PhoneSettings("en", volumes), state)
        viewModel.setLanguage("en-US")
        assertEquals(PhoneSettings("en", volumes), state)
        viewModel.setLanguage("es")
        assertEquals(PhoneSettings("es", volumes), state)
    }
}
