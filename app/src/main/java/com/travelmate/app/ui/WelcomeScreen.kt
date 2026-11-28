package com.travelmate.app.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.travelmate.app.data.AppDb
import com.travelmate.app.group.GroupRepo
import kotlinx.coroutines.launch

/** Remembers that the welcome page was answered or skipped, so it never nags. Kept apart from the encrypted data on purpose: it holds no personal detail. */
object Welcome {
    private const val PREFS = "tm_welcome"
    fun done(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("done", false)
    fun markDone(ctx: Context) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("done", true).apply() }

    /** The first word of a name, for "Good morning, Ninad". */
    fun firstName(full: String?): String = full?.trim()?.split(Regex("\\s+"))?.firstOrNull().orEmpty()
}

private val HeroBrush get() = Brush.linearGradient(
    com.travelmate.app.ui.theme.Brand.HeroGradient,
    start = Offset(0f, 0f), end = Offset(900f, 1400f),
)

/**
 * The first page a new user sees. A teal hero with the logo and three reasons to trust the app, and the form on a card that floats over it.
 * Name is enough to continue; phone and email are optional. "Skip for now" is always possible.
 */
@Composable
fun WelcomeScreen(db: AppDb, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember(db) { GroupRepo(db) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).verticalScroll(rememberScrollState()).imePadding()) {
        // ---- hero ----
        Box(Modifier.fillMaxWidth().background(HeroBrush)) {
            Canvas(Modifier.matchParentSize()) {
                drawCircle(Color(0x14FFFFFF), radius = size.width * 0.55f, center = Offset(size.width * 0.95f, size.height * 0.05f))
                drawCircle(Color(0x0DFFFFFF), radius = size.width * 0.40f, center = Offset(size.width * 0.05f, size.height * 0.95f))
            }
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 56.dp, bottom = 72.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(com.travelmate.app.R.drawable.ic_buddy_mark), null, Modifier.size(84.dp))
                Text("Welcome to Travel Buddy", color = com.travelmate.app.ui.theme.Brand.Ivory, fontFamily = com.travelmate.app.ui.theme.Brand.Display, fontSize = 36.sp, fontWeight = FontWeight.Bold, lineHeight = 40.sp)
                Text("Your travel helper that works with no signal.", color = Color(0xCCF4F2EC), fontSize = 15.sp)
                Spacer(Modifier.height(4.dp))
                Perk(Icons.Filled.WifiOff, "Works offline", "Maps, phrases and your papers, with no internet")
                Perk(Icons.Filled.Translate, "Talk to anyone", "Speak, scan menus and signs, and translate")
                Perk(Icons.Filled.Lock, "Private by design", "Everything stays on this phone, encrypted")
                Perk(Icons.Filled.Groups, "Travel together", "Share expenses with friends, no server")
            }
        }
        // ---- form card floating over the hero ----
        Card(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).offset(y = (-40).dp),
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Let's get you set up", style = MaterialTheme.typography.titleLarge)
                Text("Just your name to start. It takes five seconds.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(name, { name = it }, label = { Text("Your name") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(phone, { phone = it }, label = { Text("Phone (optional)") }, singleLine = true, shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(email, { email = it }, label = { Text("Email (optional)") }, singleLine = true, shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
                if (msg.isNotEmpty()) Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                Button(
                    modifier = Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(27.dp)).background(Brush.horizontalGradient(com.travelmate.app.ui.theme.Brand.GoldGradient)),
                    shape = RoundedCornerShape(27.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Color(0xFF1A1405)),
                    onClick = {
                        scope.launch {
                            try { repo.saveProfile(name, phone, email); Welcome.markDone(ctx); onDone() }
                            catch (e: Exception) { msg = e.message ?: "Could not save. Please try again." }
                        }
                    },
                ) { Text("Continue", fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
                TextButton(modifier = Modifier.fillMaxWidth(), onClick = { Welcome.markDone(ctx); onDone() }) { Text("Skip for now") }
                Text(
                    "Saved on this phone only, in the encrypted database. A travel group sees them only if you join one, and you choose what it sees. You can change them later from your name on Home.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        com.travelmate.app.ui.theme.BrandFooter(Modifier.offset(y = (-24).dp))
    }
}

@Composable
private fun Perk(icon: ImageVector, title: String, line: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0x26D8B768)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = com.travelmate.app.ui.theme.Brand.Gold, modifier = Modifier.size(22.dp))
        }
        Column {
            Text(title, color = com.travelmate.app.ui.theme.Brand.Ivory, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(line, color = Color(0xCCFFFFFF), fontSize = 13.sp)
        }
    }
}

