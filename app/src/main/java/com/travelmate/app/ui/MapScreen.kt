package com.travelmate.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.travelmate.app.data.Pin
import com.travelmate.app.data.PinDao
import com.travelmate.app.lang.LangData
import com.travelmate.app.logic.Geo
import com.travelmate.app.logic.MapMath
import com.travelmate.app.maps.MapOffline
import com.travelmate.app.maps.STYLE_URL
import com.travelmate.app.maps.SavedArea
import androidx.compose.ui.draw.clip
import com.travelmate.app.ui.theme.AppCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

private const val PIN_SOURCE = "tm-pins-src"
private const val PIN_LAYER = "tm-pins-layer"
private const val ROUTE_SOURCE = "tm-route-src"
private const val ROUTE_LAYER = "tm-route-layer"

@Composable
fun MapScreen(maps: MapOffline, country: String?, pinDao: PinDao) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val progress by maps.progress.collectAsState()
    val pins by pinDao.all().collectAsState(initial = emptyList())
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var areas by remember { mutableStateOf(listOf<SavedArea>()) }
    var name by remember { mutableStateOf("") }
    var pinName by remember { mutableStateOf("") }
    var newKind by remember { mutableStateOf("other") }
    var message by remember { mutableStateOf("") }
    var mobileData by remember { mutableStateOf(false) }
    var me by remember { mutableStateOf<LatLng?>(null) }
    var more by remember { mutableStateOf(false) }

    val areaStore = remember { com.travelmate.app.nearby.AreaPlacesStore(ctx) }
    var areaSets by remember { mutableStateOf(areaStore.all()) }
    suspend fun refresh() { areas = runCatching { maps.list() }.getOrDefault(emptyList()); areaSets = areaStore.all() }
    LaunchedEffect(Unit) { refresh() }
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
            m.setStyle(Style.Builder().fromUri(STYLE_URL)) { style ->
                // the route line goes under the pins
                style.addSource(GeoJsonSource(ROUTE_SOURCE, FeatureCollection.fromFeatures(emptyList<Feature>())))
                style.addLayer(
                    org.maplibre.android.style.layers.LineLayer(ROUTE_LAYER, ROUTE_SOURCE).withProperties(
                        PropertyFactory.lineColor("#1565C0"), PropertyFactory.lineWidth(6f),
                        PropertyFactory.lineCap(org.maplibre.android.style.layers.Property.LINE_CAP_ROUND),
                        PropertyFactory.lineJoin(org.maplibre.android.style.layers.Property.LINE_JOIN_ROUND),
                    )
                )
                style.addSource(GeoJsonSource(PIN_SOURCE, FeatureCollection.fromFeatures(emptyList<Feature>())))
                style.addLayer(
                    CircleLayer(PIN_LAYER, PIN_SOURCE).withProperties(
                        PropertyFactory.circleRadius(Expression.get("r")),
                        PropertyFactory.circleColor(Expression.toColor(Expression.get("color"))),
                        PropertyFactory.circleStrokeWidth(2f),
                        PropertyFactory.circleStrokeColor("#FFFFFF"),
                    )
                )
                styleReady = true
            }
            m.cameraPosition = CameraPosition.Builder().target(LatLng(20.0, 78.0)).zoom(2.0).build()
        }
        onDispose {
            lifecycle.removeObserver(obs)
            mapView.onPause(); mapView.onStop(); mapView.onDestroy()
        }
    }

    // Draw saved pins on the map: the hotel is bigger and red.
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
                src?.setGeoJson(Feature.fromGeometry(org.maplibre.geojson.LineString.fromLngLats(r.points.map { Point.fromLngLat(it.lon, it.lat) })))
                val b = org.maplibre.android.geometry.LatLngBounds.Builder(); r.points.forEach { b.include(LatLng(it.lat, it.lon)) }
                runCatching { m.animateCamera(CameraUpdateFactory.newLatLngBounds(b.build(), 90)) }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun lastKnown(): LatLng? {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val loc = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .firstNotNullOfOrNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        return loc?.let { LatLng(it.latitude, it.longitude) }
    }

    fun hasLocationPermission() =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    // open on your hotel, or on where you are, instead of the whole continent (once, when the map is ready)
    var zoomedOnce by remember { mutableStateOf(false) }
    LaunchedEffect(styleReady, pins) {
        val m = map ?: return@LaunchedEffect
        if (!styleReady || zoomedOnce) return@LaunchedEffect
        val target = pins.firstOrNull { it.home }?.let { LatLng(it.lat, it.lon) } ?: (if (hasLocationPermission()) lastKnown() else null)
        if (target != null) { zoomedOnce = true; m.animateCamera(CameraUpdateFactory.newLatLngZoom(target, 12.0)) }
    }

    fun centerOnMe() {
        me = lastKnown()
        val p = me
        if (p == null) message = "Your position is not known yet. Pan the map to where you are instead."
        else map?.animateCamera(CameraUpdateFactory.newLatLngZoom(p, 12.0))
    }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) centerOnMe() else message = "Location is optional. You can pan the map to your area instead."
    }

    // import places from a GPX or KML file (for example exported from Organic Maps)
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            message = try {
                val text = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.use { it.readNBytes(com.travelmate.app.logic.PlaceFile.MAX_BYTES + 1).toString(Charsets.UTF_8) }.orEmpty()
                }
                val found = com.travelmate.app.logic.PlaceFile.parseAny(text)
                val fresh = com.travelmate.app.logic.PlaceFile.newOnly(found, pins.map { com.travelmate.app.logic.PlacePoint(it.name, it.lat, it.lon) })
                fresh.forEach { pinDao.insert(Pin(name = it.name, lat = it.lat, lon = it.lon, note = it.note)) }
                when {
                    found.isEmpty() -> "No places found. Choose a .gpx or .kml file with places in it (up to 2 MB)."
                    fresh.isEmpty() -> "All ${found.size} places in that file are already saved."
                    else -> "Added ${fresh.size} places from the file."
                }
            } catch (e: Exception) { "Could not read that file." }
        }
    }

    fun onWifi(): Boolean {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun go(p: Pin) { map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(p.lat, p.lon), 15.0)) }
    // directions are given inside the app: the Directions card below picks the request up
    fun navigate(p: Pin) { RouteBus.request = RouteRequest(p.name, p.lat, p.lon) }

    val here = country.orEmpty()
    val (local, other) = areas.partition { it.country.isEmpty() || it.country == here }
    val hotel = pins.firstOrNull { it.home }
    val online by rememberOnline()

    /** Also keeps the nearby places (food, hospitals, ATMs...) of a saved area, so Nearby works there with no signal. */
    suspend fun savePlacesFor(areaName: String, b: org.maplibre.android.geometry.LatLngBounds) {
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
    suspend fun saveArea(areaName: String, b: org.maplibre.android.geometry.LatLngBounds): String =
        maps.save(areaName, here, b) {
            scope.launch {
                refresh()
                if (maps.progress.value.startsWith("Saved \"$areaName\"")) savePlacesFor(areaName, b)
            }
        }

    /** Saves a small area around a pin so you can always find your way back, even with no signal. */
    fun saveAround(p: Pin) {
        when {
            !mobileData && !onWifi() -> message = "Connect to Wi-Fi to save a map, or tick 'Allow mobile data'."
            !online -> message = "No internet right now. Try again when you are connected."
            else -> scope.launch {
                val b = MapMath.boxAround(p.lat, p.lon, 2.0)
                message = runCatching {
                    saveArea("Around ${p.name}", org.maplibre.android.geometry.LatLngBounds.from(b[3], b[2], b[1], b[0]))
                }.getOrElse { "Could not start: ${it.message}" }
            }
        }
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            com.travelmate.app.ui.theme.ScreenHeader("Maps", "Pick a place, press Go, follow the line", com.travelmate.app.ui.theme.PageIcons.Maps)
            com.travelmate.app.ui.theme.HintText("1  Pick a place below.\n2  Press Go.\n3  Follow the line on the map (or press Start following).")
        }
        item {
            androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(300.dp).clip(MaterialTheme.shapes.large)) {
                AndroidView(factory = { mapView }, modifier = Modifier.fillMaxWidth().height(300.dp))
                // centre mark: this is where "Pin the centre of the map" will drop the pin
                Text("+", modifier = Modifier.align(Alignment.Center), style = MaterialTheme.typography.headlineMedium,
                    color = androidx.compose.ui.graphics.Color(0xFFD32F2F))
            }
            com.travelmate.app.logic.OfflineStatus.lines(online, areas.count { it.complete }, areaSets.size, pins.size).forEach { line ->
                Text(
                    line, style = MaterialTheme.typography.bodySmall,
                    color = if (online || line != "You are offline now.") MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )
            }
        }
        item {
            DirectionsCard(pins, route, onRoute = { route = it },
                onFollow = { p -> map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(p.lat, p.lon), 17.0)) })
        }
        item {
            androidx.compose.material3.OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { more = !more }) {
                Text(if (more) "Hide more options" else "More options: save a place, offline maps, my places")
            }
        }
        if (more) {
        item {
          AppCard(title = "Offline map (works with no signal)") {
            if (hotel != null && areas.none { it.name == "Around ${hotel.name}" }) {
                Text("Save the area around ${hotel.name} so you can always find your way back, even with no signal.", style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { saveAround(hotel) }) { Text("Save area around my hotel") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { if (hasLocationPermission()) centerOnMe() else askLocation.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }) { Text("Go to my area") }
                if (hotel != null) Button(onClick = { go(hotel) }) { Text("Back to my hotel") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedButton(onClick = {
                    val c = map?.cameraPosition?.target
                    message = if (c == null) "Map is still loading."
                        else Directions.open(ctx, com.travelmate.app.logic.LatLon(c.latitude, c.longitude), "Spot from Travel Buddy") ?: ""
                }) { Text("Open the + spot in another maps app") }
                TextButton(onClick = { message = Directions.getOfflineApp(ctx) ?: "" }) { Text("Get Organic Maps") }
            }
            if (hotel != null) {
                val d = (me ?: if (hasLocationPermission()) lastKnown() else null)?.let { Geo.distanceKm(it.latitude, it.longitude, hotel.lat, hotel.lon) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Hotel: ${hotel.name}" + (d?.let { " · ${Geo.format(it)} from you" } ?: ""), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { navigate(hotel) }) { Text("Directions") }
                }
            }

            OutlinedTextField(name, { name = it }, label = { Text("Name for this area (e.g. Hanoi centre)") }, modifier = Modifier.fillMaxWidth())
            LabeledCheck(mobileData, { mobileData = it }, "Allow mobile data for map downloads")
            Button(onClick = {
                val m = map
                when {
                    m == null -> message = "Map is still loading."
                    name.isBlank() -> message = "Give this area a name first."
                    !mobileData && !onWifi() -> message = "Connect to Wi-Fi to save a map, or tick 'Allow mobile data'."
                    else -> scope.launch {
                        val bounds = m.projection.visibleRegion.latLngBounds
                        message = runCatching {
                            saveArea(name.trim(), bounds)
                        }.getOrElse { "Could not start: ${it.message}" }
                    }
                }
            }) { Text("Save this area offline") }
            if (message.isNotEmpty()) Text(message, style = MaterialTheme.typography.bodySmall)
            if (progress.isNotEmpty()) Text(progress, style = MaterialTheme.typography.bodySmall)
          }
        }

        // ---------------- pins ----------------
        item {
          AppCard(title = "Save a place") {
            com.travelmate.app.ui.theme.HintText("1 Move the map so the red + is on the place. 2 Type a name. 3 Press \"Pin the centre of the map\". Places are stored on this phone only.")
            OutlinedTextField(pinName, { pinName = it }, label = { Text("Place name, e.g. My hotel") }, modifier = Modifier.fillMaxWidth())
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("hotel", "airport", "safe", "parking", "other").forEach { k ->
                    androidx.compose.material3.FilterChip(selected = newKind == k, onClick = { newKind = k }, label = { Text(com.travelmate.app.logic.SafePlaces.kindLabel(k)) })
                }
            }
            Button(onClick = {
                val c = map?.cameraPosition?.target
                when {
                    c == null -> message = "Map is still loading."
                    pinName.isBlank() -> message = "Give the place a name first."
                    !Geo.validLat(c.latitude) || !Geo.validLon(c.longitude) -> message = "Move the map to a real place first."
                    else -> scope.launch {
                        val first = pins.isEmpty()
                        pinDao.insert(Pin(name = pinName.trim(), lat = c.latitude, lon = c.longitude, home = first, kind = if (first && newKind == "other") "hotel" else newKind))
                        message = "Saved \"${pinName.trim()}\"." + if (first) " It is marked as your hotel." else ""
                        pinName = ""
                    }
                }
            }) { Text("Pin the centre of the map") }
            if (pins.isEmpty()) Text("No places saved yet.", style = MaterialTheme.typography.bodySmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val points = pins.map { com.travelmate.app.logic.PlacePoint(it.name, it.lat, it.lon, it.note) }
                androidx.compose.material3.OutlinedButton(enabled = pins.isNotEmpty(), onClick = {
                    message = ShareFile.text(ctx, "travelbuddy-places.gpx", "application/gpx+xml", com.travelmate.app.logic.PlaceFile.gpx(points), "Travel Buddy places") ?: ""
                }) { Text("Export GPX") }
                androidx.compose.material3.OutlinedButton(enabled = pins.isNotEmpty(), onClick = {
                    message = ShareFile.text(ctx, "travelbuddy-places.kml", "application/vnd.google-earth.kml+xml", com.travelmate.app.logic.PlaceFile.kml(points), "Travel Buddy places") ?: ""
                }) { Text("Export KML") }
                androidx.compose.material3.OutlinedButton(onClick = { importFile.launchExternal(arrayOf("*/*")) }) { Text("Import GPX or KML") }
            }
          }
        }
        // Keys must be unique across the whole list: a place and a saved map area can both have the number 1, so each kind gets its own prefix.
        items(pins, key = { "pin${it.id}" }) { p ->
            val d = me?.let { Geo.distanceKm(it.latitude, it.longitude, p.lat, p.lon) }
            AppCard {
                Text((if (p.home) "★ " else "") + p.name, style = MaterialTheme.typography.titleSmall)
                Text("%.4f, %.4f".format(p.lat, p.lon) + (d?.let { " · ${Geo.format(it)} from you" } ?: ""), style = MaterialTheme.typography.bodySmall)
                Row {
                    TextButton(onClick = { go(p) }) { Text("Show") }
                    TextButton(onClick = { navigate(p) }) { Text("Directions") }
                    TextButton(onClick = { saveAround(p) }) { Text("Save area") }
                    if (!p.home) TextButton(onClick = { scope.launch { pinDao.clearHome(); pinDao.markHome(p.id) } }) { Text("Set as hotel") }
                    TextButton(onClick = {
                        val order = listOf("hotel", "airport", "safe", "parking", "other")
                        scope.launch { pinDao.setKind(p.id, order[(order.indexOf(p.kind) + 1) % order.size]) }
                    }) { Text(com.travelmate.app.logic.SafePlaces.kindLabel(p.kind)) }
                    TextButton(onClick = { scope.launch { pinDao.delete(p) } }) { Text("Delete") }
                }
            }
        }

        // ---------------- saved offline areas ----------------
        item {
            val total = areas.sumOf { it.bytes }
            com.travelmate.app.ui.theme.SectionTitle("Saved map areas (${areas.size}, ${MapMath.mb(total)})")
            if (areas.isEmpty()) com.travelmate.app.ui.theme.HintText("Nothing saved yet.")
        }
        items(local, key = { "area${it.region.id}" }) { a -> AreaRow(a, scope, maps, areaStore, areaSets.firstOrNull { s -> s.name == a.name }?.places?.size ?: 0) { refresh() } }

        if (other.isNotEmpty()) {
            item {
                val freed = other.sumOf { it.bytes }
                AppCard(title = "From other countries (frees ${MapMath.mb(freed)})") {
                    com.travelmate.app.ui.theme.HintText(
                        "You are now in ${if (here.isEmpty()) "an unknown place" else LangData.countryName(here)}. " +
                            "These areas were saved elsewhere.",
                    )
                    TextButton(onClick = { scope.launch { other.forEach { runCatching { maps.delete(it) }; areaStore.delete(it.name) }; refresh() } }) {
                        Text("Delete all from other countries")
                    }
                }
            }
            items(other, key = { "area${it.region.id}" }) { a -> AreaRow(a, scope, maps, areaStore, areaSets.firstOrNull { s -> s.name == a.name }?.places?.size ?: 0) { refresh() } }
        }
        }
    }
}

@Composable
private fun AreaRow(a: SavedArea, scope: kotlinx.coroutines.CoroutineScope, maps: MapOffline, store: com.travelmate.app.nearby.AreaPlacesStore, places: Int, refresh: suspend () -> Unit) {
    AppCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(a.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    (if (a.complete) "Ready offline" else "Incomplete ${a.percent}%") + " · " + MapMath.mb(a.bytes) +
                        (if (a.country.isNotEmpty()) " · ${LangData.countryName(a.country)}" else "") +
                        (if (places > 0) " · $places places work offline" else ""),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            TextButton(onClick = { scope.launch { runCatching { maps.delete(a) }; store.delete(a.name); refresh() } }) { Text("Delete") }
        }
    }
}
