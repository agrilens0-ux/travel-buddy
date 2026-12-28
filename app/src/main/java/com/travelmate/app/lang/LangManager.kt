package com.travelmate.app.lang

import android.content.Context
import android.telephony.TelephonyManager
import com.google.mlkit.common.model.DownloadConditions
import com.travelmate.app.logic.DownloadException
import com.travelmate.app.logic.FreeSpace
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import java.util.Locale
import kotlinx.coroutines.tasks.await

class LangManager(private val context: Context) {
    private val models = RemoteModelManager.getInstance()

    /**
     * Country from the mobile network / SIM. Needs no location permission and no GPS.
     * Falls back to the phone's region setting (e.g. when in flight mode or on Wi-Fi only).
     */
    fun currentCountry(): String? {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        return listOf(tm?.networkCountryIso, tm?.simCountryIso, Locale.getDefault().country)
            .firstOrNull { !it.isNullOrBlank() }?.lowercase()
    }

    /** Language codes whose pack is on the phone now (the base English pack is hidden). */
    suspend fun downloaded(): Set<String> =
        models.getDownloadedModels(TranslateRemoteModel::class.java).await()
            .map { it.language }.filter { it != LangData.BASE }.toSet()

    /**
     * Downloads a language pack. Wi-Fi only unless the user allows mobile data. It checks the connection and free space first
     * (so it never sits on "Downloading..." forever), gives up on a stalled download after 5 minutes, and retries twice
     * after a failure. Every problem comes back as a [DownloadException] with a plain message.
     */
    suspend fun download(code: String, allowMobileData: Boolean) {
        require(TranslateLanguage.fromLanguageTag(code) != null) { "Unsupported language: $code" }
        if (!com.travelmate.app.ui.Net.online(context)) throw DownloadException("No internet connection. Connect and try again; nothing was changed.")
        if (!allowMobileData && !com.travelmate.app.ui.Net.unmetered(context))
            throw DownloadException("You are on mobile data and downloads are set to Wi-Fi only. Connect to Wi-Fi, or tick \"Allow mobile data for downloads\".")
        FreeSpace.require(context, 100L * 1024 * 1024, "a language pack")
        val cond = DownloadConditions.Builder().apply { if (!allowMobileData) requireWifi() }.build()
        var lastError: Exception? = null
        for (attempt in 0 until 3) {
            try {
                kotlinx.coroutines.withTimeout(5 * 60_000L) { models.download(TranslateRemoteModel.Builder(code).build(), cond).await() }
                return
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                lastError = DownloadException("The download stopped after 5 minutes because the connection is too slow. Try again on a faster connection.")
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: Exception) { lastError = e }
            if (attempt < 2) kotlinx.coroutines.delay(if (attempt == 0) 3_000L else 9_000L)
        }
        throw (lastError as? DownloadException) ?: DownloadException("The download failed (${lastError?.message ?: "unknown reason"}). Check your connection and try again; whatever was downloaded is kept and resumes.")
    }

    /** Every language the phone can translate (about 59), so a trip can be prepared before you leave home. */
    fun allLanguages(): List<String> = TranslateLanguage.getAllLanguages().filter { it != LangData.BASE }

    suspend fun delete(code: String) {
        models.deleteDownloadedModel(TranslateRemoteModel.Builder(code).build()).await()
    }

    /** Translates fully on the phone. Both packs must already be downloaded; this never downloads anything. */
    suspend fun translate(text: String, from: String, to: String): String {
        // fixed travel sentences come from reviewed text, not from the machine translator (see CuratedPhrases)
        if (from == LangData.BASE) com.travelmate.app.logic.CuratedPhrases.lookup(to, text)?.let { return it }
        val options = TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build()
        val translator = Translation.getClient(options)
        return try {
            translator.translate(text).await()
        } finally {
            translator.close()
        }
    }
}
