package com.travelmate.app

import com.travelmate.app.logic.HomeCards
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeBudgetTest {
    @Test fun headingBudgetWinsOverTheOldTripBudget() {
        assertEquals(500.0, HomeCards.effectiveBudget(500.0, 1000.0), 0.0)
    }

    @Test fun fallsBackToTheOldBudgetOnlyWhenNoHeadingBudget() {
        assertEquals(1000.0, HomeCards.effectiveBudget(null, 1000.0), 0.0)
        assertEquals(1000.0, HomeCards.effectiveBudget(0.0, 1000.0), 0.0)
        assertEquals(0.0, HomeCards.effectiveBudget(null, 0.0), 0.0)
        assertEquals(0.0, HomeCards.effectiveBudget(null, Double.NaN), 0.0)
    }
}
