package com.travelmate.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.travelmate.app.lang.LangManager
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LangPackTest {
    private val lang get() = LangManager(InstrumentationRegistry.getInstrumentation().targetContext)

    @Test fun downloadTranslateDelete() = runBlocking {
        val l = lang
        runCatching { l.delete("es") }          // start clean
        assertFalse("es should not be present before download", "es" in l.downloaded())

        // The system download manager retries mid-transfer SSL errors by itself, so on a flaky link this takes 170 s to over 4 minutes.
        // The app stops waiting after 5 minutes per attempt (3 attempts), so allow 7 minutes here before calling it a failure.
        withTimeout(420_000) { l.download("es", allowMobileData = true)   // the emulator reports a metered link }
        assertTrue("es should be present after download", "es" in l.downloaded())

        val english = l.translate("¿Dónde está el baño?", "es", "en").lowercase()
        println("TRANSLATION RESULT: $english")
        assertTrue("unexpected translation: $english", "bathroom" in english || "toilet" in english || "restroom" in english)

        l.delete("es")
        assertFalse("es should be gone after delete", "es" in l.downloaded())
    }
}
