package com.travelmate.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.travelmate.app.logic.MapMath
import com.travelmate.app.maps.MapOffline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.maplibre.android.geometry.LatLngBounds

@RunWith(AndroidJUnit4::class)
class MapOfflineTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun saveSmallAreaStaysInLimitsThenDelete() = runBlocking {
        withContext(Dispatchers.Main) {
            val maps = MapOffline(ctx)
            maps.list().forEach { maps.delete(it) }

            // about 4 km x 4 km of central Hanoi
            val bounds = LatLngBounds.from(21.04, 105.86, 21.00, 105.82)
            val started = maps.save("Test Hanoi", "vn", bounds) { }
            println("MAP START: $started")
            assertTrue(started, started.startsWith("Saving"))

            withTimeout(240_000) {
                while (!maps.progress.value.startsWith("Saved") && !maps.progress.value.startsWith("Stopped")) delay(1000)
            }
            println("MAP RESULT: ${maps.progress.value}")

            val areas = maps.list()
            assertEquals(1, areas.size)
            val a = areas.first()
            println("MAP AREA: complete=${a.complete} bytes=${a.bytes} country=${a.country}")
            assertTrue("download did not complete", a.complete)
            assertTrue("over the 50 MB provider limit", a.bytes <= MapMath.MAX_BYTES)
            assertEquals("vn", a.country)

            maps.delete(a)
            assertEquals(0, maps.list().size)
        }
    }
}
