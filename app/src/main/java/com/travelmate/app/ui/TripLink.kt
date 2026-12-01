package com.travelmate.app.ui

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.travelmate.app.logic.TripFile

/**
 * Trips that arrive from outside the app: a `travelbuddy://trip?code=...` link, or a shared trip file opened with Travel Buddy.
 * The text is only read and imported into the app (Plan, hotel place, contacts). Nothing is sent anywhere.
 */
object TripLink {
    /** Trip text waiting to be imported. */
    var pending by mutableStateOf<String?>(null)

    /** The plain-English result of an import, shown once in a dialog. */
    var note by mutableStateOf<String?>(null)

    /** A shared trip file is read only when it was opened with VIEW and comes as a content:// address. */
    internal fun acceptsFileSource(scheme: String?, action: String?): Boolean = scheme == "content" && action == "android.intent.action.VIEW"

    /** Picks trip text out of an intent, if there is any. Never throws. */
    fun take(ctx: Context, intent: Intent?) {
        runCatching {
            val uri = intent?.data ?: return
            when (uri.scheme) {
                "travelbuddy" -> {
                    if (uri.host != "trip") return
                    val code = uri.getQueryParameter("code")?.trim().orEmpty()
                    if (code.isNotEmpty() && code.length <= TripFile.MAX_PACKAGE_CHARS) pending = code
                }
                // only content:// (what the manifest accepts): a file:// address sent straight to this exported screen could point into the app's own private folder
                "content" -> {
                    if (!acceptsFileSource(uri.scheme, intent.action)) return
                    val t = readTextFrom(ctx, uri)
                    if (!t.isNullOrBlank()) pending = t
                }
            }
        }
    }
}
