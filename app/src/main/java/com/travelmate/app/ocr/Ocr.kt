package com.travelmate.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await

/** Reads printed text out of a photo, entirely on the phone. The photo is never uploaded. */
object Ocr {
    enum class Script { LATIN, CHINESE, JAPANESE, KOREAN, DEVANAGARI }

    private val latin = setOf(
        "en", "es", "fr", "de", "it", "pt", "nl", "pl", "cs", "hu", "ro", "tr", "vi", "id", "ms", "sv", "da", "no", "fi",
        "tl", "sw", "af", "ca", "hr", "sk", "sl", "sq", "lt", "lv", "et", "is", "ga", "cy", "eo", "mt",
    )

    /** Which text reader suits a language, or null if the phone cannot read that script yet (e.g. Thai, Arabic). */
    fun scriptFor(lang: String): Script? = when (lang) {
        "zh" -> Script.CHINESE
        "ja" -> Script.JAPANESE
        "ko" -> Script.KOREAN
        "hi", "mr", "ne", "sa" -> Script.DEVANAGARI
        in latin -> Script.LATIN
        else -> null
    }

    private fun client(script: Script): TextRecognizer = when (script) {
        Script.LATIN -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        Script.CHINESE -> TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        Script.JAPANESE -> TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
        Script.KOREAN -> TextRecognition.getClient(KoreanTextRecognizerOptions.Builder().build())
        Script.DEVANAGARI -> TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }

    /** Text blocks in reading order, trimmed, with empty ones dropped. */
    suspend fun read(image: InputImage, script: Script): List<String> {
        val c = client(script)
        return try {
            c.process(image).await().textBlocks.map { it.text.trim() }.filter { it.isNotEmpty() }.take(60)
        } finally { c.close() }
    }

    suspend fun read(bitmap: Bitmap, script: Script) = read(InputImage.fromBitmap(bitmap, 0), script)

    /** Reads a photo file or picked image. EXIF rotation is handled so sideways photos still read correctly. */
    suspend fun read(context: Context, uri: Uri, script: Script) = read(InputImage.fromFilePath(context, uri), script)
}
