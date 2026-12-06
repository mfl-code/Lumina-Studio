package com.luminastudio.matter.domain.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorMathTest {

    @Test
    fun kelvinAndMiredsRoundTripIsAccurate() {
        val mireds = ColorMath.kelvinToMireds(2700)
        assertEquals(370, mireds)
        val kelvin = ColorMath.miredsToKelvin(mireds)
        assertTrue(kelvin in 2690..2710)
    }

    @Test
    fun matterHueDegreesRoundTrip() {
        val hue180 = ColorMath.degreesToMatterHue(180f)
        assertEquals(127, hue180)
        val deg = ColorMath.matterHueToDegrees(hue180)
        assertEquals(180f, deg, 1.5f)
    }

    @Test
    fun brightnessPercentMapsToMatterLevelRange() {
        assertEquals(254, ColorMath.brightnessPercentToMatterLevel(100))
        assertTrue(ColorMath.brightnessPercentToMatterLevel(1) >= 1)
    }
}
