package com.travelmate.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.travelmate.app.ai.AiException
import com.travelmate.app.ai.AiGateway
import com.travelmate.app.ai.AiSettings
import com.travelmate.app.ai.Budget
import com.travelmate.app.ai.Effort
import com.travelmate.app.ai.Kind
import com.travelmate.app.ai.ParsedPlan
import com.travelmate.app.ai.PlanTime
import com.travelmate.app.ai.Pricing
import com.travelmate.app.ai.Prompts
import com.travelmate.app.ai.Scrubber
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Event
import com.travelmate.app.data.EventDao
import com.travelmate.app.docs.EventReminders
import com.travelmate.app.lang.LangData
import com.travelmate.app.ui.theme.AppCard
import java.time.LocalDate
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A small preview-sized bitmap of a photo file, turned upright using its EXIF orientation. */
private fun decodePhoto(f: java.io.File, maxEdge: Int): android.graphics.Bitmap? {
    // a huge photo on a phone with little free memory: decode again at half, then a quarter of the size instead of crashing
    for (extra in intArrayOf(1, 2, 4, 8)) {
        try { return decodePhotoOnce(f, maxEdge, extra) } catch (e: OutOfMemoryError) { /* try a smaller size */ }
    }
    return null
}

private fun decodePhotoOnce(f: java.io.File, maxEdge: Int, extraSample: Int): android.graphics.Bitmap? {
    val b = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    android.graphics.BitmapFactory.decodeFile(f.path, b)
    if (b.outWidth <= 0) return null
    val o = android.graphics.BitmapFactory.Options().apply { inSampleSize = com.travelmate.app.ai.GuidePhoto.sampleSize(b.outWidth, b.outHeight, maxEdge) * extraSample }
    val bmp = android.graphics.BitmapFactory.decodeFile(f.path, o) ?: return null
    val deg = when (runCatching { android.media.ExifInterface(f.path).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)) {
        android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    val (tw, th) = com.travelmate.app.ai.GuidePhoto.targetSize(bmp.width, bmp.height, maxEdge)
    val scaled = if (tw != bmp.width) android.graphics.Bitmap.createScaledBitmap(bmp, tw, th, true) else bmp
    return if (deg == 0f) scaled else android.graphics.Bitmap.createBitmap(scaled, 0, 0, scaled.width, scaled.height, android.graphics.Matrix().apply { postRotate(deg) }, true)
}

/** The photo as a small JPEG (long edge at most 1280 px) for sending. Location data in the file is not included. */
private fun photoJpeg(f: java.io.File): ByteArray? {
    val bmp = decodePhoto(f, com.travelmate.app.ai.GuidePhoto.MAX_EDGE) ?: return null
    return try { java.io.ByteArrayOutputStream().also { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray() } catch (e: OutOfMemoryError) { null }
}

/** What is about to be sent, shown to the user for approval. Nothing leaves the phone before they tap Send. */
private data class Pending(
    val kind: Kind, val system: String, val text: String, val removed: List<String>,
    val requestedMax: Long, val effMax: Long, val effort: Effort, val worstUsd: Double, val saved: Boolean,
)

private data class Spec(val kind: Kind, val system: String, val text: String, val maxTokens: Long, val effort: Effort)

@Composable
fun GuideScreen(settings: AiSettings, gateway: AiGateway, country: String?, events: EventDao, onOpenSettings: () -> Unit = {}, onOpenPhrases: (() -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    var guideMode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }       // 0 = Country guide (free, offline), 1 = Ask AI
    var guideIso by androidx.compose.runtime.saveable.rememberSaveable(country) {
        mutableStateOf(country?.lowercase()?.takeIf { com.travelmate.app.logic.Essentials.forCountry(it) != null } ?: "in")
    }
    val guideOpen = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    val ctx = LocalContext.current
    val online by rememberOnline()
    val savedAnswers by AppDb.get(ctx).aiCache().guideAnswers().collectAsState(initial = emptyList())
    var planMode by remember { mutableStateOf(false) }
    var moreOpts by remember { mutableStateOf(false) }
    var question by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    // planner fields
    var start by remember { mutableStateOf("09:00") }
    var end by remember { mutableStateOf("18:00") }
    var interests by remember { mutableStateOf("") }
    var budget by remember { mutableStateOf("") }
    var pace by remember { mutableStateOf("Balanced") }
    var group by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    var pending by remember { mutableStateOf<Pending?>(null) }
    var working by remember { mutableStateOf(false) }
    var answer by remember { mutableStateOf("") }
    var plan by remember { mutableStateOf<ParsedPlan?>(null) }
    var planDate by remember { mutableStateOf(LocalDate.now()) }
    var status by remember { mutableStateOf("") }
    var usageLine by remember { mutableStateOf("") }

    val voice = rememberVoiceInput(prompt = "Ask your question", onResult = { question = it }, onError = { status = it })
    val provider = settings.provider
    val ready = settings.enabled && settings.hasKey(provider)
    val countryName = if (settings.includeCountry && !country.isNullOrBlank()) LangData.countryName(country) else ""
    val where = listOf(city.trim(), countryName).filter { it.isNotEmpty() }.joinToString(", ")

    // ---------------- camera option: photograph something and have it explained ----------------
    var cameraMode by remember { mutableStateOf(false) }
    var photoFile by remember { mutableStateOf<java.io.File?>(null) }
    var takingFile by remember { mutableStateOf<java.io.File?>(null) }
    val photoPreview = remember(photoFile) { photoFile?.let { f -> runCatching { decodePhoto(f, 600)?.asImageBitmap() }.getOrNull() } }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { java.io.File(ctx.cacheDir, "guidecam").deleteRecursively() } }

    fun newPhoto(f: java.io.File) { photoFile?.delete(); photoFile = f; answer = ""; status = ""; usageLine = "" }
    val takePhoto = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.TakePicture()) { ok ->
        val f = takingFile; takingFile = null
        if (ok && f != null) newPhoto(f) else f?.delete()
    }
    val pickPhoto = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val f = withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val dir = java.io.File(ctx.cacheDir, "guidecam").apply { mkdirs() }
                    java.io.File.createTempFile("pick", ".jpg", dir).also { out ->
                        ctx.contentResolver.openInputStream(uri)?.use { i -> out.outputStream().use { o -> i.copyTo(o) } }
                    }
                }.getOrNull()
            }
            if (f != null) newPhoto(f) else status = "Could not open that photo."
        }
    }
    fun snapPhoto() {
        val dir = java.io.File(ctx.cacheDir, "guidecam").apply { mkdirs() }
        val f = java.io.File.createTempFile("guide", ".jpg", dir)
        takingFile = f
        takePhoto.launchExternal(androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f))
    }
    fun cancelPhoto() { photoFile?.delete(); photoFile = null }

    fun sendPhoto() {
        val f = photoFile ?: return
        working = true; answer = ""; status = "Sending the photo to ${provider.label}…"
        scope.launch {
            try {
                val jpeg = withContext(kotlinx.coroutines.Dispatchers.IO) { photoJpeg(f) } ?: throw AiException("Could not read the photo.")
                val r = gateway.askImage(com.travelmate.app.ai.GuidePhoto.SYSTEM, com.travelmate.app.ai.GuidePhoto.question(where), jpeg, com.travelmate.app.ai.GuidePhoto.MAX_TOKENS)
                usageLine = "Used ${r.inputTokens + r.outputTokens} tokens. This month: ${settings.usedTokensTotal()} of ${settings.tokenCap} tokens."
                status = ""
                when {
                    r.refused -> status = "The service declined to explain that photo."
                    r.text.isBlank() -> status = "The service sent an empty answer. Try again, or try another model in Settings."
                    else -> { answer = r.text.trim(); cancelPhoto() }
                }
            } catch (e: AiException) { status = e.message ?: "Something went wrong." }
            catch (e: Exception) { status = "Something went wrong (${e.javaClass.simpleName})." }
            working = false
        }
    }

    /** Offline fallback: read the writing in the photo on the phone. Nothing is uploaded. */
    fun readOnPhone() {
        val f = photoFile ?: return
        working = true; answer = ""; status = "Reading the text on this phone…"
        scope.launch {
            try {
                val blocks = com.travelmate.app.ocr.Ocr.read(ctx, androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f), com.travelmate.app.ocr.Ocr.Script.LATIN)
                answer = com.travelmate.app.ai.GuidePhoto.offlineText(blocks); status = ""; cancelPhoto()
            } catch (e: Exception) { status = "Could not read the photo on this phone." }
            working = false
        }
    }


    fun prepare() {
        status = ""; answer = ""; plan = null
        val spec: Spec = if (!planMode) {
            if (question.isBlank()) { status = "Type a question first."; return }
            val ctxLine = buildString { if (where.isNotEmpty()) append("I am in $where. "); append("Today is ${LocalDate.now()}.") }
            Spec(Kind.GUIDE, Prompts.GUIDE_SYSTEM, "$ctxLine\n\nQuestion: ${question.trim()}", Prompts.GUIDE_MAX_TOKENS, Effort.LOW)
        } else {
            planDate = LocalDate.now()
            if (!PlanTime.valid(start) || !PlanTime.valid(end)) { status = "Use times like 09:00 and 18:00."; return }
            val req = Prompts.PlanRequest(where, planDate.toString(), start.trim(), end.trim(), interests.trim(), budget.trim(), pace, group.trim(), busy.trim(), notes.trim())
            Spec(Kind.PLAN, Prompts.PLAN_SYSTEM, req.toText(), Prompts.PLAN_MAX_TOKENS, Effort.MEDIUM)
        }
        val scrubbed = Scrubber.scrub(spec.text)
        scope.launch {
            val saved = gateway.cachedAnswer(spec.kind, spec.system, scrubbed.text) != null
            val eff = gateway.effectiveMax(spec.kind, spec.maxTokens)
            val worst = if (saved) 0.0 else settings.cost(provider, Pricing.estimateTokens(spec.system + scrubbed.text), eff)
            when {
                !saved && !online -> status = "You are offline. Only answers you saved earlier work right now. Try again when you have a connection."
                !saved && settings.pricesKnown(provider) && !Budget.allowed(settings.usedUsd(), settings.capUsd, worst) ->
                    status = "This could take this month past your $${"%.2f".format(settings.capUsd)} limit. Raise it in Settings."
                else -> pending = Pending(spec.kind, spec.system, scrubbed.text, scrubbed.removed, spec.maxTokens, eff, spec.effort, worst, saved)
            }
        }
    }

    fun send(p: Pending) {
        pending = null; working = true; status = if (p.saved) "" else "Asking ${provider.label}…"
        scope.launch {
            try {
                val r = gateway.ask(p.kind, p.system, p.text, p.requestedMax, p.effort)
                usageLine = if (r.cached) "Saved answer. No tokens used."
                else "Used ${r.inputTokens + r.outputTokens} tokens" + (if (settings.pricesKnown(provider)) " (about $${"%.4f".format(settings.cost(provider, r.inputTokens, r.outputTokens))})" else "") +
                    ". This month: ${settings.usedTokensTotal()} of ${settings.tokenCap} tokens."
                status = ""
                when {
                    r.refused -> status = "The service declined to answer that."
                    r.text.isBlank() -> status = "The service sent an empty answer. Try a shorter question, or turn off economy mode in Settings."
                    p.kind == Kind.PLAN -> { plan = Prompts.parsePlan(r.text); if (plan == null) answer = r.text }
                    else -> answer = r.text.trim()
                }
            } catch (e: AiException) { status = e.message ?: "Something went wrong." }
            catch (e: Exception) { status = "Something went wrong (${e.javaClass.simpleName})." }
            working = false
        }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { com.travelmate.app.ui.theme.ScreenHeader("Travel Guide", "Pocket guide, tips, safety and local info", com.travelmate.app.ui.theme.PageIcons.Guide) }
        item { com.travelmate.app.ui.theme.SegmentedTabs(listOf("Country guide", "Ask AI"), guideMode) { guideMode = it } }
        item { com.travelmate.app.ui.theme.HintText(if (guideMode == 0) "Works offline. Already on your phone." else if (online) "Needs internet and your own AI key." else "Needs internet. You are offline now.") }
        if (guideMode == 0) countryGuideItems(guideIso, { guideIso = it }, guideOpen, onOpenPhrases) else {
        item {
            if (!ready) {
                AppCard(title = "Ask AI (optional)") {
                    Text("Add your key in AI settings to ask questions, plan your day or explain a photo. The Country guide works without it.", style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = onOpenSettings) { Text("Open AI settings") }
                }
            } else {
              AppCard(title = if (cameraMode) "Photo guide" else if (planMode) "Plan my day" else "Ask a question") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.FilterChip(selected = !planMode && !cameraMode, onClick = { planMode = false; cameraMode = false; pending = null }, label = { Text("Ask") })
                        androidx.compose.material3.FilterChip(selected = planMode && !cameraMode, onClick = { planMode = true; cameraMode = false; pending = null }, label = { Text("Plan my day") })
                        androidx.compose.material3.FilterChip(selected = cameraMode, onClick = { cameraMode = true; pending = null }, label = { Text("Camera") })
                    }
                }
                Text("${provider.label} · ${settings.model(provider)}" + if (settings.economy) " · economy" else "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!online) Text("You are offline. Answers you saved before still work, and are listed below.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)

                OutlinedTextField(city, { city = it }, label = { Text("City or area (optional)") }, modifier = Modifier.fillMaxWidth())
                if (countryName.isNotEmpty()) Text("Country that will be included: $countryName", style = MaterialTheme.typography.bodySmall)

                if (cameraMode) {
                    Text("Take a photo of a monument, building, place, object, artwork or sign. You get what it is, its history, why it matters and visiting tips.", style = MaterialTheme.typography.bodyMedium)
                    Text(com.travelmate.app.ai.GuidePhoto.sendNotice(provider.label).replace("Tap Send and this", "The photo stays on your phone until you tap Send. Then it"), style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(enabled = !working, onClick = { snapPhoto() }) { Text("Take photo") }
                        androidx.compose.material3.FilledTonalButton(enabled = !working, onClick = { pickPhoto.launchExternal(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("Choose photo") }
                    }
                } else if (!planMode) {
                    OutlinedTextField(question, { question = it }, label = { Text("Ask anything about where you are") }, modifier = Modifier.fillMaxWidth(),
                        trailingIcon = { IconButton(onClick = voice) { Icon(Icons.Filled.Mic, "Speak your question") } })
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(start, { start = it }, label = { Text("Start") }, modifier = Modifier.weight(1f))
                        OutlinedTextField(end, { end = it }, label = { Text("End") }, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(interests, { interests = it }, label = { Text("Interests, e.g. food, old buildings") }, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = { moreOpts = !moreOpts }) { Text(if (moreOpts) "Fewer options" else "More options") }
                    if (moreOpts) {
                        OutlinedTextField(budget, { budget = it }, label = { Text("Budget for the day (optional)") }, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                        Row { listOf("Relaxed", "Balanced", "Packed").forEach { p -> TextButton(onClick = { pace = p }) { Text(if (pace == p) "● $p" else p) } } }
                        OutlinedTextField(group, { group = it }, label = { Text("Who is with you (optional)") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(busy, { busy = it }, label = { Text("Busy times, e.g. meeting 15:00-17:00") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(notes, { notes = it }, label = { Text("Anything else (optional)") }, modifier = Modifier.fillMaxWidth())
                    }
                }
                if (!cameraMode) Button(enabled = !working && pending == null, onClick = { prepare() }) { Text("Review before sending") }
              }
            }
            if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.bodySmall)
        }

        if (cameraMode && photoFile != null) item {
            AppCard(title = "This photo will be sent to ${provider.label}") {
                photoPreview?.let { androidx.compose.foundation.Image(it, "Your photo", Modifier.fillMaxWidth().padding(bottom = 4.dp), contentScale = androidx.compose.ui.layout.ContentScale.Fit) }
                Text(com.travelmate.app.ai.GuidePhoto.sendNotice(provider.label), style = MaterialTheme.typography.bodySmall)
                if (!online) Text("You are offline. You can still read the writing in the photo on this phone.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !working && online, onClick = { sendPhoto() }) { Text("Send") }
                    androidx.compose.material3.OutlinedButton(enabled = !working, onClick = { readOnPhone() }) { Text("Read text only") }
                    TextButton(enabled = !working, onClick = { cancelPhoto() }) { Text("Cancel") }
                }
                Text("\"Read text only\" works with no internet and sends nothing. It can read writing but cannot tell what a building or object is.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        pending?.let { p ->
            item {
                AppCard(title = if (p.saved) "Saved answer found" else "This will be sent to ${provider.label}") {
                    Text(p.text)
                    if (p.saved) Text("You asked this before. Showing the saved answer uses no tokens and no internet.", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                    else {
                        if (p.removed.isNotEmpty()) Text("Removed automatically: ${p.removed.joinToString(", ")}", color = MaterialTheme.colorScheme.error)
                        Text("Not sent: your passwords, documents, expenses, plans, recordings, exact location.", style = MaterialTheme.typography.bodySmall)
                        Text("Up to ${p.effMax} tokens of answer" + (if (settings.pricesKnown(provider)) ", highest cost about $${"%.3f".format(p.worstUsd)}" else "") + ".", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { send(p) }) { Text(if (p.saved) "Show saved answer" else "Send") }
                        TextButton(onClick = { pending = null }) { Text("Cancel") }
                    }
                }
            }
        }

        if (answer.isNotEmpty()) item {
            AppCard {
                Text(answer)
                Text("Information can be out of date. Confirm hours, prices and rules locally.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        plan?.let { pl ->
            item {
                AppCard(title = "Your plan for $planDate") {
                    if (pl.summary.isNotEmpty()) Text(pl.summary)
                    pl.stops.forEach { s ->
                        Column(Modifier.padding(top = 4.dp)) {
                            Text("${s.time}  ${s.title}", style = MaterialTheme.typography.titleSmall)
                            if (s.note.isNotEmpty()) Text(s.note, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (pl.tips.isNotEmpty()) {
                        Text("Tips", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                        pl.tips.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    }
                    Text("Opening hours may have changed. Check important stops before you go.", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = {
                        scope.launch {
                            var n = 0
                            pl.stops.forEach { s -> PlanTime.toMillis(planDate, s.time)?.let { ms -> EventReminders.add(ctx, events, Event(title = s.title, timeMillis = ms, notes = s.note)); n++ } }
                            status = "Added $n stops to your Plan, with reminders."
                        }
                    }) { Text("Add all to Plan") }
                }
            }
        }

        if (usageLine.isNotEmpty()) item { Text(usageLine, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }

        // ---------------- saved answers: free and available offline ----------------
        if (savedAnswers.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Saved answers (${savedAnswers.size})", style = MaterialTheme.typography.titleSmall)
                    val confirmClearSaved = remember { mutableStateOf(false) }
                    TextButton(onClick = { confirmClearSaved.value = true }) { Text("Clear all") }
                    if (confirmClearSaved.value) androidx.compose.material3.AlertDialog(
                        onDismissRequest = { confirmClearSaved.value = false },
                        title = { Text("Clear all saved answers?") },
                        text = { Text("They will no longer work offline.") },
                        confirmButton = { TextButton(onClick = { confirmClearSaved.value = false; scope.launch { AppDb.get(ctx).aiCache().deleteAll() } }) { Text("Clear all") } },
                        dismissButton = { TextButton(onClick = { confirmClearSaved.value = false }) { Text("Cancel") } },
                    )
                }
                Text("Work offline and cost nothing. Kept for 30 days.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(savedAnswers, key = { it.hash }) { a ->
                AppCard {
                    Text(a.prompt.substringAfter("Question: ", a.prompt).take(160), style = MaterialTheme.typography.titleSmall)
                    Text(a.answer, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { scope.launch { AppDb.get(ctx).aiCache().delete(a) } }) { Text("Delete") }
                }
            }
        }
        }
    }
}
