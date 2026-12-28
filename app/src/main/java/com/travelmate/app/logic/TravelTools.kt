package com.travelmate.app.logic

import java.util.Locale
import kotlin.math.ceil

/** Small offline helpers for the Travel tools page: unit conversion and a tip and rounding helper. */
object UnitConv {
    /** One pair of units. "a" is the left one. */
    data class UnitPair(val name: String, val a: String, val b: String)

    val PAIRS = listOf(
        UnitPair("Distance", "km", "miles"),
        UnitPair("Weight", "kg", "lb"),
        UnitPair("Temperature", "°C", "°F"),
        UnitPair("Volume", "litres", "gallons (US)"),
        UnitPair("Length", "cm", "inches"),
    )

    private const val KM_PER_MILE = 1.609344
    private const val KG_PER_LB = 0.45359237
    private const val L_PER_GAL = 3.785411784
    private const val CM_PER_IN = 2.54

    /** Converts [v] for pair [index]: a to b when [aToB], otherwise b to a. */
    fun convert(index: Int, v: Double, aToB: Boolean): Double = when (index) {
        0 -> if (aToB) v / KM_PER_MILE else v * KM_PER_MILE
        1 -> if (aToB) v / KG_PER_LB else v * KG_PER_LB
        2 -> if (aToB) v * 9.0 / 5.0 + 32.0 else (v - 32.0) * 5.0 / 9.0
        3 -> if (aToB) v / L_PER_GAL else v * L_PER_GAL
        4 -> if (aToB) v / CM_PER_IN else v * CM_PER_IN
        else -> v
    }

    /** Reads what the user typed (a comma is accepted as a decimal point). Null when it is not a number. */
    fun parse(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

    /** At most 2 decimals, no trailing zeros: 12.50 gives "12.5". */
    fun format(v: Double): String {
        val s = String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')
        return if (s == "-0" || s.isEmpty()) "0" else s
    }
}

object TipHelper {
    data class Result(val tip: Double, val total: Double, val perPerson: Double)

    /**
     * [bill] before tip, [percent] tip, [people] sharing. With [roundUp] the total is rounded up to a whole number and the extra goes
     * into the tip. Returns null for a bill or percent below 0, or fewer than 1 person.
     */
    fun calc(bill: Double, percent: Double, people: Int, roundUp: Boolean): Result? {
        if (!bill.isFinite() || !percent.isFinite() || bill < 0 || percent < 0 || people < 1) return null
        var tip = bill * percent / 100.0
        var total = bill + tip
        if (roundUp) {
            total = ceil(total - 1e-9)
            tip = total - bill
        }
        return Result(tip, total, total / people)
    }
}
