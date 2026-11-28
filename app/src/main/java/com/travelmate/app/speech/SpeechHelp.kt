package com.travelmate.app.speech

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/** One clear action when the phone's speech service cannot help: open the settings where it is fixed. */
object SpeechHelp {
    private const val GOOGLE_APP = "com.google.android.googlequicksearchbox"

    /** Opens the phone's voice input settings; if the phone has none, the Google app's page. Returns a message if nothing could open. */
    fun openSettings(ctx: Context): String? {
        val tries = listOf(
            Intent(Settings.ACTION_VOICE_INPUT_SETTINGS),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$GOOGLE_APP")),
            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$GOOGLE_APP")),
            Intent(Settings.ACTION_SETTINGS),
        )
        for (i in tries) {
            try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return null }
            catch (_: ActivityNotFoundException) { }
            catch (_: SecurityException) { }
        }
        return "Could not open the settings. Open the Google app yourself and update it."
    }
}
