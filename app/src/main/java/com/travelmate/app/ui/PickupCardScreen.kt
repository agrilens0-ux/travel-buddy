package com.travelmate.app.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.travelmate.app.logic.PickupCard

private fun Context.findActivity(): android.app.Activity? {
    var c: Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is android.app.Activity) return c
        c = c.baseContext
    }
    return null
}

/** The Pickup name card: a big card to hold up at the airport. Keeps the screen on and bright while open, then puts things back. */
@Composable
fun PickupCardScreen(guestName: String?) {
    val ctx = LocalContext.current
    var guest by rememberSaveable { mutableStateOf(guestName.orEmpty()) }
    var editing by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val window = ctx.findActivity()?.window
        val oldBrightness = window?.attributes?.screenBrightness ?: -1f
        window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window?.attributes = window?.attributes?.also { it.screenBrightness = 1f }
        onDispose {
            window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window?.attributes = window?.attributes?.also { it.screenBrightness = oldBrightness }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF053F3C)).padding(12.dp)) {
        val landscape = maxWidth > maxHeight
        val nameSp = (PickupCard.nameSizeSp(guest) * (if (landscape) 0.6f else 1f)).toInt()
        val card: @Composable (Modifier) -> Unit = { m ->
            Column(
                m.clip(RoundedCornerShape(28.dp)).background(Color.White).padding(16.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    PickupCard.title(guest), color = Color(0xFF053F3C), fontWeight = FontWeight.Bold,
                    fontSize = nameSp.sp, lineHeight = (nameSp * 1.1f).sp, textAlign = TextAlign.Center,
                    maxLines = 3, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val controls: @Composable (Modifier) -> Unit = { m ->
            Column(m, verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (editing) OutlinedTextField(guest, { guest = it }, label = { Text("Name on the card") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (editing) Button(onClick = { editing = false }) { Text("Done") } else OutlinedButton(onClick = { editing = true }) { Text("Edit name") }
                Text("Screen stays on and bright while this card is open.", color = Color(0xCCFFFFFF), fontSize = 11.sp)
            }
        }
        if (landscape) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                card(Modifier.weight(1.6f).fillMaxSize())
                controls(Modifier.weight(1f))
            }
        } else {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                card(Modifier.weight(1f).fillMaxWidth())
                controls(Modifier.fillMaxWidth())
            }
        }
    }
}
