package com.travelmate.app

import com.travelmate.app.logic.PhrasebookData
import com.travelmate.app.logic.Splitter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Found by the demo run: yen amounts with cents, and phrases the offline translator hands back unchanged. */
class DemoFindingsTest {
    @Test fun yenWithCentsIsRefusedWithAClearSentence() {
        assertNotNull(Splitter.noCentsMessage("12.50", "JPY"))
        assertNotNull(Splitter.noCentsMessage("0.01", "jpy"))
        assertEquals("JPY has no cents. Use a whole number, like 12.", Splitter.noCentsMessage("12.5", "JPY"))
        assertNotNull(Splitter.noCentsMessage("1200,75", "KRW"))
    }

    @Test fun wholeYenAndOrdinaryCurrenciesAreFine() {
        assertNull(Splitter.noCentsMessage("1500", "JPY"))
        assertNull(Splitter.noCentsMessage("1500.00", "JPY"))
        assertNull(Splitter.noCentsMessage("12.50", "USD"))
        assertNull(Splitter.noCentsMessage("12.505", "EUR"))          // three decimals have their own message
        assertNull(Splitter.noCentsMessage("12.50", "XXX"))           // unknown code: not this check's business
    }

    @Test fun anUnchangedPhraseIsNotShownAsATranslation() {
        assertTrue(PhrasebookData.looksUntranslated("Please speak slowly", "Please speak slowly"))
        assertTrue(PhrasebookData.looksUntranslated("Please speak slowly", "please speak slowly."))
        assertFalse(PhrasebookData.looksUntranslated("Please speak slowly", "ゆっくり話してください"))
        assertFalse("one word can really be the same", PhrasebookData.looksUntranslated("Taxi", "Taxi"))
    }
}
