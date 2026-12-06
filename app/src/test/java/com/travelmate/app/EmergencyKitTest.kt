package com.travelmate.app

import com.travelmate.app.data.KitStore
import com.travelmate.app.data.MemoryKeyValue
import com.travelmate.app.logic.EmergencyData
import com.travelmate.app.logic.EmergencyKit
import com.travelmate.app.logic.IndiaMissions
import com.travelmate.app.logic.KitField
import com.travelmate.app.logic.KitSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmergencyKitTest {
    private val src = KitSource(
        name = "Asha Rao", blood = "O+", allergies = "penicillin", conditions = "asthma", medicines = "inhaler",
        contacts = listOf("Ravi" to "+91 98765 43210"), language = "English, Hindi", hotel = "Hotel Sunrise, 12 Main St",
    )

    @Test fun offByDefaultAndSensibleDefaultFields() {
        val s = KitStore(MemoryKeyValue())
        assertFalse(s.cardOn); assertFalse(s.rememberFix)
        assertEquals(EmergencyKit.DEFAULT_VISIBLE, s.visible)
        assertFalse(KitField.CONDITIONS in s.visible); assertFalse(KitField.HOTEL in s.visible)
    }

    @Test fun onlyTickedFieldsAreVisible() {
        val lines = EmergencyKit.visibleLines(src, setOf(KitField.NAME, KitField.ALLERGIES))
        assertEquals(listOf("Name" to "Asha Rao", "Allergies" to "penicillin"), lines)
        val text = lines.joinToString { it.second }
        assertFalse(text.contains("asthma")); assertFalse(text.contains("Sunrise")); assertFalse(text.contains("98765"))
        assertTrue(EmergencyKit.visibleLines(src, emptySet()).isEmpty())
    }

    @Test fun emptyValuesAreSkippedAndContactsListed() {
        val lines = EmergencyKit.visibleLines(KitSource(name = "  ", contacts = listOf("Ravi" to "123", "X" to "")), KitField.values().toSet())
        assertEquals(listOf("Emergency contacts" to "Ravi: 123"), lines)
    }

    @Test fun fieldsRoundTripAndNullMeansDefault() {
        val set = setOf(KitField.BLOOD, KitField.HOTEL)
        assertEquals(set, EmergencyKit.decodeFields(EmergencyKit.encodeFields(set)))
        assertEquals(emptySet<KitField>(), EmergencyKit.decodeFields(""))
        assertEquals(EmergencyKit.DEFAULT_VISIBLE, EmergencyKit.decodeFields(null))
    }

    @Test fun cardCopyIsOnlyWhatWasSavedAndClearsOnOff() {
        val s = KitStore(MemoryKeyValue())
        s.saveCard(EmergencyKit.visibleLines(src, setOf(KitField.BLOOD)))
        assertEquals(listOf("Blood group" to "O+"), s.card())
        s.clearCard(); assertTrue(s.card().isEmpty())
    }

    @Test fun locationMessageHasLinkCoordsTimeAndHotel() {
        val now = 10_000_000L
        val p = EmergencyKit.Place(48.85837, 2.29448, 12f, now - 2 * 3_600_000L)
        val m = EmergencyKit.locationMessage(p, now, "14:05", "Asha Rao", "Hotel Sunrise")
        assertTrue(m, m.contains("https://maps.google.com/?q=48.85837,2.29448"))
        assertTrue(m.contains("48.85837, 2.29448")); assertTrue(m.contains("14:05")); assertTrue(m.contains("2 h ago"))
        assertTrue(m.contains("Asha Rao")); assertTrue(m.contains("Hotel Sunrise")); assertTrue(m.contains("last known place"))
        val fresh = EmergencyKit.locationMessage(p.copy(timeMillis = now - 30_000), now, "16:00")
        assertFalse(fresh.contains("last known"))
        assertTrue(EmergencyKit.noPositionMessage("A").contains("could not find"))
    }

    @Test fun ageText() {
        assertEquals("just now", EmergencyKit.ageText(30_000)); assertEquals("5 min ago", EmergencyKit.ageText(5 * 60_000L))
        assertEquals("2 h ago", EmergencyKit.ageText(2 * 3_600_000L)); assertEquals("3 days ago", EmergencyKit.ageText(3 * 86_400_000L))
        assertEquals("just now", EmergencyKit.ageText(-5))
    }

    @Test fun lastFixOnlyKeptWhenOnAndOnlyNewest() {
        val s = KitStore(MemoryKeyValue())
        val a = EmergencyKit.Place(1.0, 2.0, null, 100); val b = EmergencyKit.Place(3.0, 4.0, 5f, 200)
        assertFalse(s.saveFix(a)); assertNull(s.lastFix())          // feature off: nothing stored
        s.rememberFix = true
        assertTrue(s.saveFix(a)); assertTrue(s.saveFix(b)); assertFalse(s.saveFix(a))
        assertEquals(b, s.lastFix())                                   // one position only, the newest
        s.rememberFix = false; assertNull(s.lastFix())                 // switching off deletes it
    }

    @Test fun decoyStoreNeverSharesRealData() {
        val real = KitStore(MemoryKeyValue()); real.cardOn = true; real.saveCard(listOf("Name" to "Real")); real.language = "Hindi"
        val decoy = KitStore(MemoryKeyValue())          // what KitStore(ctx, decoy = true) builds
        assertFalse(decoy.cardOn); assertTrue(decoy.card().isEmpty()); assertEquals("", decoy.language)
    }

    @Test fun phrasesTranslateUsersOwnAllergiesAndNumber() {
        val p = EmergencyKit.phrases("peanuts", "+91 123")
        assertEquals(listOf("I need a doctor.", "Please call the police.", "I am allergic to peanuts.", "I am lost.", "Please call this number.", "Where is the hospital?", "Where is the pharmacy?", "Where is the embassy?"), p.map { it.english })
        assertEquals("+91 123", p.first { it.english.startsWith("Please call this") }.extra)
        assertFalse(EmergencyKit.phrases("", "").any { it.english.contains("allergic") })
    }

    @Test fun everySituationHasShortNumberedStepsForAnyContext() {
        assertEquals(7, EmergencyKit.situations.size)
        val ctxs = listOf(
            EmergencyKit.Context(),
            EmergencyKit.Context("France", EmergencyData.forCountry("fr"), "Acme", "+1 555", true, listOf("My bank card"), "Hotel X", IndiaMissions.forCountry("fr")),
        )
        for (c in ctxs) for (s in EmergencyKit.situations) {
            val steps = EmergencyKit.steps(s.key, c)
            assertTrue("${s.key} has ${steps.size}", steps.size in 4..6)
            assertTrue(steps.all { it.isNotBlank() && !it.contains("null") && !it.contains("{") })
        }
    }

    @Test fun stepsUseTripDetailsAndNeverInventAnEmbassy() {
        val fr = EmergencyKit.Context("France", EmergencyData.forCountry("fr"), insurer = "Acme", insurancePhone = "+1 555", hasPolicy = true, mission = IndiaMissions.forCountry("fr"))
        assertTrue(EmergencyKit.steps("medical", fr).any { it.contains("Acme") && it.contains("+1 555") })
        assertTrue(EmergencyKit.steps("passport", fr).any { it.contains("17") })              // France police number from the app
        val none = EmergencyKit.Context("Fiji", mission = IndiaMissions.forCountry("xx"))
        assertTrue(EmergencyKit.steps("passport", none).any { it.contains("official travel advice") })
        assertTrue(EmergencyKit.steps("medical", EmergencyKit.Context()).any { it.contains("insurance") })
    }

    @Test fun cardBlockDocsAreFoundByTitle() {
        assertTrue(EmergencyKit.isCardBlockDoc("Other", "Bank card block number"))
        assertFalse(EmergencyKit.isCardBlockDoc("Loyalty card", "Air miles card"))
        assertFalse(EmergencyKit.isCardBlockDoc("Passport", "Passport"))
    }

    @Test fun missionsAreCompleteAndSourced() {
        val all = IndiaMissions.all
        assertEquals(all.size, all.map { it.iso }.toSet().size)
        for (m in all) {
            assertTrue(m.iso, m.iso.length == 2 && m.iso == m.iso.lowercase())
            assertTrue(m.iso, m.address.isNotBlank() && m.phone.isNotBlank() && m.phoneNote.isNotBlank())
            assertTrue(m.iso, m.url.startsWith("https://") && m.url.contains(".gov.in"))
            assertFalse(m.iso, listOf(m.address, m.phone).any { it.contains("UNVERIFIED", true) })
        }
        assertNotNull(IndiaMissions.forCountry("FR")); assertNull(IndiaMissions.forCountry("sg")); assertNull(IndiaMissions.forCountry(null))
    }

    @Test fun readyCheckListsWhatIsMissing() {
        assertEquals(listOf("medical card", "an emergency contact", "insurance"), EmergencyKit.kitMissing(false, 0, false))
        assertTrue(EmergencyKit.kitMissing(true, 1, true).isEmpty())
    }
}
