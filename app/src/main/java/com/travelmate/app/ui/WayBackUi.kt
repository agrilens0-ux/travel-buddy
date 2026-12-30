package com.travelmate.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import com.travelmate.app.data.AppDb
import com.travelmate.app.data.Crumb
import com.travelmate.app.data.TripStore
import com.travelmate.app.data.WayBackPrefs
import com.travelmate.app.logic.LatLon
import com.travelmate.app.logic.Nav
import com.travelmate.app.logic.Trail
import com.travelmate.app.logic.WayBack
import com.travelmate.app.maps.MAP_LAYERS
import com.travelmate.app.maps.MapOffline
import com.travelmate.app.ui.theme.Brand
import com.travelmate.app.ui.theme.BrandNow
import com.travelmate.app.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/** The hotel the way back leads to: the active trip's hotel place, else the place marked "my hotel". Null when none has a position. */
suspend fun wayBackHotel(ctx: android.content.Context, db: AppDb): Pair<String, LatLon>? = withContext(Dispatchers.IO) {
    val pins = runCatching { db.pins().all().first() }.getOrDefault(emptyList())
    val trip = TripStore(ctx).active()
    val pin = trip?.hotelPinId?.let { id -> pins.firstOrNull { it.id == id } } ?: pins.firstOrNull { it.home && it.kind == "hotel" } ?: pins.firstOrNull { it.home }
    pin?.let { it.name to LatLon(it.lat, it.lon) }
}

/** Remembers "Later" for an hour, in memory only (a new start of the app may offer again). */
object WayBackQuiet { @Volatile var until = 0L }

/**
 * The calm banner at the top of every screen: shown only when the phone is OFFLINE, a hotel with a position is saved, and the last known
 * position is further than the chosen distance. It uses no continuous GPS: it looks at the last known position once a minute (free) and asks the
 * phone for one fresh position at most every 8 minutes, and only while the app is open and the phone is offline.
 */
@Composable
fun WayBackBanner(db: AppDb, online: Boolean, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var distance by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(online) {
        if (online) { distance = null; return@LaunchedEffect }
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val km = WayBackPrefs.km(ctx)
            val hotel = if (km > 0 && Where.hasPermission(ctx)) wayBackHotel(ctx, db)?.second else null
            if (hotel == null) { distance = null; return@repeatOnLifecycle }
            var lastFresh = 0L
            while (true) {
                var fix = Where.lastKnown(ctx)
                val now = System.currentTimeMillis()
                if ((fix == null || now - fix.timeMillis > 8 * 60_000L) && now - lastFresh > 8 * 60_000L) {
                    lastFresh = now
                    Where.fresh(ctx) { f -> if (f != null) fix = f }
                    delay(22_000L)
                }
                val f = fix
                val c = WayBack.check(false, WayBackPrefs.km(ctx), hotel, f?.point, f?.accuracyM, f?.let { System.currentTimeMillis() - it.timeMillis } ?: 0L, WayBackQuiet.until, System.currentTimeMillis())
                distance = if (c.alert) c.distanceM else null
                delay(60_000L)
            }
        }
    }
    val d = distance ?: return
    Surface(
        color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.small, border = BorderStroke(1.dp, BrandNow.gold),
        modifier = Modifier.fillMaxWidth().padding(bottom = Space.S),
    ) {
        Row(Modifier.padding(horizontal = Space.M, vertical = Space.S), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            Text(WayBack.bannerText(d), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onOpen, modifier = Modifier.defaultMinSize(minHeight = Space.MinTouch)) { Text("Open") }
            TextButton(onClick = { WayBackQuiet.until = System.currentTimeMillis() + WayBack.QUIET_MS; distance = null }) { Text("Later") }
        }
    }
}

private const val WB_LINE = "wb-line-src"; private const val WB_TRAIL = "wb-trail-src"; private const val WB_PTS = "wb-pts-src"

private fun installWayBackLayers(style: Style) {
    style.addSource(GeoJsonSource(WB_TRAIL, FeatureCollection.fromFeatures(emptyList<Feature>())))
    style.addLayer(LineLayer("wb-trail", WB_TRAIL).withProperties(PropertyFactory.lineColor("#2979FF"), PropertyFactory.lineWidth(4f), PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)))
    style.addSource(GeoJsonSource(WB_LINE, FeatureCollection.fromFeatures(emptyList<Feature>())))
    style.addLayer(LineLayer("wb-line", WB_LINE).withProperties(PropertyFactory.lineColor("#D4AF37"), PropertyFactory.lineWidth(5f), PropertyFactory.lineDasharray(arrayOf(2f, 2f))))
    style.addSource(GeoJsonSource(WB_PTS, FeatureCollection.fromFeatures(emptyList<Feature>())))
    style.addLayer(CircleLayer("wb-pts", WB_PTS).withProperties(
        PropertyFactory.circleRadius(Expression.get("r")), PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
        PropertyFactory.circleStrokeWidth(3f), PropertyFactory.circleStrokeColor("#FFFFFF")))
}

/**
 * Way back: the saved offline MAP is the main view. It opens fitted so your GPS dot and the hotel pin are both visible, with a dashed line to the
 * hotel, the trail of where you came from, and the distance and direction on top. Needs only GPS and works with no internet. If no map is saved for
 * where you are it says so in one line and offers "Go to hotel on the map". One Done button ends it (the GPS stops).
 */
@Composable
fun WayBackScreen(db: AppDb, maps: MapOffline, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val online by rememberOnline()
    var hotel by remember { mutableStateOf<Pair<String, LatLon>?>(null) }
    var hotelLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { hotel = wayBackHotel(ctx, db); hotelLoaded = true }
    val crumbs by db.crumbs().all().collectAsState(initial = emptyList())
    var boxes by remember { mutableStateOf(listOf<DoubleArray>()) }
    LaunchedEffect(Unit) { boxes = runCatching { maps.list() }.getOrDefault(emptyList()).filter { it.complete }.mapNotNull { it.box() } }

    // GPS only while this page is open and until you are back; every 5 seconds is enough for walking and driving
    var arrived by remember { mutableStateOf(false) }
    val loc = rememberFix(active = !arrived, intervalMs = 5000L)
    val fix by loc.fix
    val granted by loc.granted
    val heading by rememberHeading(active = !arrived, around = fix)
    val here = fix?.point
    val h = hotel?.second
    val dist = if (here != null && h != null) Nav.distanceM(here, h) else null
    LaunchedEffect(dist) { if (dist != null && dist <= WayBack.ARRIVED_M) arrived = true }

    // keep a trail while this page is open (a new point only when you have really moved), so there is always a way to retrace
    LaunchedEffect(fix) {
        val f = fix ?: return@LaunchedEffect
        if (arrived) return@LaunchedEffect
        if (Trail.shouldRecord(crumbs.lastOrNull()?.let { LatLon(it.lat, it.lon) }, f.point, f.accuracyM)) {
            db.crumbs().insert(Crumb(lat = f.lat, lon = f.lon, timeMillis = System.currentTimeMillis())); db.crumbs().trim(Trail.MAX_POINTS)
        }
    }
    val view = LocalView.current
    DisposableEffect(arrived) { view.keepScreenOn = !arrived; onDispose { view.keepScreenOn = false } }

    val trail = remember(crumbs) { WayBack.thin(crumbs.map { LatLon(it.lat, it.lon) }, 300) }
    val hereCovered = here != null && WayBack.covers(boxes, here)
    val hotelCovered = h != null && WayBack.covers(boxes, h)

    // ---- the map ----
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var mapFailed by remember { mutableStateOf(false) }
    val mapView = remember { MapView(ctx) }
    DisposableEffect(lifecycle) {
        mapView.onCreate(null)
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> mapView.onStart(); Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause(); Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStart()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        mapView.getMapAsync { m ->
            map = m; m.uiSettings.isLogoEnabled = false
            m.setStyle(Style.Builder().fromUri(MAP_LAYERS[0].url)) { style -> installWayBackLayers(style); styleReady = true }
        }
        onDispose { lifecycle.removeObserver(obs); mapView.onPause(); mapView.onStop(); mapView.onDestroy() }
    }
    // no saved style and no internet: the map can never draw, so a plain view takes over after a few seconds
    LaunchedEffect(styleReady) { if (!styleReady) { delay(6000); if (!styleReady) mapFailed = true } else mapFailed = false }

    // draw: dashed line me -> hotel, the trail, the two dots
    LaunchedEffect(styleReady, fix, hotel, trail) {
        val m = map ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        m.getStyle { style ->
            val pts = mutableListOf<Feature>()
            h?.let { pts += Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat)).also { f -> f.addNumberProperty("r", 11); f.addStringProperty("color", "#D32F2F") } }
            here?.let { pts += Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat)).also { f -> f.addNumberProperty("r", 9); f.addStringProperty("color", "#2979FF") } }
            style.getSourceAs<GeoJsonSource>(WB_PTS)?.setGeoJson(FeatureCollection.fromFeatures(pts))
            style.getSourceAs<GeoJsonSource>(WB_LINE)?.setGeoJson(
                if (here != null && h != null) FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(listOf(Point.fromLngLat(here.lon, here.lat), Point.fromLngLat(h.lon, h.lat))))) else FeatureCollection.fromFeatures(emptyList<Feature>()))
            style.getSourceAs<GeoJsonSource>(WB_TRAIL)?.setGeoJson(
                if (trail.size >= 2) FeatureCollection.fromFeature(Feature.fromGeometry(LineString.fromLngLats(trail.map { Point.fromLngLat(it.lon, it.lat) }))) else FeatureCollection.fromFeatures(emptyList<Feature>()))
        }
    }
    // fit both points once when the first position arrives (then the traveller may pan and zoom freely)
    var fitted by remember { mutableStateOf(false) }
    var fittedWithHere by remember { mutableStateOf(false) }
    fun fit() {
        val m = map ?: return; val hh = h ?: return
        val b = WayBack.fitBox(hh, here)
        runCatching { m.easeCamera(CameraUpdateFactory.newLatLngBounds(LatLngBounds.from(b[2], b[3], b[0], b[1]), 80)) }
    }
    LaunchedEffect(styleReady, hotel, here != null) {
        if (!styleReady || h == null) return@LaunchedEffect
        if (!fitted || (here != null && !fittedWithHere)) { fit(); fitted = true; if (here != null) fittedWithHere = true }
    }

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(Space.S)) {
        Box(Modifier.weight(1f).fillMaxWidth().clip(MaterialTheme.shapes.large)) {
            if (mapFailed) PlainWayBack(here, h, trail, Modifier.fillMaxSize())
            else AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())

            // distance and direction on top of the map
            Surface(
                modifier = Modifier.align(Alignment.TopStart).padding(Space.S), shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f), border = BorderStroke(1.dp, BrandNow.gold.copy(alpha = 0.6f)),
            ) {
                Row(Modifier.padding(Space.M), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.M)) {
                    if (here != null && h != null && dist != null && !arrived) {
                        val bearing = Nav.bearing(here, h)
                        val turn = heading?.let { Nav.turnAngle(it.toDouble(), bearing) }
                        val arrow = MaterialTheme.colorScheme.primary
                        Canvas(Modifier.size(48.dp).rotate((turn ?: bearing).toFloat())) {
                            val c = Offset(size.width / 2, size.height / 2); val r = size.minDimension / 2 - 2f
                            drawPath(Path().apply { moveTo(c.x, c.y - r); lineTo(c.x + r * 0.5f, c.y + r * 0.6f); lineTo(c.x, c.y + r * 0.3f); lineTo(c.x - r * 0.5f, c.y + r * 0.6f); close() }, arrow)
                        }
                        Column {
                            Text(WayBack.distanceText(dist), style = MaterialTheme.typography.headlineSmall)
                            Text(if (turn != null) "${Nav.hint(turn)} · ${Nav.cardinal(bearing)} ${bearing.toInt()}°" else "Towards ${Nav.cardinal(bearing)} (${bearing.toInt()}°)", style = MaterialTheme.typography.bodySmall)
                        }
                    } else Column {
                        Text(if (arrived) "You are back at your hotel." else if (h == null && hotelLoaded) "No hotel saved" else if (!granted) "Location needed" else "Finding your position…", style = MaterialTheme.typography.titleSmall)
                        if (here == null && granted && !arrived && !Where.gpsEnabled(ctx)) Text("Location is switched off on this phone.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        // one honest line about the map, then the buttons
        val note = when {
            h == null && hotelLoaded -> "Save your hotel with its position (Trip tab, Take me back) and this page can lead you back to it."
            here == null -> if (granted) "Waiting for the GPS. Go outside or near a window." else "To show where you are, the phone needs your position. It stays on the phone."
            else -> WayBack.coverageText(hereCovered, hotelCovered, online) + " " + WayBack.STRAIGHT_LINE_NOTE + if (trail.size >= 2) " The blue line is the trail of where you came from." else ""
        }
        Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!granted && !arrived) OutlinedButton(onClick = loc.request, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Space.MinTouch)) { Text("Allow location") }
        if (here != null && h != null && !online && !hereCovered && !arrived)
            OutlinedButton(onClick = { map?.easeCamera(CameraUpdateFactory.newLatLngZoom(LatLng(h.lat, h.lon), 13.0)) }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Space.MinTouch)) { Text("Go to hotel on the map") }
        else if (here != null && h != null && !arrived)
            OutlinedButton(onClick = { fit() }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = Space.MinTouch)) { Text("Show me and my hotel") }
        Button(onClick = { WayBackQuiet.until = System.currentTimeMillis() + 6 * WayBack.QUIET_MS; onDone() }, modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp)) { Text("Done") }
    }
}


/** When no map can be drawn at all (offline and no map saved), the same facts on a plain dark background: hotel, you, and the trail. */
@Composable
private fun PlainWayBack(here: LatLon?, hotel: LatLon?, trail: List<LatLon>, modifier: Modifier) {
    val gold = BrandNow.gold
    Box(modifier.background(Color(0xFF121212))) {
        Canvas(Modifier.fillMaxSize()) {
            val centre = hotel ?: here ?: return@Canvas
            val pts = listOfNotNull(hotel, here) + trail
            val size = minOf(this.size.width, this.size.height).toDouble()
            val scale = WayBack.scaleFor(pts, centre, size)
            fun px(p: LatLon): Offset { val (x, y) = WayBack.project(listOf(p), centre, scale, size).first(); return Offset((x + (this.size.width - size) / 2).toFloat(), (y + (this.size.height - size) / 2).toFloat()) }
            if (trail.size >= 2) drawPath(Path().apply { trail.forEachIndexed { i, p -> val o = px(p); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }, Color(0xFF2979FF), style = Stroke(5f))
            if (here != null && hotel != null) drawLine(gold, px(here), px(hotel), strokeWidth = 5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 14f)))
            hotel?.let { drawCircle(Color(0xFFD32F2F), 16f, px(it)); drawCircle(Color.White, 16f, px(it), style = Stroke(3f)) }
            here?.let { drawCircle(Color(0xFF2979FF), 13f, px(it)); drawCircle(Color.White, 13f, px(it), style = Stroke(3f)) }
        }
        Text("Plain view: no map is saved here", Modifier.align(Alignment.BottomCenter).padding(Space.S), style = MaterialTheme.typography.labelMedium, color = Color(0xFFCCCCCC))
    }
}
