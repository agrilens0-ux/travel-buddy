package com.travelmate.app.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Which look the app wears: Dark (the default), Light, or whatever the phone is set to. A setting only; holds no personal data. */
object ThemePrefs {
    enum class Look { DARK, LIGHT, SYSTEM }
    private const val FILE = "tm_look"
    private const val KEY = "look"

    /** Compose state, so changing it in Settings redraws the whole app at once. */
    var current by mutableStateOf(Look.DARK)
        private set

    fun parse(name: String?): Look = Look.values().firstOrNull { it.name == name } ?: Look.DARK
    fun isDark(look: Look, systemDark: Boolean): Boolean = when (look) { Look.DARK -> true; Look.LIGHT -> false; Look.SYSTEM -> systemDark }

    fun load(ctx: Context) { current = parse(ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null)) }
    fun set(ctx: Context, look: Look) { ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, look.name).apply(); current = look }
}
