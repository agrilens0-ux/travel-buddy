package com.travelmate.app.ui

import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as GSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.travelmate.app.logic.CameraOverlay
import com.travelmate.app.logic.Track
import com.travelmate.app.ocr.LiveScan

/** The live camera picture. Binds the camera to the screen's lifecycle (it stops by itself when the app goes to the background) and releases it when this leaves. */
@Composable
fun CameraLayer(
    active: Boolean, live: Boolean, previewView: PreviewView, analyzer: LiveScan,
    onReady: (ImageCapture?, Camera?) -> Unit,
) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var analysis by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<ImageAnalysis?>(null) }
    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
    DisposableEffect(active, owner) {
        if (!active) { onReady(null, null); return@DisposableEffect onDispose { } }
        var provider: ProcessCameraProvider? = null
        var disposed = false
        val uses = ArrayList<UseCase>()
        val future = ProcessCameraProvider.getInstance(ctx)
        future.addListener({
            if (disposed) return@addListener
            try {
                val p = future.get(); provider = p
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val capture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()
                // live frames are asked at about 1280 x 960: enough to read signs, small in memory, light on the battery
                val an = ImageAnalysis.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                            .setResolutionStrategy(ResolutionStrategy(Size(LiveScan.LONG_EDGE, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                            .build()
                    )
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                uses += preview; uses += capture; uses += an
                p.unbindAll()
                val cam = p.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture, an)
                analysis = an
                onReady(capture, cam)
            } catch (e: Exception) { onReady(null, null) }
        }, ContextCompat.getMainExecutor(ctx))
        onDispose {
            disposed = true
            analysis?.clearAnalyzer(); analysis = null
            runCatching { provider?.unbind(*uses.toTypedArray()) }
            onReady(null, null)
        }
    }
    // Scan on/off only starts or stops reading frames: the camera itself is not restarted
    LaunchedEffect(live, active, analysis) {
        val an = analysis ?: return@LaunchedEffect
        if (live) an.setAnalyzer(LiveScan.executor, analyzer) else an.clearAnalyzer()
    }
}

/**
 * Draws the translated text over each text block, where the original block is: a filled rounded rectangle in the block's own background
 * colour (dark if unknown), the translation scaled to fit and turned like the block, a green outline. Blocks glide to their new place.
 * [frameW] x [frameH] is the size of the picture the blocks were measured in; it is mapped like the preview fills the view.
 */
@Composable
fun TranslationOverlay(tracks: List<Track>, frameW: Int, frameH: Int, modifier: Modifier = Modifier, contain: Boolean = false) {
    val measurer = rememberTextMeasurer()
    Box(modifier) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val vw = with(density) { maxWidth.toPx() }; val vh = with(density) { maxHeight.toPx() }
            val fit = CameraOverlay.fillCenter(frameW.toFloat(), frameH.toFloat(), vw, vh, contain)
            tracks.forEach { t -> androidx.compose.runtime.key(t.id) { BlockOverlay(t, fit, measurer) } }
        }
    }
}

private val Green = Color(0xFF3DDC84)

@Composable
private fun BlockOverlay(t: Track, fit: CameraOverlay.Fit, measurer: TextMeasurer) {
    val translated = t.translated ?: return
    val s = fit.scale
    val density = LocalDensity.current
    val spec = tween<Float>(250)
    val cx by animateFloatAsState(t.cx * s + fit.dx, spec, label = "cx")
    val cy by animateFloatAsState(t.cy * s + fit.dy, spec, label = "cy")
    val w by animateFloatAsState(t.w * s, spec, label = "w")
    val h by animateFloatAsState(t.h * s, spec, label = "h")
    val ang by animateFloatAsState(t.angle, spec, label = "a")
    val pad = with(density) { 3.dp.toPx() }
    val bgInt = t.bg ?: 0xFF1B1B1F.toInt()
    val fgInt = CameraOverlay.textColorFor(bgInt)
    val targetW = t.w * s; val targetH = t.h * s
    // the text is laid out for the block's target size (in steps), not for every animation frame
    val layout = remember(translated, (targetW / 6).toInt(), (targetH / 6).toInt(), fgInt) {
        val maxW = (targetW - 2 * pad).coerceAtLeast(8f)
        val maxH = (targetH - 2 * pad).coerceAtLeast(8f)
        val minPx = 8f * density.density
        var size = CameraOverlay.fitSize(translated.length, maxW, maxH, minPx, minOf(maxH, 64f * density.density))
        var out = measurer.measure(translated, TextStyle(fontSize = with(density) { size.toSp() }, fontWeight = FontWeight.SemiBold, color = Color(fgInt), textAlign = TextAlign.Center),
            constraints = Constraints(minWidth = maxW.toInt(), maxWidth = maxW.toInt()))
        var tries = 0
        while (out.size.height > maxH && size > minPx && tries++ < 8) {
            size = maxOf(minPx, size * 0.9f)
            out = measurer.measure(translated, TextStyle(fontSize = with(density) { size.toSp() }, fontWeight = FontWeight.SemiBold, color = Color(fgInt), textAlign = TextAlign.Center),
                constraints = Constraints(minWidth = maxW.toInt(), maxWidth = maxW.toInt()))
        }
        out
    }
    val alpha = if (t.visible) 1f else 0.55f
    Canvas(Modifier.fillMaxSize()) {
        rotate(ang, pivot = Offset(cx, cy)) {
            val tl = Offset(cx - w / 2 - pad, cy - h / 2 - pad)
            val sz = GSize(w + 2 * pad, h + 2 * pad)
            val r = CornerRadius(6.dp.toPx())
            drawRoundRect(Color(bgInt).copy(alpha = 0.93f * alpha), tl, sz, r)
            drawRoundRect(Green.copy(alpha = alpha), tl, sz, r, style = Stroke(2.dp.toPx()))
            drawText(layout, topLeft = Offset(cx - layout.size.width / 2f, cy - layout.size.height / 2f), alpha = alpha)
        }
    }
}
