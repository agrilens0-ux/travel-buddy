package com.travelmate.app

import com.travelmate.app.logic.BackupNudge
import com.travelmate.app.logic.FollowGuard
import com.travelmate.app.logic.LatLon
import com.travelmate.app.logic.StillWatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NudgeAndGuardTest {
    // ---------- backup reminder ----------
    @Test fun nothingToSaveMeansNoReminder() { assertFalse(BackupNudge.due(false, 0, null, null, 100)); assertFalse(BackupNudge.due(false, 0, 0, null, 100)) }

    @Test fun aNewInstallIsLeftAloneForAWeek() {
        assertFalse(BackupNudge.due(true, 100, null, null, 100)); assertFalse(BackupNudge.due(true, 100, null, null, 106)); assertTrue(BackupNudge.due(true, 100, null, null, 107))
    }

    @Test fun anOldBackupIsStaleAfterTwoWeeks() {
        assertFalse(BackupNudge.due(true, 0, 90, null, 103)); assertTrue(BackupNudge.due(true, 0, 90, null, 104)); assertTrue(BackupNudge.due(true, 0, 90, null, 400))
    }

    @Test fun neverMoreThanOncePerWeek() {
        assertFalse(BackupNudge.due(true, 0, null, 200, 206)); assertTrue(BackupNudge.due(true, 0, null, 200, 207))
        assertFalse(BackupNudge.due(true, 0, 10, 300, 306)); assertTrue(BackupNudge.due(true, 0, 10, 300, 307))
    }

    @Test fun aFreshBackupSilencesIt() { assertFalse(BackupNudge.due(true, 0, 99, null, 100)); assertFalse(BackupNudge.due(true, 0, 100, 50, 100)) }

    @Test fun theMessageSaysHowOldAndNeverWhatIsStored() {
        assertTrue(BackupNudge.message(null).contains("not made a backup")); assertTrue(BackupNudge.message(21).contains("21 days"))
        for (m in listOf(BackupNudge.message(null), BackupNudge.message(5))) assertFalse(listOf("passport", "expense", "password", "client").any { m.lowercase().contains(it) })
    }

    // ---------- follow me: standing still ----------
    private val here = LatLon(10.0, 10.0)
    private val min = 60_000L

    @Test fun noPositionYetIsNotStill() { val w = StillWatch(); assertFalse(w.isStill(0)); assertFalse(w.isStill(100 * min)) }

    @Test fun stoppedForTenMinutesIsStill() {
        val w = StillWatch(); w.update(here, 0)
        assertFalse(w.isStill(9 * min)); assertTrue(w.isStill(10 * min))
    }

    @Test fun smallDriftWhileStandingStillCounts() {
        val w = StillWatch(); w.update(here, 0)
        w.update(LatLon(10.0001, 10.0), 3 * min)          // about 11 m: GPS wobble
        w.update(LatLon(10.0, 10.0001), 6 * min)
        assertTrue(w.isStill(10 * min))
    }

    @Test fun walkingRestartsTheClock() {
        val w = StillWatch(); w.update(here, 0)
        w.update(LatLon(10.001, 10.0), 8 * min)           // about 111 m away: you moved
        assertFalse(w.isStill(12 * min)); assertTrue(w.isStill(18 * min))
    }

    @Test fun noNewPositionsAtAllStillCountsAsStill() {
        // a phone that is not moving often sends nothing: the timer, not a new position, must notice
        val w = StillWatch(); w.update(here, 0); assertTrue(w.isStill(30 * min))
    }

    @Test fun resetForgetsEverything() { val w = StillWatch(); w.update(here, 0); w.reset(); assertFalse(w.isStill(60 * min)) }

    // ---------- follow me: battery ----------
    @Test fun batteryDecisions() {
        assertEquals(FollowGuard.Battery.OK, FollowGuard.battery(80, false)); assertEquals(FollowGuard.Battery.OK, FollowGuard.battery(16, false))
        assertEquals(FollowGuard.Battery.SAVE, FollowGuard.battery(15, false)); assertEquals(FollowGuard.Battery.SAVE, FollowGuard.battery(6, false))
        assertEquals(FollowGuard.Battery.STOP, FollowGuard.battery(5, false)); assertEquals(FollowGuard.Battery.STOP, FollowGuard.battery(1, false))
        assertEquals("charging is always fine", FollowGuard.Battery.OK, FollowGuard.battery(2, true))
        assertEquals("unknown level is fine", FollowGuard.Battery.OK, FollowGuard.battery(null, false)); assertEquals(FollowGuard.Battery.OK, FollowGuard.battery(-1, false))
    }
}
