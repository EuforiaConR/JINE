package com.euforia.jine

import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.euforia.jine.core.audio.ChatAudioVolumes
import com.euforia.jine.core.settings.PhoneSettings
import com.euforia.jine.core.settings.decodePhoneSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneSettingsDecodeTest {
    @Test
    fun defaultsAndPartialPreferences() {
        assertEquals(PhoneSettings(), decodePhoneSettings(emptyPreferences()))
        val partial = preferencesOf(
            stringPreferencesKey("language") to "en",
            floatPreferencesKey("music_volume") to 0.754f
        )
        assertEquals(PhoneSettings("en", ChatAudioVolumes(bgm = 0.754f)), decodePhoneSettings(partial))
    }

    @Test
    fun invalidValuesUseIndividualDefaultsAndFiniteVolumesAreClamped() {
        val preferences = preferencesOf(
            intPreferencesKey("language") to 1,
            stringPreferencesKey("master_volume") to "0.2",
            floatPreferencesKey("music_volume") to 1.2f,
            floatPreferencesKey("effects_volume") to -0.3f
        )
        assertEquals(PhoneSettings(volumes = ChatAudioVolumes(sfx = 0f, bgm = 1f)), decodePhoneSettings(preferences))

        val invalidNumbers = preferencesOf(
            stringPreferencesKey("language") to "fr",
            floatPreferencesKey("master_volume") to Float.POSITIVE_INFINITY,
            floatPreferencesKey("music_volume") to Float.NaN,
            floatPreferencesKey("effects_volume") to 0.35f
        )
        assertEquals(PhoneSettings(volumes = ChatAudioVolumes(sfx = 0.35f)), decodePhoneSettings(invalidNumbers))
    }
}
