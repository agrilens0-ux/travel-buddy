package com.travelmate.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemePrefsTest {
    @Test fun unknownOrMissingIsDark() { assertEquals(ThemePrefs.Look.DARK, ThemePrefs.parse(null)); assertEquals(ThemePrefs.Look.DARK, ThemePrefs.parse("nonsense")) }
    @Test fun namesRoundTrip() = ThemePrefs.Look.values().forEach { assertEquals(it, ThemePrefs.parse(it.name)) }
    @Test fun darkAndLightIgnoreThePhone() {
        assertTrue(ThemePrefs.isDark(ThemePrefs.Look.DARK, systemDark = false)); assertFalse(ThemePrefs.isDark(ThemePrefs.Look.LIGHT, systemDark = true))
    }
    @Test fun followPhoneFollowsIt() { assertTrue(ThemePrefs.isDark(ThemePrefs.Look.SYSTEM, true)); assertFalse(ThemePrefs.isDark(ThemePrefs.Look.SYSTEM, false)) }
}
