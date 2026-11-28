package com.travelmate.app.talk

import com.travelmate.app.data.ConvLine
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * The live Talk conversation: both sides, in memory only. It is separate from Speak's conversation. It is written to disk only when
 * you press "End conversation" (then it follows the "delete saved text after N days" choice), and cleared whenever the app locks.
 */
object TalkChat {
    val lines = MutableStateFlow<List<ConvLine>>(emptyList())

    fun add(line: ConvLine) { lines.value = lines.value + line }

    fun clear() { lines.value = emptyList() }
}
