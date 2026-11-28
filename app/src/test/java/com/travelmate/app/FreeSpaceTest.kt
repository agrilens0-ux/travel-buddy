package com.travelmate.app

import com.travelmate.app.logic.FreeSpace
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreeSpaceTest {
    private val mb = 1024L * 1024
    @Test fun needsRoomPlusMargin() {
        assertTrue(FreeSpace.enough(200 * mb, 100 * mb))
        assertFalse(FreeSpace.enough(120 * mb, 100 * mb))           // 20 MB spare is below the 50 MB safety margin
        assertTrue(FreeSpace.enough(150 * mb, 100 * mb))
        assertFalse(FreeSpace.enough(0, 1))
        assertFalse(FreeSpace.enough(-5, 0))
    }
    @Test fun mbNeverNegative() { assertTrue(FreeSpace.mb(-1) == 0L); assertTrue(FreeSpace.mb(5 * mb) == 5L) }
}
