package com.travelmate.app.speech

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor

/** The microphone the way speech wants it: 16 kHz mono, the "voice recognition" source, with the phone's gain, noise and echo filters on where it has them. */
class Mic private constructor(val audio: AudioRecord, val effects: List<AudioEffect>) {
    /** Plain words about what the microphone is doing, e.g. "automatic gain, noise suppression", for the screen. */
    val note: String = effects.joinToString(", ") {
        when (it) { is AutomaticGainControl -> "automatic gain"; is NoiseSuppressor -> "noise suppression"; else -> "echo cancelling" }
    }

    fun close() {
        runCatching { audio.stop() }
        runCatching { effects.forEach { it.release() } }
        runCatching { audio.release() }
    }

    companion object {
        const val RATE = 16000

        /** Opens the microphone (not yet recording). Throws with a plain message if it cannot be opened. */
        @SuppressLint("MissingPermission")
        fun open(): Mic {
            val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val audio = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min * 4, 16384))
            if (audio.state != AudioRecord.STATE_INITIALIZED) { runCatching { audio.release() }; throw IllegalStateException("The microphone could not be opened.") }
            val id = audio.audioSessionId
            val fx = buildList<AudioEffect> {
                if (AutomaticGainControl.isAvailable()) runCatching { AutomaticGainControl.create(id)?.also { it.enabled = true } }.getOrNull()?.let(::add)
                if (NoiseSuppressor.isAvailable()) runCatching { NoiseSuppressor.create(id)?.also { it.enabled = true } }.getOrNull()?.let(::add)
                if (AcousticEchoCanceler.isAvailable()) runCatching { AcousticEchoCanceler.create(id)?.also { it.enabled = true } }.getOrNull()?.let(::add)
            }
            return Mic(audio, fx)
        }
    }
}
