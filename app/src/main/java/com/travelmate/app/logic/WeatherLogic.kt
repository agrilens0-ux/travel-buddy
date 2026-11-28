package com.travelmate.app.logic

import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale

/** One day of forecast. Temperatures are in degrees Celsius, rain in millimetres. */
data class WeatherDay(val date: String, val maxC: Double, val minC: Double, val rainMm: Double, val rainChance: Int, val code: Int)

/** Reads the free Open-Meteo forecast and turns it into plain words and packing advice. Everything here works on saved text. */
object WeatherLogic {
    /** The forecast request: 7 days, no account or key. Only a rounded position is sent (about 1 km). */
    fun url(lat: Double, lon: Double): String =
        "https://api.open-meteo.com/v1/forecast?latitude=${String.format(Locale.US, "%.2f", lat)}&longitude=${String.format(Locale.US, "%.2f", lon)}" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max&timezone=auto&forecast_days=7"

    /** The days in an Open-Meteo reply, skipping any that are incomplete. Empty if the text is not a forecast. */
    fun parse(json: String): List<WeatherDay> {
        val daily = try { JSONObject(json).optJSONObject("daily") } catch (e: JSONException) { null } ?: return emptyList()
        val time = daily.optJSONArray("time") ?: return emptyList()
        val max = daily.optJSONArray("temperature_2m_max"); val min = daily.optJSONArray("temperature_2m_min")
        val rain = daily.optJSONArray("precipitation_sum"); val chance = daily.optJSONArray("precipitation_probability_max"); val code = daily.optJSONArray("weather_code")
        if (max == null || min == null) return emptyList()
        val out = ArrayList<WeatherDay>()
        for (i in 0 until time.length()) {
            if (max.isNull(i) || min.isNull(i)) continue
            out += WeatherDay(
                date = time.optString(i), maxC = max.optDouble(i), minC = min.optDouble(i),
                rainMm = if (rain == null || rain.isNull(i)) 0.0 else rain.optDouble(i),
                rainChance = if (chance == null || chance.isNull(i)) 0 else chance.optInt(i),
                code = if (code == null || code.isNull(i)) -1 else code.optInt(i),
            )
        }
        return out
    }

    /** The weather in a few words, from the international (WMO) weather code. */
    fun describe(code: Int): String = when (code) {
        0 -> "Clear sky"; 1 -> "Mostly clear"; 2 -> "Partly cloudy"; 3 -> "Overcast"
        45, 48 -> "Fog"
        51, 53, 55 -> "Drizzle"; 56, 57 -> "Freezing drizzle"
        61 -> "Light rain"; 63 -> "Rain"; 65 -> "Heavy rain"; 66, 67 -> "Freezing rain"
        71, 73, 75, 77 -> "Snow"; 80, 81, 82 -> "Rain showers"; 85, 86 -> "Snow showers"
        95 -> "Thunderstorm"; 96, 99 -> "Thunderstorm with hail"
        else -> "Unknown"
    }

    private fun wet(d: WeatherDay) = d.rainChance >= 50 || d.rainMm >= 3.0

    /** One sentence for the whole week, e.g. "24 to 31 °C, rain likely on 2 of 7 days." */
    fun summary(days: List<WeatherDay>): String {
        if (days.isEmpty()) return ""
        val lo = days.minOf { it.minC }.toInt(); val hi = days.maxOf { it.maxC }.toInt()
        val wetDays = days.count(::wet)
        return "$lo to $hi °C, " + (if (wetDays == 0) "no rain expected" else "rain likely on $wetDays of ${days.size} days") + "."
    }

    /** Things worth packing because of the forecast. */
    fun packingExtras(days: List<WeatherDay>): List<String> {
        if (days.isEmpty()) return emptyList()
        val out = ArrayList<String>()
        val hi = days.maxOf { it.maxC }; val lo = days.minOf { it.minC }
        if (days.any(::wet)) { out += "Umbrella or rain jacket"; out += "Waterproof cover for your bag" }
        if (hi >= 30) { out += "Sunscreen"; out += "Hat and sunglasses"; out += "Water bottle" }
        if (lo <= 10) out += "Warm jacket"
        if (lo <= 3) { out += "Gloves and a hat"; out += "Thermal layers" }
        if (hi - lo >= 15) out += "Layers for big temperature changes"
        if (days.any { it.code in 71..77 || it.code in 85..86 }) out += "Waterproof shoes for snow"
        return out.distinct()
    }

    /** True when saved forecast text is too old to trust (more than [hours] hours). */
    fun isStale(fetchedAtMillis: Long, nowMillis: Long, hours: Int = 6): Boolean = fetchedAtMillis <= 0 || nowMillis - fetchedAtMillis > hours * 3_600_000L

    /** "Tue 27 Nov" for a forecast date, or the text unchanged if it cannot be read. */
    fun dayLabel(date: String): String = runCatching {
        val d = LocalDate.parse(date)
        "${d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)} ${d.dayOfMonth} ${d.month.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)}"
    }.getOrDefault(date)
}
