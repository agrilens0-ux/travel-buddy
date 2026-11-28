package com.travelmate.app.ui

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.travelmate.app.backup.Backup
import com.travelmate.app.backup.BackupException
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Event
import com.travelmate.app.docs.EventReminders
import com.travelmate.app.logic.Reliability
import com.travelmate.app.ui.theme.AppCard
import kotlinx.coroutines.launch

/** Returns a function to call before saving anything with a reminder: it asks for notification permission once if the phone needs it (Android 13+). */
@Composable
fun rememberNotifyAsker(): () -> Unit {
    val ctx = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    return {
        if (Build.VERSION.SDK_INT >= 33 &&
            androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }
}

/** Tells you whether reminders can really reach you on this phone, and lets you send yourself a test. */
@Composable
fun ReminderCheckCard(db: AppDb) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableStateOf(0) }
    var msg by remember { mutableStateOf("") }
    val askNotify = rememberNotifyAsker()
    val checks = remember(refresh) {
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        Reliability.evaluate(
            NotificationManagerCompat.from(ctx).areNotificationsEnabled(),
            pm.isIgnoringBatteryOptimizations(ctx.packageName),
        )
    }
    AppCard(title = "Will my reminders arrive?") {
        checks.forEach { c ->
            Text((if (c.ok) "✓ " else "✗ ") + c.title, style = MaterialTheme.typography.titleSmall)
            if (!c.ok) Text(c.fix, style = MaterialTheme.typography.bodySmall)
        }
        Text("Reminders come 15 minutes before a plan and can be a few minutes late on some phones.", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = {
                runCatching { com.travelmate.app.security.LockGrace.expectExternal(); ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.also { }
                    .onFailure { Launch.start(ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")), "Open Settings > Apps > Travel Buddy yourself.") }
            }) { Text("Battery settings") }
            TextButton(onClick = {
                runCatching { com.travelmate.app.security.LockGrace.expectExternal(); ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }) { Text("Notifications") }
            TextButton(onClick = { refresh++ }) { Text("Check again") }
        }
        Button(onClick = {
            askNotify()
            scope.launch {
                // reminders come 15 minutes before an event, so an event 16 minutes away reminds in about a minute
                EventReminders.add(ctx, db.events(), Event(title = "Test reminder: it works", timeMillis = System.currentTimeMillis() + 16 * 60_000L))
                msg = "A test reminder will appear in about a minute. Lock the phone and wait. Delete it from Plan afterwards."
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Send me a test reminder") }
        if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall)
    }
}

/** Shows the saved crash report, if the app closed unexpectedly. It stays on the phone until you copy or share it yourself. */
@Composable
fun CrashReportCard(onCleared: () -> Unit = {}) {
    val ctx = LocalContext.current
    var report by remember { mutableStateOf(listOfNotNull(com.travelmate.app.diag.CrashLog.read(ctx), com.travelmate.app.diag.ExitReasons.report(ctx).ifBlank { null }).joinToString("\n\n").ifBlank { null }) }
    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
    var msg by remember { mutableStateOf("") }
    val text = report ?: return
    AppCard(title = "The app closed unexpectedly") {
        Text("The details below were saved on this phone, and nothing has been sent anywhere. Copy them to whoever is fixing the app. They contain your phone model and the error, not your data.", style = MaterialTheme.typography.bodySmall)
        Text(text.take(700) + if (text.length > 700) "…" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { clip.setText(androidx.compose.ui.text.AnnotatedString(text)); msg = "Copied the full report." }) { Text("Copy") }
            TextButton(onClick = {
                msg = Launch.start(ctx, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, "Travel Buddy crash report"), "Share crash report"), "No app to share with. Use Copy.") ?: ""
            }) { Text("Share") }
            TextButton(onClick = { com.travelmate.app.diag.CrashLog.clear(ctx); com.travelmate.app.diag.ExitReasons.dismiss(ctx); report = null; onCleared() }) { Text("Delete") }
        }
        if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall)
    }
}

/** Opens a backup file with its password and shows what is inside, without changing anything. Proves the backup works before you need it. */
@Composable
fun BackupCheckCard() {
    val ctx = LocalContext.current
    var blob by remember { mutableStateOf<ByteArray?>(null) }
    var pass by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { blob = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }; msg = "" }.onFailure { msg = "Could not read that file." }
    }
    AppCard(title = "Check a backup") {
        Text("Pick a backup file and enter its password. I will open it and list what is inside. Nothing on the phone is changed.", style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = { pick.launchExternal(arrayOf("*/*")) }) { Text(if (blob == null) "Choose backup file" else "File chosen (${blob!!.size / 1024} KB). Choose another") }
        if (blob != null) {
            OutlinedTextField(pass, { pass = it }, label = { Text("Backup password") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
            Button(enabled = pass.isNotEmpty(), onClick = {
                msg = try {
                    val c = Backup.check(blob!!, pass.toCharArray())
                    "This backup works. It contains: " + c.entries.filter { it.value > 0 }.joinToString(", ") { "${it.value} ${it.key.lowercase()}" }.ifEmpty { "no items" } + "."
                } catch (e: BackupException) { e.message ?: "Could not open it." } catch (e: Exception) { "Could not open it: ${e.message}" }
                pass = ""
            }) { Text("Check") }
        }
        if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodyMedium)
    }
}
