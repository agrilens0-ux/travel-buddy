package com.travelmate.app

import com.travelmate.app.nearby.NearbyException
import com.travelmate.app.nearby.Wiki
import com.travelmate.app.nearby.WikiPlace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WikiTest {
    private val sample = """{"query":{"pages":[
        {"pageid":1,"title":"Notre Dame","extract":"A cathedral. Built long ago.","coordinates":[{"lat":48.853,"lon":2.3499}]},
        {"pageid":2,"title":"No coords","extract":"Text"},
        {"pageid":3,"title":"No text","extract":"","coordinates":[{"lat":1.0,"lon":2.0}]},
        {"pageid":4,"title":"Louvre","extract":"A museum.","coordinates":[{"lat":48.8606,"lon":2.3376}]}]}}"""

    @Test fun parseKeepsOnlyCompleteArticles() {
        val l = Wiki.parse(sample)
        assertEquals(listOf("Notre Dame", "Louvre"), l.map { it.title }); assertEquals(1L, l[0].pageId); assertEquals(48.853, l[0].lat, 1e-6)
    }

    @Test fun emptyAndBadReplies() {
        assertTrue(Wiki.parse("""{"batchcomplete":true}""").isEmpty()); assertTrue(Wiki.parse("""{"query":{"pages":[]}}""").isEmpty())
        try { Wiki.parse("<html>"); org.junit.Assert.fail() } catch (e: NearbyException) { }
    }

    @Test fun urlSendsRoundedPositionAndClampsLimits() {
        val u = Wiki.url(48.853412, 2.349912, radiusM = 99_999, limit = 500)
        assertTrue(u.contains("ggscoord=48.853%7C2.350")); assertFalse(u.contains("48.853412")); assertTrue(u.contains("ggsradius=10000")); assertTrue(u.contains("ggslimit=20"))
        assertTrue(u.startsWith("https://en.wikipedia.org/"))
    }

    @Test fun sortAndRoundTrip() {
        val a = WikiPlace(1, "Far", "x", 48.90, 2.35); val b = WikiPlace(2, "Near", "y", 48.8531, 2.3500)
        val s = Wiki.sortByDistance(listOf(a, b), 48.853, 2.35)
        assertEquals(listOf("Near", "Far"), s.map { it.first.title }); assertTrue(s[0].second < 100)
        assertEquals(listOf(a, b), Wiki.decode(Wiki.encode(listOf(a, b)))); assertTrue(Wiki.decode("junk").isEmpty()); assertTrue(Wiki.decode(null).isEmpty())
    }

    @Test fun linksAreWellFormed() {
        assertEquals("https://en.wikipedia.org/?curid=7", Wiki.pageUrl(WikiPlace(7, "t", "s", 0.0, 0.0)))
        assertEquals("https://www.google.com/maps/dir/?api=1&destination=48.85300,2.35000&travelmode=transit", Wiki.transitUrl(48.853, 2.35))
    }
}
