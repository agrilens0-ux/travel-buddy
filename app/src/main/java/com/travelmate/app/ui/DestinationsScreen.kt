package com.travelmate.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.travelmate.app.logic.Destinations
import com.travelmate.app.data.WishlistStore
import com.travelmate.app.logic.Destination
import com.travelmate.app.logic.DestinationMood
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

// Gold and obsidian colours, the same as ui.theme.Brand, kept here so this file stands alone.
private val Obsidian = Color(0xFF08080A)
private val Gold = Color(0xFFD8B768)
private val GoldBright = Color(0xFFFAECC8)
private val Ivory = Color(0xFFF4F2EC)
private val CardColor = Color(0xFF121217)
private val InkOnGold = Color(0xFF1A1405)
private val Display = com.travelmate.app.ui.theme.Brand.Display
private val GoldGradient = Brush.horizontalGradient(listOf(Gold, GoldBright))
private val FallbackGradient = Brush.linearGradient(listOf(Color(0xFF3A2E12), Color(0xFF1B1608), Color(0xFF0B0B0D)))

// ------------------------------------------------------------------------------------------------------ data and photos

/** Loads the bundled list once per run, off the main thread. */
internal object DestinationData {
    @Volatile private var cached: List<Destination>? = null
    suspend fun get(ctx: Context): List<Destination> {
        cached?.let { return it }
        val list = withContext(Dispatchers.IO) {
            val tags = runCatching { ctx.applicationContext.assets.open(Destinations.TAGS_ASSET).bufferedReader().use { it.readText() } }.map { Destinations.parseTags(it) }.getOrDefault(emptyMap())
            runCatching { ctx.applicationContext.assets.open(Destinations.ASSET).bufferedReader().use { it.readText() } }.map { Destinations.withTags(Destinations.parse(it), tags) }.getOrDefault(emptyList())
        }
        if (list.isNotEmpty()) cached = list
        return list
    }
}

/** The seven travel moods, loaded once per run. */
private object DestinationMoodData {
    @Volatile private var cached: List<DestinationMood>? = null
    suspend fun get(ctx: Context): List<DestinationMood> {
        cached?.let { return it }
        val list = withContext(Dispatchers.IO) {
            runCatching { ctx.applicationContext.assets.open(Destinations.MOODS_ASSET).bufferedReader().use { it.readText() } }.map { Destinations.parseMoods(it) }.getOrDefault(emptyList())
        }
        if (list.isNotEmpty()) cached = list
        return list
    }
}

/**
 * Remembers the last opened place while the app is running, so when the app opens Destinations again
 * (for example after the Trip planner) it returns to that place. Cleared by the in-screen back.
 */
object DestinationState {
    @Volatile var lastId: String? = null
}

/** The hearts, kept in the private [WishlistStore] and shown as Compose state. */
private class WishState(private val store: WishlistStore) {
    var ids by mutableStateOf(store.list())
        private set
    fun has(id: String) = id in ids
    fun toggle(id: String) { store.toggle(id); ids = store.list() }
}

@Composable
private fun rememberWish(): WishState {
    val ctx = LocalContext.current
    return remember { WishState(WishlistStore.get(ctx)) }
}

@Composable
private fun HeartButton(on: Boolean, name: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.minimumInteractiveComponentSize().size(40.dp).clip(CircleShape).background(Color(0x88000000)).clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (on) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, if (on) "Remove $name from my wishlist" else "Add $name to my wishlist", tint = if (on) Gold else Ivory, modifier = Modifier.size(22.dp))
    }
}

/** Small memory cache for the photos. Decoded smaller than the bundled file when the picture is shown small, never on the main thread. */
private object DestinationImages {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 1024 / 10).coerceIn(4_096L, 24_576L).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }

    /** Three sizes only, so the same photo is reused instead of decoded again and again. */
    fun bucket(px: Int) = if (px <= 240) 240 else if (px <= 480) 480 else 720
    private fun key(id: String, bucket: Int) = "$id@$bucket"
    fun peek(id: String, px: Int): Bitmap? = cache.get(key(id, bucket(px)))

    suspend fun load(ctx: Context, id: String, px: Int): Bitmap? {
        val b = bucket(px)
        cache.get(key(id, b))?.let { return it }
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                val path = "destinations/img/$id.webp"
                val am = ctx.applicationContext.assets
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                am.open(path).use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= b) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.RGB_565 }
                am.open(path).use { BitmapFactory.decodeStream(it, null, opts) }
            }.getOrNull()
        }
        if (bmp != null) cache.put(key(id, b), bmp)
        return bmp
    }
}

private fun currentMonth() = LocalDate.now().monthValue

/** The photo, or a gold-dark card with the Travel Buddy compass mark when there is no photo. */
@Composable
private fun DestinationPhoto(s: Destination, widthDp: Int, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val px = with(LocalDensity.current) { widthDp.dp.roundToPx() }
    val bmp by produceState<ImageBitmap?>(DestinationImages.peek(s.id, px)?.asImageBitmap(), s.id, px) {
        if (value == null) value = DestinationImages.load(ctx, s.id, px)?.asImageBitmap()
    }
    val photo = bmp
    if (photo != null) {
        Image(photo, s.name, modifier, contentScale = ContentScale.Crop)
    } else {
        Box(modifier.background(FallbackGradient), contentAlignment = Alignment.Center) {
            Image(painterResource(com.travelmate.app.R.drawable.ic_buddy_mark), null, Modifier.size(48.dp).alpha(0.6f))
        }
    }
}

// ------------------------------------------------------------------------------------------------------ small pieces

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.heightIn(min = 38.dp).clip(shape)
            .then(if (selected) Modifier.background(GoldGradient) else Modifier.background(CardColor).border(BorderStroke(1.dp, Gold.copy(alpha = 0.35f)), shape))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (selected) InkOnGold else Ivory, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, fontSize = 14.sp) }
}

@Composable
private fun GoldButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(50)).background(GoldGradient).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = InkOnGold, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
}

@Composable
private fun QuietButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier.fillMaxWidth().height(48.dp).clip(shape).border(BorderStroke(1.dp, Gold.copy(alpha = 0.5f)), shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = GoldBright, fontWeight = FontWeight.Medium, fontSize = 15.sp) }
}

/** Quiet line at the bottom of a page: a general-guide note, then the footer. */
@Composable
private fun DestinationFooter() {
    Text("A general guide. Seasons, prices and opening times change, so check before you go.", color = Ivory.copy(alpha = 0.5f), fontSize = 12.sp, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    com.travelmate.app.ui.theme.BrandFooter()
}

private val ShadeBottom = Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000), Color(0xEE000000)))

// ------------------------------------------------------------------------------------------------------ Destinations

/**
 * Destinations: places to browse and dream about. Browse, search, filter, open one for the full story.
 * [onOpenPlanner] gets the Trip planner country code (only offered when a bundled sample plan exists).
 * [initialId] opens one place straight away (used by the month guide).
 */
@Composable
fun DestinationsScreen(
    onOpenPlanner: (iso: String) -> Unit,
    initialId: String? = null,
    startThisMonth: Boolean = false,
) {
    val ctx = LocalContext.current
    val all by produceState(emptyList<Destination>()) { value = DestinationData.get(ctx) }
    val moods by produceState(emptyList<DestinationMood>()) { value = DestinationMoodData.get(ctx) }
    val wish = rememberWish()
    // The last opened place comes back when the app opens this screen again (for example after the Trip planner).
    var selectedId by rememberSaveable { mutableStateOf(initialId ?: DestinationState.lastId) }
    LaunchedEffect(initialId) { if (initialId != null) selectedId = initialId }
    LaunchedEffect(selectedId) { DestinationState.lastId = selectedId }
    val selected = selectedId?.let { id -> all.firstOrNull { it.id == id } }
    fun back() { selectedId = null; DestinationState.lastId = null }
    BackHandler(enabled = selected != null) { back() }

    Box(Modifier.fillMaxSize().background(Obsidian)) {
        if (selected != null) DestinationDetail(selected, wish, onBack = { back() }, onOpenPlanner = onOpenPlanner)
        else DestinationList(all, moods, wish, onOpen = { selectedId = it.id }, startThisMonth = startThisMonth)
    }
}

@Composable
private fun DestinationList(all: List<Destination>, moods: List<DestinationMood>, wish: WishState, onOpen: (Destination) -> Unit, startThisMonth: Boolean = false) {
    val ctx = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    val store = remember { com.travelmate.app.data.PlaceFilterStore(ctx) }
    // the last filter is remembered on the phone (not the typed search)
    var f by remember { mutableStateOf(store.load()) }
    fun setFilter(n: Destinations.PlaceFilter) { f = n; store.save(n) }
    // Home's "This month, See all" opens Places with the one "This month" chip already on
    LaunchedEffect(startThisMonth) { if (startThisMonth) setFilter(f.copy(quick = Destinations.Filter.THIS_MONTH)) }
    var showSheet by rememberSaveable { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    val month = remember { currentMonth() }
    // hearts for places that still exist, in the order they were added
    val hearted = remember(all, wish.ids) { val known = all.map { it.id }.toSet(); wish.ids.filter { it in known } }
    // a trip to Japan opens the list on Japan, not on India (only when nothing is typed and no filter is on)
    val tripCountry = remember { com.travelmate.app.data.TripStore(ctx, false).active()?.country }
    val shown = remember(all, query, f, hearted, tripCountry) {
        Destinations.browse(all, f, month, query, hearted).let { if (query.isBlank() && f.activeCount == 0) Destinations.countryFirst(it, tripCountry) else it }
    }
    val onlyWish = f.wishlistOnly
    val names = remember(all, hearted) { hearted.mapNotNull { id -> Destinations.byId(all, id)?.name } }
    Box(Modifier.fillMaxSize()) {
    // imePadding on the list only, so the list stays visible above the keyboard
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = if (hearted.isNotEmpty() && !searching) 88.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                com.travelmate.app.ui.theme.ScreenHeader("Places", "Explore places, plan & get travel ideas.")
                Text("Works offline. Photos and text are on your phone.", color = Ivory.copy(alpha = 0.55f), fontSize = 12.sp)
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth().onFocusChanged { searching = it.isFocused },
                    placeholder = { Text("Search a place or country", color = Ivory.copy(alpha = 0.5f)) },
                    leadingIcon = { Icon(Icons.Filled.Search, null, tint = Gold) },
                    shape = RoundedCornerShape(50),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Ivory, unfocusedTextColor = Ivory, cursorColor = GoldBright,
                        focusedBorderColor = Gold, unfocusedBorderColor = Gold.copy(alpha = 0.35f),
                        focusedContainerColor = CardColor, unfocusedContainerColor = CardColor,
                    ),
                )
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Destinations.Filter.values().forEach { q ->
                        val label = if (q == Destinations.Filter.THIS_MONTH) "This month" else q.label
                        Chip(label, selected = f.quick == q) { setFilter(f.copy(quick = q)) }
                    }
                    Chip(if (hearted.isEmpty()) "Wishlist" else "Wishlist (${hearted.size})", selected = onlyWish) { setFilter(f.copy(wishlistOnly = !onlyWish)) }
                    Chip(if (f.sheetCount == 0) "Filters" else "Filters (${f.sheetCount})", selected = f.sheetCount > 0) { showSheet = true }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (shown.isEmpty()) "No places" else if (f.quick == Destinations.Filter.THIS_MONTH) "${shown.size} at their best in ${Destinations.monthName(month)}" else if (shown.size == 1) "1 place matches" else "${shown.size} places match",
                        color = Ivory.copy(alpha = 0.6f), fontSize = 13.sp, modifier = Modifier.weight(1f),
                    )
                    if (f.activeCount > 0) Text("Clear filters", color = GoldBright, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { setFilter(Destinations.PlaceFilter()) }.padding(horizontal = 12.dp, vertical = 8.dp))
                }
                if (f.budget.isNotEmpty() || f.duration.isNotEmpty()) Text("Budget and duration are known only for places with a trip guide, so the others are left out.", color = Ivory.copy(alpha = 0.45f), fontSize = 12.sp)
            }
        }
        if (shown.isEmpty()) {
            item {
                Text(
                    if (all.isEmpty()) "Loading the places..."
                    else if (onlyWish && hearted.isEmpty()) "Your wishlist is empty. Tap the heart on any place to save it here, then share the list."
                    else if (onlyWish) "None of your hearted places match these filters. Try clearing some filters."
                    else "No place matches that. Try a shorter word, or clear the filters.",
                    color = Ivory.copy(alpha = 0.7f), modifier = Modifier.padding(vertical = 24.dp),
                )
            }
        }
        items(shown, key = { it.id }) { s -> DestinationCard(s, hearted = wish.has(s.id), onHeart = { wish.toggle(s.id) }, onClick = { onOpen(s) }) }
        item { Spacer(Modifier.height(8.dp)); DestinationFooter() }
    }
    if (showSheet) FilterSheet(all, moods, f, query, hearted, month, onChange = { setFilter(it) }, onClose = { showSheet = false })
    if (hearted.isNotEmpty() && !searching) {
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Obsidian))).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp)) {
            GoldButton("Share my wishlist (${names.size})", onClick = {
                val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, Destinations.wishlistShareText(names)) }
                ctx.startActivity(Intent.createChooser(send, "Share my wishlist").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            })
        }
    }
    }
}

private fun <T> Set<T>.flip(x: T): Set<T> = if (x in this) this - x else this + x

/** The Filters sheet: Travel type, Budget, Duration, Experience, Season, Destination (region, country) and Mood. Changes apply at once and the button shows how many places match. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(
    all: List<Destination>, moods: List<DestinationMood>, f: Destinations.PlaceFilter, query: String, hearted: List<String>, nowMonth: Int,
    onChange: (Destinations.PlaceFilter) -> Unit, onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val count = remember(all, f, query, hearted) { Destinations.browse(all, f, nowMonth, query, hearted).size }
    val countries = remember(all) { Destinations.countries(all) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheetState, containerColor = Obsidian, contentColor = Ivory) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Filters", color = Ivory, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 24.sp, modifier = Modifier.weight(1f))
                if (f.sheetCount > 0) Text("Clear filters", color = GoldBright, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onChange(f.copy(area = "", countries = emptySet(), travel = emptySet(), budget = emptySet(), duration = emptySet(), experience = emptySet(), month = 0, moods = emptySet())) }.padding(horizontal = 12.dp, vertical = 8.dp))
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                @Composable fun Group(title: String, note: String? = null, content: @Composable () -> Unit) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(title, color = Gold, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        if (note != null) Text(note, color = Ivory.copy(alpha = 0.5f), fontSize = 12.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
                    }
                }
                Group("Travel type") { Destinations.TravelType.values().forEach { t -> Chip(t.label, t in f.travel) { onChange(f.copy(travel = f.travel.flip(t))) } } }
                Group("Budget", "Only places with a trip guide have a budget band.") { Destinations.BudgetBand.values().forEach { t -> Chip(t.label, t in f.budget) { onChange(f.copy(budget = f.budget.flip(t))) } } }
                Group("Duration", "Only places with a trip guide have a suggested stay.") { Destinations.Stay.values().forEach { t -> Chip(t.label, t in f.duration) { onChange(f.copy(duration = f.duration.flip(t))) } } }
                Group("Experience") { Destinations.Experience.values().forEach { t -> Chip(t.label, t in f.experience) { onChange(f.copy(experience = f.experience.flip(t))) } } }
                Group("Season (best month)") { for (m in 1..12) Chip(Destinations.shortMonth(m), f.month == m) { onChange(f.copy(month = if (f.month == m) 0 else m)) } }
                Group("Region") { Destinations.CONTINENTS.forEach { c -> Chip(c, f.area == c) { onChange(f.copy(area = if (f.area == c) "" else c)) } } }
                if (moods.isNotEmpty()) Group("Mood") { moods.forEach { m -> Chip(m.label, m.id in f.moods) { onChange(f.copy(moods = f.moods.flip(m.id))) } } }
                Group("Country") { countries.forEach { (code, name) -> Chip(name, code in f.countries) { onChange(f.copy(countries = f.countries.flip(code))) } } }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Visa", color = Gold, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Visa rules change often and depend on your passport, so the app shows none. Check the official embassy site of the country.", color = Ivory.copy(alpha = 0.6f), fontSize = 13.sp)
                    Text(Destinations.VISA_NOTE, color = GoldBright, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { openVisaSearch(ctx, "") }.padding(vertical = 8.dp))
                }
                Spacer(Modifier.height(4.dp))
            }
            GoldButton(if (count == 1) "Show 1 place" else "Show $count places", onClick = onClose, modifier = Modifier.padding(top = 8.dp, bottom = 16.dp))
        }
    }
}

/** Opens a web search for the official embassy visa page. No visa facts are stored in the app. */
private fun openVisaSearch(ctx: Context, country: String) {
    val q = (if (country.isBlank()) "" else "$country ") + "embassy visa requirements official"
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://duckduckgo.com/?q=" + android.net.Uri.encode(q))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
private fun DestinationCard(s: Destination, hearted: Boolean, onHeart: () -> Unit, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(Modifier.fillMaxWidth().height(200.dp).clip(shape).border(BorderStroke(1.dp, Gold.copy(alpha = 0.25f)), shape).clickable(onClick = onClick)) {
        DestinationPhoto(s, widthDp = 360, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(ShadeBottom))
        HeartButton(hearted, s.name, onHeart, Modifier.align(Alignment.TopEnd).padding(10.dp))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(s.name, color = Ivory, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 24.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.tagline, color = Ivory.copy(alpha = 0.85f), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.country, color = GoldBright, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                if (s.months.isNotEmpty()) Text("Best: ${Destinations.bestLabel(s)}", color = Ivory.copy(alpha = 0.75f), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun DestinationDetail(s: Destination, wish: WishState, onBack: () -> Unit, onOpenPlanner: (String) -> Unit) {
    val ctx = LocalContext.current
    val month = remember { currentMonth() }
    val iso = Destinations.plannerIso(s)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(280.dp)) {
            DestinationPhoto(s, widthDp = 720, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(ShadeBottom))
            IconButton(onClick = onBack, modifier = Modifier.padding(8.dp).clip(CircleShape).background(Color(0x88000000))) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Ivory)
            }
            HeartButton(wish.has(s.id), s.name, { wish.toggle(s.id) }, Modifier.align(Alignment.TopEnd).padding(12.dp))
            Column(Modifier.align(Alignment.BottomStart).padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(s.name, color = Ivory, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 36.sp)
                Text(listOf(s.city, s.country).filter { it.isNotBlank() && it != s.name }.joinToString(", ").ifEmpty { s.country }, color = GoldBright, fontSize = 14.sp)
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (s.tagline.isNotBlank()) Text(s.tagline, color = Ivory, fontFamily = Display, fontSize = 19.sp, lineHeight = 26.sp)
            val allMoods by produceState(emptyList<DestinationMood>()) { value = DestinationMoodData.get(ctx) }
            val moodLabels = s.moods.mapNotNull { id -> allMoods.firstOrNull { it.id == id }?.label }
            if (moodLabels.isNotEmpty()) Text(moodLabels.joinToString("  |  "), color = Gold, fontSize = 13.sp)
            Text(s.longDescription.ifBlank { s.description }, color = Ivory.copy(alpha = 0.85f), fontSize = 15.sp, lineHeight = 22.sp)

            SummaryStrip(s)
            GuideSections(s, month)

            if (iso != null) {
                GoldButton(if (s.guide.itinerary.isEmpty()) "See a sample itinerary" else "Open the Trip planner for ${s.country}", onClick = { onOpenPlanner(iso) })
            }
            // Flights and hotels page, opened with this place filled in (links only, nothing is looked up here)
            val cmp by produceState<com.travelmate.app.logic.compare.PlaceLink?>(null) {
                value = withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { com.travelmate.app.data.CompareStore.data(ctx).place(s.id) }.getOrNull() }
            }
            cmp?.let { p ->
                QuietButton("Hotels in ${p.hotelText}", onClick = { CompareBus.pending = CompareRequest.HotelsInPlace(s.id, s.name) })
                if (p.iata.isNotBlank()) QuietButton("Flights to ${p.hotelText}", onClick = { CompareBus.pending = CompareRequest.FlightsToPlace(s.id, s.name) })
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).clickable {
                    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, Destinations.shareText(s)) }
                    ctx.startActivity(Intent.createChooser(send, "Share ${s.name}").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Share, null, tint = Gold, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                Text("Share", color = GoldBright, fontSize = 15.sp)
            }
            DestinationFooter()
        }
    }
}

/** Three facts in one strip: Duration, Best season, Budget. A fact with no data is left out. */
@Composable
private fun SummaryStrip(s: Destination) {
    val cells = listOf(
        "Duration" to Destinations.stayLabel(s.guide.bestDays),
        "Best season" to Destinations.bestLabel(s),
        "Budget" to Destinations.budgetLabel(Destinations.budgetBands(s.guide.budget)),
    ).filter { it.second.isNotBlank() }
    if (cells.isEmpty()) return
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardColor).padding(vertical = 14.dp, horizontal = 8.dp)) {
        cells.forEach { (label, value) ->
            Column(Modifier.weight(1f).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, color = Ivory.copy(alpha = 0.55f), fontSize = 12.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text(value, color = GoldBright, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 19.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

/** One section that opens with a single tap and is closed when the page opens. Nothing is remembered. */
@Composable
private fun ExpandSection(title: String, content: @Composable () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(CardColor)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Gold, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, if (open) "Close $title" else "Open $title", tint = Gold)
        }
        if (open) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

/**
 * The trip guide as expandable sections. Only sections that have data are shown; nothing is written for the rest
 * (no data yet for: Best areas to stay, Safety and travel advice, Shopping and local markets).
 */
@Composable
private fun GuideSections(s: Destination, month: Int) {
    val g = s.guide
    @Composable fun Bullets(items: List<String>) {
        items.forEach { Text("•  $it", color = Ivory.copy(alpha = 0.85f), fontSize = 14.sp, lineHeight = 20.sp) }
    }
    @Composable fun Plain(text: String) = Text(text, color = Ivory.copy(alpha = 0.85f), fontSize = 14.sp, lineHeight = 20.sp)
    if (g.highlights.isNotEmpty()) ExpandSection("Top attractions") { Bullets(g.highlights) }
    if (g.itinerary.isNotEmpty() || g.routes.isNotEmpty()) ExpandSection("Day-by-day itinerary") {
        g.itinerary.forEachIndexed { i, d ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Day ${i + 1}" + if (d.title.isNotBlank()) ": ${d.title}" else "", color = GoldBright, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Plain(d.text)
            }
        }
        if (g.routes.isNotEmpty()) {
            Text("Classic routes and tours", color = GoldBright, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Bullets(g.routes)
        }
    }
    if (g.budget.isNotBlank()) ExpandSection("Estimated trip expenses") {
        Text("Estimate", color = Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Plain(g.budget)
        Text("A general band, not a price quote. No exact prices are shown.", color = Ivory.copy(alpha = 0.45f), fontSize = 12.sp)
    }
    if (g.gettingAround.isNotBlank()) ExpandSection("Transport and getting around") { Plain(g.gettingAround) }
    if (g.food.isNotEmpty()) ExpandSection("Local food and restaurants") { Bullets(g.food) }
    if (g.bookAhead.isNotEmpty()) ExpandSection("Tickets and advance bookings") { Bullets(g.bookAhead) }
    ExpandSection("Weather and best time to visit") {
        listOf(1..6, 7..12).forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (m in r) MonthBox(m, good = m in s.months, now = m == month, modifier = Modifier.weight(1f))
            }
        }
        if (s.bestSeason.isNotBlank()) Text(s.bestSeason, color = Ivory.copy(alpha = 0.7f), fontSize = 13.sp)
        Text("Gold months are the best ones. The ring marks this month.", color = Ivory.copy(alpha = 0.45f), fontSize = 12.sp)
    }
    val ctx = LocalContext.current
    Text(Destinations.VISA_NOTE, color = GoldBright, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { openVisaSearch(ctx, s.country) }.padding(vertical = 8.dp))
    if (s.photoCredit.isNotBlank()) Text("Photo: ${s.photoCredit}", color = Ivory.copy(alpha = 0.4f), fontSize = 11.sp)
}

@Composable
private fun MonthBox(m: Int, good: Boolean, now: Boolean, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier.height(40.dp).clip(shape)
            .then(if (good) Modifier.background(GoldGradient) else Modifier.background(Color(0xFF1F1F25)))
            .then(if (now) Modifier.border(BorderStroke(2.dp, Ivory), shape) else Modifier),
        contentAlignment = Alignment.Center,
    ) { Text(Destinations.shortMonth(m), color = if (good) InkOnGold else Ivory.copy(alpha = 0.55f), fontSize = 13.sp, fontWeight = if (good) FontWeight.Bold else FontWeight.Normal) }
}

// ------------------------------------------------------------------------------------------------------ seasonal guide

/** Where to go in each month. Tapping a place calls [onOpenDestination] with its id. */
@Composable
fun BestPlacesByMonthScreen(onOpenDestination: (id: String) -> Unit) {
    val ctx = LocalContext.current
    val all by produceState(emptyList<Destination>()) { value = DestinationData.get(ctx) }
    val now = remember { currentMonth() }
    var month by rememberSaveable { mutableStateOf(now) }
    val wish = rememberWish()
    val here = remember(all, month) { Destinations.bestIn(all, month) }
    val india = here.filter { it.isIndia }
    val abroad = here.filter { !it.isIndia }
    val chipsScroll = rememberScrollState()
    val chipStepPx = with(LocalDensity.current) { 100.dp.toPx() }
    LaunchedEffect(Unit) { chipsScroll.scrollTo(((now - 2).coerceAtLeast(0) * chipStepPx).toInt()) }

    Box(Modifier.fillMaxSize().background(Obsidian)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    com.travelmate.app.ui.theme.ScreenHeader("Where to go", "Pick a month to see the best places.")
                    Row(Modifier.fillMaxWidth().horizontalScroll(chipsScroll), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (m in 1..12) Chip(Destinations.monthName(m), selected = m == month) { month = m }
                    }
                    Text("Where to go in ${Destinations.monthName(month)}", color = Ivory, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                    Text(Destinations.monthNote(month), color = Ivory.copy(alpha = 0.7f), fontSize = 14.sp)
                    Text(if (here.isEmpty()) "No places listed for this month." else if (here.size == 1) "1 place is at its best." else "${here.size} places are at their best.", color = Gold, fontSize = 13.sp)
                }
            }
            if (india.isNotEmpty()) {
                item(key = "h-india") { Text("India", color = Gold, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(top = 6.dp)) }
                items(india, key = { "i-" + it.id }) { s -> SmallPlaceCard(s, wish.has(s.id), { wish.toggle(s.id) }) { onOpenDestination(s.id) } }
            }
            // International places grouped by area of the world, so a long month stays easy to scan
            Destinations.CONTINENTS.forEach { area ->
                val inArea = abroad.filter { Destinations.continent(it.countryCode) == area }
                if (inArea.isNotEmpty()) {
                    item(key = "h-$area") { Text(area, color = Gold, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(top = 6.dp)) }
                    items(inArea, key = { "w-" + it.id }) { s -> SmallPlaceCard(s, wish.has(s.id), { wish.toggle(s.id) }) { onOpenDestination(s.id) } }
                }
            }
            item { Spacer(Modifier.height(8.dp)); DestinationFooter() }
        }
    }
}

@Composable
private fun SmallPlaceCard(s: Destination, hearted: Boolean, onHeart: () -> Unit, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(CardColor).border(BorderStroke(1.dp, Gold.copy(alpha = 0.2f)), shape).clickable(onClick = onClick).padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        DestinationPhoto(s, widthDp = 88, modifier = Modifier.size(width = 88.dp, height = 68.dp).clip(RoundedCornerShape(12.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(s.name, color = Ivory, fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.country, color = GoldBright, fontSize = 12.sp, maxLines = 1)
            Text("Best: ${Destinations.bestLabel(s)}", color = Ivory.copy(alpha = 0.65f), fontSize = 12.sp, maxLines = 1)
        }
        HeartButton(hearted, s.name, onHeart)
    }
}
