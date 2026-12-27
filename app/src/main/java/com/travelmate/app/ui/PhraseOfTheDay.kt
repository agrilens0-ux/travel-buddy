package com.travelmate.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.travelmate.app.lang.LangData
import com.travelmate.app.lang.LangManager
import com.travelmate.app.logic.FirstPair
import com.travelmate.app.logic.PhrasebookData
import com.travelmate.app.ui.theme.AppCard
import java.time.LocalDate

/**
 * One useful phrase a day in the language of the trip, on Home. A new one every day (the same one all day, on every phone), picked from the
 * 80-phrase book. It is shown only when the trip's language pack is already on the phone, so it works with no signal and never shows an empty card.
 */
@Composable
fun PhraseOfTheDay(lang: LangManager, tripCountry: String?, today: LocalDate) {
    val code = FirstPair.tripLanguage(tripCountry)?.takeIf { it != LangData.BASE } ?: return
    val all = remember { PhrasebookData.all() }
    if (all.isEmpty()) return
    val phrase = all[(today.toEpochDay() % all.size).toInt()]
    var shown by remember(code, phrase) { mutableStateOf<String?>(null) }
    var problem by remember(code, phrase) { mutableStateOf("") }
    LaunchedEffect(code, phrase) {
        shown = runCatching { if (code in lang.downloaded()) lang.translate(phrase, LangData.BASE, code) else null }.getOrNull()
    }
    val text = shown ?: return
    val speak = rememberSpeaker()
    AppCard(title = "Phrase of the day  ·  " + LangData.name(code)) {
        Text(phrase, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.headlineSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { problem = speak(text, code).orEmpty() }, Modifier.defaultMinSize(minHeight = 48.dp)) { Text("Say it") }
        }
        if (problem.isNotEmpty()) Text(problem, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}
