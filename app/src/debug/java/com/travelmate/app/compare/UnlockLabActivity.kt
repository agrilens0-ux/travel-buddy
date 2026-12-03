package com.travelmate.app.compare

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.travelmate.app.logic.compare.CompareKind
import com.travelmate.app.ui.UnlockDialog
import kotlinx.coroutines.launch
import java.io.File

/**
 * DEBUG BUILDS ONLY. Measurement lab for the one-time unlock: `am start -n .../com.travelmate.app.compare.UnlockLabActivity --es site kayak --es url https://... --es action unlock|read|forget`.
 * unlock = the visible browser (a person passes the check, taps Done), then ONE hidden read; read = ONE hidden read with the kept cookies (the 30 and 60 minute tests).
 * Obeys the same Politeness (3 requests per site per hour, 30 minute pause after a block) as the app. Page text goes to files/unlock_lab/, one line to logcat tag UNLOCKLAB.
 */
class UnlockLabActivity : ComponentActivity() {
    private var showing by mutableStateOf(false)
    private lateinit var site: UnlockSite
    private lateinit var url: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getStringExtra("site") ?: return finish()
        site = UnlockSites.byId(id) ?: return finish()
        url = intent.getStringExtra("url") ?: site.home
        val store = UnlockStore.get(this)
        when (intent.getStringExtra("action") ?: "unlock") {
            "forget" -> { store.forget(id); Log.i("UNLOCKLAB", "$id forgotten"); finish(); return }
            "read" -> { lifecycleScope.launch { hiddenRead("read-only"); finish() }; return }
        }
        showing = true
        setContent {
            if (showing) UnlockDialog(site, url) { captured ->
                showing = false
                Log.i("UNLOCKLAB", "$id DONE captured=$captured cookies=${if (captured) "kept" else "none"}")
                if (captured) SearchManager.ensure(this).polite.liftBlock(site.name)          // same as SearchManager.afterUnlock
                if (captured) lifecycleScope.launch { hiddenRead("after-unlock"); finish() } else finish()
            }
        }
    }

    private suspend fun hiddenRead(tag: String) {
        val mgr = SearchManager.ensure(this)
        val gate = mgr.polite.gate(site.name)
        if (gate !is Politeness.Gate.Open) { Log.i("UNLOCKLAB", "${site.id} $tag SKIPPED by politeness: $gate"); return }
        mgr.polite.noteRequest(site.name)
        val real = UnlockSources.byId(site.id)
        val src = real ?: LiveSource(site.id, site.name, CompareKind.FLIGHTS, false, site.name, 999, scrolls = 0, timeoutMs = 40_000, mb = 5.0, about = "lab")
        val out = SiteReader(applicationContext).read(url, src, 0)
        val text = out.snapshots.maxByOrNull { it.length } ?: ""
        val prices = Regex("(₹|Rs\\.?|INR|US\\$|\\$|€|£)\\s?\\d{1,3}(,\\d{2,3})*").findAll(text).count()
        if (out.end == SiteReader.End.BLOCKED) mgr.polite.noteBlocked(site.name)
        val dir = File(filesDir, "unlock_lab").also { it.mkdirs() }
        val f = File(dir, "${site.id}_${tag}_${System.currentTimeMillis() / 1000}.txt").also { it.writeText("URL: ${out.finalUrl}\n$text") }
        if (real != null) {
            val c = LiveSources.readFlights(real, out.snapshots, listOf("BOM", "Mumbai"), listOf("DEL", "Delhi"))
            Log.i("UNLOCKLAB", "${site.id} $tag PARSED verdict=${c.verdict} rows=${c.rows.size} min=${c.rows.minOfOrNull { it.priceNum }} first=${c.rows.firstOrNull()}")
        }
        Log.i("UNLOCKLAB", "${site.id} $tag end=${out.end} http=${out.http} secs=${"%.1f".format(out.seconds)} chars=${text.length} prices=$prices note=${out.note} unlocked=${UnlockStore.get(this).isUnlocked(site.id)} file=${f.name} title=${text.lineSequence().firstOrNull()?.take(80)}")
    }
}
