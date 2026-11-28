package com.travelmate.app

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Crumb
import com.travelmate.app.data.Pin
import com.travelmate.app.nearby.Nearby
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NavDeviceTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test fun pinKindAndCrumbsSurviveInEncryptedDb() = runBlocking {
        val db = AppDb.get(ctx)
        db.pins().deleteAll(); db.crumbs().deleteAll()
        db.pins().insert(Pin(name = "Hotel X", lat = 10.0, lon = 106.0, home = true, kind = "hotel"))
        db.pins().insert(Pin(name = "My car", lat = 10.1, lon = 106.1, kind = "parking"))
        repeat(5) { db.crumbs().insert(Crumb(lat = 10.0 + it * 0.001, lon = 106.0, timeMillis = 1000L + it)) }
        db.crumbs().trim(3)
        assertEquals(listOf("hotel", "parking"), db.pins().all().first().map { it.kind }.sorted().let { listOf(it[0], it[1]) })
        assertEquals(3, db.crumbs().count())
        // newest three are kept
        assertEquals(1002L, db.crumbs().list().first().timeMillis)
        db.pins().deleteAll(); db.crumbs().deleteAll()
    }

    @Test fun liveOverpassReturnsPlacesNearSaigon() = runBlocking {
        val places = try { Nearby.fetch(10.7769, 106.7009, 800) } catch (e: Exception) {
            println("Overpass unavailable: ${e.message}"); return@runBlocking
        }
        assertTrue("expected places in central Ho Chi Minh City", places.isNotEmpty())
        assertTrue(places.all { it.category in Nearby.labels.keys })
    }
}
