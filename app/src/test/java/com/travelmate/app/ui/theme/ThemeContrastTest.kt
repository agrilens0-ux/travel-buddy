package com.travelmate.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards the colour pairs the design rules promise: text 4.5:1, component outlines 3:1, in both looks. */
class ThemeContrastTest {
    private fun ratio(a: Color, b: Color): Double {
        val x = a.luminance().toDouble(); val y = b.luminance().toDouble()
        return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
    }

    private fun check(name: String, s: androidx.compose.material3.ColorScheme) {
        val text = listOf(
            "onBackground/background" to (s.onBackground to s.background), "onSurface/surface" to (s.onSurface to s.surface),
            "onSurfaceVariant/surfaceVariant" to (s.onSurfaceVariant to s.surfaceVariant), "onPrimary/primary" to (s.onPrimary to s.primary),
            "primary/background" to (s.primary to s.background), "primary/surface" to (s.primary to s.surface),
            "onPrimaryContainer/primaryContainer" to (s.onPrimaryContainer to s.primaryContainer),
            "onSecondaryContainer/secondaryContainer" to (s.onSecondaryContainer to s.secondaryContainer),
            "error/background" to (s.error to s.background), "onError/error" to (s.onError to s.error),
        )
        text.forEach { (n, p) -> assertTrue("$name $n is ${ratio(p.first, p.second)}", ratio(p.first, p.second) >= 4.5) }
        assertTrue("$name outline/surface is ${ratio(s.outline, s.surface)}", ratio(s.outline, s.surface) >= 3.0)
        assertTrue("$name outline/background is ${ratio(s.outline, s.background)}", ratio(s.outline, s.background) >= 3.0)
    }

    @Test fun darkPairsPass() = check("dark", DarkBrandColors)
    @Test fun lightPairsPass() = check("light", LightBrandColors)
    @Test fun emergencyRedCarriesWhiteText() = assertTrue(ratio(Color.White, Brand.Emergency) >= 4.5)
}
