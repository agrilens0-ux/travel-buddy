package com.travelmate.app

import com.travelmate.app.data.Expense
import com.travelmate.app.logic.CurrencyPairs
import com.travelmate.app.logic.ExpenseReport
import com.travelmate.app.logic.ExpenseSummary
import com.travelmate.app.logic.Ledgers
import com.travelmate.app.logic.RateTrend
import com.travelmate.app.money.LedgerStore
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.ZoneId

/**
 * Golden examples for expense headings (ledgers), the summary, the report with a heading, and currency pairs, saved in docs/ios/ledgers-vectors.json.
 * The first run writes the file; later runs check the Android code still agrees. The iPhone code must reproduce every example.
 */
class LedgersVectorsTest {
    private val file = File("../docs/ios/ledgers-vectors.json")
    private val t0 = 1_700_000_000_000L
    private val day = 86_400_000L
    private val rates = mapOf("USD" to 1.0, "VND" to 25_000.0, "EUR" to 0.9)
    private val zones = listOf("UTC", "Asia/Ho_Chi_Minh")

    private fun ex(title: String, minor: Long, ledger: String = "", business: Boolean = false, cur: String = "USD", cat: String = "", pay: String = "", at: Long = t0, home: Long? = null, homeCur: String = "") =
        Expense(title = title, amountMinor = minor, currency = cur, category = cat, paidBy = "Me", participants = "Me", dateMillis = at, business = business, payment = pay, homeMinor = home, homeCurrency = homeCur, ledger = ledger)

    private val expenses = listOf(
        ex("Lunch at cafe", 1_000, pay = "Cash", home = 1_000, homeCur = "USD"),
        ex("Hotel Goa", 25_000_00, "Goa trip", cur = "VND", pay = "Card", at = t0 + day),
        ex("Flight, to Hanoi", 40_000, "Business", business = true, pay = "Card", at = t0 + 2 * day, home = 40_000, homeCur = "USD"),
        ex("Taxi", 500, "goa TRIP", at = t0 + day, home = 500, homeCur = "USD", pay = "Card"),
        ex("Raj paid me back", 2_000, "Goa trip", cat = "Settlement"),
        ex("=cmd", 700, cur = "EUR"),
        ex("Mystery", 300, cur = "XYZ"),
        ex("Dinner", 2_000, "Business", business = true, at = t0 + 2 * day, home = 2_000, homeCur = "USD"),
    )

    private fun expJson(e: Expense) = JSONObject().put("title", e.title).put("amountMinor", e.amountMinor).put("currency", e.currency).put("category", e.category)
        .put("dateMillis", e.dateMillis).put("business", e.business).put("payment", e.payment).put("homeMinor", e.homeMinor ?: JSONObject.NULL).put("homeCurrency", e.homeCurrency).put("ledger", e.ledger)
    private fun ratesJson() = JSONObject().also { j -> rates.forEach { (k, v) -> j.put(k, v) } }
    private fun pairs(l: List<RateTrend.Pair>) = JSONArray(l.map { it.key })
    private fun strs(l: List<String>) = JSONArray(l)

    private fun generate(): JSONObject {
        val out = JSONObject()
        out.put("expenses", JSONArray(expenses.map { expJson(it) })).put("rates", ratesJson())

        val cleanInputs = listOf("  Group:   Goa\n trip  ", "   ", "", "x".repeat(100), "Tab\tand  spaces", "Goa trip ")
        out.put("clean", JSONArray(cleanInputs.map { JSONObject().put("input", it).put("output", Ledgers.clean(it) ?: JSONObject.NULL) }))
        val storedInputs = listOf("personal", "PERSONAL ", "Business", "Goa trip", "")
        out.put("stored", JSONArray(storedInputs.map { JSONObject().put("input", it).put("output", Ledgers.stored(it)) }))

        out.put("names", JSONObject().put("plain", strs(Ledgers.names(expenses))).put("extra", strs(Ledgers.names(expenses, listOf("goa TRIP", "Spain", " ", "business")))))
        val known = Ledgers.names(expenses)
        out.put("canonical", JSONArray(listOf("goa TRIP", " New   one ", "", "PERSONAL").map { JSONObject().put("input", it).put("output", Ledgers.canonical(it, known) ?: JSONObject.NULL) }))
        out.put("filter", JSONObject().put("goa", Ledgers.filter(expenses, "GOA trip").size).put("all", Ledgers.filter(expenses, null).size).put("personal", Ledgers.filter(expenses, "Personal").size))
        out.put("totals", JSONArray(Ledgers.totals(expenses, "USD", rates, listOf("Empty one")).map { JSONObject().put("name", it.name).put("count", it.count).put("total", it.total).put("unconverted", it.unconverted) }))

        val names = JSONArray()
        for (raw in listOf("Goa trip\ngoa TRIP\n  Spain  \n", "", "a\nb\nA")) names.put(JSONObject().put("raw", raw).put("decoded", strs(LedgerStore.decode(raw))))
        names.put(JSONObject().put("list", strs(listOf("Goa trip", "goa TRIP", "  Spain  ", ""))).put("encoded", LedgerStore.encode(listOf("Goa trip", "goa TRIP", "  Spain  ", ""))))
        out.put("nameText", names)

        val summaries = JSONArray()
        for (z in zones) for (led in listOf<String?>(null, "Goa trip")) {
            val s = ExpenseSummary.build(Ledgers.filter(expenses, led), "USD", rates, ZoneId.of(z))
            fun pl(l: List<Pair<String, Double>>) = JSONArray(l.map { JSONObject().put("name", it.first).put("amount", it.second) })
            summaries.put(JSONObject().put("zone", z).put("ledger", led ?: JSONObject.NULL).put("total", s.total).put("count", s.count).put("business", s.business).put("personal", s.personal)
                .put("byCategory", pl(s.byCategory)).put("byPayment", pl(s.byPayment)).put("byLedger", pl(s.byLedger))
                .put("byDay", JSONArray(s.byDay.map { JSONObject().put("day", it.first.toString()).put("amount", it.second) }))
                .put("notConverted", JSONObject().also { j -> s.notConverted.forEach { (k, v) -> j.put(k, v) } }))
        }
        out.put("summary", summaries)

        val reports = JSONArray()
        for (z in zones) for (led in listOf<String?>(null, "goa TRIP", "Business")) for (bo in listOf(false, true)) {
            val zone = ZoneId.of(z)
            val r = ExpenseReport.build(expenses, Long.MIN_VALUE, Long.MAX_VALUE, bo, "USD", led)
            reports.put(JSONObject().put("zone", z).put("ledger", led ?: JSONObject.NULL).put("businessOnly", bo)
                .put("lines", r.lines.size).put("total", r.totalHomeMinor).put("business", r.businessHomeMinor)
                .put("byCategory", JSONArray(r.byCategory.map { JSONObject().put("name", it.first).put("minor", it.second) }))
                .put("notConverted", JSONObject().also { j -> r.notConverted.forEach { (k, v) -> j.put(k, v) } })
                .put("csv", ExpenseReport.csv(r, zone)).put("csvHeading", ExpenseReport.csv(r, zone, withHeading = true))
                .put("sections", JSONArray(ExpenseReport.sections(r, "Everything", bo, zone).map { JSONObject().put("title", it.title).put("lines", strs(it.lines)) })))
        }
        out.put("report", reports)

        val starts = JSONArray()
        val now = t0 + 3 * day
        for (z in zones) for (p in ExpenseReport.Period.entries) starts.put(JSONObject().put("zone", z).put("period", p.name).put("label", p.label).put("start", ExpenseReport.start(p, now, ZoneId.of(z))))
        out.put("periods", JSONObject().put("now", now).put("starts", starts))

        // saving pairs: a run of steps, each says what it saved and what it said
        val steps = listOf("USD" to "VND", "usd" to "vnd", "USD" to "USD", "US" to "VND", "" to "", "EUR" to "GBP", "AUD" to "BRL", "CAD" to "CHF", "CNY" to "EUR", "HKD" to "IDR", "INR" to "JPY", "KRW" to "THB")
        var list = emptyList<RateTrend.Pair>()
        val saveOut = JSONArray()
        for ((f, t) in steps) {
            val r = CurrencyPairs.save(list, f, t); list = r.list
            saveOut.put(JSONObject().put("from", f).put("to", t).put("saved", r.saved).put("message", r.message).put("list", pairs(r.list)))
        }
        out.put("savePair", saveOut)

        val all = CurrencyPairs.codes(mapOf("USD" to 1.0, "VND" to 25_000.0, "INR" to 83.0, "EUR" to 0.9, "THB" to 35.0, "bad" to 1.0))
        val queries = listOf("dong", "ind", "thb", "zzzz", "usd", "eur", "")
        out.put("pairSearch", JSONObject().put("codes", strs(all)).put("commonHasUsdVnd", CurrencyPairs.codes(emptyMap()).containsAll(listOf("USD", "VND")))
            .put("queries", JSONArray(queries.map { JSONObject().put("query", it).put("result", strs(CurrencyPairs.search(all, it))) }))
            .put("preferred", strs(CurrencyPairs.search(all, "", prefer = listOf("VND"))))
            .put("names", JSONObject().put("VND", CurrencyPairs.name("VND")).put("XYZ", CurrencyPairs.name("XYZ")).put("usd", CurrencyPairs.name("usd"))))
        return out
    }

    @Test fun goldenExamplesStayTrue() {
        if (!file.exists()) { file.parentFile.mkdirs(); file.writeText(generate().toString(2)) }
        val j = JSONObject(file.readText())
        val fresh = generate()
        for (k in fresh.keys().asSequence().toList()) assertTrue("$k changed", jsonSame(j.get(k), fresh.get(k)))
    }

    private fun jsonSame(a: Any, b: Any): Boolean = when {
        a is JSONObject && b is JSONObject -> a.similar(b)
        a is JSONArray && b is JSONArray -> a.similar(b)
        else -> a == b
    }

    @Test fun theExamplesReallyExerciseThem() {
        val j = generate()
        val reports = j.getJSONArray("report")
        assertTrue(reports.length() == 12)
        assertTrue((0 until reports.length()).any { reports.getJSONObject(it).getJSONObject("notConverted").length() > 0 })
        assertTrue(j.getJSONArray("savePair").getJSONObject(11).getString("message").contains("Remove one"))
        assertTrue(j.getJSONArray("summary").getJSONObject(0).getJSONArray("byDay").length() == 3)
    }
}
