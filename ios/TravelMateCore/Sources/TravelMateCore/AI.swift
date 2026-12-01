import Foundation
import CryptoKit

// Swift port of the AI logic: privacy scrubbing, prompts, plan reading, providers, models, prices, budget, and how each service's reply is read.
// Proven by docs/ios/ai-vectors.json (made by the Android code).

enum Rx {
    static func make(_ p: String, _ opts: NSRegularExpression.Options = []) -> NSRegularExpression { try! NSRegularExpression(pattern: p, options: opts) }
    static func full(_ re: NSRegularExpression, _ s: String) -> Bool { re.firstMatch(in: s, options: [.anchored], range: NSRange(s.startIndex..., in: s)).map { $0.range.length == (s as NSString).length } ?? false }

    /// Replaces every match with whatever `f` makes from the groups (group 0 is the whole match).
    static func replace(_ re: NSRegularExpression, in s: String, _ f: ([String]) -> String) -> String {
        let ns = s as NSString; var out = ""; var last = 0
        for m in re.matches(in: s, range: NSRange(location: 0, length: ns.length)) {
            out += ns.substring(with: NSRange(location: last, length: m.range.location - last))
            out += f((0..<m.numberOfRanges).map { m.range(at: $0).location == NSNotFound ? "" : ns.substring(with: m.range(at: $0)) })
            last = m.range.location + m.range.length
        }
        return out + ns.substring(from: last)
    }
}

/// Removes things that must never leave the phone from any text before it is sent to the AI. A safety net for accidents; the preview exists because it cannot catch everything.
public enum Scrubber {
    public struct Result: Equatable { public let text: String; public let removed: [String] }

    static let ws = "[ \\t\\n\\x{0B}\\x{0C}\\r]"
    static let apiKey = Rx.make("\\bsk-[A-Za-z0-9_\\-]{16,}")
    static let email = Rx.make("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9\\-]+(\\.[A-Za-z0-9\\-]+)+")
    static let secretLabel = Rx.make("\\b(password|passcode|passwd|pwd|pin|cvv|cvc|otp)\\b(\(ws)*(?:is|:|=)\(ws)*|\(ws)+)([^ \\t\\n\\x{0B}\\x{0C}\\r]+)", .caseInsensitive)
    static let digitRun = Rx.make("[0-9](?:[ \\-]?[0-9]){12,18}")
    static let idNumber = Rx.make("\\b[A-Z]{1,2}[0-9]{6,9}\\b")
    static let phone = Rx.make("\\+?[0-9][0-9 \\t\\n\\x{0B}\\x{0C}\\r().\\-]{7,}[0-9]")
    static let longDigits = Rx.make("[0-9]{9,}")
    static let date = Rx.make("^[0-9]{4}-[0-9]{1,2}-[0-9]{1,2}$|^[0-9]{1,2}[/.\\-][0-9]{1,2}[/.\\-][0-9]{2,4}$")

    static func luhn(_ digits: String) -> Bool {
        var sum = 0; var alt = false
        for ch in digits.reversed() { var n = Int(String(ch))!; if alt { n *= 2; if n > 9 { n -= 9 } }; sum += n; alt.toggle() }
        return sum % 10 == 0
    }

    public static func scrub(_ input: String) -> Result {
        var order: [String] = []; var counts: [String: Int] = [:]
        func note(_ l: String) { if counts[l] == nil { order.append(l) }; counts[l, default: 0] += 1 }
        var t = input
        t = Rx.replace(apiKey, in: t) { _ in note("API key"); return "[key removed]" }
        t = Rx.replace(email, in: t) { _ in note("email address"); return "[email removed]" }
        t = Rx.replace(secretLabel, in: t) { g in note("password or PIN"); return g[1] + g[2] + "[removed]" }
        t = Rx.replace(digitRun, in: t) { g in
            let digits = g[0].filter { $0 >= "0" && $0 <= "9" }
            if (13...19).contains(digits.count) && luhn(digits) { note("card number"); return "[card number removed]" }
            return g[0]
        }
        t = Rx.replace(idNumber, in: t) { _ in note("passport or ID number"); return "[ID number removed]" }
        t = Rx.replace(phone, in: t) { g in
            let digits = g[0].filter { $0 >= "0" && $0 <= "9" }.count
            if digits < 9 || Rx.full(date, g[0].trimmingCharacters(in: .whitespacesAndNewlines)) { return g[0] }
            note("phone number"); return "[phone number removed]"
        }
        t = Rx.replace(longDigits, in: t) { _ in note("long number"); return "[number removed]" }
        return Result(text: t, removed: order.map { counts[$0]! > 1 ? "\($0) x\(counts[$0]!)" : $0 })
    }
}

public struct PlanStop: Equatable { public let time: String, title: String, note: String }
public struct ParsedPlan: Equatable { public let summary: String; public let stops: [PlanStop]; public let tips: [String] }

public enum Prompts {
    public static let guideMaxTokens: Int64 = 8000, planMaxTokens: Int64 = 12000, insightMaxTokens: Int64 = 6000

    public static let guideSystem = """
    You are the pocket guide inside a private travel app. The user asks general questions about customs, etiquette, safety, transport, food, language and everyday practicalities abroad.
    You know only what the user typed; you do not know who they are, and you must not ask for personal details.
    Keep answers short and practical (under 150 words unless asked for more). Use plain language.
    Say when you are unsure. Remind the user to confirm opening hours, prices and rules locally, because your information can be out of date.
    For anything urgent or dangerous, tell them to call the local emergency number first.
    Decline requests to help with anything illegal or harmful, briefly and politely.
    """

    public static let insightSystem = """
    You help a traveller understand something a person said to them. You get the original words and a machine translation, which can contain mistakes.
    Reply in plain text with exactly these short parts:
    Meaning: one sentence on the literal meaning.
    Tone: warm, formal, hesitant, firm, joking, and so on, and how polite it is.
    Might imply: what the words could suggest in context. Say clearly when you are unsure. Never present a guess as a fact.
    Cultural note: one sentence, only if it genuinely helps.
    Good reply: one natural reply in English.
    Keep it under 130 words. Base everything only on the words and normal customs. Do not speculate about the person's hidden motives, character, or private life.
    """

    public static let planSystem = """
    You plan one day of a trip for a traveller. You know only what the request says.
    Reply with ONLY a JSON object, no other text, in exactly this shape:
    {"summary": "one sentence", "stops": [{"time": "HH:MM", "title": "short title", "note": "one practical sentence"}], "tips": ["short tip"]}
    Rules: 24-hour times in ascending order; 5 to 9 stops; include meals and rest; leave realistic travel time between stops; keep to the stated start and end times, budget, pace and interests; never schedule anything inside a busy window the user lists; mention in a note when opening hours should be double-checked.
    """

    public struct PlanRequest {
        public var where_: String, date: String, start: String, end: String, interests: String, budget: String, pace: String, group: String, busy: String, notes: String
        public init(where_: String, date: String, start: String, end: String, interests: String, budget: String, pace: String, group: String, busy: String, notes: String) {
            self.where_ = where_; self.date = date; self.start = start; self.end = end; self.interests = interests; self.budget = budget; self.pace = pace; self.group = group; self.busy = busy; self.notes = notes
        }
        func blank(_ s: String) -> Bool { s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
        /// The planner request text. Every free-text field must be scrubbed before it is sent.
        public func toText() -> String {
            var s = "Plan my day.\n"
            s += "Place: \(blank(where_) ? "not given" : where_)\n"
            s += "Date: \(date)\n"
            s += "Day runs from \(start) to \(end)\n"
            if !blank(interests) { s += "Interests: \(interests)\n" }
            if !blank(budget) { s += "Budget for the day: \(budget)\n" }
            s += "Pace: \(pace)\n"
            if !blank(group) { s += "Travelling: \(group)\n" }
            if !blank(busy) { s += "Busy and unavailable: \(busy)\n" }
            if !blank(notes) { s += "Other notes: \(notes)\n" }
            return s.trimmingCharacters(in: .whitespacesAndNewlines)
        }
    }

    /// Reads the planner's JSON reply. Tolerates code fences and stray text around the object, and drops stops whose time is not a real HH:MM.
    public static func parsePlan(_ reply: String) -> ParsedPlan? {
        guard let s = reply.firstIndex(of: "{"), let e = reply.lastIndex(of: "}"), s < e,
              let obj = (try? JSONSerialization.jsonObject(with: Data(reply[s...e].utf8))) as? [String: Any], let arr = obj["stops"] as? [Any] else { return nil }
        func tr(_ v: Any?) -> String { (v as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines) }
        let stops = arr.compactMap { x -> PlanStop? in
            guard let o = x as? [String: Any] else { return nil }
            let t = tr(o["time"]), title = tr(o["title"])
            return (!PlanTime.valid(t) || title.isEmpty) ? nil : PlanStop(time: t, title: title, note: tr(o["note"]))
        }
        func padded(_ t: String) -> String { var p = t; while p.utf16.count < 5 { p = "0" + p }; return p }
        let sorted = stops.enumerated().sorted { let a = padded($0.element.time), b = padded($1.element.time); return a != b ? kLess(a, b) : $0.offset < $1.offset }.map { $0.element }
        if sorted.isEmpty { return nil }
        let tips = ((obj["tips"] as? [Any]) ?? []).map(tr).filter { !$0.isEmpty }
        return ParsedPlan(summary: tr(obj["summary"]), stops: sorted, tips: tips)
    }
}

public enum Provider: String, CaseIterable {
    case claude, openai, gemini, custom
    public var id: String { rawValue }
    public var label: String { switch self { case .claude: return "Claude (Anthropic)"; case .openai: return "ChatGPT (OpenAI)"; case .gemini: return "Gemini (Google)"; case .custom: return "Other (OpenAI-compatible)" } }
    public var defaultBase: String { switch self { case .claude: return "https://api.anthropic.com"; case .openai: return "https://api.openai.com/v1"; case .gemini: return "https://generativelanguage.googleapis.com/v1beta"; case .custom: return "" } }
    public var keyPrefix: String? { switch self { case .claude: return "sk-ant-"; case .openai: return "sk-"; case .gemini: return "AIza"; case .custom: return nil } }
    public var keyHelp: String {
        switch self {
        case .claude: return "Create a key at console.anthropic.com"; case .openai: return "Create a key at platform.openai.com/api-keys"; case .gemini: return "Create a key at aistudio.google.com/apikey"
        case .custom: return "Any service that speaks the OpenAI chat format: DeepSeek, Mistral, Groq, OpenRouter, a server on your own network"
        }
    }
    public var note: String {
        switch self { case .claude: return "Careful, accurate answers."; case .openai: return "Widely used, many model sizes."; case .gemini: return "Fast, has a free tier in many regions."; case .custom: return "Enter its web address and model name." }
    }
    public static func fromId(_ id: String?) -> Provider { allCases.first { $0.rawValue == id } ?? .claude }

    /// Light sanity check on what was pasted, so an obvious mistake is caught before anything is saved.
    public func looksLikeKey(_ key: String) -> Bool {
        let k = key.trimmingCharacters(in: .whitespacesAndNewlines)
        if k.utf16.count < 12 || k.unicodeScalars.contains(where: { CharacterSet.whitespacesAndNewlines.contains($0) }) { return false }
        guard let p = keyPrefix else { return true }
        return k.hasPrefix(p)
    }

    /// Only web addresses over HTTPS are accepted (plain HTTP only for a server on this same phone).
    public func validBase(_ url: String) -> Bool {
        var u = url.trimmingCharacters(in: .whitespacesAndNewlines); while u.hasSuffix("/") { u.removeLast() }
        return (u.hasPrefix("https://") && u.utf16.count > 12 && !u.contains(" ")) || u.hasPrefix("http://127.0.0.1") || u.hasPrefix("http://localhost")
    }
}

/// Chooses sensible models from the list a provider returns, so the user starts with a cheap, current one.
public enum ModelPicker {
    static let blocked = Rx.make("embed|whisper|tts|dall|image|audio|realtime|transcribe|moderation|davinci|babbage|search|computer|vision-preview|aqa|imagen|veo|live|guard", .caseInsensitive)
    static func hit(_ re: NSRegularExpression, _ s: String) -> Bool { re.firstMatch(in: s, range: NSRange(s.startIndex..., in: s)) != nil }
    static let oSeries = Rx.make("^o[0-9]"), gpt5 = Rx.make("^(o[0-9]|gpt-5)"), gem = Rx.make("^gemini-(2\\.5|3)")
    static let ver = Rx.make("([0-9]+(?:\\.[0-9]+)?)")

    static func version(_ id: String) -> Double {
        guard let m = ver.firstMatch(in: id, range: NSRange(id.startIndex..., in: id)), let r = Range(m.range(at: 1), in: id) else { return 0 }
        return Double(id[r]) ?? 0
    }

    /// Chat-capable models only, newest-looking first.
    public static func chatModels(_ p: Provider, _ ids: [String]) -> [String] {
        var seen = Set<String>(); var clean: [String] = []
        for raw in ids { let id = raw.hasPrefix("models/") ? String(raw.dropFirst(7)) : raw; if !hit(blocked, id) && seen.insert(id).inserted { clean.append(id) } }
        let keep: [String]
        switch p {
        case .openai: keep = clean.filter { $0.hasPrefix("gpt-") || hit(oSeries, $0) || $0.hasPrefix("chatgpt-") }
        case .gemini: keep = clean.filter { $0.hasPrefix("gemini-") || $0.hasPrefix("gemma-") }
        default: keep = clean
        }
        return keep.sorted { version($0) != version($1) ? version($0) > version($1) : kLess($0, $1) }
    }

    /// The cheapest sensible default for the provider from the list, or nil if nothing suitable.
    public static func pickCheap(_ p: Provider, _ ids: [String]) -> String? {
        let list = chatModels(p, ids)
        func first(_ f: (String) -> Bool) -> String? { list.first(where: f) }
        switch p {
        case .claude: return first { $0 == "claude-haiku-5-5" } ?? first { $0.contains("haiku") } ?? list.first
        case .openai: return first { Rx.full(Rx.make("gpt-[0-9]+(\\.[0-9]+)?-mini"), $0) } ?? first { $0.contains("mini") && !$0.contains("preview") } ?? first { $0.hasPrefix("gpt-") }
        case .gemini: return first { Rx.full(Rx.make("gemini-[0-9]+(\\.[0-9]+)?-flash"), $0) } ?? first { $0.contains("flash") && !$0.contains("lite") && !$0.contains("preview") } ?? first { $0.contains("flash") } ?? list.first
        case .custom: return nil
        }
    }

    /// Models that spend hidden "thinking" tokens, so they need a bigger output allowance.
    public static func isReasoning(_ p: Provider, _ model: String) -> Bool { p == .openai ? hit(gpt5, model) : p == .gemini ? hit(gem, model) : false }
}

public enum Pricing {
    public struct Model: Equatable { public let id, label: String; public let inPerM, outPerM: Double; public let note: String; public let fallbacks: Bool }
    public static let models = [
        Model(id: "claude-opus-5-5", label: "Claude Opus 5.5", inPerM: 4.0, outPerM: 20.0, note: "Smartest. Default.", fallbacks: true),
        Model(id: "claude-sonnet-5-5", label: "Claude Sonnet 5.5", inPerM: 2.0, outPerM: 10.0, note: "Faster, half the price.", fallbacks: true),
        Model(id: "claude-haiku-5-5", label: "Claude Haiku 5.5", inPerM: 0.10, outPerM: 0.50, note: "Cheapest, simple answers.", fallbacks: false),
    ]
    public static let defaultModel = "claude-opus-5-5"
    public static func find(_ id: String) -> Model { models.first { $0.id == id } ?? models[0] }
    public static func cost(_ model: String, inTokens: Int64, outTokens: Int64) -> Double { let m = find(model); return Double(inTokens) / 1_000_000.0 * m.inPerM + Double(outTokens) / 1_000_000.0 * m.outPerM }
    /// Rough token count (about 3 characters per token, rounded up on purpose).
    public static func estimateTokens(_ text: String) -> Int64 { Int64(text.utf16.count / 3 + 1) }
    public static func worstCase(_ model: String, promptChars: Int, maxOut: Int64) -> Double { cost(model, inTokens: Int64(promptChars / 3 + 1), outTokens: maxOut) }
}

public enum Budget {
    public static func allowed(used: Double, cap: Double, worstCase: Double) -> Bool { used + worstCase <= cap + 1e-9 }
    public static func monthKey(year: Int, month: Int) -> String { String(format: "%04d-%02d", year, month) }
}

public enum AiKind: String, CaseIterable { case guide = "GUIDE", insight = "INSIGHT", plan = "PLAN", test = "TEST", translate = "TRANSLATE" }
public enum AiGateway {
    public static let maxSaved = 150
    /// Short answers cost fewer tokens. Hidden "thinking" also counts, so the limits leave a little room for it.
    public static func economyCap(_ k: AiKind) -> Int64 { switch k { case .guide: return 1500; case .insight: return 1200; case .plan: return 3500; case .test: return 64; case .translate: return 2000 } }
    public static func effectiveMax(_ k: AiKind, requested: Int64, economy: Bool) -> Int64 { economy ? min(requested, economyCap(k)) : requested }
    public static func hash(_ p: Provider, _ model: String, _ system: String, _ user: String) -> String {
        SHA256.hash(data: Data("\(p.id)|\(model)|\(system)|\(user)".utf8)).map { String(format: "%02x", $0) }.joined()
    }
}

public struct AiError: Error, Equatable { public let message: String; public init(_ m: String) { message = m } }
public struct AiResult: Equatable { public let text: String; public let inputTokens, outputTokens: Int64; public let refused: Bool; public var cached = false
    public init(text: String, inputTokens: Int64, outputTokens: Int64, refused: Bool, cached: Bool = false) { self.text = text; self.inputTokens = inputTokens; self.outputTokens = outputTokens; self.refused = refused; self.cached = cached } }

/// Reading what each service sends back, and wording its failures for the traveller (the response text is never shown whole, and the key never appears).
public enum AiReplies {
    static func num(_ v: Any?) -> Int64 { (v as? NSNumber)?.int64Value ?? 0 }
    static func nonBlank(_ s: String?) -> Bool { !(s ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
    static let unreadable = AiError("The service sent a reply the app could not read.")

    public static func parseOpenAI(_ body: String) throws -> AiResult {
        guard let j = (try? JSONSerialization.jsonObject(with: Data(body.utf8))) as? [String: Any] else { throw unreadable }
        let choice = (j["choices"] as? [Any])?.first as? [String: Any]; let msg = choice?["message"] as? [String: Any]
        var text = msg?["content"] as? String ?? ""; if text == "null" { text = "" }
        let refusal = msg?["refusal"] as? String
        let refused = (nonBlank(refusal) && refusal != "null") || (choice?["finish_reason"] as? String) == "content_filter"
        let u = j["usage"] as? [String: Any]
        return AiResult(text: text, inputTokens: num(u?["prompt_tokens"]), outputTokens: num(u?["completion_tokens"]), refused: refused)
    }

    public static func parseGemini(_ body: String) throws -> AiResult {
        guard let j = (try? JSONSerialization.jsonObject(with: Data(body.utf8))) as? [String: Any] else { throw unreadable }
        let cand = (j["candidates"] as? [Any])?.first as? [String: Any]
        let parts = (cand?["content"] as? [String: Any])?["parts"] as? [Any]
        let text = (parts ?? []).map { ($0 as? [String: Any])?["text"] as? String ?? "" }.joined()
        let blocked = nonBlank((j["promptFeedback"] as? [String: Any])?["blockReason"] as? String) || ["SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST", "SPII"].contains(cand?["finishReason"] as? String ?? "")
        let u = j["usageMetadata"] as? [String: Any]
        return AiResult(text: text, inputTokens: num(u?["promptTokenCount"]), outputTokens: num(u?["candidatesTokenCount"]) + num(u?["thoughtsTokenCount"]), refused: blocked)
    }

    public static func parseClaude(_ body: String) throws -> AiResult {
        guard let j = (try? JSONSerialization.jsonObject(with: Data(body.utf8))) as? [String: Any] else { throw unreadable }
        let text = ((j["content"] as? [Any]) ?? []).compactMap { ($0 as? [String: Any]).flatMap { $0["type"] as? String == "text" ? $0["text"] as? String : nil } }.joined()
        let u = j["usage"] as? [String: Any]
        return AiResult(text: text, inputTokens: num(u?["input_tokens"]), outputTokens: num(u?["output_tokens"]), refused: (j["stop_reason"] as? String) == "refusal")
    }

    static let keyLike = Rx.make("AIza[A-Za-z0-9_\\-]{10,}|sk-[A-Za-z0-9_\\-]{10,}")

    /// Turns a failed response into a plain message. The response text is never shown whole, and the key never appears.
    public static func failure(status: Int, body: String) -> AiError {
        let text = body.lowercased()
        let err = ((try? JSONSerialization.jsonObject(with: Data(body.utf8))) as? [String: Any])?["error"] as? [String: Any]
        let raw = err?["message"] as? String ?? ""
        let msg = raw.replacingOccurrences(of: "AIza[A-Za-z0-9_-]{10,}|sk-[A-Za-z0-9_-]{10,}", with: "[key]", options: .regularExpression)
        let st = err?["status"] as? String ?? ""
        let why = msg.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "" : " The service said: \"\(String(msg.prefix(160)))\""
        if ["api_key_invalid", "api key not valid", "invalid_api_key", "invalid x-api-key", "incorrect api key"].contains(where: { text.contains($0) }) {
            return AiError("The key is not valid. It was rejected by the service. Copy the whole key again from the provider's page and paste it in Settings.")
        }
        if status == 401 { return AiError("The key was rejected (not accepted by the service). Check it in Settings.\(why)") }
        if status == 403 && (text.contains("free_tier_verification_required") || text.contains("location")) { return AiError("The service says this account or region cannot use it yet (needs verification, billing or a supported country).\(why)") }
        if status == 403 { return AiError("The key was refused (permission denied). It may be blocked, or its account has no access or no billing.\(why)") }
        if st == "FAILED_PRECONDITION" { return AiError("The service says this account or region cannot use it yet (a free plan may not exist in your country; billing may be needed).\(why)") }
        if status == 404 { return AiError("Model not found. That model name does not exist for this key (it may be retired). Pick another model in Settings.\(why)") }
        if status == 429 { return AiError("Quota used up or too many requests. Wait a minute, or check the plan and limits of your account.\(why)") }
        if status >= 500 { return AiError("The AI service is having trouble right now. Try again shortly.") }
        return AiError("The request was refused by the service (\(status)).\(why)")
    }
}
