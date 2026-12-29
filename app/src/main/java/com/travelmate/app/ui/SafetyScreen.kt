package com.travelmate.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.travelmate.app.backup.Backup
import com.travelmate.app.backup.BackupCrypto
import com.travelmate.app.backup.BackupException
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.DocStore
import com.travelmate.app.data.EmergencyContact
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.EmergencyData
import com.travelmate.app.security.EraseAll
import com.travelmate.app.security.PinStore
import androidx.compose.ui.platform.testTag
import com.travelmate.app.ui.theme.touchTarget
import kotlinx.coroutines.launch

private fun dial(ctx: Context, number: String) {
    Launch.dial(ctx, number)
}

/** [decoy] hides backup and security settings, so the decoy session cannot reach or change real data. */
@Composable
fun SafetyScreen(db: AppDb, lang: LangManager, pins: PinStore, country: String?, decoy: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val contacts by db.contacts().all().collectAsState(initial = emptyList())
    var deleteContact by remember { mutableStateOf<com.travelmate.app.data.EmergencyContact?>(null) }          // one tap must never remove the person SOS texts
    val numbers = EmergencyData.forCountry(country)
    var packs by remember { mutableStateOf(setOf<String>()) }
    var helpText by remember { mutableStateOf<Pair<String, String>?>(null) }
    var msg by remember { mutableStateOf("") }
    var more by remember { mutableStateOf(false) }

    // contacts form
    var cName by remember { mutableStateOf("") }
    var cPhone by remember { mutableStateOf("") }
    var cNote by remember { mutableStateOf("") }
    var addOpen by remember { mutableStateOf(false) }          // with contacts already saved, the form stays folded until "Add a contact"

    // backup
    var backupPass by remember { mutableStateOf("") }
    var pendingRestore by remember { mutableStateOf<ByteArray?>(null) }
    var restorePass by remember { mutableStateOf("") }
    var backupMsg by remember { mutableStateOf("") }

    // security
    var curPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var newPin2 by remember { mutableStateOf("") }
    var duressPin by remember { mutableStateOf("") }
    var secMsg by remember { mutableStateOf("") }
    var hasMain by remember { mutableStateOf(pins.hasMain()) }
    var hasDuress by remember { mutableStateOf(pins.hasDuress()) }
    var wipeLimit by remember { mutableIntStateOf(pins.wipeLimit) }

    LaunchedEffect(Unit) { packs = runCatching { lang.downloaded() }.getOrDefault(emptySet()) }
    val helpLang = LangData.suggest(country).firstOrNull { it in packs }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) scope.launch {
            backupMsg = runCatching {
                // reading every photo, encrypting and writing the file take seconds: never on the main thread (it freezes the screen, and Android can stop the app)
                val bytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    Backup.export(db, backupPass.toCharArray(), DocStore(ctx, decoy = false), ctx).also { b -> ctx.contentResolver.openOutputStream(uri)!!.use { it.write(b) } }
                }
                com.travelmate.app.backup.BackupInfo.mark(ctx)
                backupPass = ""
                "Backup saved (${bytes.size / 1024} KB). Keep the password safe: without it the file cannot be opened."
            }.getOrElse { if (it is OutOfMemoryError) "Not enough memory to make the backup. Close other apps, or free some space, and try again." else "Backup failed: ${it.message}" }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                pendingRestore = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }
            }.onFailure { backupMsg = if (it is OutOfMemoryError) "That file is too big to open on this phone." else "Could not read that file." }
        }
    }

    if (helpText != null) AlertDialog(
        onDismissRequest = { helpText = null },
        confirmButton = { TextButton(onClick = { helpText = null }) { Text("Close") } },
        text = {
            Column {
                Text(helpText!!.second, fontSize = 30.sp, lineHeight = 38.sp)
                Text(helpText!!.first, modifier = Modifier.padding(top = 16.dp), style = MaterialTheme.typography.bodySmall)
            }
        },
    )

    var restoreErr by remember { mutableStateOf("") }          // shown inside the dialog: the page behind it is covered
    deleteContact?.let { c ->
        AlertDialog(
            onDismissRequest = { deleteContact = null }, title = { Text("Remove ${c.name}?") },
            text = { Text("They will no longer appear in SOS, \"Tell someone where I am\" or the safety check-in. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { scope.launch { db.contacts().delete(c) }; deleteContact = null }) { Text("Remove", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleteContact = null }) { Text("Keep") } },
        )
    }

    if (pendingRestore != null) AlertDialog(
        onDismissRequest = { pendingRestore = null; restorePass = ""; restoreErr = "" },
        title = { Text("Restore backup") },
        text = {
            Column {
                Text("This REPLACES all expenses, schedule items, passwords and contacts in the app with the backup.")
                OutlinedTextField(restorePass, { restorePass = it; restoreErr = "" }, label = { Text("Backup password") },
                    visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                if (restoreErr.isNotEmpty()) Text(restoreErr, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val blob = pendingRestore!!
                scope.launch {
                    backupMsg = try {
                        // the safety copy and the restore itself decrypt and rebuild everything: off the main thread
                        val n = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            com.travelmate.app.backup.Snapshots.take(ctx, db)      // a way back if this was the wrong file
                            Backup.restore(db, blob, restorePass.toCharArray(), DocStore(ctx, decoy = false), ctx)
                        }
                        ModeBus.mode.value = TripState(ctx).mode          // a restored travel mode (and its text size) shows at once
                        pendingRestore = null; restorePass = ""; restoreErr = ""
                        "Restored $n items."
                    } catch (e: BackupException) { (e.message ?: "Restore failed.").also { restoreErr = it } }
                    catch (e: OutOfMemoryError) { "Not enough memory to restore this backup. Close other apps and try again. Your current data was not changed.".also { restoreErr = it } }
                    catch (e: Exception) { "Restore failed: ${e.message}".also { restoreErr = it } }
                }
            }) { Text("Replace my data") }
        },
        dismissButton = { TextButton(onClick = { pendingRestore = null; restorePass = ""; restoreErr = "" }) { Text("Cancel") } },
    )

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    // position of the "Encrypted backup" card: it comes right after the header (and the emergency numbers card when More is open)
    val backupIndex = if (more) 2 else 1          // header, (emergency numbers), then the backup card

    LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { com.travelmate.app.ui.theme.ScreenHeader("Backup and security", "Backup, safety copies, PIN and emergency contacts", com.travelmate.app.ui.theme.PageIcons.Safety) }
        // ---------------- emergency numbers ----------------
        if (more) item {
            com.travelmate.app.ui.theme.AppCard(title = "Emergency numbers") {
                Text(
                    if (country.isNullOrBlank()) "Country not detected."
                    else "For ${LangData.countryName(country)}" + if (EmergencyData.isKnown(country)) "." else " (not in the list, showing the common number).",
                    style = MaterialTheme.typography.bodyMedium,
                )
                numbers.forEach { n ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("${n.label}: ${n.number}", Modifier.weight(1f))
                        Button(onClick = { dial(ctx, n.number) }) { Text("Call") }
                    }
                }
                com.travelmate.app.ui.theme.HintText("Numbers can change. Confirm with your hotel or embassy when you arrive.")
            }
        }

        // ---------------- backup first: it is what this page is for ----------------
        if (!decoy) {
            // ---------------- backup ----------------
            item {
              com.travelmate.app.ui.theme.AppCard(title = "Encrypted backup") {
                com.travelmate.app.ui.theme.HintText(
                    "Saves expenses, schedule, passwords and contacts into one password-protected file that you keep " +
                        "(USB stick, another device). If your phone is lost, restore it on a new phone. Nothing is sent online.",
                )
                var remind by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.travelmate.app.backup.BackupInfo.remindersOn(ctx)) }
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("Remind me to back up (after a week with no backup, then every two weeks)", style = androidx.compose.material3.MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    androidx.compose.material3.Switch(checked = remind, onCheckedChange = { remind = it; com.travelmate.app.backup.BackupInfo.setRemindersOn(ctx, it) })
                }
                OutlinedTextField(backupPass, { backupPass = it }, label = { Text("Backup password (min ${BackupCrypto.MIN_PASSWORD} characters)") },
                    visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        if (backupPass.length < BackupCrypto.MIN_PASSWORD) backupMsg = "Password must be at least ${BackupCrypto.MIN_PASSWORD} characters."
                        else exportLauncher.launchExternal("travelmate-backup.tmb")
                    }) { Text("Create backup") }
                    Button(onClick = { importLauncher.launchExternal(arrayOf("*/*")) }) { Text("Restore backup") }
                }
                if (backupMsg.isNotEmpty()) Text(backupMsg, style = MaterialTheme.typography.bodySmall)
              }
            }
        }

        // ---------------- help card ----------------
        if (more) item {
          com.travelmate.app.ui.theme.AppCard(title = "Help card") {
            if (helpLang == null) {
                com.travelmate.app.ui.theme.HintText("Download this country's language pack in Menu > Language packs to show help messages in the local language.")
            } else {
                com.travelmate.app.ui.theme.HintText("Tap a message to show it full-screen in ${LangData.name(helpLang)}.")
            }
            EmergencyData.helpPhrases.forEach { phrase ->
                TextButton(onClick = {
                    if (helpLang == null) msg = "Download the language pack first."
                    else scope.launch {
                        helpText = runCatching { phrase to lang.translate(phrase, "en", helpLang) }
                            .getOrElse { phrase to "Could not translate: ${it.message}" }
                    }
                }) { Text(phrase) }
            }
            if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall)
          }
        }

        // ---------------- my contacts ----------------
        item {
          com.travelmate.app.ui.theme.AppCard(title = "My emergency contacts and medical notes") {
            if (contacts.isEmpty()) com.travelmate.app.ui.theme.HintText("No contacts yet. Add someone to call in an emergency, or a medical note such as blood group or allergies.")
            if (contacts.isEmpty() || addOpen) OutlinedTextField(cName, { cName = it }, label = { Text("Name (or 'Medical')") }, modifier = Modifier.fillMaxWidth())
            if (contacts.isEmpty() || addOpen) OutlinedTextField(cPhone, { cPhone = it }, label = { Text("Phone (optional for notes)") }, modifier = Modifier.fillMaxWidth())
            if (contacts.isEmpty() || addOpen) OutlinedTextField(cNote, { cNote = it }, label = { Text("Note, e.g. blood group, allergies, embassy") }, modifier = Modifier.fillMaxWidth())
            if (contacts.isEmpty() || addOpen) Button(onClick = {
                if (cName.isNotBlank()) {
                    // copy the typed text first: the save runs a moment later, after the boxes below are emptied
                    val saved = EmergencyContact(name = cName.trim(), phone = cPhone.trim(), note = cNote.trim())
                    scope.launch { db.contacts().insert(saved) }
                    cName = ""; cPhone = ""; cNote = ""; addOpen = false
                }
            }, modifier = Modifier.touchTarget()) { Text("Save") }
            if (contacts.isNotEmpty() && !addOpen) Button(onClick = { addOpen = true }, modifier = Modifier.touchTarget()) { Text("Add a contact") }
          }
        }
        items(contacts, key = { it.id }) { c ->
            com.travelmate.app.ui.theme.AppCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = MaterialTheme.typography.titleSmall)
                        if (c.phone.isNotEmpty()) Text(c.phone, style = MaterialTheme.typography.bodySmall)
                        if (c.note.isNotEmpty()) Text(c.note, style = MaterialTheme.typography.bodySmall)
                    }
                    if (c.phone.isNotEmpty()) TextButton(onClick = { dial(ctx, c.phone) }) { Text("Call") }
                    TextButton(onClick = { deleteContact = c }) { Text("Delete") }
                }
            }
        }

        if (!decoy) {
            // ---------------- automatic safety copies ----------------
            if (more) item {
                var snaps by remember { mutableStateOf(com.travelmate.app.backup.Snapshots.list(ctx)) }
                var snapMsg by remember { mutableStateOf("") }
                var confirm by remember { mutableStateOf<com.travelmate.app.backup.Snapshots.Item?>(null) }
                val fmt = remember { java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT) }
              com.travelmate.app.ui.theme.AppCard(title = "Safety copies on this phone") {
                com.travelmate.app.ui.theme.HintText("A copy is saved automatically about once a week (when you open the app) and before any restore. The last ${com.travelmate.app.backup.Snapshots.KEEP} are kept. " +
                    "They can undo a mistake, but they stay on this phone, so they do not replace a backup file.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { scope.launch { snapMsg = if (kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.travelmate.app.backup.Snapshots.take(ctx, db) }) "Saved." else "Could not save a copy."; snaps = com.travelmate.app.backup.Snapshots.list(ctx) } }) { Text("Save a copy now") }
                }
                snaps.forEach { s ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(fmt.format(java.util.Date(s.at)), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { confirm = s }) { Text("Go back to this") }
                    }
                }
                if (snapMsg.isNotEmpty()) Text(snapMsg, style = MaterialTheme.typography.bodySmall)
              }
                confirm?.let { s ->
                    AlertDialog(
                        onDismissRequest = { confirm = null },
                        title = { Text("Go back to this copy?") },
                        text = { Text("This replaces what is in the app now with the copy from ${fmt.format(java.util.Date(s.at))}. A copy of what you have now is saved first.") },
                        confirmButton = { TextButton(onClick = { confirm = null; scope.launch { snapMsg = runCatching { "Restored ${kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.travelmate.app.backup.Snapshots.restore(ctx, db, s) }.also { ModeBus.mode.value = TripState(ctx).mode }} items." }.getOrElse { if (it is OutOfMemoryError) "Not enough memory to restore this copy. Your current data was not changed." else "Could not restore: ${it.message}" }; snaps = com.travelmate.app.backup.Snapshots.list(ctx) } }) { Text("Replace my data") } },
                        dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } },
                    )
                }
            }

            // ---------------- app PIN / duress PIN ----------------
            item {
              com.travelmate.app.ui.theme.AppCard(title = "App lock (PIN) and decoy PIN") {
                com.travelmate.app.ui.theme.HintText(
                    "With an app PIN, Travel Buddy opens only with that PIN (fingerprint is switched off, because it can be forced). " +
                        "A second PIN, the decoy (duress) PIN, opens a harmless decoy version of the app instead, with none of your real data, " +
                        "and nothing on screen shows that it is a decoy.",
                )
                if (hasMain) OutlinedTextField(curPin, { curPin = it.filter(Char::isDigit) }, label = { Text("Current app PIN") },
                    visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(newPin, { newPin = it.filter(Char::isDigit) }, label = { Text(if (hasMain) "New app PIN (4-12 digits)" else "App PIN (4-12 digits)") },
                    visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(newPin2, { newPin2 = it.filter(Char::isDigit) }, label = { Text("Repeat PIN") },
                    visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        secMsg = when {
                            hasMain && pins.check(curPin) != com.travelmate.app.security.PinResult.MAIN -> "Current PIN is wrong."
                            newPin != newPin2 -> "The two PINs do not match."
                            !com.travelmate.app.security.PinLogic.isValid(newPin) -> "Use 4 to 12 digits."
                            !pins.setMain(newPin) -> "That PIN is already your decoy PIN. Choose a different one."
                            else -> { hasMain = true; curPin = ""; newPin = ""; newPin2 = ""; "App PIN saved. It is needed next time you open the app." }
                        }
                    }) { Text(if (hasMain) "Change PIN" else "Set PIN") }
                    if (hasMain) TextButton(onClick = {
                        secMsg = if (pins.check(curPin) == com.travelmate.app.security.PinResult.MAIN) {
                            pins.removeMain(); hasMain = false; hasDuress = false; wipeLimit = 0; curPin = ""
                            "App PIN removed (and the decoy PIN with it)."
                        } else "Enter the current PIN to remove it."
                    }) { Text("Remove PIN") }
                }

                if (hasMain) {
                    OutlinedTextField(duressPin, { duressPin = it.filter(Char::isDigit) }, label = { Text("Decoy PIN (4-12 digits, different from app PIN)") },
                        visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            secMsg = if (pins.setDuress(duressPin)) { hasDuress = true; duressPin = ""; "Decoy PIN saved." }
                            else "Use 4-12 digits that differ from your app PIN."
                        }) { Text(if (hasDuress) "Change decoy PIN" else "Set decoy PIN") }
                        if (hasDuress) TextButton(onClick = { pins.removeDuress(); hasDuress = false; secMsg = "Decoy PIN removed." }) { Text("Remove") }
                    }

                    Text("Erase real data after wrong PINs in a row", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                    Text("Off by default. If on, the real data is erased permanently and cannot be recovered except from your backup file.",
                        style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(0 to "Off", 5 to "5", 10 to "10").forEach { (v, label) ->
                            TextButton(onClick = { pins.wipeLimit = v; wipeLimit = v }) { Text(if (wipeLimit == v) "● $label" else label) }
                        }
                    }
                }
                if (secMsg.isNotEmpty()) Text(secMsg, style = MaterialTheme.typography.bodySmall)
              }
            }

            // ---------------- erase all data (real session only; the decoy never shows it) ----------------
            if (!decoy) item { CrashReportCard() }
            if (!decoy) item { ReminderCheckCard(db) }
            if (!decoy) item { BackupCheckCard() }
            // checks and old crash notes sit low on the page: useful, but not why people come here
            if (EraseAll.available(decoy)) item { EraseAllCard(db, pins, onBackupFirst = { scope.launch { listState.animateScrollToItem(backupIndex) } }) }
        }
        if (!more) item { TextButton(onClick = { more = true }, modifier = Modifier.fillMaxWidth()) { Text("More: emergency numbers, help card, safety copies") } }
    }
}

private fun Context.findActivity(): android.app.Activity? {
    var c: Context? = this
    while (c is android.content.ContextWrapper) { if (c is android.app.Activity) return c; c = c.baseContext }
    return null
}

/** The red "Erase all data" button with a plain explanation and a two-step confirmation (dialog, then typing ERASE). */
@Composable
private fun EraseAllCard(db: AppDb, pins: PinStore, onBackupFirst: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var ask by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val red = androidx.compose.ui.graphics.Color(0xFFE5484D)

    com.travelmate.app.ui.theme.AppCard(title = "Erase all data") {
        com.travelmate.app.ui.theme.HintText(
            "Removes everything Travel Buddy keeps on this phone: trips, plans, documents and their photos, expenses, receipts, notes, " +
                "conversations, saved places, contacts, your AI key, your PIN and all settings. The app then starts again as if it was new.",
        )
        com.travelmate.app.ui.theme.HintText(
            "Not removed: backup files you already saved somewhere else (a backup can bring your data back), and downloaded language and map packs, " +
                "which hold no personal data. This cannot be undone.",
        )
        androidx.compose.material3.OutlinedButton(
            onClick = { ask = true },
            border = androidx.compose.foundation.BorderStroke(1.5.dp, red),
            colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = red),
            modifier = Modifier.fillMaxWidth().testTag("erase-all-button"),
        ) { Text("Erase all data") }
    }

    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text("Erase everything on this phone?") },
        text = { Text("All your trips, documents, expenses, notes, keys and your PIN will be deleted for good. Backup files you saved elsewhere stay. This cannot be undone. Have you made a backup?") },
        confirmButton = { TextButton(onClick = { ask = false; typed = ""; typing = true }, colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = red)) { Text("Continue") } },
        dismissButton = {
            Column {
                TextButton(onClick = { ask = false; onBackupFirst() }) { Text("Make a backup first") }
                TextButton(onClick = { ask = false }) { Text("Cancel") }
            }
        },
    )

    if (typing) AlertDialog(
        onDismissRequest = { if (!busy) typing = false },
        title = { Text("Type ERASE to confirm") },
        text = {
            Column {
                Text("Type the word ERASE (capital letters) to delete everything now.")
                OutlinedTextField(typed, { typed = it }, singleLine = true, label = { Text("ERASE") },
                    modifier = Modifier.fillMaxWidth().testTag("erase-all-confirm-field"))
            }
        },
        confirmButton = {
            TextButton(
                enabled = EraseAll.confirmed(typed) && !busy,
                colors = androidx.compose.material3.ButtonDefaults.textButtonColors(contentColor = red),
                modifier = Modifier.testTag("erase-all-go"),
                onClick = {
                    busy = true
                    scope.launch {
                        EraseAll.run(ctx, pins)
                        ctx.findActivity()?.let { EraseAll.restart(it) }
                    }
                },
            ) { Text(if (busy) "Erasing..." else "Erase everything") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { typing = false }) { Text("Cancel") } },
    )
}
