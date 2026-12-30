package com.travelmate.app.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import java.io.File
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.travelmate.app.lang.CameraTranslator
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.AutoScript
import com.travelmate.app.logic.BlockTracker
import com.travelmate.app.logic.CameraLang
import com.travelmate.app.logic.CameraOverlay
import com.travelmate.app.logic.CameraSummary
import com.travelmate.app.logic.Det
import com.travelmate.app.logic.LangPlan
import com.travelmate.app.logic.LangVote
import com.travelmate.app.logic.Track
import com.travelmate.app.ocr.LiveFrame
import com.travelmate.app.ocr.LiveScan
import com.travelmate.app.ocr.Ocr
import com.travelmate.app.ocr.StillScan
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.Brand
import com.travelmate.app.ui.theme.BrandNow
import com.travelmate.app.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private data class Found(val original: String, val translated: String, val lines: List<String> = emptyList())

private val scriptOrder = listOf(Ocr.Script.LATIN, Ocr.Script.DEVANAGARI, Ocr.Script.CHINESE, Ocr.Script.JAPANESE, Ocr.Script.KOREAN)
private val GreenOk = Color(0xFF3DDC84)

/**
 * Camera translate. Live Scan draws the translation over the text on the camera picture; Capture and Gallery do the same on a still
 * picture. Everything is read and translated on the phone; camera frames are never stored or uploaded.
 */
@Composable
fun CameraScreen(lang: LangManager, onNeedPack: () -> Unit = {}, rates: com.travelmate.app.money.RateStore? = null, country: String? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { ctx.getSharedPreferences("camera_translate", Context.MODE_PRIVATE) }
    var from by remember { mutableStateOf(prefs.getString("from", CameraLang.AUTO) ?: CameraLang.AUTO) }
    var to by remember { mutableStateOf(prefs.getString("to", "en") ?: "en") }
    var packs by remember { mutableStateOf(setOf<String>()) }
    var allCodes by remember { mutableStateOf(listOf<String>()) }
    var hasPermission by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    var live by remember { mutableStateOf(false) }
    var torch by remember { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var message by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var detected by remember { mutableStateOf<String?>(null) }
    var tracks by remember { mutableStateOf(listOf<Track>()) }
    var frameW by remember { mutableStateOf(0) }
    var frameH by remember { mutableStateOf(0) }
    var still by remember { mutableStateOf<Bitmap?>(null) }
    var summary by remember { mutableStateOf<Found?>(null) }
    var showLines by remember { mutableStateOf(false) }
    var place by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    var showTyped by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<Boolean?>(null) }      // true = From, false = To
    var downloading by remember { mutableStateOf<String?>(null) }
    var showHistory by remember { mutableStateOf(false) }
    var historyTick by remember { mutableStateOf(0) }
    val speak = rememberSpeaker()
    val rateMap = remember(rates) { rates?.rates().orEmpty() }
    val localCur = com.travelmate.app.logic.CurrencyLogic.currencyOf(country)
    val homeCur = rates?.homeCurrency

    val translator = remember { CameraTranslator(ctx.applicationContext) }
    val tracker = remember { BlockTracker() }
    val vote = remember { LangVote() }
    val auto = remember { AutoScript(scriptOrder) }
    val inflight = remember { HashSet<String>() }
    val failedAt = remember { HashMap<String, Long>() }
    val previewView = remember { PreviewView(ctx).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE; scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val langId = remember { LanguageIdentification.getClient(LanguageIdentificationOptions.Builder().setConfidenceThreshold(0.3f).build()) }
    var lastIdText by remember { mutableStateOf("") }

    fun supported(c: String) = TranslateLanguage.fromLanguageTag(c) != null
    val source: String? = if (from == CameraLang.AUTO) detected else from
    val plan = CameraLang.plan(source, to, packs + "en", ::supported)
    val readySource = (plan as? LangPlan.Ready)?.code

    fun refreshPacks() { scope.launch { packs = runCatching { lang.downloaded() }.getOrDefault(emptySet()) } }
    LaunchedEffect(Unit) {
        refreshPacks()
        allCodes = (lang.allLanguages() + LangData.BASE).distinct().sortedBy { LangData.name(it) }
    }

    fun setFrom(c: String) { from = c; prefs.edit().putString("from", c).apply(); detected = null; vote.reset(); lastIdText = ""; tracker.clear(); tracks = emptyList(); failedAt.clear() }
    fun setTo(c: String) { to = c; prefs.edit().putString("to", c).apply(); tracker.clear(); tracks = emptyList(); failedAt.clear(); summary = null }

    fun request(text: String, src: String, dst: String) {
        val key = CameraOverlay.cacheKey(text, src, dst)
        if (key in inflight || inflight.size >= 3) return
        val f = failedAt[key]; if (f != null && SystemClock.elapsedRealtime() - f < 5000) return
        inflight += key
        scope.launch {
            val r = translator.translate(text, src, dst, live = true)      // the blocks over the camera picture are always translated on the phone
            inflight -= key
            if (r == null) failedAt[key] = SystemClock.elapsedRealtime()
            else if (src == readySource || from != CameraLang.AUTO) { tracker.setTranslation(text, r); tracks = tracker.current() }
        }
    }

    /** One live reading arrived (on the main thread). */
    fun onFrame(f: LiveFrame) {
        frameW = f.w; frameH = f.h
        Log.d("CamScan", "frame ${f.dets.size} blocks, ${f.millis} ms, script ${f.script}")
        val joined = f.dets.joinToString("\n") { it.text }
        if (from == CameraLang.AUTO) {
            if (f.dets.isEmpty()) auto.report(false) else auto.report(true)
            if (joined.isNotBlank() && !CameraOverlay.sameText(joined, lastIdText)) {
                lastIdText = joined
                scope.launch {
                    val code = runCatching { langId.identifyLanguage(joined).await() }.getOrNull()
                    val win = vote.add(CameraLang.fromIdentified(code))
                    if (win != null) { detected = win; Ocr.scriptFor(win)?.let { auto.lock(it) } }
                }
            }
        }
    }
    val frameSink = remember { arrayOf<(LiveFrame) -> Unit>({ }) }
    val analyzer = remember {
        LiveScan({ f -> frameSink[0](f) }, { sc, e ->
            if (from == CameraLang.AUTO && sc != Ocr.Script.LATIN) { auto.disable(sc); message = "Reading ${sc.name.lowercase()} writing needs a one-time download, so Auto skips it for now. Choose the language to try it." }
            else message = "Could not read ${sc.name.lowercase()} writing. " + com.travelmate.app.logic.Friendly.why(e, "reading it")
        })
    }
    // keep the reader on the right script, and translate whatever the reader found
    LaunchedEffect(from, live) {
        while (true) {
            analyzer.script = if (from == CameraLang.AUTO) auto.current else (Ocr.scriptFor(from) ?: Ocr.Script.LATIN)
            delay(200)
        }
    }
    LaunchedEffect(live) { if (!live) { tracker.clear(); tracks = emptyList() } }
    DisposableEffect(Unit) {
        onDispose {
            analyzer.close(); translator.close(); runCatching { langId.close() }
            camera?.cameraControl?.enableTorch(false)
            File(ctx.cacheDir, "camera").deleteRecursively()
        }
    }
    LaunchedEffect(torch, camera) { camera?.cameraControl?.enableTorch(torch) }

    fun updateTracks(f: LiveFrame) {
        val src = readySource
        tracks = tracker.update(SystemClock.elapsedRealtime(), f.dets) { t -> if (src != null) translator.cached(t, src, to) else null }
        if (src != null) tracks.filter { it.translated == null && it.visible }.forEach { request(it.text, src, to) }
    }
    frameSink[0] = { f -> onFrame(f); updateTracks(f) }

    // blocks that were waiting for a language pack or a detected language get translated as soon as it is known
    LaunchedEffect(readySource, to, live) {
        val src = readySource ?: return@LaunchedEffect
        tracks.filter { it.translated == null }.forEach { request(it.text, src, to) }
    }

    fun processStill(bmp: Bitmap) {
        working = true; message = "Reading the text…"; summary = null; saved = false; showLines = false
        still?.let { if (it !== bmp && !it.isRecycled) it.recycle() }
        still = bmp; frameW = bmp.width; frameH = bmp.height; tracker.clear(); tracks = emptyList()
        scope.launch {
            try {
                var dets: List<Det> = emptyList()
                var src: String? = if (from == CameraLang.AUTO) null else from
                if (from != CameraLang.AUTO) {
                    val sc = Ocr.scriptFor(from)
                    if (sc == null) { message = "This phone cannot read ${LangData.name(from)} writing from a photo yet."; return@launch }
                    dets = StillScan.detect(bmp, sc)
                } else {
                    for (sc in scriptOrder) {
                        if (!auto.enabled(sc)) continue
                        val d = runCatching { StillScan.detect(bmp, sc) }.onFailure { if (sc != Ocr.Script.LATIN) auto.disable(sc) }.getOrDefault(emptyList())
                        if (d.isEmpty()) continue
                        val raw = runCatching { langId.identifyLanguage(d.joinToString("\n") { it.text }).await() }
                        Log.d("CamScan", "still lang id: ${raw.getOrNull()} ${raw.exceptionOrNull()}")
                        val code = CameraLang.fromIdentified(raw.getOrNull())
                        dets = d; src = code; break      // text was found with this script: stop here (other scripts may need a download)
                    }
                    detected = src
                }
                if (dets.isEmpty()) { message = "No text found. Try a closer, steadier photo with good light."; return@launch }
                val p = CameraLang.plan(src, to, packs + "en", ::supported)
                if (p !is LangPlan.Ready) { message = ""; tracks = emptyList(); summary = Found(CameraSummary.joinOriginal(dets.map { it.text }), "", dets.map { it.text }); return@launch }
                message = "Translating…"
                val ordered = dets.sortedWith(compareBy({ (it.cy / 40).toInt() }, { it.cx }))
                val t = BlockTracker(); val done = ArrayList<Track>()
                t.update(0, ordered) { null }
                for (tr in t.current()) {
                    val r = withContext(Dispatchers.Default) { translator.translate(tr.text, p.code, to, live = true) }
                    t.setTranslation(tr.text, r ?: "")
                }
                done += t.current().map { it.copy(translated = it.translated?.takeIf { s -> s.isNotBlank() }, visible = true) }
                tracks = done
                val parts = CameraSummary.chunks(ordered.map { it.text }).map { c -> translator.translate(c, p.code, to) ?: "(could not translate)" }
                summary = Found(CameraSummary.joinOriginal(ordered.map { it.text }), CameraSummary.joinTranslated(parts), ordered.map { it.text })
                message = ""
            } catch (e: Exception) {
                message = "Could not read the photo. " + com.travelmate.app.logic.Friendly.why(e, "reading it")
            } finally { working = false }
        }
    }
    // a language pack arrived after the picture was taken: translate the same picture again
    var lastStillPlanKey by remember { mutableStateOf("") }
    LaunchedEffect(readySource, to) {
        val b = still ?: return@LaunchedEffect
        if (readySource != null && lastStillPlanKey != "$readySource>$to" && summary?.translated.isNullOrEmpty() && !working) { lastStillPlanKey = "$readySource>$to"; processStill(b) }
    }

    fun closeStill() { still?.let { if (!it.isRecycled) it.recycle() }; still = null; summary = null; tracks = emptyList(); tracker.clear(); message = ""; saved = false; lastStillPlanKey = "" }

    var camBlocked by remember { mutableStateOf(false) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        hasPermission = ok
        camBlocked = !ok && PermHelp.blocked(ctx, Manifest.permission.CAMERA)
        if (!ok) message = "The camera is off. You can still choose a photo from the gallery."
    }
    LaunchedEffect(Unit) { if (!hasPermission) askPermission.launch(Manifest.permission.CAMERA) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) { working = true; message = "Opening the photo…"; scope.launch {
            val b = withContext(Dispatchers.IO) { StillScan.load(ctx, uri) }
            if (b == null) { message = "Could not open that photo."; working = false } else { live = false; processStill(b) }
        } }
    }

    fun takePhoto() {
        val cap = capture ?: return
        working = true; message = "Taking the picture…"
        cap.takePicture(ContextCompat.getMainExecutor(ctx), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val deg = image.imageInfo.rotationDegrees
                scope.launch {
                    val bmp = withContext(Dispatchers.Default) {
                        try { StillScan.scaleDown(StillScan.rotated(image.toBitmap(), deg)) } finally { image.close() }
                    }
                    live = false; processStill(bmp)
                }
            }
            override fun onError(e: ImageCaptureException) { working = false; message = "Could not take the picture: ${e.message}" }
        })
    }

    fun download(code: String) {
        downloading = code; message = "Downloading the ${LangData.name(code)} pack…"
        scope.launch {
            runCatching { lang.download(code, allowMobileData = !OfflinePrefs.wifiOnly(ctx)) }.onFailure { message = com.travelmate.app.logic.Friendly.why(it, "the download") }.onSuccess { message = "" }
            packs = runCatching { lang.downloaded() }.getOrDefault(packs); downloading = null; failedAt.clear()
        }
    }

    // text for the result card
    val shownTracks = if (still != null) tracks.filter { it.translated != null } else tracks.filter { it.visible && it.translated != null }
    val ordered = shownTracks.sortedWith(compareBy({ (it.cy / 40).toInt() }, { it.cx }))
    val translatedText = if (still != null && summary != null && !summary!!.translated.isEmpty()) summary!!.translated else ordered.joinToString("\n") { it.translated.orEmpty() }
    val originalText = if (still != null && summary != null) summary!!.original else ordered.joinToString("\n") { it.text }
    val srcName = source?.let { LangData.name(it) } ?: "Original"
    val dstName = LangData.name(to)

    fun share(text: String) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        ctx.startActivity(Intent.createChooser(i, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    fun copy(text: String) {
        (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("translation", text)); message = "Copied."
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        item {
            // ---- camera card ----
            Box(
                Modifier.fillMaxWidth().aspectRatio(0.78f).clip(RoundedCornerShape(Space.Corner))
                    .border(1.dp, BrandNow.gold.copy(alpha = 0.45f), RoundedCornerShape(Space.Corner)).background(Color.Black),
            ) {
                val bmp = still
                if (bmp != null) Image(bmp.asImageBitmap(), "Captured picture", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                else if (hasPermission) CameraLayer(active = true, live = live, previewView = previewView, analyzer = analyzer) { c, cam -> capture = c; camera = cam }
                else Column(Modifier.fillMaxSize().padding(Space.L), Arrangement.Center, Alignment.CenterHorizontally) {
                    Text("Allow the camera to translate what you see", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Text("Pictures stay on this phone.", color = Color(0xCCFFFFFF), style = MaterialTheme.typography.bodySmall)
                    Button(onClick = { askPermission.launch(Manifest.permission.CAMERA) }, modifier = Modifier.padding(top = Space.M)) { Text("Allow camera") }
                    if (camBlocked) {
                        Text("The camera is off for Travel Buddy. Turn it on in the phone's settings.", color = Color.White, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = Space.S))
                        OpenPhoneSettingsButton(Modifier.padding(top = Space.S))
                    }
                }
                if (frameW > 0 && (live || still != null)) TranslationOverlay(tracks, frameW, frameH, Modifier.fillMaxSize(), contain = still != null)

                // top: language pill + flash
                Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(Space.M), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(50)).background(Color(0xAA000000)).border(1.dp, BrandNow.gold.copy(alpha = 0.5f), RoundedCornerShape(50)).padding(horizontal = Space.S, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        LangChip(if (from == CameraLang.AUTO) (detected?.let { "Auto: " + LangData.name(it) } ?: "Auto detect") else LangData.name(from), Modifier.weight(1f)) { picker = true }
                        Box(Modifier.minimumInteractiveComponentSize().size(40.dp).clip(CircleShape).clickable(role = androidx.compose.ui.semantics.Role.Button) {
                            if (from == CameraLang.AUTO) { val d = detected; if (d == null) message = "Point at some text first so the language is known, or choose a language." else { val old = to; setFrom(old); setTo(d) } }
                            else { val a = from; setFrom(to); setTo(a) }
                        }, contentAlignment = Alignment.Center) { Icon(Icons.Filled.SwapHoriz, "Swap languages", tint = BrandNow.gold) }
                        LangChip(dstName, Modifier.weight(1f)) { picker = false }
                    }
                    if (camera?.cameraInfo?.hasFlashUnit() == true && still == null) Box(
                        Modifier.minimumInteractiveComponentSize().size(44.dp).clip(CircleShape).background(Color(0xAA000000)).clickable(role = androidx.compose.ui.semantics.Role.Button) { torch = !torch }, contentAlignment = Alignment.Center,
                    ) { Icon(if (torch) Icons.Filled.FlashOn else Icons.Filled.FlashOff, if (torch) "Flash on" else "Flash off", tint = if (torch) BrandNow.gold else Color.White) }
                }

                // "Translated successfully"
                if (tracks.any { it.translated != null && it.visible }) Row(
                    Modifier.align(Alignment.BottomCenter).padding(bottom = 128.dp).clip(RoundedCornerShape(50)).background(Color(0xCC0B2415)).border(1.dp, GreenOk, RoundedCornerShape(50)).padding(horizontal = Space.M, vertical = Space.S),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S),
                ) { Icon(Icons.Filled.CheckCircle, null, tint = GreenOk, modifier = Modifier.size(18.dp)); Text("Translated successfully", color = Color.White, style = MaterialTheme.typography.labelLarge) }

                // bottom: Gallery / Capture / Scan
                Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(Space.M), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                    RoundAction(Icons.Filled.PhotoLibrary, "Gallery", false) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    if (still != null) CaptureButton("Retake") { closeStill() }
                    else CaptureButton("Capture", enabled = capture != null && !working) { takePhoto() }
                    RoundAction(Icons.Filled.QrCodeScanner, "Scan", live) {
                        if (!hasPermission) askPermission.launch(Manifest.permission.CAMERA)
                        else { if (still != null) closeStill(); live = !live; message = if (live) "" else message }
                    }
                }
            }
        }

        // ---- language status ----
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Space.S)) {
                if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                when (val p = plan) {
                    is LangPlan.NeedPack -> AppCard {
                        Text("The ${p.missing.joinToString(" and ") { LangData.name(it) }} pack${if (p.missing.size > 1) "s are" else " is"} not on this phone yet.", style = MaterialTheme.typography.bodyMedium)
                        val first = p.missing.first()
                        Button(enabled = downloading == null, onClick = { download(first) }) { Text(if (downloading == first) "Downloading…" else "Download ${LangData.name(first)} pack") }
                        Text("Then everything works with no internet. More languages: Menu > Language packs.", style = MaterialTheme.typography.bodySmall)
                    }
                    is LangPlan.Unsupported -> Text("This phone cannot translate ${LangData.name(p.code)}.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    is LangPlan.SameAsTarget -> Text("This text is already in ${LangData.name(p.code)}. Choose another language to translate into.", style = MaterialTheme.typography.bodySmall)
                    is LangPlan.Unknown -> if (from == CameraLang.AUTO && (live || still != null)) Text(if (still != null && !working) "Could not tell the language of this text. Choose it at the top left." else "Looking for the language of the text…", style = MaterialTheme.typography.bodySmall)
                    else -> {}
                }
                if (from != CameraLang.AUTO && Ocr.scriptFor(from) == null) Text("This phone cannot read ${LangData.name(from)} writing from a picture yet. Type or paste the text below.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }

        // ---- result card ----
        item {
            AppCard {
                if (translatedText.isEmpty() && originalText.isEmpty()) Text(
                    if (live) "Looking for text…" else "Point the camera at a sign, menu or document. Tap Scan to translate live, or Capture for one picture.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else {
                    ResultRow(dstName, translatedText.ifEmpty { "…" }, "Copy", Icons.Filled.ContentCopy, { speak(translatedText, to)?.let { message = it } }) { copy(translatedText) }
                    androidx.compose.material3.HorizontalDivider(color = BrandNow.gold.copy(alpha = 0.3f))
                    ResultRow(srcName, originalText, "Share", Icons.Filled.Share, { source?.let { c -> speak(originalText, c)?.let { message = it } } }) { share(if (translatedText.isEmpty()) originalText else "$originalText\n\n$translatedText") }
                }
            }
        }

        // ---- still extras: whole-photo summary, notes, prices ----
        val sm = summary
        if (still != null && sm != null && sm.translated.isNotEmpty()) item {
            AppCard {
                if (sm.lines.size > 1) Text("Summary of the whole photo", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(sm.translated, style = MaterialTheme.typography.titleMedium)
                if (sm.lines.size > 1) {
                    TextButton(onClick = { showLines = !showLines }) { Text(if (showLines) "Hide the original lines" else "Show the original line by line") }
                    if (showLines) sm.lines.forEach { l -> Text(l, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp)) }
                }
                OutlinedTextField(place, { place = it.take(80) }, label = { Text("Place for notes (optional), e.g. Hotel Sol restaurant") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                TextButton(enabled = !saved, onClick = {
                    val whenText = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date())
                    val (title, body) = com.travelmate.app.logic.ConvSummary.cameraNote(sm.original, sm.translated, source?.let { LangData.name(it) } ?: "?", whenText, place)
                    val ns = com.travelmate.app.data.NotesStore(ctx)
                    ns.add(title, body, com.travelmate.app.data.NoteKind.CAMERA)
                    if (!ns.lastWriteOk) android.widget.Toast.makeText(ctx, com.travelmate.app.data.SafeFile.NO_SPACE_MESSAGE, android.widget.Toast.LENGTH_LONG).show()
                    else { saved = true; historyTick++ }
                }) { Text(if (saved) "Saved to Notes (also in Translation History below)" else "Save to Notes") }
                if (homeCur != null && to == "en") {
                    val conv = com.travelmate.app.logic.Prices.convertAll(sm.original, localCur, homeCur, rateMap).ifEmpty { com.travelmate.app.logic.Prices.convertAll(sm.translated, localCur, homeCur, rateMap) }
                    conv.forEach {
                        Text("≈ ${com.travelmate.app.logic.CurrencyLogic.format(it.inHome, homeCur)} $homeCur  (${com.travelmate.app.logic.CurrencyLogic.format(it.original, localCur ?: "")} $localCur)",
                            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // ---- translation history (camera notes) ----
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(Space.Corner)).border(1.dp, BrandNow.gold.copy(alpha = 0.35f), RoundedCornerShape(Space.Corner))
                    .clickable { showHistory = !showHistory }.padding(horizontal = Space.L, vertical = Space.M).defaultMinTouch(),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.M),
            ) {
                Icon(Icons.Filled.History, null, tint = BrandNow.gold)
                Text("Translation History", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                Icon(if (showHistory) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (showHistory) {
            val notes = com.travelmate.app.data.NotesStore(ctx).list().filter { it.kind == com.travelmate.app.data.NoteKind.CAMERA }.also { historyTick.let { _ -> } }
            if (notes.isEmpty()) item { Text("Nothing saved yet. After a Capture or Gallery photo, press Save to Notes and it appears here (and in Menu > Notes).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(notes.take(30), key = { it.id }) { n ->
                var gone by remember { mutableStateOf(false) }
                if (!gone) AppCard {
                    Text(n.title, style = MaterialTheme.typography.titleSmall)
                    Text(n.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 6)
                    Row {
                        TextButton(onClick = { copy(n.body) }) { Text("Copy") }
                        TextButton(onClick = { share(n.body) }) { Text("Share") }
                        TextButton(onClick = { com.travelmate.app.data.NotesStore(ctx).delete(n.id); gone = true }) { Icon(Icons.Filled.Delete, null); Text(" Delete") }
                    }
                }
            }
        }

        // ---- typed text (for scripts the phone cannot read, or no camera) ----
        item {
            AppCard(title = "Type or paste text instead") {
                val typedFrom = if (from == CameraLang.AUTO) (detected ?: "") else from
                // open on its own when the phone cannot read that writing from a picture; otherwise one tap away
                val typedOpen = showTyped || typed.isNotEmpty() || (from != CameraLang.AUTO && Ocr.scriptFor(from) == null)
                if (!typedOpen) TextButton(onClick = { showTyped = true }, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Type or paste the text") }
                if (typedOpen) OutlinedTextField(typed, { typed = it }, label = { Text("Text${if (typedFrom.isNotEmpty()) " in " + LangData.name(typedFrom) else ""}") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                if (typedOpen) Button(enabled = typed.isNotBlank() && !working, onClick = {
                    val src = typed.trim()
                    scope.launch {
                        val code = if (typedFrom.isNotEmpty()) typedFrom else CameraLang.fromIdentified(runCatching { langId.identifyLanguage(src).await() }.getOrNull())
                        if (code == null) { message = "Could not tell the language. Choose it at the top."; return@launch }
                        val out = translator.translate(src, code, to)
                        if (out == null) message = "Could not translate. Is the ${LangData.name(code)} pack downloaded?"
                        else { summary = Found(src, out); typed = ""; message = ""; if (from == CameraLang.AUTO) detected = code }
                    }
                }) { Text("Translate typed text") }
                Text("Pictures are read on this phone and never stored or uploaded. Live frames are read one by one and dropped. If you chose Better translation, only the words read from a captured picture are sent to your AI service, never the picture.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    val which = picker
    if (which != null) {
        val codes = if (which) listOf(CameraLang.AUTO) + allCodes else allCodes
        AlertDialog(
            onDismissRequest = { picker = null },
            title = { Text(if (which) "Language on the sign" else "Translate into") },
            text = {
                Column {
                    Text("${allCodes.size} languages. Downloaded packs work with no internet.", style = MaterialTheme.typography.bodySmall)
                    LazyColumn(Modifier.padding(top = Space.S)) {
                        items(codes) { c ->
                            val sub = when {
                                c == CameraLang.AUTO -> "Finds the language by itself"
                                c == "en" || c in packs -> "On this phone" + if (which && Ocr.scriptFor(c) == null) " (no picture reading)" else ""
                                else -> "Pack needed" + if (which && Ocr.scriptFor(c) == null) " (no picture reading)" else ""
                            }
                            Column(Modifier.fillMaxWidth().clickable { if (which) setFrom(c) else setTo(c); picker = null }.padding(vertical = Space.S)) {
                                Text(if (c == CameraLang.AUTO) "Auto detect" else LangData.name(c), style = MaterialTheme.typography.titleSmall,
                                    color = if ((which && c == from) || (!which && c == to)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picker = null }) { Text("Close") } },
        )
    }
}

private fun Modifier.defaultMinTouch() = this.then(Modifier.padding(0.dp))

@Composable
private fun LangChip(text: String, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick).padding(horizontal = Space.S, vertical = Space.S), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        Icon(Icons.Filled.KeyboardArrowDown, null, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun RoundAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.Xs)) {
        Box(
            Modifier.size(56.dp).clip(CircleShape).background(if (on) BrandNow.gold else Color(0xAA000000)).border(1.5.dp, BrandNow.gold, CircleShape).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, label, tint = if (on) Color(0xFF1A1405) else BrandNow.gold, modifier = Modifier.size(26.dp)) }
        Text(if (on && label == "Scan") "Scanning" else label, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun CaptureButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.Xs)) {
        Box(Modifier.size(80.dp).clip(CircleShape).border(2.dp, BrandNow.gold, CircleShape).padding(6.dp).clip(CircleShape)
            .background(Brush.linearGradient(Brand.GoldGradient)).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.CameraAlt, label, tint = Color(0xFF1A1405), modifier = Modifier.size(32.dp))
        }
        Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ResultRow(label: String, text: String, actionLabel: String, actionIcon: androidx.compose.ui.graphics.vector.ImageVector, onSpeak: () -> Unit, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.M), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(width = 3.dp, height = 44.dp).background(BrandNow.gold))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.Xs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                Text(label, color = BrandNow.gold, style = MaterialTheme.typography.titleSmall)
                Icon(Icons.AutoMirrored.Filled.VolumeUp, "Play $label", tint = BrandNow.gold, modifier = Modifier.minimumInteractiveComponentSize().size(22.dp).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onSpeak))
            }
            Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = 8, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        OutlinedButton(onClick = onAction, border = BorderStroke(1.dp, BrandNow.gold), shape = RoundedCornerShape(50)) {
            Icon(actionIcon, null, tint = BrandNow.gold, modifier = Modifier.size(16.dp)); Text(" $actionLabel", color = BrandNow.gold)
        }
    }
}
