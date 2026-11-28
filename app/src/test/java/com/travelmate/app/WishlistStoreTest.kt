package com.travelmate.app

import com.travelmate.app.data.MemoryWishlistStorage
import com.travelmate.app.data.WishlistStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WishlistStoreTest {
    @Test fun addRemoveToggleContainsList() {
        val s = WishlistStore(MemoryWishlistStorage())
        assertTrue(s.list().isEmpty())
        assertTrue(s.add("paris")); assertTrue(s.add("kyoto")); assertTrue(s.add("bali"))
        assertFalse(s.add("paris")); assertFalse(s.add("  "))
        assertEquals(listOf("paris", "kyoto", "bali"), s.list()); assertEquals(3, s.size)
        assertTrue(s.contains("kyoto")); assertFalse(s.contains("rome"))
        assertTrue(s.remove("kyoto")); assertFalse(s.remove("kyoto"))
        assertEquals(listOf("paris", "bali"), s.list())
        assertFalse(s.toggle("paris")); assertTrue(s.toggle("paris"))      // off then on again: now last
        assertEquals(listOf("bali", "paris"), s.list())
    }

    @Test fun savesAndReloadsInOrder() {
        val mem = MemoryWishlistStorage()
        WishlistStore(mem).apply { add("b"); add("a"); add("c"); remove("a") }
        assertEquals(listOf("b", "c"), WishlistStore(mem).list())
    }

    @Test fun ignoresUnknownIdsAndGarbageOnLoad() {
        val known = setOf("paris", "kyoto")
        val s = WishlistStore(MemoryWishlistStorage("""["paris","gone","kyoto","paris",5,""]"""), known)
        assertEquals(listOf("paris", "kyoto", "5").filter { it in known }, s.list())
        assertFalse(s.add("gone"))
        assertEquals(emptyList<String>(), WishlistStore(MemoryWishlistStorage("not json")).list())
        assertEquals(emptyList<String>(), WishlistStore(MemoryWishlistStorage(null)).list())
    }
}
