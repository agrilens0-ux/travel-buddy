package com.travelmate.app.security

import android.content.Context
import android.content.ContextWrapper
import android.os.SystemClock
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * The extra lock on the document wallet: fingerprint or face, with the phone's screen-lock PIN as the fallback. Two switches
 * (open the wallet / show a number), both on by default. The unlock is remembered for a short time only.
 */
class DocLock(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("tm_doclock", Context.MODE_PRIVATE)

    var lockWallet: Boolean
        get() = prefs.getBoolean("wallet", true)
        set(v) { prefs.edit().putBoolean("wallet", v).apply() }

    var lockReveal: Boolean
        get() = prefs.getBoolean("reveal", true)
        set(v) { prefs.edit().putBoolean("reveal", v).apply() }

    companion object {
        /** The wallet stays open this long after you unlock it. */
        const val WALLET_MS = 2 * 60_000L
        /** A fresh unlock also covers revealing a number for this long. */
        const val REVEAL_MS = 30_000L

        @Volatile private var unlockedAt = -1L

        fun markUnlocked(now: Long = SystemClock.elapsedRealtime()) { unlockedAt = now }
        fun relock() { unlockedAt = -1L }

        /** Pure: must the traveller authenticate now? False when the switch is off, the phone cannot authenticate, or a recent unlock still counts. */
        fun needsAuth(switchOn: Boolean, canAuth: Boolean, unlockedAt: Long, now: Long, windowMs: Long): Boolean =
            switchOn && canAuth && (unlockedAt < 0 || now - unlockedAt > windowMs)

        fun needsWallet(lock: DocLock, canAuth: Boolean, now: Long = SystemClock.elapsedRealtime()) = needsAuth(lock.lockWallet, canAuth, unlockedAt, now, WALLET_MS)
        fun needsReveal(lock: DocLock, canAuth: Boolean, now: Long = SystemClock.elapsedRealtime()) = needsAuth(lock.lockReveal, canAuth, unlockedAt, now, REVEAL_MS)

        private const val ALLOWED = BIOMETRIC_STRONG or DEVICE_CREDENTIAL

        fun canAuthenticate(ctx: Context) = BiometricManager.from(ctx).canAuthenticate(ALLOWED) == BiometricManager.BIOMETRIC_SUCCESS

        fun activityOf(ctx: Context): FragmentActivity? {
            var c: Context? = ctx
            while (c is ContextWrapper) { if (c is FragmentActivity) return c; c = c.baseContext }
            return null
        }

        /** Shows the system prompt. [onResult] gets true only after a successful fingerprint, face or screen-lock PIN. */
        fun prompt(ctx: Context, title: String, onResult: (Boolean) -> Unit) {
            val act = activityOf(ctx)
            if (act == null || !canAuthenticate(ctx)) { onResult(true); return }
            val p = BiometricPrompt(act, ContextCompat.getMainExecutor(act), object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { markUnlocked(); onResult(true) }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { onResult(false) }
            })
            p.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle(title).setSubtitle("Your documents stay on this phone")
                .setAllowedAuthenticators(ALLOWED).build())
        }
    }
}
