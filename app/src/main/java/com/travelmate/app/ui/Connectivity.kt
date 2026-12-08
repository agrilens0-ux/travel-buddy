package com.travelmate.app.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** What kind of connection the phone has right now. */
object Net {
    private fun caps(ctx: Context): NetworkCapabilities? {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        return cm.getNetworkCapabilities(cm.activeNetwork)
    }

    /** True when the phone can really reach the internet (not just connected to a Wi-Fi with no internet). */
    fun online(ctx: Context): Boolean =
        caps(ctx)?.let { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && it.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) } ?: false

    /** True on Wi-Fi or any connection that is not billed by the megabyte. */
    fun unmetered(ctx: Context): Boolean = caps(ctx)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ?: false
}

/** A value that follows the phone's connection, so screens can switch between online and offline behaviour. */
@Composable
fun rememberOnline(): State<Boolean> {
    val ctx = LocalContext.current
    val state = remember { mutableStateOf(Net.online(ctx)) }
    DisposableEffect(Unit) {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { state.value = Net.online(ctx) }
            override fun onLost(network: Network) { state.value = false }          // the default network is gone: activeNetwork can still name it for a moment, so do not ask it
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { state.value = Net.online(ctx) }
        }
        runCatching { cm.registerDefaultNetworkCallback(cb) }
        onDispose { runCatching { cm.unregisterNetworkCallback(cb) } }
    }
    return state
}
