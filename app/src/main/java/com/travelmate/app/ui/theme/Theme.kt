package com.travelmate.app.ui.theme

import androidx.compose.runtime.remember
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The Travel Buddy palette: obsidian black, champagne gold, ivory text. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
object Brand {
    val Obsidian = Color(0xFF08080A)
    val Gold = Color(0xFFD8B768)
    val GoldDeep = Color(0xFFC59F37)
    val GoldBright = Color(0xFFFAECC8)
    val Ivory = Color(0xFFF4F2EC)
    val Card = Color(0xFF121217)
    /** Emergency red for the call buttons: white text on it is 5.0:1. Used only for emergencies. */
    val Emergency = Color(0xFFD92D20)
    /** Hero panels: a warm dark bronze fading to obsidian. */
    val HeroGradient: List<Color> get() = listOf(Color(0xFF3A2F14), Color(0xFF1B160C), Color(0xFF0B0B0E))
    /** Gold surfaces (the main button, the AI card). */
    val GoldGradient: List<Color> get() = listOf(Color(0xFFE8CC88), Color(0xFFD8B768), Color(0xFFB88A2E))
    /** Serif display face for headings (Cormorant Garamond). */
    val Display: androidx.compose.ui.text.font.FontFamily get() = androidx.compose.ui.text.font.FontFamily(
        androidx.compose.ui.text.font.Font(com.travelmate.app.R.font.cormorant_garamond, FontWeight.Medium,
            variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(androidx.compose.ui.text.font.FontVariation.weight(500))),
        androidx.compose.ui.text.font.Font(com.travelmate.app.R.font.cormorant_garamond, FontWeight.SemiBold,
            variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(androidx.compose.ui.text.font.FontVariation.weight(600))),
        androidx.compose.ui.text.font.Font(com.travelmate.app.R.font.cormorant_garamond, FontWeight.Bold,
            variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(androidx.compose.ui.text.font.FontVariation.weight(700))),
    )
}

private val BrandColors = darkColorScheme(
    primary = Brand.Gold, onPrimary = Color(0xFF1A1405),
    primaryContainer = Color(0xFF3A2F12), onPrimaryContainer = Brand.GoldBright,
    secondary = Color(0xFFC9B27A), onSecondary = Color(0xFF1A1405),
    secondaryContainer = Color(0xFF26211A), onSecondaryContainer = Color(0xFFEFE6D0),
    tertiary = Color(0xFFE6C77A), onTertiary = Color(0xFF1A1405),
    background = Brand.Obsidian, onBackground = Brand.Ivory,
    surface = Brand.Card, onSurface = Brand.Ivory,
    surfaceVariant = Color(0xFF1D1D25), onSurfaceVariant = Color(0xFFC9C3B3),
    surfaceContainer = Color(0xFF16161C), surfaceContainerHigh = Color(0xFF1D1D25),
    error = Color(0xFFFF8A80), onError = Color(0xFF2B0A07), outline = Color(0xFF8C846A), outlineVariant = Color(0xFF34312A),
)

/**
 * The light look (warm white, ink text, deep brass instead of bright gold, which would be too faint on white).
 * Step 1 of the light-theme plan: defined and tested, but the app still starts in the dark look until every screen is converted.
 */
internal val LightBrandColors = lightColorScheme(
    primary = Color(0xFF8A6410), onPrimary = Color.White,
    primaryContainer = Color(0xFFF3E7C6), onPrimaryContainer = Color(0xFF3B2B05),
    secondary = Color(0xFF6B5A2E), onSecondary = Color.White,
    secondaryContainer = Color(0xFFEFE8D6), onSecondaryContainer = Color(0xFF2C2410),
    tertiary = Color(0xFF7A5C00), onTertiary = Color.White,
    background = Color(0xFFFAFAF7), onBackground = Color(0xFF14161A),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF14161A),
    surfaceVariant = Color(0xFFEFEEE8), onSurfaceVariant = Color(0xFF4F545C),
    surfaceContainer = Color(0xFFF4F3EE), surfaceContainerHigh = Color(0xFFEFEEE8),
    error = Color(0xFFB3261E), onError = Color.White, outline = Color(0xFF7A7566), outlineVariant = Color(0xFFD6D2C4),
)


/** The few brand colours that must flip between the dark and the light look (accent text, ink, page). */
class BrandPalette(val gold: Color, val goldBright: Color, val ivory: Color, val obsidian: Color, val onGold: Color)
internal val DarkPalette = BrandPalette(Brand.Gold, Brand.GoldBright, Brand.Ivory, Brand.Obsidian, Color(0xFF1A1405))
internal val LightPalette = BrandPalette(Color(0xFF8A6410), Color(0xFF5E4408), Color(0xFF14161A), Color(0xFFFAFAF7), Color.White)
val LocalBrand = androidx.compose.runtime.staticCompositionLocalOf { DarkPalette }

/** Use these (not `Brand.Gold` and friends) for anything drawn on a page or card, so it follows the dark or light look. */
object BrandNow {
    /** Ink for text and icons drawn on a flat theme-gold surface (dark ink on bright gold, white on deep brass). */
    val onGold: Color @Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalBrand.current.onGold
    val gold: Color @Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalBrand.current.gold
    val goldBright: Color @Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalBrand.current.goldBright
    val ivory: Color @Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalBrand.current.ivory
    val obsidian: Color @Composable @androidx.compose.runtime.ReadOnlyComposable get() = LocalBrand.current.obsidian
}


/** Re-themes what is inside to the dark look: for panels that are always dark (the bronze hero cards), also in the light look. */
@Composable
fun DarkScope(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = BrandColors, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalBrand provides DarkPalette,
            androidx.compose.material3.LocalContentColor provides BrandColors.onSurface,
            content = content,
        )
    }
}

/** The dark scheme, exposed for tests. */
internal val DarkBrandColors get() = BrandColors

private fun appTypography(): Typography {
    val d = Brand.Display
    return Typography(
        headlineMedium = TextStyleDefaults.big(32).copy(fontFamily = d),
        headlineSmall = TextStyleDefaults.big(26).copy(fontFamily = d),
        titleLarge = TextStyleDefaults.big(22).copy(fontFamily = d),
        titleMedium = TextStyleDefaults.mid(17),
        titleSmall = TextStyleDefaults.mid(15),
    )
}

private object TextStyleDefaults {
    fun big(size: Int) = androidx.compose.ui.text.TextStyle(fontSize = size.sp, lineHeight = (size + 6).sp, fontWeight = FontWeight.Bold)
    fun mid(size: Int) = androidx.compose.ui.text.TextStyle(fontSize = size.sp, lineHeight = (size + 5).sp, fontWeight = FontWeight.SemiBold)
}

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

/** The dark gold look by default. `dark = false` gives the light look (not offered to users yet; see docs/design). */
@Composable
fun TravelTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) BrandColors else LightBrandColors,
        typography = remember { appTypography() },
        shapes = AppShapes,
        content = { androidx.compose.runtime.CompositionLocalProvider(LocalBrand provides (if (dark) DarkPalette else LightPalette), content = content) },
    )
}

/** The small compass symbol and "Made with love from India", shown at the bottom of the main pages. */
@Composable
fun BrandFooter(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(com.travelmate.app.R.drawable.ic_buddy_mark), null, Modifier.size(34.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Made with", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Favorite, null, tint = Color(0xFFE5484D), modifier = Modifier.size(14.dp))
            Text("from India", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A rounded card with a title, used for every block of content so screens feel consistent. */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    accent: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        border = androidx.compose.foundation.BorderStroke(1.dp, Brand.Gold.copy(alpha = 0.16f)),
        colors = CardDefaults.cardColors(containerColor = accent ?: MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.padding(Space.Card), verticalArrangement = Arrangement.spacedBy(Space.S)) {
            if (title != null) Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

/**
 * The header at the top of every page: the same teal gradient as the Home dashboard, a round icon, the page title and one line saying
 * what the page is for. Putting this first on each screen is what makes all the tabs look like one app.
 */
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val brush = androidx.compose.ui.graphics.Brush.linearGradient(
        Brand.HeroGradient,
        start = androidx.compose.ui.geometry.Offset(0f, 0f), end = androidx.compose.ui.geometry.Offset(900f, 320f),
    )
    Row(
        modifier.fillMaxWidth().padding(bottom = Space.Xs).semantics(mergeDescendants = true) { heading() }
            .clip(MaterialTheme.shapes.large).background(brush).androidx_border().padding(horizontal = Space.L, vertical = Space.M),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.M),
    ) {
        if (icon != null) androidx.compose.material3.Surface(shape = androidx.compose.foundation.shape.CircleShape, color = Color(0x33FFFFFF)) {
            androidx.compose.material3.Icon(icon, null, tint = Color.White, modifier = Modifier.padding(Space.S).size(24.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White)
            // with very large text the one-line purpose is dropped so the page content stays above the fold
            if (subtitle != null && androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.3f) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color(0xCCFFFFFF))
        }
        trailing?.invoke()
    }
}

/** A heading between cards ("Countries", "History"), the same on every page. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground, modifier = modifier.padding(top = Space.Xs).semantics { heading() })
}

/** A short note in a quiet colour, for empty lists and hints. */
@Composable
fun HintText(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primaryContainer, onColor: Color = MaterialTheme.colorScheme.onPrimaryContainer) {
    Row(
        modifier.then(Modifier.padding(0.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Surface(shape = RoundedCornerShape(50), color = color) {
            Text(text, Modifier.padding(horizontal = 12.dp, vertical = 5.dp), color = onColor, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** A thin champagne-gold hairline on cards and panels. */
@Composable
internal fun Modifier.androidx_border(): Modifier = this.then(Modifier.border(1.dp, Brand.Gold.copy(alpha = 0.35f), MaterialTheme.shapes.large))
