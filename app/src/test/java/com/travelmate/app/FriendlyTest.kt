package com.travelmate.app

import com.travelmate.app.logic.Friendly
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.UnknownHostException

class FriendlyTest {
    @Test fun offlineIsRecognisedThroughCauses() {
        assertTrue(Friendly.isOffline(UnknownHostException("Unable to resolve host x")))
        assertTrue(Friendly.isOffline(RuntimeException("wrapped", UnknownHostException("x"))))
        assertFalse(Friendly.isOffline(IllegalStateException("bad")))
    }

    @Test fun offlineMessageIsPlainAndNeverBlamesTheUser() {
        val s = Friendly.why(UnknownHostException("Unable to resolve host api.x.com"), "the download")
        assertTrue(s.startsWith("There is no internet"))
        assertFalse(s.contains("resolve"))
    }

    @Test fun missingModuleGetsPlainWording() {
        val s = Friendly.why(RuntimeException("Waiting for the text optional module to be downloaded. Please wait."))
        assertFalse(s.contains("optional module"))
        assertTrue(s.contains("Connect to the internet once"))
    }

    @Test fun codeLikeMessagesAreHidden() {
        assertTrue(Friendly.why(java.io.IOException("java.io.IOException: boom"), "saving").startsWith("Something went wrong"))
        assertTrue(Friendly.why(null).startsWith("Something went wrong"))
        assertTrue(Friendly.why(RuntimeException("Disk is full")) == "Disk is full")
    }
}
