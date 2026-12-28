package com.travelmate.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.travelmate.app.MainActivity
import com.travelmate.app.R
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.PlanExtraStore
import com.travelmate.app.logic.PlanLogic
import com.travelmate.app.logic.PlanStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import java.util.TimeZone

/** The one switch for the "Next plan" widget. OFF by default: anyone who can see the home screen could otherwise read your plans. */
object WidgetPrefs {
    private const val PREFS = "tm_widget"          // a setting with no personal data: kept on "erase all data" (see WipeList.keptPrefs)
    fun showPlan(ctx: Context): Boolean = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("show_plan", false)
    fun setShowPlan(ctx: Context, on: Boolean) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("show_plan", on).apply()
        NextPlanWidget.refreshAll(ctx)
    }
}

/**
 * The next plan item (title and time) on the home screen. Only when the owner switched it on in Settings; otherwise it shows a plain
 * "Open Travel Buddy" line and no plan data. Reads the plan on the phone only; nothing is downloaded.
 */
class NextPlanWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            val (title, detail) = runCatching { lines(app) }.getOrDefault("Next plan" to "Open Travel Buddy")
            ids.forEach { id ->
                val v = RemoteViews(app.packageName, R.layout.widget_next)
                v.setTextViewText(R.id.n_title, title); v.setTextViewText(R.id.n_detail, detail)
                v.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(
                    app, 21, Intent(app, MainActivity::class.java).setAction("com.travelmate.app.OPEN").putExtra("tm_group", "Trip").putExtra("tm_sub", "Plan").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                manager.updateAppWidget(id, v)
            }
            pending.finish()
        }
    }

    private suspend fun lines(ctx: Context): Pair<String, String> {
        if (!WidgetPrefs.showPlan(ctx)) return "Next plan" to "Tap to open. Switch on details in Settings."
        val now = System.currentTimeMillis()
        val events = AppDb.get(ctx).events().all().first()
        val extras = PlanExtraStore(ctx).all()
        val next = PlanLogic.expand(events, { extras[it] ?: com.travelmate.app.logic.PlanExtra() }, now - 60 * 60_000L, now + 30L * 86_400_000L)
            .firstOrNull { PlanLogic.statusOf(it, now) == PlanStatus.UPCOMING && (it.startMillis >= now || PlanLogic.isNow(it, now)) }
            ?: return "Next plan" to "Nothing coming up"
        val zone = next.extra.zone
        val sameDay = java.time.Instant.ofEpochMilli(next.startMillis).atZone(zone).toLocalDate() == java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val time = DateFormat.getTimeInstance(DateFormat.SHORT).also { it.timeZone = TimeZone.getTimeZone(zone) }.format(Date(next.startMillis))
        val day = if (sameDay) "Today" else DateFormat.getDateInstance(DateFormat.MEDIUM).also { it.timeZone = TimeZone.getTimeZone(zone) }.format(Date(next.startMillis))
        return next.event.title to (if (PlanLogic.isNow(next, now)) "On now" else "$day, $time")
    }

    companion object {
        /** Asks every placed Next plan widget to redraw (the switch changed, or the app was left after editing the plan). */
        fun refreshAll(ctx: Context) {
            val m = AppWidgetManager.getInstance(ctx)
            val ids = m.getAppWidgetIds(ComponentName(ctx, NextPlanWidget::class.java))
            if (ids.isNotEmpty()) ctx.sendBroadcast(Intent(ctx, NextPlanWidget::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
        }
    }
}
