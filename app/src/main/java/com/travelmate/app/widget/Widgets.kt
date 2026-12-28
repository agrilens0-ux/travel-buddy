package com.travelmate.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.travelmate.app.MainActivity
import com.travelmate.app.R
import com.travelmate.app.logic.CurrencyLogic
import com.travelmate.app.logic.RateTrend
import com.travelmate.app.money.RateStore

/** Opens the app on a given screen. The app still asks you to unlock first, so a widget never shows private data. */
private fun open(ctx: Context, group: String, sub: String, code: Int): PendingIntent =
    PendingIntent.getActivity(
        ctx, code, Intent(ctx, MainActivity::class.java).setAction("com.travelmate.app.OPEN").putExtra("tm_group", group).putExtra("tm_sub", sub).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

/** One tap to "Take me back to my hotel". It shows no hotel name or position, only a button. */
class BackWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id ->
            val v = RemoteViews(context.packageName, R.layout.widget_back)
            v.setOnClickPendingIntent(R.id.widget_root, open(context, "Trip", "Back", 1))
            manager.updateAppWidget(id, v)
        }
    }
}

/** Four buttons: SOS, Plan, Show this to a local, Compass. It shows no private data; each button opens the app (after the lock screen) on that page. */
class QuickWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id ->
            val v = RemoteViews(context.packageName, R.layout.widget_quick)
            v.setOnClickPendingIntent(R.id.q_sos, open(context, "More", "SOS", 11))
            v.setOnClickPendingIntent(R.id.q_plan, open(context, "Trip", "Plan", 12))
            v.setOnClickPendingIntent(R.id.q_show, open(context, "More", "ShowLocal", 13))
            v.setOnClickPendingIntent(R.id.q_compass, open(context, "More", "Compass", 14))
            manager.updateAppWidget(id, v)
        }
    }
}

/** Your first saved currency pair (or home/local if none is saved), from the rates already on the phone. Nothing is downloaded by the widget. */
class CurrencyWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val store = RateStore(context)
        val rates = store.rates()
        val pair = store.favourites.firstOrNull()
        val (line, note) = describe(pair?.from, pair?.to, rates, store.ageDays())
        ids.forEach { id ->
            val v = RemoteViews(context.packageName, R.layout.widget_currency)
            v.setTextViewText(R.id.widget_rate, line); v.setTextViewText(R.id.widget_note, note)
            v.setOnClickPendingIntent(R.id.widget_root, open(context, "More", "Currency", 2))
            manager.updateAppWidget(id, v)
        }
    }

    companion object {
        fun describe(from: String?, to: String?, rates: Map<String, Double>, ageDays: Long?) = RateTrend.widgetLines(from, to, rates, ageDays)

        /** Asks every placed currency widget to redraw (after new rates arrive). */
        fun refreshAll(context: Context) {
            val m = AppWidgetManager.getInstance(context)
            val ids = m.getAppWidgetIds(android.content.ComponentName(context, CurrencyWidget::class.java))
            if (ids.isNotEmpty()) context.sendBroadcast(Intent(context, CurrencyWidget::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE).putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids))
        }
    }
}
