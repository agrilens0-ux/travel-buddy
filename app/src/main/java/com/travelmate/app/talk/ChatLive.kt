package com.travelmate.app.talk

import com.travelmate.app.data.ConvLine
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The live Chat conversation: both sides, typed or dictated, in memory only. Separate from Speak and Talk. Written to disk only
 * when you press "End and save", and cleared whenever the app locks.
 */
object ChatLive {
    val lines = MutableStateFlow<List<ConvLine>>(emptyList())

    fun add(line: ConvLine) { lines.value = lines.value + line }

    fun clear() { lines.value = emptyList() }
}
