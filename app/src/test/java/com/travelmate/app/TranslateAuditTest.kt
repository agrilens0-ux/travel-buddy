package com.travelmate.app

import com.travelmate.app.lang.CameraTranslator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regression tests for the Translate and AI audit (final quality phase). */
class TranslateAuditTest {
    @Test fun liveScanNeverUsesTheOnlineEngine() {
        assertFalse(CameraTranslator.usesOnlineEngine(live = true, hasContext = true))
        assertFalse(CameraTranslator.usesOnlineEngine(live = false, hasContext = false))
        assertTrue(CameraTranslator.usesOnlineEngine(live = false, hasContext = true))
    }
}
