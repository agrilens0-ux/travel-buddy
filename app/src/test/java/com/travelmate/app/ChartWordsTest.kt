package com.travelmate.app

import com.travelmate.app.logic.ChartData
import java.time.LocalDate
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartWordsTest {
    @Test fun describesTheBusiestDayAndTotal() {
        val d = LocalDate.of(2026, 3, 1)
        val s = ChartData.describeDays(listOf(d to 10.0, d.plusDays(1) to 30.0, d.plusDays(2) to 0.0), "USD")
        assertTrue(s, s.contains("last 3 days") && s.contains("Total 40.00 USD") && s.contains("Busiest day 2 Mar"))
    }

    @Test fun emptyChartSaysSo() {
        assertTrue(ChartData.describeDays(listOf(LocalDate.of(2026, 3, 1) to 0.0), "USD").contains("No spending"))
        assertTrue(ChartData.describeDays(emptyList(), "USD").contains("No spending"))
    }
}
