package com.travelmate.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Profile
import com.travelmate.app.data.TravelGroup
import com.travelmate.app.group.GroupRepo
import com.travelmate.app.group.JoinOutcome
import com.travelmate.app.group.NearbySync
import com.travelmate.app.logic.GroupNearby
import com.travelmate.app.group.toLogic
import com.travelmate.app.logic.GExpense
import com.travelmate.app.logic.GNotice
import com.travelmate.app.logic.GroupCrypto
import com.travelmate.app.logic.GroupException
import com.travelmate.app.logic.GroupMeta
import com.travelmate.app.logic.GroupSplit
import com.travelmate.app.logic.GroupState
import com.travelmate.app.logic.Splitter
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.PageIcons
import com.travelmate.app.ui.theme.ScreenHeader
import com.travelmate.app.ui.theme.SectionTitle
import kotlinx.coroutines.launch
import java.io.File

private val dateTime = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)

private fun whenText(t: Long): String = if (t <= 1L) "not yet" else dateTime.format(java.util.Date(t))

internal fun explain(e: Exception): String = when (e) {
    is GroupException -> e.message ?: "Something went wrong."
    is IllegalArgumentException -> e.message ?: "Please check what you typed."
    else -> "Something went wrong: ${e.message ?: e.javaClass.simpleName}"
}

/** A QR code for [text], or null if it cannot be made. */
private fun qrBitmap(text: String, px: Int = 640): Bitmap? = runCatching {
    val hints = mapOf(
        com.google.zxing.EncodeHintType.ERROR_CORRECTION to com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.L,
        com.google.zxing.EncodeHintType.MARGIN to 2, com.google.zxing.EncodeHintType.CHARACTER_SET to "UTF-8",
    )
    val m = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, px, px, hints)
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.RGB_565)
    for (x in 0 until px) for (y in 0 until px) bmp.setPixel(x, y, if (m[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
    bmp
}.getOrNull()

/** Opens Google's code scanner (it brings its own camera screen, so TravelMate needs no camera permission). */
private fun scanQr(ctx: Context, onText: (String) -> Unit, onProblem: (String) -> Unit) {
    com.travelmate.app.security.LockGrace.expectExternal()
    val opts = com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions.Builder().setBarcodeFormats(com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE).build()
    com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(ctx, opts).startScan()
        .addOnSuccessListener { b -> val v = b.rawValue; if (v != null) onText(v) else onProblem("The code could not be read.") }
        .addOnFailureListener { onProblem("Scanning needs Google Play services on this phone. Paste the invitation text instead.") }
}

private fun copyText(ctx: Context, label: String, text: String) {
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun readLimited(ctx: Context, uri: android.net.Uri): ByteArray? = runCatching {
    ctx.contentResolver.openInputStream(uri)?.use { input ->
        val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(16 * 1024); var total = 0
        while (true) { val n = input.read(buf); if (n < 0) break; total += n; if (total > GroupCrypto.MAX_FILE_BYTES) return@use null; out.write(buf, 0, n) }
        out.toByteArray()
    }
}.getOrNull()

// =====================================================================================================================
// My details
// =====================================================================================================================
@Composable
fun MyDetailsScreen(db: AppDb) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember(db) { GroupRepo(db) }
    val profile by db.groups().profile().collectAsState(initial = null)
    var name by remember(profile?.name) { mutableStateOf(profile?.name ?: "") }
    var phone by remember(profile?.phone) { mutableStateOf(profile?.phone ?: "") }
    var email by remember(profile?.email) { mutableStateOf(profile?.email ?: "") }
    var msg by remember { mutableStateOf("") }
    var showId by remember { mutableStateOf(false) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenHeader("My details", "Stay on this phone, in the encrypted database", PageIcons.Profile) }
        item {
            AppCard(title = if (profile == null) "Make your details" else "Your details") {
                HintText("Your name is needed to travel in a group. Phone and email are optional: they are never sent to us, and a group sees them only if you choose that in the group.")
                OutlinedTextField(name, { name = it }, label = { Text("Your name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(phone, { phone = it }, label = { Text("Phone (optional)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(email, { email = it }, label = { Text("Email (optional)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
                Button(onClick = {
                    scope.launch { msg = try { repo.saveProfile(name, phone, email); "Saved." } catch (e: Exception) { explain(e) } }
                }) { Text("Save") }
                if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall, color = if (msg == "Saved.") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
            }
        }
        if (profile != null) item { TextButton(onClick = { showId = !showId }) { Text(if (showId) "Hide my ID" else "More: my unique ID") } }
        if (showId) profile?.let { p ->
            item {
                AppCard(title = "Your unique ID") {
                    Text(p.userId, style = MaterialTheme.typography.headlineSmall, fontFamily = FontFamily.Monospace)
                    HintText("This ID was made on your phone and never changes, even if you change your name. Groups use it, not your name, so two people with the same name are never mixed up. It comes back with your backup if you change phone.")
                    TextButton(onClick = { copyText(ctx, "Travel Buddy ID", p.userId); msg = "ID copied." }) { Text("Copy my ID") }
                }
            }
        }
    }
}

// =====================================================================================================================
// Groups
// =====================================================================================================================
@Composable
fun GroupScreen(db: AppDb, onOpen: (String, String) -> Unit) {
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = selected != null) { selected = null }
    // arriving from the Expenses tab ("open the group it went to")
    androidx.compose.runtime.LaunchedEffect(Unit) { CrossTab.group?.let { selected = it; CrossTab.group = null } }
    val groups by db.groups().groups().collectAsState(initial = emptyList())
    val profile by db.groups().profile().collectAsState(initial = null)
    val g = groups.firstOrNull { it.groupId == selected }
    if (g != null) GroupDetail(db, g, profile, onOpen) { selected = null }
    else GroupHome(db, groups, profile, onOpen) { selected = it }
}

@Composable
private fun GroupHome(db: AppDb, groups: List<TravelGroup>, profile: Profile?, onOpen: (String, String) -> Unit, onPick: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember(db) { GroupRepo(db) }
    var name by remember { mutableStateOf("") }
    var size by remember { mutableStateOf(GroupMeta.SMALL) }
    var invite by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    // only the box you asked for is shown: start a group, or join one
    var panel by rememberSaveable { mutableStateOf<String?>(null) }
    val shownPanel = panel ?: if (groups.isEmpty()) "start" else null
    // the Split a bill card starts in the trip's currency, else the last one used, else home
    // a friend who copied the invitation message (from WhatsApp, Telegram, SMS...) just opens this page and taps Join
    val clipInvite = remember(profile != null) {
        if (profile == null) null else runCatching {
            val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
            com.travelmate.app.logic.GroupInvite.decode(text)?.let { text to it }
        }.getOrNull()
    }
    val splitHome = remember { com.travelmate.app.money.RateStore(ctx).homeCurrency }
    val splitTrip = remember { com.travelmate.app.data.TripStore(ctx).active()?.country?.let { com.travelmate.app.logic.CurrencyLogic.currencyOf(it) } }
    val splitCurrency = remember { com.travelmate.app.logic.CurrencyPick.initial(splitTrip, com.travelmate.app.money.LedgerStore(ctx).lastCurrency, null, splitHome) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenHeader("Split with friends", "Split a bill in seconds. Friends do not need the app.", PageIcons.Group) }
        item { SplitBillCard(splitCurrency, listOf(splitHome, splitTrip ?: splitHome)) }
        item { SectionTitle("Share with friends who have the app") }
        if (profile == null) item {
            AppCard(title = "First, your name") {
                Text("To travel in a group, the app needs your name and makes your unique ID. It takes a few seconds.", style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { onOpen("More", "MyDetails") }) { Text("Add my details") }
            }
        }
        clipInvite?.takeIf { (_, inv) -> groups.none { it.groupId == inv.groupId } }?.let { (text, inv) ->
            item {
                AppCard(title = "Invitation found") {
                    Text("${inv.leaderName} invited you to \"${inv.name}\".", style = MaterialTheme.typography.bodyLarge)
                    Button(onClick = {
                        scope.launch {
                            when (val r = repo.join(text)) {
                                is JoinOutcome.Joined -> { msg = "You joined \"${r.group.name}\". Open it and send your first update to the group."; onPick(r.group.groupId) }
                                is JoinOutcome.AlreadyIn -> { msg = "You are already in \"${r.group.name}\"."; onPick(r.group.groupId) }
                                is JoinOutcome.Failed -> msg = r.why
                            }
                        }
                    }) { Text("Join \"${inv.name}\"") }
                    HintText("Found in the message you copied. Nothing is sent anywhere until you tap Join.")
                    if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        if (groups.isNotEmpty()) {
            item { SectionTitle("My groups") }
            items(groups, key = { "grp-${it.groupId}" }) { g ->
                AppCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(g.name, style = MaterialTheme.typography.titleMedium)
                            Text(if (g.leaderId == profile?.userId) "You lead this group · up to ${g.maxMembers} people" else "Up to ${g.maxMembers} people", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        FilledTonalButton(onClick = { onPick(g.groupId) }) { Text("Open") }
                    }
                }
            }
        }
        if (profile != null) {
            item {
                com.travelmate.app.ui.theme.SegmentedTabs(listOf("Start a group", "Join a group"), if (shownPanel == "join") 1 else 0) { panel = if (it == 1) "join" else "start" }
                if (groups.isNotEmpty()) HintText("Tap Open on one of your groups above to add expenses, see who pays whom, or share an update.")
            }
            if (shownPanel == "join") item {
                AppCard(title = "Join a group") {
                    HintText("Ask the group leader for the invitation: scan their QR code, or paste the text they sent you.")
                    FilledTonalButton(onClick = { scanQr(ctx, { invite = it; msg = "Code read. Tap Join." }, { msg = it }) }) { Text("Scan the QR code") }
                    OutlinedTextField(invite, { invite = it }, label = { Text("Or paste the invitation here") }, modifier = Modifier.fillMaxWidth())
                    Button(enabled = invite.isNotBlank(), onClick = {
                        scope.launch {
                            when (val r = repo.join(invite)) {
                                is JoinOutcome.Joined -> { invite = ""; msg = "You joined \"${r.group.name}\". Open it and send your first update to the group."; onPick(r.group.groupId) }
                                is JoinOutcome.AlreadyIn -> { msg = "You are already in \"${r.group.name}\"."; onPick(r.group.groupId) }
                                is JoinOutcome.Failed -> msg = r.why
                            }
                        }
                    }) { Text("Join") }
                }
            }
            if (shownPanel == "start") item {
                AppCard(title = "Start a group") {
                    OutlinedTextField(name, { name = it }, label = { Text("Group name, e.g. Vietnam 2027") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = size == GroupMeta.SMALL, onClick = { size = GroupMeta.SMALL }, label = { Text("Small: up to ${GroupMeta.SMALL}") })
                        FilterChip(selected = size == GroupMeta.LARGE, onClick = { size = GroupMeta.LARGE }, label = { Text("Large: up to ${GroupMeta.LARGE}") })
                    }
                    HintText("You become the leader: you invite people, post notices and can remove someone who has left the trip.")
                    Button(enabled = name.isNotBlank(), onClick = {
                        scope.launch { try { val g = repo.createGroup(name, size); name = ""; msg = ""; onPick(g.groupId) } catch (e: Exception) { msg = explain(e) } }
                    }) { Text("Create the group") }
                }
            }
        }
        if (msg.isNotEmpty()) item { Text(msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary) }
        item { HintText("Nothing is sent to any server. Your group shares small encrypted files through WhatsApp or any other app, and the phones merge them safely.") }
    }
}

private enum class GTab(val label: String, val hint: String) {
    EXPENSES("Expenses", "Add what the group spent and see who pays whom."),
    PEOPLE("People", "Who is in the group, and your own family or room name."),
    NOTICES("Notices", "Meeting points and messages from the leader."),
    SHARE("Share and sync", "Invite friends and swap updates. Do this after you add something."),
}

@Composable
private fun GroupDetail(db: AppDb, g: TravelGroup, profile: Profile?, onOpen: (String, String) -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember(db) { GroupRepo(db) }
    val dao = db.groups()
    val memberRows by dao.members(g.groupId).collectAsState(initial = emptyList())
    val expenseRows by dao.expenses(g.groupId).collectAsState(initial = emptyList())
    val noticeRows by dao.notices(g.groupId).collectAsState(initial = emptyList())
    val state = remember(memberRows, expenseRows, noticeRows) {
        GroupState(memberRows.map { it.toLogic() }.associateBy { it.userId }, expenseRows.map { it.toLogic() }.associateBy { it.id }, noticeRows.map { it.toLogic() }.associateBy { it.id })
    }
    val seen = remember(memberRows) { memberRows.associate { it.userId to it.lastSeenAt } }
    val me = profile?.userId ?: ""
    val isLeader = g.leaderId == me
    val active = remember(state) { state.members.values.filter { !it.removed }.sortedWith(compareByDescending<com.travelmate.app.logic.GMember> { it.userId == g.leaderId }.thenBy { it.name.lowercase() }) }
    fun nameOf(id: String) = state.members[id]?.name ?: "Someone (${id.takeLast(4)})"

    var tab by rememberSaveable { mutableStateOf(0) }
    val cur = GTab.entries[tab.coerceIn(0, GTab.entries.lastIndex)]
    var msg by remember { mutableStateOf("") }
    // the personal expenses that were sent to this group, and the Expenses tab rows they came from
    val personal by db.expenses().all().collectAsState(initial = emptyList())
    val links = remember(personal, msg) { com.travelmate.app.logic.GroupBridge.forGroup(com.travelmate.app.money.PeopleStore(ctx).links, g.groupId) }
    var showInvite by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmNewCode by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf<String?>(null) }
    var moreSync by rememberSaveable { mutableStateOf(false) }
    var moreOptions by rememberSaveable { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val bytes = readLimited(ctx, uri)
            msg = if (bytes == null) "That file could not be read, or it is too big." else try {
                val r = repo.import(bytes)
                "Opened. New people: ${r.newPeople}, new expenses: ${r.newExpenses}, changed: ${r.changedExpenses}, new notices: ${r.newNotices}" + if (r.skipped > 0) " (${r.skipped} entries were ignored as invalid)." else "."
            } catch (e: Exception) { explain(e) }
        }
    }

    // ---- sync with friends' phones nearby (Bluetooth and Wi-Fi, no internet) ----
    val nearby = remember(g.groupId) { NearbySync(ctx, repo, scope) }
    val ns by nearby.state.collectAsState()
    androidx.compose.runtime.DisposableEffect(g.groupId) { onDispose { nearby.stop(null) } }
    // ---- sync on the same Wi-Fi (works with iPhones too) ----
    val lan = remember(g.groupId) { com.travelmate.app.group.LanSync(ctx, repo, scope) }
    val ls by lan.state.collectAsState()
    androidx.compose.runtime.DisposableEffect(g.groupId) { onDispose { lan.stop(null) } }
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(ns.running, ls.running) { view.keepScreenOn = ns.running || ls.running; onDispose { view.keepScreenOn = false } }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.all { it }) scope.launch { nearby.start(g, me) }
        else msg = "Sync nearby needs the \"Nearby devices\" permission (Bluetooth and Wi-Fi). You can allow it in the phone's settings."
    }
    fun startNearby() {
        val need = GroupNearby.permissions(android.os.Build.VERSION.SDK_INT).filter { androidx.core.content.ContextCompat.checkSelfPermission(ctx, it) != android.content.pm.PackageManager.PERMISSION_GRANTED }
        if (need.isEmpty()) scope.launch { nearby.start(g, me) } else { com.travelmate.app.security.LockGrace.expectExternal(); permLauncher.launch(need.toTypedArray()) }
    }

    if (showInvite) {
        var invite by remember { mutableStateOf("") }
        androidx.compose.runtime.LaunchedEffect(Unit) { invite = repo.inviteFor(g, state.members[g.leaderId]?.name ?: profile?.name ?: "") }
        val qr = remember(invite) { if (invite.isEmpty()) null else qrBitmap(invite) }
        AlertDialog(
            onDismissRequest = { showInvite = false },
            title = { Text("Invite to \"${g.name}\"") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Friends scan this code in the app (Travel group, Join). Or send them the text.", style = MaterialTheme.typography.bodySmall)
                    qr?.let { Image(it.asImageBitmap(), "Invitation QR code", Modifier.fillMaxWidth().size(260.dp)) }
                    Text("Anyone who has this invitation can join and read the group, so share it only with people you trust.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                Row {
                    TextButton(onClick = { copyText(ctx, "Invitation", invite); msg = "Invitation copied." }) { Text("Copy") }
                    TextButton(onClick = {
                        Launch.start(ctx, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Join my group \"${g.name}\" on Travel Buddy."+"\n\n1. Copy this whole message.\n2. Open Travel Buddy > Money > Split. You will see a Join button.\n\n$invite"), "Send the invitation"), "No app can send this.")
                    }) { Text("Share") }
                }
            },
            dismissButton = { TextButton(onClick = { showInvite = false }) { Text("Close") } },
        )
    }
    if (confirmLeave) AlertDialog(
        onDismissRequest = { confirmLeave = false }, title = { Text("Leave \"${g.name}\"?") },
        text = { Text("This removes the group and its expenses from THIS phone only. Your friends keep theirs, and you can join again with the invitation.") },
        confirmButton = { TextButton(onClick = { confirmLeave = false; scope.launch { repo.leave(g.groupId); com.travelmate.app.money.PeopleStore(ctx).let { it.links = com.travelmate.app.logic.GroupBridge.forgetGroup(it.links, g.groupId) }; onBack() } }) { Text("Leave") } },
        dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Stay") } },
    )
    if (confirmNewCode) AlertDialog(
        onDismissRequest = { confirmNewCode = false }, title = { Text("Start a new group code?") },
        text = { Text("Use this if an invitation reached someone it should not have. The people and expenses move to a new group with a new secret code. The old code stops working, and everyone must join again with the new invitation.") },
        confirmButton = { TextButton(onClick = { confirmNewCode = false; scope.launch { try { val n = repo.newCode(g.groupId); com.travelmate.app.money.PeopleStore(ctx).let { ps -> ps.links = ps.links.map { l -> if (l.groupId == g.groupId) l.copy(groupId = n.groupId) else l } }; msg = "New code made. Share the new invitation."; showInvite = false; onBack() } catch (e: Exception) { msg = explain(e) } } }) { Text("Start a new code") } },
        dismissButton = { TextButton(onClick = { confirmNewCode = false }) { Text("Cancel") } },
    )
    confirmRemove?.let { id ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null }, title = { Text("Remove ${nameOf(id)}?") },
            text = { Text("They stay in old expenses, but cannot be added to new ones. Do this for someone who has left the trip.") },
            confirmButton = { TextButton(onClick = { confirmRemove = null; scope.launch { try { repo.removeMember(g.groupId, id) } catch (e: Exception) { msg = explain(e) } } }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmRemove = null }) { Text("Cancel") } },
        )
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { TextButton(onClick = onBack) { Text("‹ All groups") } }
        item { ScreenHeader(g.name, "${active.size} of ${g.maxMembers} people · " + if (isLeader) "you lead this group" else "you are a member", PageIcons.Group) }

        if (msg.isNotEmpty()) item {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                if (msg.contains("Send your update", true) && cur != GTab.SHARE) TextButton(onClick = { tab = GTab.SHARE.ordinal }) { Text("Go to Share and sync") }
            }
        }
        item {
            com.travelmate.app.ui.theme.SegmentedTabs(GTab.entries.map { if (it == GTab.SHARE) "Share" else it.label }, tab) { tab = it }
            HintText(cur.hint)
        }

        // ---- sharing ----
        if (cur == GTab.SHARE) item {
            AppCard(title = "Share with the group") {
                HintText("Nothing goes online. Send your update in WhatsApp (or any app) after you add something.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { showInvite = true }) { Text("Invite") }
                    Button(onClick = {
                        scope.launch {
                            msg = try {
                                val f = File(File(ctx.cacheDir, "reports").apply { mkdirs() }, "travelmate-" + g.name.replace(Regex("""[^A-Za-z0-9]+"""), "-").trim('-').take(30).ifEmpty { "group" } + ".tmgroup")
                                f.writeBytes(repo.export(g.groupId))
                                ShareFile.file(ctx, f, "application/octet-stream", "Travel Buddy group update") ?: "Update ready. Send it to the group."
                            } catch (e: Exception) { explain(e) }
                        }
                    }) { Text("Send my update") }
                }
                TextButton(onClick = { moreSync = !moreSync }) { Text(if (moreSync || ns.running || ls.running) "Fewer ways to sync" else "More ways to sync") }
                if (moreSync || ns.running || ls.running) {
                Button(onClick = { if (ns.running) nearby.stop("Stopped.") else startNearby() }) { Text(if (ns.running) "Stop searching" else "Sync nearby") }
                HintText("Sync nearby swaps updates directly with friends' phones close by, over Bluetooth and Wi-Fi, with no internet. Both of you open it in this group.")
                // the full result card is further down the page, so say what is happening right here, next to the button that was tapped
                if (ns.status.isNotEmpty()) Text(ns.status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                Button(onClick = { if (ls.running) lan.stop("Stopped.") else scope.launch { nearby.stop(null); lan.start(g, me) } }) { Text(if (ls.running) "Stop Wi-Fi sync" else "Sync on Wi-Fi") }
                HintText("Sync on Wi-Fi swaps updates with friends on the same Wi-Fi, or on one friend's hotspot, including friends with an iPhone. Both of you open it in this group.")
                if (ls.status.isNotEmpty()) Text(ls.status, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                FilledTonalButton(onClick = { com.travelmate.app.security.LockGrace.expectExternal(); picker.launch(arrayOf("*/*")) }) { Text("Open a friend's update (file)") }
                }
                Text("Last sent: ${whenText(g.lastExportAt)}   ·   Last received: ${whenText(g.lastImportAt)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!isLeader && g.lastExportAt == 0L) Text("Tip: send your first update to the group leader now, so they can see you in the group.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
        if (cur == GTab.SHARE && (ns.running || ns.status.isNotEmpty() || ns.results.isNotEmpty())) item {
            AppCard(title = "Sync nearby") {
                if (ns.status.isNotEmpty()) Text(ns.status, style = MaterialTheme.typography.bodyMedium)
                ns.results.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                if (ns.running) TextButton(onClick = { nearby.stop("Stopped.") }) { Text("Stop") }
            }
        }
        if (cur == GTab.SHARE && (ls.running || ls.status.isNotEmpty() || ls.results.isNotEmpty())) item {
            AppCard(title = "Sync on Wi-Fi") {
                if (ls.status.isNotEmpty()) Text(ls.status, style = MaterialTheme.typography.bodyMedium)
                ls.results.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                if (ls.running) TextButton(onClick = { lan.stop("Stopped.") }) { Text("Stop") }
            }
        }
        when (cur) {
            GTab.EXPENSES -> expensesTab(ctx, repo, g, state, active, me, ::nameOf, personal, links, onOpen, { tab = GTab.SHARE.ordinal }) { msg = it }
            GTab.PEOPLE -> peopleTab(repo, g, state, active, seen, me, isLeader, profile, { msg = it }, { confirmRemove = it })
            GTab.NOTICES -> noticesTab(ctx, repo, g, state, isLeader, onOpen) { msg = it }
            GTab.SHARE -> {}
        }

        if (cur == GTab.SHARE) item {
            AppCard {
                TextButton(onClick = { moreOptions = !moreOptions }) { Text(if (moreOptions) "Hide options" else "More options") }
                if (moreOptions) {
                    if (isLeader) {
                        TextButton(onClick = { confirmNewCode = true }) { Text("Start a new group code") }
                        HintText("Use it if an invitation reached someone it should not have.")
                    }
                    TextButton(onClick = { confirmLeave = true }) { Text("Leave this group", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Expenses
// ---------------------------------------------------------------------------------------------------------------------
private fun androidx.compose.foundation.lazy.LazyListScope.expensesTab(
    ctx: Context, repo: GroupRepo, g: TravelGroup, state: GroupState, active: List<com.travelmate.app.logic.GMember>, me: String, nameOf: (String) -> String,
    personal: List<com.travelmate.app.data.Expense>, links: List<com.travelmate.app.logic.GroupBridge.Link>, onOpen: (String, String) -> Unit, goShare: () -> Unit, say: (String) -> Unit,
) {
    val live = state.expenses.values.filter { !it.deleted }.sortedWith(compareByDescending<GExpense> { it.dateMillis }.thenBy { it.id })
    item { ExpenseForm(ctx, repo, g, active, me, say) }
    item { FilledTonalButton(onClick = goShare, modifier = Modifier.fillMaxWidth()) { Text("Share with the group (send my update)") } }

    // the personal expenses that were sent into this group, with a way back to the Expenses tab
    val fromMine = links.mapNotNull { l -> personal.firstOrNull { it.id == l.expenseId }?.let { it to l } }
    if (fromMine.isNotEmpty()) item {
        AppCard(title = "From your Expenses tab") {
            fromMine.forEach { (e, _) ->
                Text("${e.title}: ${Splitter.format(e.amountMinor)} ${e.currency}, paid by ${e.paidBy}", style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { CrossTab.heading = com.travelmate.app.logic.Ledgers.of(e); onOpen("Money", "Expenses") }) { Text("Open in Expenses (${com.travelmate.app.logic.Ledgers.of(e)})") }
            }
        }
    }

    if (live.isNotEmpty()) {
        item {
            val transfers = GroupSplit.settle(state)
            AppCard(title = "Who pays whom") {
                if (transfers.isEmpty()) Text("Everyone is even.", style = MaterialTheme.typography.bodyMedium)
                transfers.forEach { t -> Text("${t.fromLabel} pays ${t.toLabel}  ${Splitter.format(t.amountMinor)} ${t.currency}", style = MaterialTheme.typography.bodyMedium) }
                if (transfers.isNotEmpty()) FilledTonalButton(modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp), onClick = {
                    say(shareMessage(ctx, com.travelmate.app.logic.SettleMessage.build(g.name, transfers.map { com.travelmate.app.logic.SettleMessage.Line(it.fromLabel, it.toLabel, it.amountMinor, it.currency) }), "Settling up: ${g.name}") ?: "")
                }) { Text("Send a reminder message") }
                HintText(com.travelmate.app.logic.SettleText.GROUP_SHORT_LIST)
                val cur = live.map { it.currency }.distinct().sorted()
                cur.forEach { c ->
                    val total = live.filter { it.currency == c }.sumOf { it.amountMinor }; val (paid, share) = GroupSplit.totals(state, me, c)
                    Text("$c: group total ${Splitter.format(total)} · you paid ${Splitter.format(paid)} · your share ${Splitter.format(share)}", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
    item { SectionTitle("Latest expenses") }
    if (live.isEmpty()) item { HintText("No expenses yet. Tap \"Add an expense\" above to start.") }
    items(live, key = { "gx-${it.id}" }) { e -> ExpenseRow(repo, g, e, active, me, nameOf, links.any { it.groupExpenseId == e.id }, say) }
}

private val StringSetSaver = androidx.compose.runtime.saveable.Saver<Set<String>, ArrayList<String>>(save = { ArrayList(it) }, restore = { it.toSet() })

@Composable
private fun ExpenseForm(ctx: Context, repo: GroupRepo, g: TravelGroup, active: List<com.travelmate.app.logic.GMember>, me: String, say: (String) -> Unit, editing: GExpense? = null, onDone: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val defaultCur = remember { runCatching { com.travelmate.app.money.RateStore(ctx).homeCurrency }.getOrDefault("USD") }
    var open by rememberSaveable { mutableStateOf(editing != null) }
    var title by rememberSaveable(editing?.id) { mutableStateOf(editing?.title ?: "") }
    var amount by rememberSaveable(editing?.id) { mutableStateOf(editing?.let { Splitter.format(it.amountMinor) } ?: "") }
    var currency by rememberSaveable(editing?.id) { mutableStateOf(editing?.currency ?: defaultCur) }
    var payer by rememberSaveable(editing?.id) { mutableStateOf(editing?.payerId ?: me) }
    var shared by rememberSaveable(editing?.id, stateSaver = StringSetSaver) { mutableStateOf(editing?.sharedWith?.toSet() ?: emptySet<String>()) }     // empty = everyone
    var error by remember { mutableStateOf("") }
    var heard by remember { mutableStateOf("") }

    // Say it instead of typing it: "dinner 1200 paid by Raj". The form is filled in and you check it.
    val voice = rememberVoiceInput(
        prompt = "Say what the group spent",
        onResult = { text ->
            val d = com.travelmate.app.logic.VoiceParser.parse(text, currency.ifBlank { defaultCur })
            if (d == null) { heard = "Heard: \"$text\". Say an amount too, like \"dinner 1200 paid by Raj\"."; error = "" }
            else {
                val r = com.travelmate.app.logic.GroupBridge.fromVoice(d, active, me)
                title = d.title; amount = Splitter.format(d.amountMinor); currency = d.currency
                payer = r.payerId ?: me; shared = r.sharedIds.toSet()
                open = true; error = ""
                heard = "Heard: \"$text\". Check the details, then tap Save expense." +
                    if (r.unmatched.isNotEmpty()) " These names are not in the group, so they were left out: ${r.unmatched.joinToString(", ")}." else ""
            }
        },
        onError = { error = it; open = true },
    )

    AppCard(title = if (editing != null) "Change your expense" else null) {
        if (!open) {
            Button(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text("Add an expense") }
            FilledTonalButton(onClick = voice, modifier = Modifier.fillMaxWidth()) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Mic, null)
                Text("  Speak it, e.g. \"dinner 1200 paid by Raj\"")
            }
            if (heard.isNotEmpty()) Text(heard, style = MaterialTheme.typography.bodySmall)
            return@AppCard
        }
        if (editing == null) {
            FilledTonalButton(onClick = voice) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Mic, null)
                Text("  Speak it")
            }
            if (heard.isNotEmpty()) Text(heard, style = MaterialTheme.typography.bodySmall)
        }
        OutlinedTextField(title, { title = it }, label = { Text("What for") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(amount, { amount = it }, label = { Text("Amount") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
            OutlinedTextField(currency, { currency = it.uppercase().take(3) }, label = { Text("Currency") }, singleLine = true, modifier = Modifier.weight(0.6f))
        }
        // the group's people as drop-downs (two people with the same name get the end of their ID added)
        fun label(m: com.travelmate.app.logic.GMember): String =
            (if (m.userId == me) "Me" else m.name) + if (active.count { it.name.equals(m.name, true) } > 1) " (${m.userId.takeLast(4)})" else ""
        var payOpen by remember { mutableStateOf(false) }
        var shOpen by remember { mutableStateOf(false) }
        Text("Paid by", style = MaterialTheme.typography.bodySmall)
        androidx.compose.material3.OutlinedButton(onClick = { payOpen = true }, modifier = Modifier.fillMaxWidth()) {
            Text(active.firstOrNull { it.userId == payer }?.let(::label) ?: "Choose", modifier = Modifier.weight(1f)); Text("▾")
        }
        androidx.compose.material3.DropdownMenu(expanded = payOpen, onDismissRequest = { payOpen = false }) {
            active.forEach { m -> androidx.compose.material3.DropdownMenuItem(text = { Text(label(m)) }, onClick = { payer = m.userId; payOpen = false }) }
        }
        Text("Shared by", style = MaterialTheme.typography.bodySmall)
        androidx.compose.material3.OutlinedButton(onClick = { shOpen = true }, modifier = Modifier.fillMaxWidth()) {
            Text(if (shared.isEmpty()) "Everyone" else active.filter { it.userId in shared }.joinToString(", ") { label(it) }, modifier = Modifier.weight(1f)); Text("▾")
        }
        androidx.compose.material3.DropdownMenu(expanded = shOpen, onDismissRequest = { shOpen = false }) {
            androidx.compose.material3.DropdownMenuItem(text = { Text("Everyone") }, onClick = { shared = emptySet(); shOpen = false })
            active.forEach { m ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Row(verticalAlignment = Alignment.CenterVertically) { androidx.compose.material3.Checkbox(checked = m.userId in shared, onCheckedChange = null); Text(label(m), modifier = Modifier.padding(start = 8.dp)) } },
                    onClick = { shared = if (m.userId in shared) shared - m.userId else shared + m.userId },
                )
            }
            androidx.compose.material3.DropdownMenuItem(text = { Text("Done", color = MaterialTheme.colorScheme.primary) }, onClick = { shOpen = false })
        }
        HintText("Everyone means all people in the group. New people join through Invite in Share and sync.")
        if (error.isNotEmpty()) Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = {
                val minor = Splitter.parseMinor(amount)
                when {
                    title.isBlank() -> error = "Say what the expense was for."
                    Splitter.noCentsMessage(amount, currency) != null -> error = Splitter.noCentsMessage(amount, currency)!!
                    minor == null -> error = Splitter.tooManyDecimals(amount) ?: "Enter an amount like 12.50."
                    currency.length != 3 -> error = "Use a three-letter currency code, like USD."
                    else -> scope.launch {
                        val who = if (shared.isEmpty()) active.map { it.userId } else shared.toList()
                        try {
                            if (editing != null) repo.editExpense(g.groupId, editing.id, title, minor, currency, editing.category, payer, who)
                            else repo.addExpense(g.groupId, title, minor, currency, "", payer, who, System.currentTimeMillis())
                            error = ""; title = ""; amount = ""; shared = emptySet(); payer = me; open = editing != null; heard = ""
                            say("Saved. Send your update so friends see it."); onDone()
                        } catch (e: Exception) { error = explain(e) }
                    }
                }
            }, modifier = Modifier.weight(1f)) { Text("Save expense") }
            TextButton(onClick = { open = false; error = ""; onDone() }) { Text("Cancel") }
        }
    }
}

@Composable
private fun ExpenseRow(repo: GroupRepo, g: TravelGroup, e: GExpense, active: List<com.travelmate.app.logic.GMember>, me: String, nameOf: (String) -> String, fromMyExpenses: Boolean, say: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf(false) }
    if (editing) { ExpenseForm(ctx, repo, g, active, me, say, editing = e) { editing = false }; return }
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(e.title, style = MaterialTheme.typography.titleSmall)
                Text("${Splitter.format(e.amountMinor)} ${e.currency} · paid by ${if (e.payerId == me) "you" else nameOf(e.payerId)} · shared by ${e.sharedWith.size}", style = MaterialTheme.typography.bodySmall)
                Text("added by ${if (e.ownerId == me) "you" else nameOf(e.ownerId)} · ${whenText(e.dateMillis)}" + if (fromMyExpenses) " · from your Expenses tab" else "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (e.ownerId == me) {
                TextButton(onClick = { editing = true }) { Text("Edit") }
                TextButton(onClick = { scope.launch { try { repo.deleteExpense(g.groupId, e.id); say("Deleted. Send your update so friends see it.") } catch (x: Exception) { say(explain(x)) } } }) { Text("Delete") }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// People
// ---------------------------------------------------------------------------------------------------------------------
private fun androidx.compose.foundation.lazy.LazyListScope.peopleTab(
    repo: GroupRepo, g: TravelGroup, state: GroupState, active: List<com.travelmate.app.logic.GMember>, seen: Map<String, Long>, me: String, isLeader: Boolean, profile: Profile?,
    say: (String) -> Unit, askRemove: (String) -> Unit,
) {
    item { MyPart(repo, g, state, me, profile, say) }
    item { SectionTitle("People (${active.size} of ${g.maxMembers})") }
    items(active, key = { "pp-${it.userId}" }) { m ->
        val ctx = androidx.compose.ui.platform.LocalContext.current
        AppCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(m.name + (if (m.userId == me) " (you)" else "") + (if (m.userId == g.leaderId) " · leader" else ""), style = MaterialTheme.typography.titleSmall)
                    if (m.family.isNotBlank()) Text(m.family, style = MaterialTheme.typography.bodySmall)
                    Text(if (m.userId == me) "Your ID: ${m.userId}" else "Heard from: " + whenText(seen[m.userId] ?: 0L), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    m.phone?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                }
                if (m.phone != null && m.userId != me) TextButton(onClick = { say(Launch.dial(ctx, m.phone) ?: "") }) { Text("Call") }
                if (isLeader && m.userId != me) TextButton(onClick = { askRemove(m.userId) }) { Text("Remove") }
            }
        }
    }
    val gone = state.members.values.filter { it.removed }
    if (gone.isNotEmpty()) item { HintText("No longer in the group: " + gone.joinToString(", ") { it.name }) }
}

@Composable
private fun MyPart(repo: GroupRepo, g: TravelGroup, state: GroupState, me: String, profile: Profile?, say: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val mine = state.members[me]
    var family by remember(mine?.family) { mutableStateOf(mine?.family ?: "") }
    var sharePhone by remember(g.sharePhone) { mutableStateOf(g.sharePhone) }
    AppCard(title = "About me in this group") {
        OutlinedTextField(family, { family = it }, label = { Text("My family or room (people with the same name settle up as one)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (profile != null && profile.phone.isNotBlank()) LabeledCheck(sharePhone, { sharePhone = it }, "Let this group see my phone number (so they can call me if I am lost)")
        else HintText("Add your phone number in My details if you want the group to be able to call you.")
        Button(onClick = { scope.launch { try { repo.updateMe(g.groupId, family, sharePhone && profile?.phone?.isNotBlank() == true); say("Saved. Send your update so friends see it.") } catch (e: Exception) { say(explain(e)) } } }) { Text("Save") }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Notices
// ---------------------------------------------------------------------------------------------------------------------
private fun androidx.compose.foundation.lazy.LazyListScope.noticesTab(
    ctx: Context, repo: GroupRepo, g: TravelGroup, state: GroupState, isLeader: Boolean, onOpen: (String, String) -> Unit, say: (String) -> Unit,
) {
    val live = state.notices.values.filter { !it.deleted }.sortedByDescending { it.updatedAt }
    if (isLeader) item { NoticeForm(ctx, repo, g, say) }
    if (live.isEmpty()) item { HintText(if (isLeader) "No notices yet. Post a meeting point or an announcement above." else "No notices from the leader yet.") }
    items(live, key = { "nt-${it.id}" }) { n ->
        val scope = rememberCoroutineScope()
        AppCard(Modifier.fillMaxWidth()) {
            Text(if (n.kind == GNotice.MEET) "Meet here" else "Notice", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Text(n.text, style = MaterialTheme.typography.bodyLarge)
            Text(whenText(n.updatedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (n.lat != null && n.lon != null) TextButton(onClick = { RouteBus.request = RouteRequest(n.text.take(40), n.lat, n.lon); onOpen("Trip", "Maps") }) { Text("Directions") }
                if (isLeader) TextButton(onClick = { scope.launch { try { repo.deleteNotice(g.groupId, n.id) } catch (e: Exception) { say(explain(e)) } } }) { Text("Delete") }
            }
        }
    }
}

@Composable
private fun NoticeForm(ctx: Context, repo: GroupRepo, g: TravelGroup, say: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var meet by remember { mutableStateOf(true) }
    var text by remember { mutableStateOf("") }
    var useHere by remember { mutableStateOf(true) }
    AppCard(title = "Post to the group") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = meet, onClick = { meet = true }, label = { Text("Meet here") })
            FilterChip(selected = !meet, onClick = { meet = false }, label = { Text("Notice") })
        }
        OutlinedTextField(text, { text = it }, label = { Text(if (meet) "Where and when, e.g. Hotel lobby at 8:00" else "Your message") }, modifier = Modifier.fillMaxWidth())
        if (meet) LabeledCheck(useHere, { useHere = it }, "Pin my current position as the meeting point")
        Button(enabled = text.isNotBlank(), onClick = {
            scope.launch {
                val here = if (meet && useHere) Where.lastKnown(ctx)?.point else null
                try {
                    repo.postNotice(g.groupId, if (meet) GNotice.MEET else GNotice.NOTICE, text, here?.lat, here?.lon)
                    text = ""; say(if (meet && useHere && here == null) "Posted without a position (your location is not known yet). Send your update so friends see it." else "Posted. Send your update so friends see it.")
                } catch (e: Exception) { say(explain(e)) }
            }
        }) { Text("Post") }
    }
}
