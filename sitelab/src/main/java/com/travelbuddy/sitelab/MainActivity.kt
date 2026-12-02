package com.travelbuddy.sitelab

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.util.Locale

/** Thin demo UI: Home (choose + run), Search (live table), Other (options, share, log). It only observes SearchManager. */
class MainActivity : Activity() {
    private val ui = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var tabs: List<View>
    private lateinit var table: TextView
    private lateinit var status: TextView
    private lateinit var logView: TextView
    private lateinit var runBtn: Button
    private lateinit var cancelBtn: Button
    private var tab = 0

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun text(s: String, size: Float = 14f, bold: Boolean = false) = TextView(this).apply {
        this.text = s; setTextSize(TypedValue.COMPLEX_UNIT_SP, size); if (bold) setTypeface(null, Typeface.BOLD)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tab = savedInstanceState?.getInt("tab") ?: 0
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)

        val content = FrameLayout(this)
        tabs = listOf(buildHome(), buildSearch(), buildOther())
        tabs.forEach { content.addView(it, ViewGroup.LayoutParams(-1, -1)) }
        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Home", "Search", "Other").forEachIndexed { i, n ->
            bar.addView(Button(this).apply { text = n; setOnClickListener { select(i) } }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(28), dp(8), dp(4))
            addView(content, LinearLayout.LayoutParams(-1, 0, 1f)); addView(bar, LinearLayout.LayoutParams(-1, -2))
        }
        setContentView(root)
        select(tab)

        ui.launch { SearchManager.state.collect { render() } }
        ui.launch { while (true) { delay(1000); render() } }     // live seconds on the running rows
        handleAutoStart(intent)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); handleAutoStart(intent) }

    /** adb helper: am start -n com.travelbuddy.sitelab/.MainActivity --es token 1 --es kinds flights --es set quick ... */
    private fun handleAutoStart(i: Intent?) {
        val token = i?.getStringExtra("token") ?: return
        if (token == autoToken) return
        autoToken = token
        i.getStringExtra("soak")?.let { SearchManager.startSoak(it.toInt(), i.getStringExtra("keepalive") == "1"); return }
        val kinds = when (i.getStringExtra("kinds")) { "flights" -> setOf(Kind.FLIGHTS); "hotels" -> setOf(Kind.HOTELS); else -> setOf(Kind.FLIGHTS, Kind.HOTELS) }
        val only = i.getStringExtra("only")?.split(",")?.filter { it.isNotBlank() }?.toSet() ?: emptySet()
        SearchManager.config = SurveyConfig(kinds, i.getStringExtra("set") ?: "standard", i.getStringExtra("cycles")?.toInt() ?: 1,
            i.getStringExtra("gap")?.toInt() ?: 60, i.getStringExtra("workers")?.toInt() ?: 2, i.getStringExtra("keepalive") == "1", only)
        SearchManager.start()
        if (i.getStringExtra("tab") != null) select(i.getStringExtra("tab")!!.toInt())
    }

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putInt("tab", tab) }
    override fun onDestroy() { ui.cancel(); super.onDestroy() }       // only the screen's own coroutines; the search is not touched

    private fun select(i: Int) { tab = i; tabs.forEachIndexed { n, v -> v.visibility = if (n == i) View.VISIBLE else View.GONE } }

    private fun scroll(inner: View) = ScrollView(this).apply { addView(inner) }

    private fun buildHome(): View {
        val c = SearchManager.config
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(8), dp(8), dp(8)) }
        col.addView(text("Site Lab: can the app read prices?", 20f, true))
        col.addView(text("Tests which flight and hotel sites show readable prices in a hidden browser on this phone. India routes, rupees. Nothing is bought or logged in. Each site is opened at most 3 times an hour; a site that blocks us is left alone.", 13f))

        fun radios(title: String, options: List<String>, selected: Int, onPick: (Int) -> Unit) {
            col.addView(text(title, 14f, true).apply { setPadding(0, dp(10), 0, 0) })
            val g = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
            options.forEachIndexed { i, o -> g.addView(RadioButton(this).apply { text = o; id = 1000 + i; isChecked = i == selected }) }
            g.setOnCheckedChangeListener { _, id -> onPick(id - 1000) }
            col.addView(g)
        }
        radios("What to test", listOf("Flights", "Hotels", "Both"), when (c.kinds.size) { 2 -> 2; else -> if (Kind.FLIGHTS in c.kinds) 0 else 1 }) {
            SearchManager.config = SearchManager.config.copy(kinds = when (it) { 0 -> setOf(Kind.FLIGHTS); 1 -> setOf(Kind.HOTELS); else -> setOf(Kind.FLIGHTS, Kind.HOTELS) })
        }
        radios("Routes / places", listOf("Quick (1)", "Standard (2)", "All (5)"), listOf("quick", "standard", "all").indexOf(c.setName)) {
            SearchManager.config = SearchManager.config.copy(setName = listOf("quick", "standard", "all")[it])
        }
        col.addView(text("Flights: BOM-DEL, DEL-DXB, DEL-GOI (return), DEL-BLR, BLR-HYD, 14-21 days ahead. Hotels: Goa, Dubai, Mumbai, Jaipur, Delhi, 3 nights, 2 adults.", 12f))
        radios("Sites at once", listOf("1", "2", "3 (test only)"), c.concurrency - 1) { SearchManager.config = SearchManager.config.copy(concurrency = it + 1) }

        runBtn = Button(this).apply { text = "Run survey"; setOnClickListener { SearchManager.start(); select(1) } }
        cancelBtn = Button(this).apply { text = "Stop"; setOnClickListener { SearchManager.cancel() } }
        col.addView(runBtn); col.addView(cancelBtn)
        status = text("", 13f)
        col.addView(status)
        return scroll(col)
    }

    private fun buildSearch(): View {
        table = TextView(this).apply { typeface = Typeface.MONOSPACE; setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f); setTextIsSelectable(true) }
        return scroll(table)
    }

    private fun buildOther(): View {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(8), dp(8), dp(8)) }
        col.addView(text("Other", 20f, true))
        col.addView(CheckBox(this).apply {
            text = "Keep search alive in the background (foreground service + notification)"
            isChecked = SearchManager.config.keepAliveService
            setOnCheckedChangeListener { _, b -> SearchManager.config = SearchManager.config.copy(keepAliveService = b) }
        })
        col.addView(Button(this).apply { text = "Share results"; setOnClickListener { share() } })
        col.addView(text("Sends a text summary and a JSON file with every run (what each site showed). No personal data is included.", 12f))
        logView = text("", 10f).apply { typeface = Typeface.MONOSPACE }
        col.addView(logView)
        return scroll(col)
    }

    private fun render() {
        val s = SearchManager.state.value
        val done = s.rows.count { it.state != PageState.QUEUED && it.state != PageState.RUNNING }
        val running = s.rows.count { it.state == PageState.RUNNING }
        status.text = "${s.message}\nCycle ${s.cycle}/${s.cycles}   done $done of ${s.rows.size}   running $running\n${s.configText}"
        runBtn.isEnabled = !s.running; cancelBtn.isEnabled = s.running
        val sb = StringBuilder()
        sb.append("${s.message}  [$done/${s.rows.size}]\n")
        sb.append(String.format(Locale.US, "%-15s %-9s %-5s %4s %3s %7s %s\n", "site", "route", "state", "sec", "n", "min", "note"))
        val now = System.currentTimeMillis()
        for (r in s.rows) {
            val sec = if (r.state == PageState.RUNNING) (now - r.startedAtMs) / 1000.0 else r.seconds
            sb.append(String.format(Locale.US, "%-15s %-9s %-5s %4.0f %3d %7s %s\n", r.site.take(15), r.target.take(9), r.state.short, sec, r.prices,
                if (r.prices > 0) r.minPrice.toString() else "-", r.note.take(24)))
        }
        table.text = sb.toString()
        logView.text = s.log.takeLast(40).joinToString("\n")
    }

    private fun share() {
        val (j, t) = SearchManager.save()
        val uris = arrayListOf(FileProvider.getUriForFile(this, "com.travelbuddy.sitelab.files", t), FileProvider.getUriForFile(this, "com.travelbuddy.sitelab.files", j))
        val i = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Site Lab results")
            putExtra(Intent.EXTRA_TEXT, SearchManager.toText().take(20_000))
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(i, "Share results"))
    }

    companion object { private var autoToken: String? = null }
}
