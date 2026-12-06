package com.travelmate.app.docs

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.travelmate.app.data.AppDb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * After the phone restarts, or after the app is updated, re-creates every upcoming reminder. The scheduler normally keeps
 * them across a restart, but on some phones the list is lost (battery managers, restores, a restart right after adding one),
 * and a missed meeting reminder is the one failure a traveller cannot afford. Reads only the plan titles' ids and times.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val app = context.applicationContext
        runCatching { KitNotifier.refresh(app) }          // the lock-screen emergency card notification comes back after a restart (only when it is switched on)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDb.get(app)
                EventReminders.rescheduleAll(app, db.events(), db.events().all().first())
                ExpiryNotifier.schedule(app)
                Sync.schedule(app)
                CheckIn.reschedule(app)
            } catch (_: Throwable) {
                // a damaged database is handled when the app is opened; nothing to do here
            } finally { pending.finish() }
        }
    }
}
