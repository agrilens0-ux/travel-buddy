package com.travelmate.app

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Process
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.travelmate.app.logic.RateTrend
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Both home-screen widgets are registered with the system, and their layouts draw with the texts they are given. */
@RunWith(AndroidJUnit4::class)
class WidgetDeviceTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test fun bothWidgetsAreRegistered() {
        val m = AppWidgetManager.getInstance(ctx)
        val mine = m.getInstalledProvidersForPackage(ctx.packageName, Process.myUserHandle()).map { it.provider.className }
        assertTrue(mine.toString(), mine.contains("com.travelmate.app.widget.BackWidget"))
        assertTrue(mine.toString(), mine.contains("com.travelmate.app.widget.CurrencyWidget"))
    }

    @Test fun layoutsInflateAndShowText() {
        val host = FrameLayout(InstrumentationRegistry.getInstrumentation().targetContext)
        val back = RemoteViews(ctx.packageName, R.layout.widget_back).apply(ctx, host)
        assertTrue(back.findViewById<android.view.View>(R.id.widget_root) != null)
        val (line, note) = RateTrend.widgetLines("EUR", "USD", mapOf("USD" to 1.0, "EUR" to 0.9), 0)
        val rv = RemoteViews(ctx.packageName, R.layout.widget_currency).apply { setTextViewText(R.id.widget_rate, line); setTextViewText(R.id.widget_note, note) }
        val v = rv.apply(ctx, host)
        assertEquals("1.00 EUR = 1.11 USD", v.findViewById<TextView>(R.id.widget_rate).text.toString())
        assertEquals("Rates up to date", v.findViewById<TextView>(R.id.widget_note).text.toString())
    }
}
