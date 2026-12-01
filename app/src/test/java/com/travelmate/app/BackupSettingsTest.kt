package com.travelmate.app

import com.travelmate.app.backup.BackupSettings
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSettingsTest {
    @Test fun goodSettingsAreAccepted() {
        val raw = JSONObject("""{"tm_trip":{"home_country":"in","home_zone":"Asia/Kolkata","mode":"BUSINESS","allowance":"daily=60.00;Food=25.00","home_saved":true,"world_zones":"Asia/Tokyo"},
            "tm_rates":{"home":"INR","favs":"USD>VND"},"tm_checkin":{"enabled":false,"repeat":true,"minutes":90},"tm_lostphone":{"show":false},"tm_backup":{"remind":false}}""")
        val a = BackupSettings.accepted(raw)
        assertEquals("in", a["tm_trip"]!!["home_country"]); assertEquals(true, a["tm_trip"]!!["home_saved"]); assertEquals("INR", a["tm_rates"]!!["home"])
        assertEquals(false, a["tm_checkin"]!!["enabled"]); assertEquals(90, a["tm_checkin"]!!["minutes"]); assertEquals(false, a["tm_lostphone"]!!["show"]); assertEquals(false, a["tm_backup"]!!["remind"])
    }

    @Test fun onlyListedFilesAndKeysAreEverRestored() {
        val raw = JSONObject("""{"tm_trip":{"last_country":"fr","home_country":"vn","evil":"x"},"tm_route":{"route":"{}"},"tm_ai":{"key":"sk-secret"},"tm_checkin":{"deadline":5,"contact":3}}""")
        val a = BackupSettings.accepted(raw)
        assertEquals(setOf("home_country"), a["tm_trip"]!!.keys); assertFalse(a.containsKey("tm_route")); assertFalse(a.containsKey("tm_ai")); assertFalse(a.containsKey("tm_checkin"))
    }

    @Test fun wrongTypesAreRefused() {
        val raw = JSONObject("""{"tm_trip":{"home_country":5,"home_saved":"yes","mode":true,"allowance":null,"world_zones":["a"]},"tm_checkin":{"minutes":"90","enabled":1},"tm_rates":{"home":"EUR"}}""")
        val a = BackupSettings.accepted(raw)
        assertFalse(a.containsKey("tm_trip")); assertFalse(a.containsKey("tm_checkin")); assertEquals("EUR", a["tm_rates"]!!["home"])
    }

    @Test fun absurdValuesAreRefused() {
        val raw = JSONObject("""{"tm_checkin":{"minutes":0,"enabled":true},"tm_trip":{"allowance":"${"x".repeat(5000)}","mode":"SOLO"}}""")
        val a = BackupSettings.accepted(raw)
        assertEquals(setOf("enabled"), a["tm_checkin"]!!.keys); assertEquals(setOf("mode"), a["tm_trip"]!!.keys)
    }

    @Test fun realListsAreNeverCutSilently() {
        // a ledger/budget list or a companions list of ~50 KB is ordinary use and must restore; before the fix anything over 4000 characters vanished
        val big = "n".repeat(50_000)
        val raw = JSONObject().put("tm_ledgers", JSONObject().put("names", big).put("budgets", big)).put("tm_people", JSONObject().put("names", big)).put("tm_gxlinks", JSONObject().put("links", big))
        val a = BackupSettings.accepted(raw)
        assertEquals(big, a["tm_ledgers"]!!["names"]); assertEquals(big, a["tm_ledgers"]!!["budgets"]); assertEquals(big, a["tm_people"]!!["names"]); assertEquals(big, a["tm_gxlinks"]!!["links"])
        assertTrue(BackupSettings.maxChars("tm_ledgers") >= 400_000)
    }

    @Test fun anOldBackupWithNoSettingsChangesNothing() { assertTrue(BackupSettings.accepted(JSONObject("{}")).isEmpty()); assertTrue(BackupSettings.accepted(JSONObject("""{"tm_trip":{}}""")).isEmpty()) }
}
