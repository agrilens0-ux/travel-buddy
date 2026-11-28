package com.travelmate.app

import com.travelmate.app.data.DocumentItem
import com.travelmate.app.logic.DocTrash
import org.junit.Assert.assertEquals
import org.junit.Test

class DocTrashTest {
    private val day = 86_400_000L

    @Test fun thirtyDaysThenGone() {
        val now = 100 * day
        assertEquals(70 * day, DocTrash.cutoff(now))
        assertEquals(30, DocTrash.daysLeft(now, now)); assertEquals(20, DocTrash.daysLeft(now - 10 * day, now))
        assertEquals(0, DocTrash.daysLeft(now - 45 * day, now))
    }

    @Test fun visasSortBySoonestWithUndatedLast() {
        fun d(t: String, type: String, e: Long?) = DocumentItem(title = t, type = type, number = "", holder = "", expiryDay = e, notes = "", photoFile = "")
        val l = DocTrash.visas(listOf(d("c", "Visa", null), d("a", "Visa", 50), d("p", "Passport", 1), d("b", "Visa", 10)))
        assertEquals(listOf("b", "a", "c"), l.map { it.title })
    }
}
