package com.travelmate.app.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.travelmate.app.BuildConfig
import com.travelmate.app.diag.CrashLog
import com.travelmate.app.diag.ExitReasons
import com.travelmate.app.logic.Diagnostics
import com.travelmate.app.logic.HelpDoc
import com.travelmate.app.logic.OfflineLogic
import com.travelmate.app.logic.StorageLogic
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.NavRow
import com.travelmate.app.ui.theme.PageIcons
import com.travelmate.app.ui.theme.ScreenHeader
import com.travelmate.app.ui.theme.Space
import com.travelmate.app.ui.theme.touchTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Help and support: the list of help pages. Each opens as its own page (see MoreMenuData.subPages), all offline, no web view. */
@Composable
fun HelpScreen(onOpenPage: (String) -> Unit) {
    LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        item { ScreenHeader("Help and support", "Works without internet", Icons.Filled.SupportAgent) }
        item {
            AppCard(title = "Help") {
                NavRow(Icons.Filled.MenuBook, "How to use the app", "Short steps for the main things") { onOpenPage("HelpHowTo") }
                NavRow(PageIcons.Safety, "Report a problem", "Copy or share a note for whoever is fixing the app") { onOpenPage("HelpReport") }
            }
        }
        item {
            AppCard(title = "About and legal") {
                NavRow(Icons.Filled.Info, "About", "Version and build") { onOpenPage("HelpAbout") }
                NavRow(PageIcons.Privacy, "Privacy policy", "What is stored and what is sent") { onOpenPage("HelpPrivacy") }
                NavRow(Icons.Filled.Description, "Terms of use", "The rules of using the app") { onOpenPage("HelpTerms") }
                NavRow(PageIcons.Travels, "Credits and licences", "Photos, maps, fonts and open-source parts") { onOpenPage("HelpCredits") }
            }
        }
        item { com.travelmate.app.ui.theme.BrandFooter() }
    }
}

private fun readAsset(ctx: Context, name: String): String =
    runCatching { ctx.assets.open("help/$name").use { String(it.readBytes(), Charsets.UTF_8) } }.getOrDefault("This text could not be loaded.")

/** A bundled text page (how-to, privacy policy, terms, credits) drawn with plain Text. */
@Composable
fun HelpDocScreen(title: String, subtitle: String, asset: String) {
    val ctx = LocalContext.current
    val raw = remember(asset) { readAsset(ctx, asset) }
    val blocks = remember(raw) { HelpDoc.parse(HelpDoc.fillPlaceholders(raw)) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.M)) {
        item { ScreenHeader(title, subtitle, Icons.Filled.Description) }
        if (HelpDoc.hasPlaceholders(raw)) item {
            AppCard(title = "Draft text") { HintText("Owner details to be added before public release: the owner's name and contact email are not filled in yet.") }
        }
        items(blocks) { b ->
            when (b) {
                is HelpDoc.Block.H1 -> Text(b.text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = Space.S))
                is HelpDoc.Block.H2 -> Text(b.text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = Space.S))
                is HelpDoc.Block.Bullet -> Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                    Text("•", style = MaterialTheme.typography.bodyMedium)
                    Text(b.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                }
                is HelpDoc.Block.Para -> Text(b.text, style = MaterialTheme.typography.bodyMedium)
            }
        }
        item { com.travelmate.app.ui.theme.BrandFooter() }
    }
}

private fun packageInfo(ctx: Context) = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0) }.getOrNull()

private fun versionCode(ctx: Context): Long = packageInfo(ctx)?.let {
    if (android.os.Build.VERSION.SDK_INT >= 28) it.longVersionCode else @Suppress("DEPRECATION") it.versionCode.toLong()
} ?: BuildConfig.VERSION_CODE.toLong()

@Composable
fun AboutScreen() {
    val ctx = LocalContext.current
    val name = packageInfo(ctx)?.versionName ?: BuildConfig.VERSION_NAME
    LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        item { ScreenHeader("About", "Travel Buddy", Icons.Filled.Info) }
        item {
            AppCard {
                Text("Version $name", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("Build ${versionCode(ctx)} (${if (BuildConfig.DEBUG) "test build" else "release"})", style = MaterialTheme.typography.bodyMedium)
                HintText("Made for travellers. No account, no ads, no tracking. Your data stays on this phone unless you choose to back it up or share it.")
            }
        }
        item { com.travelmate.app.ui.theme.BrandFooter() }
    }
}

/** What the app uses on the phone, grouped, measured from the files. Counts only sizes. */
private suspend fun appStorage(ctx: Context): List<Pair<String, Long>> = withContext(Dispatchers.IO) {
    val out = linkedMapOf<StorageLogic.Bucket, Long>()
    listOf(ctx.filesDir, ctx.noBackupFilesDir, ctx.cacheDir, ctx.getDatabasePath("x").parentFile).forEach { root ->
        root?.walkTopDown()?.filter { it.isFile }?.forEach { f -> out.merge(StorageLogic.classify(f.absolutePath), f.length(), Long::plus) }
    }
    out.map { it.key.label to it.value }
}

/** "Report a problem": the saved crash report (if any) and a diagnostics note to copy or share. Nothing is uploaded. */
@Composable
fun ReportProblemScreen() {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    var parts by remember { mutableStateOf<List<Pair<String, Long>>?>(null) }
    var text by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { parts = appStorage(ctx) }

    fun build() {
        val p = parts ?: return
        text = Diagnostics.build(
            appVersion = packageInfo(ctx)?.versionName ?: BuildConfig.VERSION_NAME, versionCode = versionCode(ctx),
            phoneModel = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}", androidVersion = android.os.Build.VERSION.RELEASE, sdk = android.os.Build.VERSION.SDK_INT,
            usedBytes = p.sumOf { it.second }, freeBytes = ctx.filesDir.usableSpace, parts = p, exitReport = ExitReasons.report(ctx),
            crashFirstLine = CrashLog.read(ctx)?.lineSequence()?.firstOrNull { it.isNotBlank() },
        )
        msg = ""
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        item { ScreenHeader("Report a problem", "Nothing is sent unless you send it", Icons.Filled.Warning) }
        item { CrashReportCard() }
        item {
            AppCard(title = "A note about my phone and the app") {
                HintText("This makes a short text with the app version, your phone model, Android version, how much space the app uses and why the app last stopped. It has no names, trips, documents or expenses. You choose where it goes.")
                Button(onClick = { build() }, enabled = parts != null, modifier = Modifier.touchTarget()) { Text(if (text.isEmpty()) "Make the note" else "Make it again") }
                if (text.isNotEmpty()) {
                    Text(text, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                        OutlinedButton(onClick = { clip.setText(AnnotatedString(text)); msg = "Copied." }, modifier = Modifier.touchTarget()) { Text("Copy") }
                        OutlinedButton(onClick = {
                            msg = Launch.start(ctx, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, "Travel Buddy problem report"), "Share"), "No app to share with. Use Copy.") ?: ""
                        }, modifier = Modifier.touchTarget()) { Text("Share") }
                    }
                }
                if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
        item { com.travelmate.app.ui.theme.BrandFooter() }
    }
}
