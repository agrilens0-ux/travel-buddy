package com.travelmate.app.logic

import java.util.Locale

object CurrencyLogic {
    /** Rates are "units of this currency per 1 US dollar", as published by the rate source. */
    fun convert(amount: Double, from: String, to: String, rates: Map<String, Double>): Double? {
        val f = rates[from.uppercase()] ?: return null
        val t = rates[to.uppercase()] ?: return null
        if (f <= 0.0 || t <= 0.0) return null
        return amount / f * t
    }

    fun isCode(s: String) = s.length == 3 && s.all { it in 'A'..'Z' }

    /** 1234567.891 -> "1,234,567.89". Whole currencies like VND/JPY show no decimals above 1000. */
    fun format(value: Double, code: String = ""): String {
        val noDecimals = code.uppercase() in setOf("VND", "JPY", "KRW", "IDR", "CLP", "UGX") && kotlin.math.abs(value) >= 100
        return String.format(Locale.US, if (noDecimals) "%,.0f" else "%,.2f", value)
    }

    /** A typed amount: "1234.5" and "1,234.5" (US), "12,50" and "1.234,56" (European). A lone comma before 1-2 digits is a decimal comma. */
    fun parseAmount(text: String): Double? {
        val t = text.trim()
        t.toDoubleOrNull()?.takeIf { it >= 0 && it.isFinite() }?.let { return it }
        return ReceiptParser.normalize(t)?.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    private val byCountry = mapOf(
        "in" to "INR", "vn" to "VND", "th" to "THB", "id" to "IDR", "my" to "MYR", "sg" to "SGD", "ph" to "PHP",
        "jp" to "JPY", "kr" to "KRW", "cn" to "CNY", "tw" to "TWD", "hk" to "HKD",
        "fr" to "EUR", "de" to "EUR", "es" to "EUR", "it" to "EUR", "nl" to "EUR", "be" to "EUR", "at" to "EUR",
        "pt" to "EUR", "ie" to "EUR", "fi" to "EUR", "gr" to "EUR",
        "gb" to "GBP", "ch" to "CHF", "se" to "SEK", "dk" to "DKK", "no" to "NOK", "pl" to "PLN", "cz" to "CZK",
        "hu" to "HUF", "ro" to "RON", "tr" to "TRY", "ru" to "RUB", "ua" to "UAH",
        "ae" to "AED", "sa" to "SAR", "qa" to "QAR", "kw" to "KWD", "il" to "ILS", "eg" to "EGP", "ma" to "MAD", "jo" to "JOD",
        "us" to "USD", "ca" to "CAD", "mx" to "MXN", "br" to "BRL", "ar" to "ARS", "cl" to "CLP", "co" to "COP", "pe" to "PEN",
        "au" to "AUD", "nz" to "NZD", "za" to "ZAR", "ke" to "KES", "ng" to "NGN", "tz" to "TZS",
        "pk" to "PKR", "bd" to "BDT", "lk" to "LKR",
    )

    fun currencyOf(country: String?): String? = byCountry[country?.trim()?.lowercase().orEmpty()]
}
