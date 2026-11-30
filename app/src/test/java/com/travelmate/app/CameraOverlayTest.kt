package com.travelmate.app

import com.travelmate.app.logic.AutoScript
import com.travelmate.app.logic.BlockTracker
import com.travelmate.app.logic.CameraLang
import com.travelmate.app.logic.CameraOverlay
import com.travelmate.app.logic.Det
import com.travelmate.app.logic.LangPlan
import com.travelmate.app.logic.LangVote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraOverlayTest {
    private fun det(text: String, cx: Float = 100f, cy: Float = 100f, w: Float = 80f, h: Float = 20f) = Det(text, cx, cy, w, h)

    @Test fun cacheKeyIgnoresSpacingButNotLanguages() {
        assertEquals(CameraOverlay.cacheKey("  Hello   world ", "en", "hi"), CameraOverlay.cacheKey("Hello world", "en", "hi"))
        assertTrue(CameraOverlay.cacheKey("a", "en", "hi") != CameraOverlay.cacheKey("a", "hi", "en"))
    }

    @Test fun sameTextAllowsSmallReaderMistakes() {
        assertTrue(CameraOverlay.sameText("Mumbai Central", "Mumbai Centra1"))
        assertTrue(!CameraOverlay.sameText("Mumbai", "Delhi"))
        assertTrue(CameraOverlay.sameText("a  b", "a b"))
    }

    @Test fun trackerKeepsOneBlockAcrossFramesAndSmoothsMovement() {
        val t = BlockTracker(smooth = 0.5f)
        val a = t.update(0, listOf(det("Exit", 100f)), { null })
        assertEquals(1, a.size)
        val b = t.update(400, listOf(det("Exit", 110f)), { null })
        assertEquals(1, b.size)
        assertEquals(a[0].id, b[0].id)
        assertEquals(105f, b[0].cx, 0.01f)
    }

    @Test fun translationIsKeptWhileTextIsUnchangedAndAskedAgainWhenItChanges() {
        val t = BlockTracker()
        var asked = 0
        val lookup: (String) -> String? = { asked++; null }
        t.update(0, listOf(det("Exit")), lookup)
        t.setTranslation("Exit", "Sortie")
        val b = t.update(400, listOf(det("Exit")), lookup)
        assertEquals("Sortie", b[0].translated)
        val c = t.update(800, listOf(det("Entrance door")), lookup)
        assertNull(c[0].translated)
        assertEquals("Entrance door", c[0].text)
    }

    @Test fun blockStaysForGraceTimeThenGoes() {
        val t = BlockTracker()
        t.update(0, listOf(det("Exit")), { null })
        val gone = t.update(400, emptyList(), { null })
        assertEquals(1, gone.size); assertTrue(!gone[0].visible)
        assertEquals(0, t.update(CameraOverlay.GRACE_MS + 100, emptyList(), { null }).size)
    }

    @Test fun twoDifferentBlocksStaySeparate() {
        val t = BlockTracker()
        val a = t.update(0, listOf(det("One", 100f, 50f), det("Two", 100f, 200f)), { null })
        val b = t.update(300, listOf(det("Two", 100f, 202f), det("One", 100f, 50f)), { null })
        assertEquals(2, b.size)
        assertEquals(a.first { it.text == "One" }.id, b.first { it.text == "One" }.id)
    }

    @Test fun cachedTranslationIsUsedForNewBlock() {
        val t = BlockTracker()
        val r = t.update(0, listOf(det("Exit")), { if (it == "Exit") "Sortie" else null })
        assertEquals("Sortie", r[0].translated)
    }

    @Test fun fillCenterMapsLikeThePreview() {
        val f = CameraOverlay.fillCenter(300f, 400f, 600f, 600f)
        assertEquals(2f, f.scale, 0.001f)
        assertEquals(0f, f.dx, 0.001f)
        assertEquals(-100f, f.dy, 0.001f)
    }

    @Test fun fitSizeShrinksForLongTextAndRespectsLimits() {
        val short = CameraOverlay.fitSize(5, 200f, 40f)
        val long = CameraOverlay.fitSize(80, 200f, 40f)
        assertTrue(long < short)
        assertEquals(6f, CameraOverlay.fitSize(5000, 50f, 10f), 0.001f)
        assertEquals(6f, CameraOverlay.fitSize(0, 50f, 10f), 0.001f)
        // the result really fits: lines * size * 1.2 <= height
        val s = CameraOverlay.fitSize(30, 150f, 60f)
        val perLine = (150f / (s * 0.55f)).toInt().coerceAtLeast(1)
        assertTrue(Math.ceil(30.0 / perLine) * s * 1.2 <= 60f + 0.01)
    }

    @Test fun cornersGiveSizeCentreAndAngle() {
        val d = CameraOverlay.detFromCorners("x", floatArrayOf(0f, 0f, 100f, 0f, 100f, 20f, 0f, 20f))!!
        assertEquals(100f, d.w, 0.01f); assertEquals(20f, d.h, 0.01f)
        assertEquals(50f, d.cx, 0.01f); assertEquals(10f, d.cy, 0.01f); assertEquals(0f, d.angle, 0.01f)
        val tilted = CameraOverlay.detFromCorners("x", floatArrayOf(0f, 0f, 100f, 100f, 80f, 120f, -20f, 20f))!!
        assertEquals(45f, tilted.angle, 0.5f)
        assertNull(CameraOverlay.detFromCorners("x", floatArrayOf(1f, 2f)))
    }

    @Test fun backgroundIsTheMedianAroundTheBlock() {
        val blue = 0xFF1060C0.toInt()
        val c = CameraOverlay.sampleBackground(det("x", 100f, 100f, 80f, 20f), 300, 300) { x, y -> if (x == 0 && y == 0) 0xFFFF0000.toInt() else blue }
        assertEquals(blue, c)
        assertNull(CameraOverlay.sampleBackground(det("x", 100f, 100f, 80f, 20f), 300, 300) { _, _ -> null })
    }

    @Test fun textColourContrastsWithBackground() {
        assertEquals(0xFFFFFFFF.toInt(), CameraOverlay.textColorFor(0xFF1060C0.toInt()))
        assertEquals(0xFF111111.toInt(), CameraOverlay.textColorFor(0xFFF0F0E0.toInt()))
    }

    @Test fun uprightToRawInvertsRotation() {
        // a 40x30 raw frame rotated 90 degrees is 30 wide and 40 high when upright
        assertEquals(0 to 29, CameraOverlay.uprightToRaw(0, 0, 30, 40, 90))
        assertEquals(39 to 0, CameraOverlay.uprightToRaw(0, 0, 30, 40, 270))
        assertEquals(29 to 39, CameraOverlay.uprightToRaw(0, 0, 30, 40, 180))
        assertEquals(5 to 6, CameraOverlay.uprightToRaw(5, 6, 30, 40, 0))
    }

    @Test fun yuvGreyAndColour() {
        assertEquals(0xFF808080.toInt(), CameraOverlay.yuvToArgb(128, 128, 128))
        val red = CameraOverlay.yuvToArgb(80, 90, 240)
        assertTrue(((red shr 16) and 0xFF) > 200 && (red and 0xFF) < 80)
    }

    @Test fun planDecidesWhatToDoAboutTheLanguage() {
        val sup = { c: String -> c != "xx" }
        assertTrue(CameraLang.plan(null, "en", emptySet(), sup) is LangPlan.Unknown)
        assertTrue(CameraLang.plan("und", "en", emptySet(), sup) is LangPlan.Unknown)
        assertTrue(CameraLang.plan("en", "en", emptySet(), sup) is LangPlan.SameAsTarget)
        assertTrue(CameraLang.plan("xx", "en", emptySet(), sup) is LangPlan.Unsupported)
        assertTrue(CameraLang.plan("hi", "en", setOf("hi"), sup) is LangPlan.Ready)
        val need = CameraLang.plan("hi", "fr", setOf("fr"), sup) as LangPlan.NeedPack
        assertEquals(listOf("hi"), need.missing)
        val both = CameraLang.plan("hi", "fr", emptySet(), sup) as LangPlan.NeedPack
        assertEquals(listOf("hi", "fr"), both.missing)
    }

    @Test fun identifiedCodesAreMapped() {
        assertEquals("he", CameraLang.fromIdentified("iw"))
        assertEquals("hi", CameraLang.fromIdentified("hi-Latn"))
        assertNull(CameraLang.fromIdentified("und"))
        assertNotNull(CameraLang.fromIdentified("fr"))
    }

    @Test fun voteNeedsTwoAgreeingFrames() {
        val v = LangVote(4, 2)
        assertNull(v.add("hi"))
        assertNull(v.add("fr"))
        assertEquals("hi", v.add("hi"))
        v.reset()
        assertNull(v.add(null))
    }

    @Test fun autoScriptStepsOnWhenNothingIsFoundAndStaysWhenFound() {
        val a = AutoScript(listOf("latin", "deva", "zh"), patience = 2)
        assertEquals("latin", a.current)
        a.report(false); assertEquals("latin", a.current)
        a.report(false); assertEquals("deva", a.current)
        a.report(true); a.report(true); assertEquals("deva", a.current)
        a.lock("zh"); assertEquals("zh", a.current)
    }
}
