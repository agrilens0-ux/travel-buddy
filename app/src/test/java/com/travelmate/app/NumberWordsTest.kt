package com.travelmate.app

import com.travelmate.app.logic.NumberWords
import com.travelmate.app.logic.VoiceParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NumberWordsTest {
    private fun r(s: String) = NumberWords.replace(s)

    @Test fun simpleNumbers() {
        assertEquals("5 dollars", r("five dollars")); assertEquals("19", r("nineteen")); assertEquals("30", r("thirty")); assertEquals("25", r("twenty five")); assertEquals("25", r("twenty-five"))
        assertEquals("100", r("a hundred")); assertEquals("100", r("one hundred")); assertEquals("105", r("one hundred and five")); assertEquals("1000", r("a thousand"))
    }

    @Test fun bigNumbers() {
        assertEquals("25000 dong", r("twenty five thousand dong")); assertEquals("1500", r("one thousand five hundred")); assertEquals("2500000", r("two million five hundred thousand"))
        assertEquals("1000000000", r("one billion")); assertEquals("999999", r("nine hundred ninety nine thousand nine hundred ninety nine"))
    }

    @Test fun capitalsAndSentences() {
        assertEquals("Lunch 12 dollars with Raj", r("Lunch Twelve dollars with Raj")); assertEquals("paid 3 for 2 coffees", r("paid three for two coffees")); assertEquals("TAXI 40", r("TAXI FORTY"))
    }

    @Test fun thingsThatAreNotOneNumber() {
        assertEquals("5 5", r("five five")); assertEquals("5 and 10", r("five and ten")); assertEquals("5, 10", r("five, ten")); assertEquals("25 3", r("twenty five three"))
    }

    @Test fun wordsThatAreNotNumbers() {
        assertEquals("a coffee and a tea", r("a coffee and a tea")); assertEquals("and", r("and")); assertEquals("a", r("a")); assertEquals("", r("")); assertEquals("none ones", r("none ones"))
        assertEquals("tennis", r("tennis")); assertEquals("someone", r("someone")); assertEquals("hundreds", r("hundreds"))
    }

    @Test fun bigWordsAfterDigitsAreNotNumbersOfTheirOwn() {
        assertEquals("dinner 2 million dong", r("dinner 2 million dong")); assertEquals("1.5 million", r("1.5 million")); assertEquals("3 thousand baht", r("3 thousand baht")); assertEquals("2 hundred", r("2 hundred"))
        assertEquals("2 million 5000", r("2 million five thousand"))        // digits first, then a separate spoken number
        val d = VoiceParser.parse("dinner 2 million dong with raj and anna", "USD")!!; assertEquals(200_000_000L, d.amountMinor)
    }

    @Test fun existingDigitsAreLeftAlone() { assertEquals("lunch 500 dong 2 people", r("lunch 500 dong 2 people")); assertEquals("12:30 - 1,500.50", r("12:30 - 1,500.50")) }

    @Test fun spokenExpensesInWords() {
        val a = VoiceParser.parse("lunch twenty five thousand dong split with Raj", "USD")!!
        assertEquals(2_500_000L, a.amountMinor); assertEquals("VND", a.currency); assertEquals("Lunch", a.title); assertEquals(listOf("Me", "Raj"), a.people)
        val b = VoiceParser.parse("taxi five dollars", "VND")!!; assertEquals(500L, b.amountMinor); assertEquals("USD", b.currency)
        val c = VoiceParser.parse("one coffee for fifty thousand dong", "USD")!!; assertEquals(5_000_000L, c.amountMinor)          // the price, not the "one"
        val d = VoiceParser.parse("dinner for two cost one hundred and twenty", "USD")!!; assertEquals(12_000L, d.amountMinor)    // no currency word: the larger number
        assertNull(VoiceParser.parse("lunch with Raj", "USD"))
    }

    @Test fun veryLongSpeechIsQuick() {
        val t = System.nanoTime(); val s = "twenty five ".repeat(30_000); r(s); r("one ".repeat(60_000)); r("a ".repeat(60_000)); r("and five ".repeat(30_000))
        assertTrue("took ${(System.nanoTime() - t) / 1_000_000} ms", (System.nanoTime() - t) / 1_000_000 < 3_000)
    }
}
