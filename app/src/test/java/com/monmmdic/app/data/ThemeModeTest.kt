package com.monmmdic.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeModeTest {

    @Test
    fun savedName_roundTripsAndDefaultsToSystem() {
        ThemeMode.entries.forEach { assertEquals(it, ThemeMode.fromSavedName(it.name)) }
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromSavedName(null))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromSavedName("SEPIA"))
    }

    @Test
    fun onlySystemFollowsThePhone() {
        for (isSystemDark in listOf(true, false)) {
            assertFalse(ThemeMode.LIGHT.isDark(isSystemDark))
            assertTrue(ThemeMode.DARK.isDark(isSystemDark))
            assertEquals(isSystemDark, ThemeMode.SYSTEM.isDark(isSystemDark))
        }
    }

    @Test
    fun toggling_alwaysFlipsTheColorsShown() {
        for (isSystemDark in listOf(true, false)) {
            ThemeMode.entries.forEach { mode ->
                val toggled = mode.toggled(isSystemDark)
                assertEquals(!mode.isDark(isSystemDark), toggled.isDark(isSystemDark))
                assertTrue(toggled != ThemeMode.SYSTEM)
            }
        }
    }
}
