package com.travelmate.app

import com.travelmate.app.logic.Assistant
import com.travelmate.app.logic.AssistantContext
import com.travelmate.app.logic.Intent
import com.travelmate.app.logic.StorageLogic
import com.travelmate.app.logic.Target
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class AssistantBatchATest {
    @Test fun newIntentsAreRecognised() {
        assertEquals(Intent.TAXI, Assistant.classify("show the driver where my hotel is"))
        assertEquals(Intent.PACKING, Assistant.classify("What should I pack for Vietnam?"))
        assertEquals(Intent.PACKING, Assistant.classify("checklist before leaving home"))
        assertEquals(Intent.TRAVELS, Assistant.classify("how many schengen days do I have"))
        assertEquals("existing intents still win", Intent.LOST_PASSPORT, Assistant.classify("I lost my passport"))
        assertEquals(Intent.NEARBY, Assistant.classify("find a restaurant near me"))
    }

    @Test fun repliesOfferTheRightScreens() {
        val c = AssistantContext()
        assertEquals(Target.TAXI, Assistant.reply(Intent.TAXI, "", c)!!.actions.first().target)
        assertEquals(Target.PACKING, Assistant.reply(Intent.PACKING, "", c)!!.actions.first().target)
        assertNotNull(Assistant.reply(Intent.TRAVELS, "", c)); assertEquals(Target.TRAVELS, Assistant.reply(Intent.TRAVELS, "", c)!!.actions.first().target)
    }

    @Test fun safetyCopiesGetTheirOwnStorageBucket() {
        assertEquals(StorageLogic.Bucket.SNAPSHOTS, StorageLogic.classify("/data/user/0/app/files/snapshots/snap-1.tmb"))
    }
}
