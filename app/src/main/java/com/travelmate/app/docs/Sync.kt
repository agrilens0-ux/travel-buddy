package com.travelmate.app.docs

import android.content.Context
import android.net.TrafficStats
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.travelmate.app.money.RateStore
import java.util.concurrent.TimeUnit

/** One switch that keeps internet use low: background updates wait for Wi-Fi (or any connection that is not billed by the megabyte). */
object DataSaver {
    private const val PREFS = "tm_prefs"
    fun on(ctx: Context): Boolean = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("data_saver", true)
    fun set(ctx: Context, v: Boolean) { ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("data_saver", v).apply(); Sync.schedule(ctx) }

    /** Everything this app has sent and received since the phone last restarted, in bytes. -1 if the phone does not report it. */
    fun bytesSinceBoot(ctx: Context): Long {
        val uid = ctx.applicationInfo.uid
        val rx = TrafficStats.getUidRxBytes(uid); val tx = TrafficStats.getUidTxBytes(uid)
        return if (rx == TrafficStats.UNSUPPORTED.toLong() || tx == TrafficStats.UNSUPPORTED.toLong()) -1L else rx + tx
    }
}

/**
 * Keeps exchange rates fresh in the background so they are ready when you have no signal. It asks at most once a day,
 * only when connected, and with Data saver on only on Wi-Fi. The request is a tiny public rate table.
 */
object Sync {
    fun schedule(ctx: Context) {
        val type = if (DataSaver.on(ctx)) NetworkType.UNMETERED else NetworkType.CONNECTED
        WorkManager.getInstance(ctx.applicationContext).enqueueUniquePeriodicWork(
            "daily_sync", ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.DAYS).setConstraints(Constraints.Builder().setRequiredNetworkType(type).setRequiresBatteryNotLow(true).build()).build(),
        )
    }
}

class SyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = try { RateStore(applicationContext).refresh(); Result.success() } catch (e: Exception) { Result.retry() }
}
