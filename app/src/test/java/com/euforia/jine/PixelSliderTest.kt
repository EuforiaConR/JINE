package com.euforia.jine

import com.euforia.jine.ui.components.normalizedPixelSliderValue
import org.junit.Assert.assertEquals
import org.junit.Test

class PixelSliderTest {
    @Test
    fun finiteValuesAreClampedWithoutRounding() {
        assertEquals(0f, normalizedPixelSliderValue(-1f), 0f)
        assertEquals(0.617f, normalizedPixelSliderValue(0.617f), 0f)
        assertEquals(1f, normalizedPixelSliderValue(2f), 0f)
    }

    @Test
    fun nonFiniteValuesUseTheMinimum() {
        listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY).forEach {
            assertEquals(0f, normalizedPixelSliderValue(it), 0f)
        }
    }
}
