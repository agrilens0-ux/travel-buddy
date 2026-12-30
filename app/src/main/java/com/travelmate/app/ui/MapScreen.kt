package com.travelmate.app.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.travelmate.app.data.Pin
import com.travelmate.app.data.PinDao
import com.travelmate.app.lang.LangData
import com.travelmate.app.logic.FreeSpace
import com.travelmate.app.logic.Geo
import com.travelmate.app.logic.MapMath
import com.travelmate.app.logic.OfflineStatus
import com.travelmate.app.logic.PlaceFile
import com.travelmate.app.logic.PlacePoint
import com.travelmate.app.logic.PlaceSearch
import com.travelmate.app.logic.SafePlaces
import com.travelmate.app.maps.MAP_LAYERS
import com.travelmate.app.maps.MapOffline
import com.travelmate.app.maps.SavedArea
import com.travelmate.app.ui.theme.AppCard
import com.travelmate.app.ui.theme.Brand
import com.travelmate.app.ui.theme.BrandNow
import com.travelmate.app.ui.theme.HintText
import com.travelmate.app.ui.theme.PageIcons
import com.travelmate.app.ui.theme.ScreenHeader
import com.travelmate.app.ui.theme.SectionTitle
import com.travelmate.app.ui.theme.Space
import com.travelmate.app.ui.theme.touchTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import org.maplibre.android.camera.CameraPosition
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
import java.text.DateFormat
import java.util.Date

private const val PIN_SOURCE = "tm-pins-src"
private const val PIN_LAYER = "tm-pins-layer"
private const val ROUTE_SOURCE = "tm-route-src"
private const val ROUTE_LAYER = "tm-route-layer"
private const val MARK_SOURCE = "tm-mark-src"      // the tapped point and "you are here"
private const val MARK_LAYER = "tm-mark-layer"

private val Green = Color(0xFF4CAF50)

private enum class Panel { NONE, OFFLINE, PLACES }

/** Position of the four-tiles row in the Maps list (header, search, map, route preview, then the tiles). */
private const val TILES_ITEM = 4

/** Adds the route line, the saved pins and the marks (tapped point, my position) on top of whichever map look is loaded. */
private fun installLayers(style: Style) {
    style.addSource(GeoJsonSource(ROUTE_SOURCE, FeatureCollection.fromFeatures(emptyList<Feature>())))
    style.addLayer(
        LineLayer(ROUTE_LAYER, ROUTE_SOURCE).withProperties(
            PropertyFactory.lineColor("#1565C0"), PropertyFactory.lineWidth(6f),
            PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
        )
    )
    style.addSource(GeoJsonSource(PIN_SOURCE, FeatureCollection.fromFeatures(emptyList<Feature>())))
    style.addLayer(
        CircleLayer(PIN_LAYER, PIN_SOURCE).withProperties(
            PropertyFactory.circleRadius(Expression.get("r")),
            PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
            PropertyFactory.circleStrokeWidth(2f), PropertyFactory.circleStrokeColor("#FFFFFF"),
        )
    )
    style.addSource(GeoJsonSource(MARK_SOURCE, FeatureCollection.fromFeatures(emptyList<Feature>())))
    style.addLayer(
        CircleLayer(MARK_LAYER, MARK_SOURCE).withProperties(
            PropertyFactory.circleRadius(Expression.get("r")),
            PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
            PropertyFactory.circleStrokeWidth(3f), PropertyFactory.circleStrokeColor("#FFFFFF"),
        )
    )
}

/** Where the map was last left, so switching tabs and coming back does not reopen on the world view. */
private var rememberedCamera: CameraPosition? = null

/**
 * Explore > Maps. Search box with mic, a large map with floating buttons (layers, my location, zoom, scale), the route preview,
 * three tiles (Save Place, Offline Map, More: My Places and the map tools), "Take me back to the hotel" on top when a hotel is saved, and the saved offline maps.
 */
@Composable
fun MapScreen(maps: MapOffline, country: String?, pinDao: PinDao, onTakeMeBack: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val progress by maps.progress.collectAsState()
    val percent by maps.percent.collectAsState()
    val pins by pinDao.all().collectAsState(initial = emptyList())
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var layerIdx by remember { mutableStateOf(0) }
    var areas by remember { mutableStateOf(listOf<SavedArea>()) }
    var name by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    // same choice as Offline Center ("Wi-Fi only"), so every download button obeys one setting
    var mobileDataState by remember { mutableStateOf(!OfflinePrefs.wifiOnly(ctx)) }
    val mobileData = mobileDataState
    var me by remember { mutableStateOf<LatLng?>(null) }
    var tapped by remember { mutableStateOf<LatLng?>(null) }
    var panel by remember { mutableStateOf(Panel.NONE) }
    var statusOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var camera by remember { mutableStateOf<CameraPosition?>(null) }
    var view by remember { mutableStateOf<LatLngBounds?>(null) }
    var renaming by remember { mutableStateOf<Pin?>(null) }
    var pendingName by remember { mutableStateOf<String?>(null) }
    val fontBig = LocalDensity.current.fontScale > 1.15f

    val areaStore = remember { com.travelmate.app.nearby.AreaPlacesStore(ctx) }
    var areaSets by remember { mutableStateOf(areaStore.all()) }
    suspend fun refresh() { areas = runCatching { maps.list() }.getOrDefault(emptyList()); areaSets = areaStore.all() }
    LaunchedEffect(Unit) { refresh() }
    // the first time the map opens it starts where the traveller is (last known position), else at the saved hotel, not on the whole world
    LaunchedEffect(map) {
        val m = map ?: return@LaunchedEffect
        if (rememberedCamera != null) return@LaunchedEffect
        val at = Where.lastKnown(ctx)?.let { LatLng(it.lat, it.lon) }
            ?: runCatching { pinDao.all().first().firstOrNull { it.home } }.getOrNull()?.let { LatLng(it.lat, it.lon) }
        if (at != null) m.moveCamera(CameraUpdateFactory.newLatLngZoom(at, 12.0))
    }
    LaunchedEffect(progress) { if (progress.startsWith("Saved") || progress.startsWith("Stopped")) refresh() }

    val mapView = remember { MapView(ctx) }
    DisposableEffect(lifecycle) {
        mapView.onCreate(null)
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStart()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        mapView.getMapAsync { m ->
            map = m
            m.setStyle(Style.Builder().fromUri(MAP_LAYERS[0].url)) { style -> installLayers(style); styleReady = true }
            m.cameraPosition = rememberedCamera ?: CameraPosition.Builder().target(LatLng(20.0, 78.0)).zoom(2.0).build()
            m.uiSettings.isLogoEnabled = false
            m.addOnMapClickListener { p -> tapped = p; true }
            m.addOnCameraMoveListener { camera = m.cameraPosition }
            m.addOnCameraIdleListener { camera = m.cameraPosition; rememberedCamera = m.cameraPosition; view = runCatching { m.projection.visibleRegion.latLngBounds }.getOrNull() }
        }
        onDispose {
            lifecycle.removeObserver(obs)
            mapView.onPause(); mapView.onStop(); mapView.onDestroy()
        }
    }

    fun pickLayer(i: Int) {
        val m = map ?: return
        layerIdx = i; styleReady = false
        m.setStyle(Style.Builder().fromUri(MAP_LAYERS[i].url)) { style -> installLayers(style); styleReady = true }
        if (i != 0) message = "Offline areas are always saved in the Standard look."
    }

    // saved pins on the map: the hotel is bigger and red
    LaunchedEffect(pins, styleReady) {
        val m = map ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        m.getStyle { style ->
            val features = pins.map { p ->
                Feature.fromGeometry(Point.fromLngLat(p.lon, p.lat)).also {
                    it.addNumberProperty("r", if (p.home) 10 else 7)
                    it.addStringProperty("color", if (p.home) "#D32F2F" else "#1976D2")
                }
            }
            style.getSourceAs<GeoJsonSource>(PIN_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(features))
        }
    }

    // the tapped point (gold) and my position (blue)
    LaunchedEffect(tapped, me, styleReady) {
        val m = map ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        m.getStyle { style ->
            val f = mutableListOf<Feature>()
            me?.let { p -> f += Feature.fromGeometry(Point.fromLngLat(p.longitude, p.latitude)).also { it.addNumberProperty("r", 8); it.addStringProperty("color", "#2979FF") } }
            tapped?.let { p -> f += Feature.fromGeometry(Point.fromLngLat(p.longitude, p.latitude)).also { it.addNumberProperty("r", 9); it.addStringProperty("color", "#D4AF37") } }
            style.getSourceAs<GeoJsonSource>(MARK_SOURCE)?.setGeoJson(FeatureCollection.fromFeatures(f))
        }
    }

    // the current route (kept on the phone), drawn as a line and brought into view when it changes
    var route by remember { mutableStateOf(RouteStore.load(ctx)) }
    LaunchedEffect(route, styleReady) {
        val m = map ?: return@LaunchedEffect
        if (!styleReady) return@LaunchedEffect
        val r = route
        m.getStyle { style ->
            val src = style.getSourceAs<GeoJsonSource>(ROUTE_SOURCE)
            if (r == null) src?.setGeoJson(FeatureCollection.fromFeatures(emptyList<Feature>()))
            else {
                src?.setGeoJson(Feature.fromGeometry(LineString.fromLngLats(r.points.map { Point.fromLngLat(it.lon, it.lat) })))
                val b = LatLngBounds.Builder(); r.points.forEach { b.include(LatLng(it.lat, it.lon)) }
                runCatching { m.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), 90)) }
            }
        }
    }

    fun lastKnown(): LatLng? = Where.lastKnown(ctx)?.let { LatLng(it.lat, it.lon) }

    // open on your hotel, or on where you are, instead of the whole continent (once, when the map is ready)
    // (when the map was left somewhere earlier it comes back there instead; with neither, the first saved map area, so offline it is not blank)
    var zoomedOnce by remember { mutableStateOf(rememberedCamera != null) }
    LaunchedEffect(styleReady, pins, areas) {
        val m = map ?: return@LaunchedEffect
        if (!styleReady || zoomedOnce) return@LaunchedEffect
        val boxes = areas.filter { it.complete }.mapNotNull { a ->
            runCatching { (a.region.definition as org.maplibre.android.offline.OfflineTilePyramidRegionDefinition).bounds?.let { b -> doubleArrayOf(b.latitudeSouth, b.longitudeWest, b.latitudeNorth, b.longitudeEast) } }.getOrNull()
        }
        val v = com.travelmate.app.logic.OfflineCoverage.startView(
            pins.firstOrNull { it.home }?.let { it.lat to it.lon }, Where.lastKnown(ctx)?.let { it.lat to it.lon }, boxes)
        if (v != null) { zoomedOnce = true; m.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(v.first, v.second), v.third)) }
    }

    fun centerOnMe() {
        me = lastKnown()
        val p = me
        if (p == null) {
            message = "Finding your position… this can take a few seconds."
            Where.fresh(ctx) { f ->
                if (f == null) message = "Your position is not known yet. Turn on location and wait a moment outdoors, or pan the map to where you are."
                else { message = ""; me = LatLng(f.lat, f.lon); map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(f.lat, f.lon), 14.0)) }
            }
        }
        else map?.animateCamera(CameraUpdateFactory.newLatLngZoom(p, 14.0))
    }
    var locNote by remember { mutableStateOf("") }          // shown on the map itself, right where My location was tapped
    var locBlocked by remember { mutableStateOf(false) }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) { locNote = ""; centerOnMe() } else {
            locBlocked = PermHelp.blocked(ctx, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            locNote = "Location is off for Travel Buddy, so My location cannot work. " + if (locBlocked) "Turn it on in the phone's settings, or pan the map to your area." else "Tap My location to try again, or pan the map to your area."
        }
    }
    fun gps() { if (Where.hasPermission(ctx)) { locNote = ""; centerOnMe() } else askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }

    // import places from a GPX or KML file (for example exported from Organic Maps)
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            message = try {
                val text = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.use { it.readNBytes(PlaceFile.MAX_BYTES + 1).toString(Charsets.UTF_8) }.orEmpty()
                }
                val found = PlaceFile.parseAny(text)
                val fresh = PlaceFile.newOnly(found, pins.map { PlacePoint(it.name, it.lat, it.lon) })
                fresh.forEach { pinDao.insert(Pin(name = it.name, lat = it.lat, lon = it.lon, note = it.note)) }
                when {
                    found.isEmpty() -> "No places found. Choose a .gpx or .kml file with places in it (up to 2 MB)."
                    fresh.isEmpty() -> "All ${found.size} places in that file are already saved."
                    else -> "Added ${fresh.size} places from the file."
                }
            } catch (e: Exception) { "Could not read that file." }
        }
    }

    // unmetered, not just "Wi-Fi": a phone hotspot is Wi-Fi but still costs data
    fun onWifi(): Boolean = Net.unmetered(ctx)

    fun go(lat: Double, lon: Double, zoom: Double = 15.0) { map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(lat, lon), zoom)) }
    fun go(p: Pin) = go(p.lat, p.lon)
    // directions are given inside the app: the route preview card picks the request up
    fun navigate(p: Pin) { RouteBus.request = RouteRequest(p.name, p.lat, p.lon) }

    val here = country.orEmpty()
    val (local, other) = areas.partition { it.country.isEmpty() || it.country == here }
    val hotel = pins.firstOrNull { it.home }
    val online by rememberOnline()
    fun spotNow(): LatLng? = tapped ?: map?.cameraPosition?.target

    /** Opens the spot in a maps app: [pkg] for one named app, null to let the phone offer its apps. */
    fun openSpot(pkg: String?, label: String) {
        val c = spotNow() ?: run { message = "Map is still loading."; return }
        if (pkg == null) { message = Directions.open(ctx, com.travelmate.app.logic.LatLon(c.latitude, c.longitude), "Spot from Travel Buddy") ?: ""; return }
        try {
            com.travelmate.app.security.LockGrace.expectExternal()
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Geo.geoUri(c.latitude, c.longitude, "Spot from Travel Buddy"))).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) { message = "$label is not installed on this phone." }
    }

    /** One tap: pins the tapped point (or the centre of the map). The name is asked right after. */
    fun savePlaceHere() {
        val c = spotNow()
        when {
            c == null -> message = "Map is still loading."
            !Geo.validLat(c.latitude) || !Geo.validLon(c.longitude) -> message = "Move the map to a real place first."
            else -> scope.launch {
                val first = pins.isEmpty()
                val tmp = "Place " + DateFormat.getTimeInstance(DateFormat.MEDIUM).format(Date())
                pinDao.insert(Pin(name = tmp, lat = c.latitude, lon = c.longitude, home = first, kind = if (first) "hotel" else "other"))
                pendingName = tmp; tapped = null
                message = "Place saved on this phone." + if (first) " It is marked as your hotel." else ""
            }
        }
    }
    // when the new pin appears in the list, ask for its name
    LaunchedEffect(pins, pendingName) {
        val n = pendingName ?: return@LaunchedEffect
        pins.firstOrNull { it.name == n }?.let { renaming = it; pendingName = null }
    }

    /** Also keeps the nearby places (food, hospitals, ATMs...) of a saved area, so Nearby works there with no signal. */
    suspend fun savePlacesFor(areaName: String, b: LatLngBounds) {
        val (la, lo, r) = com.travelmate.app.nearby.AreaPlaces.circleFor(b.latitudeSouth, b.longitudeWest, b.latitudeNorth, b.longitudeEast)
        message = "Map saved. Now saving the nearby places for \"$areaName\"…"
        message = try {
            val found = com.travelmate.app.nearby.AreaPlaces.inside(com.travelmate.app.nearby.Nearby.fetch(la, lo, r), b.latitudeSouth, b.longitudeWest, b.latitudeNorth, b.longitudeEast)
            if (found.isEmpty()) "Map saved. No places were found in this area."
            else {
                areaStore.save(com.travelmate.app.nearby.AreaPlaceSet(areaName, b.latitudeSouth, b.longitudeWest, b.latitudeNorth, b.longitudeEast, System.currentTimeMillis(), found))
                areaSets = areaStore.all()
                "Map saved with ${found.size} places. Nearby works offline in this area."
            }
        } catch (e: com.travelmate.app.nearby.NearbyException) { "Map saved. The nearby places could not be saved: ${e.message}" }
    }

    /** Saves the map of [b] and, when that finishes, the places in it. */
    suspend fun saveArea(areaName: String, b: LatLngBounds): String =
        maps.save(areaName, here, b) {
            scope.launch {
                refresh()
                if (maps.progress.value.startsWith("Saved \"$areaName\"")) savePlacesFor(areaName, b)
            }
        }

    /** Saves a small area around a pin so you can always find your way back, even with no signal. */
    fun saveAround(p: Pin) {
        when {
            !mobileData && !onWifi() -> message = "Connect to Wi-Fi to save a map, or tick 'Allow mobile data' in Offline Map."
            !online -> message = "No internet right now. Try again when you are connected."
            else -> scope.launch {
                val b = MapMath.boxAround(p.lat, p.lon, 2.0)
                message = runCatching { saveArea("Around ${p.name}", LatLngBounds.from(b[3], b[2], b[1], b[0])) }.getOrElse { "Could not start: ${it.message}" }
                panel = Panel.OFFLINE
            }
        }
    }

    // search: saved places and the places saved with offline areas. Both work with no internet.
    val searchPool = remember(pins, areaSets) {
        pins.map { PlacePoint(it.name, it.lat, it.lon, SafePlaces.kindLabel(it.kind)) } +
            areaSets.flatMap { s -> s.places.map { PlacePoint(it.name, it.lat, it.lon, it.category.lowercase().replaceFirstChar { c -> c.uppercase() }) } }
    }
    val hits = remember(query, searchPool) { PlaceSearch.filter(searchPool, query) }
    val voice = rememberVoiceInput("Say a place name", onResult = { query = it }, onError = { message = it })

    renaming?.let { p -> RenameDialog(p, onDismiss = { renaming = null }) { newName, kind ->
        renaming = null
        scope.launch { pinDao.rename(p.id, newName, kind) }
    } }

    // The panels (Offline Map, My Places) and messages open BELOW the four tiles. On a normal phone the tiles sit at the bottom edge, so
    // the tap seemed to do nothing: bring the tile row to the top so the panel is on screen.
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(panel) { if (panel != Panel.NONE) listState.animateScrollToItem(TILES_ITEM) }
    LaunchedEffect(message) { if (message.isNotEmpty() && listState.firstVisibleItemIndex < TILES_ITEM - 1) listState.animateScrollToItem(TILES_ITEM - 1) }
    LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(Space.Between)) {
        item {
            ScreenHeader("Maps & Navigation", "Search, navigate, save & use offline", PageIcons.Maps)
            // the one way back, at the top of the map: only when a hotel is saved, and it opens the existing Take me back page
            if (com.travelmate.app.logic.MapsLayout.showTakeMeBack(hotel != null)) Button(
                onClick = onTakeMeBack, modifier = Modifier.fillMaxWidth().padding(top = Space.S).touchTarget(),
            ) { Icon(Icons.Filled.Directions, null); Text("  ${com.travelmate.app.logic.MapsLayout.takeMeBackLabel(hotel?.name)}", maxLines = 2) }
        }

        // ---------------- search ----------------
        item {
            OutlinedTextField(
                query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search saved places", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Clear, "Clear search") }
                        IconButton(onClick = voice) { Icon(Icons.Filled.Mic, "Speak a place name", tint = MaterialTheme.colorScheme.primary) }
                    }
                },
            )
            if (query.isNotBlank()) {
                if (hits.isEmpty()) HintText(
                    "No saved place has that name. To find new places, open the Nearby tab or Places above.",
                    Modifier.padding(top = Space.S),
                )
                else AppCard(Modifier.padding(top = Space.S)) {
                    hits.forEach { h ->
                        Row(Modifier.fillMaxWidth().touchTarget(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).clickable { go(h.lat, h.lon); tapped = LatLng(h.lat, h.lon) }) {
                                Text(h.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (h.note.isNotEmpty()) HintText(h.note)
                            }
                            IconButton(onClick = { RouteBus.request = RouteRequest(h.name, h.lat, h.lon) }) { Icon(Icons.Filled.Directions, "Directions to ${h.name}", tint = MaterialTheme.colorScheme.primary) }
                        }
                    }
                }
            }
        }

        // ---------------- the map ----------------
        item {
            Box(Modifier.fillMaxWidth().height(if (fontBig) 380.dp else 340.dp).clip(MaterialTheme.shapes.large)) {
                AndroidView(factory = { mapView }, modifier = Modifier.fillMaxWidth().height(if (fontBig) 380.dp else 340.dp))
                // centre mark: where Save Place drops the pin when nothing was tapped
                Text("+", modifier = Modifier.align(Alignment.Center), style = MaterialTheme.typography.headlineMedium, color = Color(0xFFD32F2F))

                // online / offline status chip (details open on tap)
                Surface(
                    modifier = Modifier.align(Alignment.TopStart).padding(Space.S).clickable(role = Role.Button) { statusOpen = !statusOpen },
                    shape = RoundedCornerShape50, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f), border = BorderStroke(1.dp, BrandNow.gold.copy(alpha = 0.4f)),
                ) {
                    Row(Modifier.padding(horizontal = Space.M, vertical = Space.S), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(10.dp).clip(CircleShape).background(if (online) Green else MaterialTheme.colorScheme.error))
                        Text(OfflineStatus.chip(online, areas.count { it.complete }), style = MaterialTheme.typography.labelMedium, maxLines = 2)
                    }
                }

                // floating buttons
                Column(Modifier.align(Alignment.CenterEnd).padding(end = Space.S), verticalArrangement = Arrangement.spacedBy(Space.S)) {
                    var layersOpen by remember { mutableStateOf(false) }
                    Box {
                        MapFab(Icons.Filled.Layers, "Map layers") { layersOpen = true }
                        DropdownMenu(layersOpen, { layersOpen = false }) {
                            MAP_LAYERS.forEachIndexed { i, l ->
                                DropdownMenuItem(
                                    text = { Text(l.label + if (i == layerIdx) "  ✓" else "") },
                                    onClick = { layersOpen = false; if (i != layerIdx) pickLayer(i) },
                                )
                            }
                        }
                    }
                    MapFab(Icons.Filled.MyLocation, "My location") { gps() }
                    MapFab(Icons.Filled.Add, "Zoom in") { map?.animateCamera(CameraUpdateFactory.zoomIn()) }
                    MapFab(Icons.Filled.Remove, "Zoom out") { map?.animateCamera(CameraUpdateFactory.zoomOut()) }
                }

                if (locNote.isNotEmpty()) Surface(
                    Modifier.align(Alignment.BottomCenter).padding(Space.S).fillMaxWidth(), shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f), border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                ) {
                    Column(Modifier.padding(Space.M), verticalArrangement = Arrangement.spacedBy(Space.S)) {
                        Text(locNote, style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                            if (locBlocked) OpenPhoneSettingsButton()
                            TextButton(onClick = { locNote = "" }) { Text("OK") }
                        }
                    }
                }

                // offline and zoomed in outside every saved area: the map is blank, so say why and offer a way back
                val savedBoxes = areas.filter { it.complete }.mapNotNull { a ->
                    runCatching { (a.region.definition as org.maplibre.android.offline.OfflineTilePyramidRegionDefinition).bounds?.let { b -> doubleArrayOf(b.latitudeSouth, b.longitudeWest, b.latitudeNorth, b.longitudeEast) } }.getOrNull()
                }
                val blankNow = camera?.let { cam -> cam.target?.let { t -> com.travelmate.app.logic.OfflineCoverage.blankHere(online, cam.zoom, t.latitude, t.longitude, savedBoxes) } } == true
                if (blankNow) {
                    Surface(
                        // leaves the zoom buttons on the right free (the card used to sit on top of them)
                        Modifier.align(Alignment.BottomStart).padding(start = Space.S, bottom = Space.S, end = 76.dp).fillMaxWidth(),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f), border = BorderStroke(1.dp, BrandNow.gold.copy(alpha = 0.4f)),
                    ) {
                        Column(Modifier.padding(Space.M), verticalArrangement = Arrangement.spacedBy(Space.Xs)) {
                            Text(com.travelmate.app.logic.OfflineCoverage.message(savedBoxes.isNotEmpty()), style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                                TextButton(onClick = { map?.animateCamera(CameraUpdateFactory.zoomTo(3.0)) }) { Text("Zoom out") }
                                if (savedBoxes.isNotEmpty()) TextButton(onClick = { val (la, lo) = com.travelmate.app.logic.OfflineCoverage.centre(savedBoxes.first()); map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(la, lo), 11.0)) }) { Text("Go to saved map") }
                            }
                        }
                    }
                }

                // scale bar
                camera?.let { cam ->
                    val mpp = MapMath.metersPerPixel(cam.target?.latitude ?: 0.0, cam.zoom)
                    val (meters, label) = MapMath.niceScale(mpp * 90)
                    if (meters > 0 && !blankNow) Column(Modifier.align(Alignment.BottomStart).padding(start = Space.S, bottom = Space.S + Space.L), horizontalAlignment = Alignment.Start) {
                        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.Black,
                            modifier = Modifier.background(Color.White.copy(alpha = 0.75f)).padding(horizontal = 4.dp))
                        Box(Modifier.width((meters / mpp).dp.coerceAtLeast(8.dp)).height(3.dp).background(Color.Black))
                    }
                }
            }
            if (statusOpen) AppCard(Modifier.padding(top = Space.S), title = "What works with no signal") {
                OfflineStatus.lines(online, areas.count { it.complete }, areaSets.size, pins.size).forEach { line ->
                    Text(line, style = MaterialTheme.typography.bodySmall, color = if (!online && line == "You are offline now.") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // ---------------- route preview ----------------
        item {
            DirectionsCard(pins, route, onRoute = { route = it },
                onFollow = { p -> map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(p.lat, p.lon), 17.0)) })
        }

        // ---------------- the four tiles ----------------
        item {
            var toolsOpen by remember { mutableStateOf(false) }
            val tiles: List<@Composable (Modifier) -> Unit> = listOf(
                { m -> MapTile(Icons.Filled.AddLocationAlt, "Save Place", false, m) { savePlaceHere() } },
                { m -> MapTile(Icons.Filled.Download, "Offline Map", panel == Panel.OFFLINE, m) { panel = if (panel == Panel.OFFLINE) Panel.NONE else Panel.OFFLINE } },
                { m ->
                    Box(m) {
                        MapTile(Icons.Filled.Tune, "More", toolsOpen || panel == Panel.PLACES, Modifier) { toolsOpen = true }
                        DropdownMenu(toolsOpen, { toolsOpen = false }) {
                            val points = pins.map { PlacePoint(it.name, it.lat, it.lon, it.note) }
                            @Composable fun item(t: String, enabled: Boolean = true, f: () -> Unit) = DropdownMenuItem(text = { Text(t) }, enabled = enabled, onClick = { toolsOpen = false; f() })
                            item("My Places") { panel = if (panel == Panel.PLACES) Panel.NONE else Panel.PLACES }
                            androidx.compose.material3.HorizontalDivider()
                            item("Import GPX or KML") { importFile.launchExternal(arrayOf("*/*")) }
                            item("Export places as GPX", pins.isNotEmpty()) { message = ShareFile.text(ctx, "travelbuddy-places.gpx", "application/gpx+xml", PlaceFile.gpx(points), "Travel Buddy places") ?: "" }
                            item("Export places as KML", pins.isNotEmpty()) { message = ShareFile.text(ctx, "travelbuddy-places.kml", "application/vnd.google-earth.kml+xml", PlaceFile.kml(points), "Travel Buddy places") ?: "" }
                            item("Open this spot in Google Maps") { openSpot("com.google.android.apps.maps", "Google Maps") }
                            item("Open this spot in Organic Maps") { openSpot("app.organicmaps", "Organic Maps") }
                            item("Open this spot in any maps app") { openSpot(null, "") }
                            item("Get Organic Maps (offline maps)") { message = Directions.getOfflineApp(ctx) ?: "" }
                        }
                    }
                },
            )
            if (fontBig) Column(verticalArrangement = Arrangement.spacedBy(Space.S)) {
                tiles.chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) { row.forEach { t -> t(Modifier.weight(1f)) } } }
            } else Row(horizontalArrangement = Arrangement.spacedBy(Space.S)) { tiles.forEach { t -> t(Modifier.weight(1f)) } }
            HintText("Tap the map to mark a spot; Save Place pins it, or the + in the middle. My Places and map tools are under More.", Modifier.padding(top = Space.S))
        }

        if (message.isNotEmpty()) item {
            AppCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(message, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { message = "" }) { Text("OK") }
                }
            }
        }

        // ---------------- Offline Map panel ----------------
        if (panel == Panel.OFFLINE) item {
            AppCard(title = "Save this area for offline") { var moreOpts by remember { mutableStateOf(false) }
                val b = view
                val maxZ = b?.let { MapMath.bestMaxZoom(it.longitudeWest, it.latitudeSouth, it.longitudeEast, it.latitudeNorth) }
                val tiles = if (b != null && maxZ != null) MapMath.tileCount(b.longitudeWest, b.latitudeSouth, b.longitudeEast, b.latitudeNorth, MapMath.MIN_ZOOM, maxZ) else 0L
                val estimate = MapMath.estimateBytes(tiles)
                val free = ctx.filesDir.usableSpace
                val roomOk = FreeSpace.enough(free, estimate)
                // the easiest path first: one tap saves the area around the hotel
                if (hotel != null && areas.none { it.name == "Around ${hotel.name}" }) {
                    Button(onClick = { saveAround(hotel) }, enabled = percent < 0, modifier = Modifier.fillMaxWidth().touchTarget()) { Text("Save area around ${hotel.name}", maxLines = 2) }
                    HintText("One tap, about 4 km wide. Or choose another area below.")
                }
                Text("Keeps the map you see now on this phone, so it works with no signal. Zoom in on the city or district first.", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text("Name (e.g. Hanoi centre)") }, modifier = Modifier.fillMaxWidth())
                when {
                    b == null -> HintText("Map is loading…")
                    maxZ == null -> Text("This view is too large for one download. Zoom in on one city or district.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    else -> Text("Estimated size: up to about ${MapMath.mb(estimate)} (an estimate; the real size is shown when it finishes). Detail level $maxZ.", style = MaterialTheme.typography.bodySmall)
                }
                if (moreOpts || (!roomOk && maxZ != null)) Text("Free space on this phone:${FreeSpace.mb(free)} MB" + if (!roomOk && maxZ != null) ". Not enough room: free some space first." else "",
                    style = MaterialTheme.typography.bodySmall, color = if (roomOk) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
                if (moreOpts || !onWifi()) LabeledCheck(mobileData, { mobileDataState = it; OfflinePrefs.setWifiOnly(ctx, !it) }, "Allow mobile data for map downloads")
                Button(
                    enabled = maxZ != null && roomOk && percent < 0, modifier = Modifier.fillMaxWidth().touchTarget(),
                    onClick = {
                        val m = map
                        when {
                            m == null -> message = "Map is still loading."
                            name.isBlank() -> message = "Give this area a name first."
                            !mobileData && !onWifi() -> message = "Connect to Wi-Fi to save a map, or tick 'Allow mobile data'."
                            !online -> message = "No internet right now. Try again when you are connected."
                            else -> scope.launch {
                                val bounds = m.projection.visibleRegion.latLngBounds
                                message = runCatching { saveArea(name.trim(), bounds) }.getOrElse { "Could not start: ${it.message}" }
                            }
                        }
                    },
                ) { Text("Download this area") }
                TextButton(onClick = { moreOpts = !moreOpts }, modifier = Modifier.touchTarget()) { Text(if (moreOpts) "Fewer options" else "More options") }; if (percent >= 0) LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
                if (progress.isNotEmpty()) Text(progress, style = MaterialTheme.typography.bodySmall)
            }
        }

        // ---------------- My Places panel ----------------
        if (panel == Panel.PLACES) {
            item {
                AppCard(title = "My Places") {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                        listOf("hotel" to "Hotel", "airport" to "Airport", "parking" to "Parking").forEach { (k, label) ->
                            AssistChip(onClick = {
                                val p = (if (k == "hotel") pins.firstOrNull { it.home } else null) ?: pins.firstOrNull { it.kind == k }
                                if (p != null) go(p) else message = "No $label saved yet. Move the map there, tap Save Place and choose \"$label\" as the type."
                            }, label = { Text(label) }, leadingIcon = { Icon(Icons.Filled.Place, null, Modifier.size(18.dp)) })
                        }
                    }
                    if (pins.isEmpty()) HintText("No places saved yet. Tap Save Place to pin the spot on the map.")
                }
            }
            // Keys must be unique across the whole list: a place and a saved map area can both have the number 1, so each kind gets its own prefix.
            items(pins, key = { "pin${it.id}" }) { p ->
                val d = me?.let { Geo.distanceKm(it.latitude, it.longitude, p.lat, p.lon) }
                AppCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable { go(p) }) {
                            Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(
                                (if (p.home) "★ Main hotel · " else "") + SafePlaces.kindLabel(p.kind) + (d?.let { " · ${Geo.format(it)} from you" } ?: ""),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { navigate(p) }) { Icon(Icons.Filled.Directions, "Directions to ${p.name}", tint = MaterialTheme.colorScheme.primary) }
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More for ${p.name}") }
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem(text = { Text("Show on map") }, onClick = { menu = false; go(p) })
                                DropdownMenuItem(text = { Text("Rename or change type") }, onClick = { menu = false; renaming = p })
                                if (!p.home) DropdownMenuItem(text = { Text("Set as my hotel") }, onClick = { menu = false; scope.launch { pinDao.clearHome(); pinDao.markHome(p.id) } })
                                DropdownMenuItem(text = { Text("Save map around it") }, onClick = { menu = false; saveAround(p) })
                                DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; scope.launch { pinDao.delete(p) } })
                            }
                        }
                    }
                }
            }
        }

        // ---------------- saved offline maps ----------------
        item {
            val total = areas.sumOf { it.bytes }
            SectionTitle("Saved Maps (Offline)" + if (areas.isNotEmpty()) " · ${areas.size}, ${MapMath.mb(total)}" else "")
            if (areas.isEmpty()) HintText("Nothing saved yet. Tap Offline Map above to save the area you need.")
        }
        items(local, key = { "area${it.region.id}" }) { a -> AreaRow(a, scope, maps, areaStore, areaSets.firstOrNull { s -> s.name == a.name }?.places?.size ?: 0) { refresh() } }

        if (other.isNotEmpty()) {
            item {
                val freed = other.sumOf { it.bytes }
                AppCard(title = "From other countries (frees ${MapMath.mb(freed)})") {
                    HintText("You are now in ${if (here.isEmpty()) "an unknown place" else LangData.countryName(here)}. These areas were saved elsewhere.")
                    TextButton(onClick = { scope.launch { other.forEach { runCatching { maps.delete(it) }; areaStore.delete(it.name) }; refresh() } }) { Text("Delete all from other countries") }
                }
            }
            items(other, key = { "area${it.region.id}" }) { a -> AreaRow(a, scope, maps, areaStore, areaSets.firstOrNull { s -> s.name == a.name }?.places?.size ?: 0) { refresh() } }
        }
    }
}

private val RoundedCornerShape50 = androidx.compose.foundation.shape.RoundedCornerShape(50)

/** A round 48 dp button floating on the map. */
@Composable
private fun MapFab(icon: ImageVector, description: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.size(Space.MinTouch).clickable(role = Role.Button, onClickLabel = description, onClick = onClick),
        shape = CircleShape, color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f), border = BorderStroke(1.dp, BrandNow.gold.copy(alpha = 0.5f)), shadowElevation = 4.dp,
    ) { Box(contentAlignment = Alignment.Center) { Icon(icon, description, tint = MaterialTheme.colorScheme.primary) } }
}

/** One of the four tiles under the map: icon over a short label. */
@Composable
private fun MapTile(icon: ImageVector, label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = 76.dp).clip(MaterialTheme.shapes.large).clickable(role = Role.Button, onClick = onClick),
        shape = MaterialTheme.shapes.large,
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, BrandNow.gold.copy(alpha = if (selected) 0.8f else 0.3f)),
    ) {
        Column(Modifier.padding(vertical = Space.M, horizontal = Space.Xs), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.Xs)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2)
        }
    }
}

/** Asks for the name (and type) of a saved place: used right after Save Place and for Rename. */
@Composable
private fun RenameDialog(p: Pin, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var n by remember(p.id) { mutableStateOf(p.name) }
    var kind by remember(p.id) { mutableStateOf(p.kind) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Name this place") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.S)) {
                OutlinedTextField(n, { n = it }, singleLine = true, label = { Text("Name, e.g. My hotel") }, modifier = Modifier.fillMaxWidth())
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.S)) {
                    SafePlaces.KINDS.forEach { k -> FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(SafePlaces.kindLabel(k)) }) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(n.trim().ifEmpty { p.name }, kind) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep as is") } },
    )
}

@Composable
private fun AreaRow(a: SavedArea, scope: kotlinx.coroutines.CoroutineScope, maps: MapOffline, store: com.travelmate.app.nearby.AreaPlacesStore, places: Int, refresh: suspend () -> Unit) {
    AppCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.S)) {
            if (a.complete) Icon(Icons.Filled.CheckCircle, "Complete", tint = Green)
            else Icon(Icons.Filled.Download, "Incomplete", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f)) {
                Text(a.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    (if (a.complete) "Ready offline" else "Incomplete ${a.percent}%") + " · " + MapMath.mb(a.bytes) +
                        (if (a.country.isNotEmpty()) " · ${LangData.countryName(a.country)}" else "") +
                        (if (places > 0) " · $places places work offline" else ""),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            var ask by remember { mutableStateOf(false) }
            IconButton(onClick = { ask = true }) { Icon(Icons.Filled.Delete, "Delete ${a.name}") }
            // a map costs minutes and data to download again, and may be the only one the traveller has: ask first
            if (ask) AlertDialog(
                onDismissRequest = { ask = false },
                title = { Text("Delete this map?") },
                text = { Text("\"${a.name}\" (${MapMath.mb(a.bytes)}) will be removed from this phone. You can download it again while you have internet.") },
                confirmButton = { TextButton(onClick = { ask = false; scope.launch { runCatching { maps.delete(a) }; store.delete(a.name); refresh() } }) { Text("Delete it") } },
                dismissButton = { TextButton(onClick = { ask = false }) { Text("Keep it") } },
            )
        }
    }
}
