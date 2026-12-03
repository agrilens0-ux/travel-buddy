package com.travelmate.app.logic

/** Turns technical failures (network, Google module downloads) into one plain sentence for a traveller. */
object Friendly {
    /** True when the failure is simply "there is no usable internet". */
    fun isOffline(e: Throwable?): Boolean {
        var t = e
        var depth = 0
        while (t != null && depth < 6) {
            if (t is java.net.UnknownHostException || t is java.net.ConnectException || t is java.net.SocketTimeoutException || t is java.net.NoRouteToHostException) return true
            val m = t.message.orEmpty().lowercase()
            if ("unable to resolve host" in m || "no internet" in m || "network is unreachable" in m || "failed to connect" in m) return true
            t = t.cause; depth++
        }
        return false
    }

    /** True when a Google on-device module (picture reader, language model) is still missing and could not be fetched. */
    fun isModuleMissing(e: Throwable?): Boolean {
        val m = e?.message.orEmpty().lowercase()
        return "optional module" in m || "module to be downloaded" in m || "model to be downloaded" in m || "waiting for the" in m && "download" in m
    }

    /** One plain sentence saying why something failed, without class names or error codes. */
    fun why(e: Throwable?, what: String = "that"): String = when {
        isOffline(e) -> "There is no internet right now, so $what could not finish. Nothing was changed."
        isModuleMissing(e) -> "This tool is not on the phone yet. Connect to the internet once and try again; after that it works offline."
        else -> e?.message?.takeIf { it.isNotBlank() && it.length < 140 && !it.contains("Exception") } ?: "Something went wrong with $what. Please try again."
    }
}
