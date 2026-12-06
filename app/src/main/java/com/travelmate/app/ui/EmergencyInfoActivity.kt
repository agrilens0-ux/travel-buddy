package com.travelmate.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.travelmate.app.BuildConfig
import com.travelmate.app.MainActivity
import com.travelmate.app.data.KitStore
import com.travelmate.app.logic.EmergencyKit
import com.travelmate.app.ui.theme.TravelTheme

/**
 * The emergency card that opens from the lock screen with no PIN. It can be opened only from the notification the traveller switched on
 * (not exported), reads ONLY the small copy in [KitStore.card] (the fields the traveller ticked) and never the database, and has one other
 * button, "Open Travel Buddy", which goes to the normal app and its lock. Screenshots are blocked in installed versions.
 */
class EmergencyInfoActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)          // also set in the manifest, which is what the lock screen checks before it starts us
        if (!BuildConfig.DEBUG) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        val store = KitStore(this)
        // switched off meanwhile (or erased): show only the generic text, never old data
        val lines = if (store.cardOn) store.card() else emptyList()
        setContent {
            TravelTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(EmergencyKit.GENERIC_TITLE, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                        if (lines.isEmpty()) Text(EmergencyKit.GENERIC_TEXT, style = MaterialTheme.typography.titleMedium)
                        else lines.forEach { (k, v) ->
                            Text(k, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(v, style = MaterialTheme.typography.headlineSmall)
                        }
                        Text("This is the owner's own card. It is shown without unlocking the phone.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(onClick = { finish() }, Modifier.fillMaxWidth()) { Text("Close") }
                        OutlinedButton(onClick = { startActivity(Intent(this@EmergencyInfoActivity, MainActivity::class.java)); finish() }, Modifier.fillMaxWidth()) { Text("Open Travel Buddy (needs the PIN)") }
                    }
                }
            }
        }
    }
}
