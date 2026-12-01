package com.travelmate.app.ui

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import java.io.File

/** Draws trip-sheet sections onto A4 pages with Android's own PDF writer. Plain text, no network, nothing leaves the phone until you share it. */
object TripPdf {
    fun write(file: File, title: String, sections: List<com.travelmate.app.logic.TripSheet.Section>) {
        val doc = android.graphics.pdf.PdfDocument()
        val w = 595; val h = 842; val margin = 40f
        val body = android.graphics.Paint().apply { textSize = 11f; isAntiAlias = true; color = android.graphics.Color.BLACK }
        val head = android.graphics.Paint().apply { textSize = 14f; isFakeBoldText = true; isAntiAlias = true; color = android.graphics.Color.rgb(11, 122, 114) }
        val big = android.graphics.Paint().apply { textSize = 20f; isFakeBoldText = true; isAntiAlias = true; color = android.graphics.Color.BLACK }
        var page: android.graphics.pdf.PdfDocument.Page? = null
        var canvas: android.graphics.Canvas? = null
        var y = 0f
        var n = 0
        fun newPage() {
            page?.let { doc.finishPage(it) }
            n++
            page = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(w, h, n).create())
            canvas = page!!.canvas; y = margin
        }
        fun line(text: String, paint: android.graphics.Paint, gap: Float) {
            // wide letters (capitals, CJK) can make a 95-character line longer than the page: cut by measured width, not by count
            var rest = text
            while (true) {
                val n = paint.breakText(rest, true, w - 2 * margin, null).coerceAtLeast(1)
                if (page == null || y + gap > h - margin) newPage()
                canvas!!.drawText(rest, 0, minOf(n, rest.length), margin, y + paint.textSize, paint); y += gap
                if (n >= rest.length) break
                rest = rest.substring(n)
            }
        }
        try {
            newPage()
            line(title, big, 30f)
            sections.forEach { s ->
                if (y + 60f > h - margin) newPage()
                y += 8f
                line(s.title, head, 20f)
                s.lines.forEach { l -> com.travelmate.app.logic.TripSheet.wrap(l, 95).forEach { part -> line(part, body, 15f) } }
            }
            page?.let { doc.finishPage(it) }
            file.outputStream().use { doc.writeTo(it) }
        } finally { doc.close() }
    }
}

/** A screen requested from outside the app (a widget tap). Handled after the lock screen, so nothing opens without unlocking. */
object OpenRequest {
    var pending by androidx.compose.runtime.mutableStateOf<kotlin.Pair<String, String>?>(null)

    fun take(intent: Intent?) {
        if (intent?.action != "com.travelmate.app.OPEN") return
        val g = intent.getStringExtra("tm_group"); val s = intent.getStringExtra("tm_sub")
        if (g != null && s != null) pending = g to s
    }
}

/** A picture shared into the app from elsewhere, waiting for Docs to show it for review. In memory only: gone when the app closes. */
object SharedIn {
    var pending by androidx.compose.runtime.mutableStateOf<android.net.Uri?>(null)

    @Suppress("DEPRECATION")
    fun take(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND || intent.type?.startsWith("image/") != true) return
        val uri = if (android.os.Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java) else intent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM)
        if (uri != null) pending = uri
    }
}

/** Copies a secret and removes it from the clipboard after [CLEAR_AFTER_MS], but only if nothing else was copied meanwhile. */
object ClipboardGuard {
    const val CLEAR_AFTER_MS = 30_000L
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    fun copySecret(ctx: Context, label: String, secret: String) {
        val cm = ctx.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        val clip = android.content.ClipData.newPlainText(label, secret)
        clip.description.extras = android.os.PersistableBundle().apply { putBoolean("android.content.extra.IS_SENSITIVE", true) }
        cm.setPrimaryClip(clip)
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            runCatching {
                val now = cm.primaryClip?.getItemAt(0)?.text?.toString()
                if (now == secret) { if (android.os.Build.VERSION.SDK_INT >= 28) cm.clearPrimaryClip() else cm.setPrimaryClip(android.content.ClipData.newPlainText("", "")) }
            }
        }, CLEAR_AFTER_MS)
    }
}

/** Shares a text file (CSV, vCard, calendar...) through the phone's share sheet. The file lives in the cache, which Privacy and storage can clear. */
object ShareFile {
    /** Shares an existing file from the cache folder. */
    fun file(ctx: Context, f: File, mime: String, subject: String): String? = try {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        Launch.start(ctx, Intent.createChooser(Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, subject).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), subject), "No app can receive this file.")
    } catch (e: Exception) { "Could not share the file: ${e.message ?: e.javaClass.simpleName}" }

    fun text(ctx: Context, fileName: String, mime: String, content: String, subject: String): String? = try {
        val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
        val f = File(dir, fileName.replace(Regex("""[^A-Za-z0-9._-]"""), "_"))
        f.writeText(content)
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        Launch.start(
            ctx,
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_SUBJECT, subject).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                subject,
            ),
            "No app can receive this file.",
        )
    } catch (e: Exception) { "Could not create the file: ${e.message ?: e.javaClass.simpleName}" }
}
