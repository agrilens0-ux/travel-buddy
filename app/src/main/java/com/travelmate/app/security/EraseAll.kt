package com.travelmate.app.security

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebStorage
import com.travelmate.app.data.AppDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The manual "Erase all data" button (Menu > Safety and backup). The rules are plain functions so they can be unit tested;
 * the erasing itself is [AppDb.wipeReal] (one list of what goes: data/WipeList.kt), plus what a manual erase adds:
 * the PIN and duress PIN, the welcome flag (so the app starts at first-run onboarding) and the travel sites' browser cookies.
 */
object EraseAll {
    const val WORD = "ERASE"

    /** The typed word counts when it is ERASE, ignoring capitals and spaces around it. Nothing else (no partial word) is accepted. */
    fun confirmed(typed: String): Boolean = typed.trim().equals(WORD, ignoreCase = true)

    /** The button exists only in the real session. The decoy shows no such button, so it can never erase real data. */
    fun available(decoy: Boolean): Boolean = !decoy

    /** Erases everything, off the main thread. Call [restart] afterwards. */
    suspend fun run(ctx: Context, pins: PinStore) {
        val app = ctx.applicationContext
        withContext(Dispatchers.Main) {
            runCatching { CookieManager.getInstance().removeAllCookies(null); CookieManager.getInstance().flush(); WebStorage.getInstance().deleteAllData() }
        }
        withContext(Dispatchers.IO) {
            AppDb.wipeReal(app)          // database, keys, documents, receipts, AI key, every settings file and folder on the wipe list, live search cancelled and forgotten
            pins.removeMain()            // a fresh start: no PIN (the duress PIN goes with it)
            app.getSharedPreferences("tm_welcome", Context.MODE_PRIVATE).edit().clear().commit()      // first-run onboarding shows again
        }
    }

    /** Closes the app and starts it again in a new process, so nothing old stays in memory (a helper in its own process does the relaunch). */
    fun restart(activity: Activity) {
        activity.startActivity(Intent(activity, RestartActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
        Handler(Looper.getMainLooper()).postDelayed({ android.os.Process.killProcess(android.os.Process.myPid()) }, 500)
    }
}

/** Runs in the ":restart" process: waits until the main process is gone, then opens the app fresh and closes itself. */
class RestartActivity : Activity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        Handler(Looper.getMainLooper()).postDelayed({
            packageManager.getLaunchIntentForPackage(packageName)?.let {
                startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            }
            finish()
        }, 1200)
    }
}
