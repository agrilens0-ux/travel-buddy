import Foundation
import Observation
import TravelMateCore

/// AI settings. Off by default. Each service's key is kept in the iPhone Keychain, is never shown again after saving, never written to backups, and is removed by "Remove key".
@Observable
final class AiSettingsStore {
    private let defaults: UserDefaults
    private let secrets: SecretStore

    init(defaults: UserDefaults = .standard, secrets: SecretStore = KeychainSecretStore(service: "com.travelbuddy.app.ai")) { self.defaults = defaults; self.secrets = secrets; rollover() }

    var enabled: Bool { get { defaults.bool(forKey: "ai_enabled") } set { defaults.set(newValue, forKey: "ai_enabled") } }
    var provider: Provider { get { Provider.fromId(defaults.string(forKey: "ai_provider")) } set { defaults.set(newValue.id, forKey: "ai_provider") } }
    /// Economy mode: cheapest model by default, short answers, low thinking effort, answers remembered.
    var economy: Bool { get { defaults.object(forKey: "ai_economy") as? Bool ?? true } set { defaults.set(newValue, forKey: "ai_economy") } }
    var capUsd: Double { get { defaults.object(forKey: "ai_cap") as? Double ?? 2 } set { defaults.set(newValue, forKey: "ai_cap") } }
    var tokenCap: Int64 { get { defaults.object(forKey: "ai_token_cap") as? Int64 ?? 300_000 } set { defaults.set(newValue, forKey: "ai_token_cap") } }
    var customBase: String { get { defaults.string(forKey: "ai_custom_base") ?? "" } set { var u = newValue.trimmingCharacters(in: .whitespacesAndNewlines); while u.hasSuffix("/") { u.removeLast() }; defaults.set(u, forKey: "ai_custom_base") } }

    private func keyName(_ p: Provider) -> String { "key.\(p.id)" }
    func hasKey(_ p: Provider? = nil) -> Bool { apiKey(p ?? provider) != nil }
    func apiKey(_ p: Provider? = nil) -> String? { secrets.get(keyName(p ?? provider)).flatMap { String(data: $0, encoding: .utf8) } }
    func keyHint(_ p: Provider? = nil) -> String { apiKey(p).map { "…" + $0.suffix(4) } ?? "" }
    /// True only when the key can be read back, so a failed write is never reported as saved.
    @discardableResult func setApiKey(_ p: Provider, _ key: String) -> Bool { secrets.set(keyName(p), Data(key.trimmingCharacters(in: .whitespacesAndNewlines).utf8)) && hasKey(p) }
    func clearKey(_ p: Provider? = nil) { secrets.remove(keyName(p ?? provider)) }

    func chosenModel(_ p: Provider? = nil) -> String? { let m = defaults.string(forKey: "ai_model_\((p ?? provider).id)"); return (m ?? "").isEmpty ? nil : m }
    func setModel(_ p: Provider, _ id: String) { defaults.set(id.trimmingCharacters(in: .whitespacesAndNewlines), forKey: "ai_model_\(p.id)") }
    /// The model that will actually be used: the chosen one, else a cheap default for the service.
    func model(_ p: Provider? = nil) -> String {
        let p = p ?? provider
        if let m = chosenModel(p) { return m }
        return AiRequests.defaultModel(p, economy: economy)
    }
    func baseUrl(_ p: Provider? = nil) -> String { let p = p ?? provider; return p == .custom ? customBase : p.defaultBase }

    func priceIn(_ p: Provider? = nil) -> Double { let p = p ?? provider; return p == .claude ? Pricing.find(model(p)).inPerM : defaults.double(forKey: "ai_pin_\(p.id)") }
    func priceOut(_ p: Provider? = nil) -> Double { let p = p ?? provider; return p == .claude ? Pricing.find(model(p)).outPerM : defaults.double(forKey: "ai_pout_\(p.id)") }
    func setPrices(_ p: Provider, inPerM: Double, outPerM: Double) { defaults.set(inPerM, forKey: "ai_pin_\(p.id)"); defaults.set(outPerM, forKey: "ai_pout_\(p.id)") }
    func pricesKnown(_ p: Provider? = nil) -> Bool { priceIn(p) > 0 || priceOut(p) > 0 }
    func cost(_ p: Provider, _ i: Int64, _ o: Int64) -> Double { Double(i) / 1_000_000 * priceIn(p) + Double(o) / 1_000_000 * priceOut(p) }

    // this month's usage, all services together
    static func monthKey(_ d: Date = Date()) -> String { let c = Calendar(identifier: .gregorian).dateComponents([.year, .month], from: d); return Budget.monthKey(year: c.year!, month: c.month!) }
    private func rollover(_ now: Date = Date()) {
        if defaults.string(forKey: "ai_month") != Self.monthKey(now) { defaults.set(Self.monthKey(now), forKey: "ai_month"); defaults.set(0.0, forKey: "ai_used"); defaults.set(0, forKey: "ai_tin"); defaults.set(0, forKey: "ai_tout"); defaults.set(0, forKey: "ai_cached") }
    }
    func usedUsd() -> Double { rollover(); return defaults.double(forKey: "ai_used") }
    func usedTokens() -> (Int64, Int64) { rollover(); return (Int64(defaults.integer(forKey: "ai_tin")), Int64(defaults.integer(forKey: "ai_tout"))) }
    func usedTokensTotal() -> Int64 { let u = usedTokens(); return u.0 + u.1 }
    func cacheHits() -> Int { rollover(); return defaults.integer(forKey: "ai_cached") }
    func noteCacheHit() { rollover(); defaults.set(cacheHits() + 1, forKey: "ai_cached") }
    @discardableResult func record(_ p: Provider, _ i: Int64, _ o: Int64) -> Double {
        rollover(); let c = cost(p, i, o)
        defaults.set(defaults.double(forKey: "ai_used") + c, forKey: "ai_used"); defaults.set(defaults.integer(forKey: "ai_tin") + Int(i), forKey: "ai_tin"); defaults.set(defaults.integer(forKey: "ai_tout") + Int(o), forKey: "ai_tout"); return c
    }
    func resetUsage() { for k in ["ai_used", "ai_tin", "ai_tout", "ai_cached"] { defaults.set(0, forKey: k) }; defaults.set(Self.monthKey(), forKey: "ai_month") }
    /// Removes every key and setting, e.g. when the app is wiped.
    func wipe() { for p in Provider.allCases { clearKey(p) }; for k in defaults.dictionaryRepresentation().keys where k.hasPrefix("ai_") { defaults.removeObject(forKey: k) } }
}

/// Answers kept on the phone, so a repeat question is free and works offline. At most 150, and none older than 30 days (a day-plan, 1 day).
final class AiCache {
    struct Entry: Codable, Equatable { var hash: String; var kind: String; var question: String; var answer: String; var time: Int64 }
    private(set) var entries: [Entry] = []
    private let url: URL
    init(directory: URL) {
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        url = directory.appendingPathComponent("ai-cache.json")
        if let d = try? Data(contentsOf: url), let v = try? JSONDecoder().decode([Entry].self, from: d) { entries = v }
    }
    private func save() { if let d = try? JSONEncoder().encode(entries) { try? d.write(to: url, options: [.atomic, .completeFileProtection]) } }
    func get(_ hash: String) -> Entry? { entries.first { $0.hash == hash } }
    func put(_ e: Entry) { entries.removeAll { $0.hash == e.hash }; entries.append(e); if entries.count > AiGateway.maxSaved { entries = Array(entries.sorted { $0.time > $1.time }.prefix(AiGateway.maxSaved)) }; save() }
    func prune(before: Int64) { entries.removeAll { $0.time < before }; save() }
    func clear() { entries = []; save() }
}

/// One way to send a web request, so tests can answer without the internet.
typealias HttpSend = (URLRequest) async throws -> (Data, Int)
func urlSessionSend(_ r: URLRequest) async throws -> (Data, Int) { let (d, resp) = try await URLSession.shared.data(for: r); return (d, (resp as? HTTPURLResponse)?.statusCode ?? 0) }

enum AiEffort { case low, medium }

/// Talks to each service in its own format. The key is only ever sent to that service.
struct AiBackend {
    let provider: Provider; let base: String; let send: HttpSend
    static let noNet = AiError("No internet connection, or the service could not be reached.")

    func request(_ method: String, _ path: String, key: String, body: [String: Any]? = nil) -> URLRequest {
        var r = URLRequest(url: URL(string: base + path)!, timeoutInterval: method == "GET" ? 30 : 60); r.httpMethod = method
        switch provider {
        case .claude: r.setValue(key, forHTTPHeaderField: "x-api-key"); r.setValue("2023-06-01", forHTTPHeaderField: "anthropic-version")
        case .gemini: r.setValue(key, forHTTPHeaderField: "x-goog-api-key")
        default: r.setValue("Bearer \(key)", forHTTPHeaderField: "Authorization")
        }
        if let b = body { r.setValue("application/json", forHTTPHeaderField: "Content-Type"); r.httpBody = try? JSONSerialization.data(withJSONObject: b, options: [.sortedKeys]) }
        return r
    }

    func call(_ r: URLRequest) async throws -> (Data, Int) { do { return try await send(r) } catch { throw Self.noNet } }

    func openAIBody(model: String, system: String, user: String, maxTokens: Int64, effort: AiEffort, economy: Bool, withEffort: Bool, officialStyle: Bool) -> [String: Any] {
        var b: [String: Any] = ["model": model, "messages": [["role": "system", "content": system], ["role": "user", "content": user]], officialStyle ? "max_completion_tokens" : "max_tokens": maxTokens]
        if withEffort { b["reasoning_effort"] = (economy || effort == .low) ? "low" : "medium" }
        return b
    }

    func geminiBody(system: String, user: String, maxTokens: Int64, noThinking: Bool) -> [String: Any] {
        // newer models think silently and that counts against the limit, so leave room for it
        let out: Int64 = noThinking ? maxTokens : Swift.max(maxTokens, 1024)
        var cfg: [String: Any] = ["maxOutputTokens": out]; if noThinking { cfg["thinkingConfig"] = ["thinkingBudget": 0] }
        return ["systemInstruction": ["parts": [["text": system]]], "contents": [["role": "user", "parts": [["text": user]]]], "generationConfig": cfg]
    }

    func ask(key: String, model: String, system: String, user: String, maxTokens: Int64, effort: AiEffort, economy: Bool) async throws -> AiResult {
        func text(_ d: Data) -> String { String(decoding: d, as: UTF8.self) }
        switch provider {
        case .openai, .custom:
            let official = provider == .openai
            let reasoning = official && ModelPicker.isReasoning(.openai, model)
            var (d, s) = try await call(request("POST", "/chat/completions", key: key, body: openAIBody(model: model, system: system, user: user, maxTokens: maxTokens, effort: effort, economy: economy, withEffort: reasoning, officialStyle: official)))
            if s == 400, ["reasoning_effort", "max_tokens", "max_completion_tokens"].contains(where: { text(d).contains($0) }) {      // some models reject a setting: retry once with the plainest request
                (d, s) = try await call(request("POST", "/chat/completions", key: key, body: openAIBody(model: model, system: system, user: user, maxTokens: maxTokens, effort: effort, economy: economy, withEffort: false, officialStyle: !official)))
            }
            guard (200...299).contains(s) else { throw AiReplies.failure(status: s, body: text(d)) }
            return try AiReplies.parseOpenAI(text(d))
        case .gemini:
            let path = "/models/" + (model.hasPrefix("models/") ? String(model.dropFirst(7)) : model) + ":generateContent"
            let canSkip = AiRequests.geminiCanSkipThinking(model: model, economy: economy, low: effort == .low)
            var (d, s) = try await call(request("POST", path, key: key, body: geminiBody(system: system, user: user, maxTokens: maxTokens, noThinking: canSkip)))
            if s == 400, canSkip, text(d).lowercased().contains("thinking") { (d, s) = try await call(request("POST", path, key: key, body: geminiBody(system: system, user: user, maxTokens: maxTokens, noThinking: false))) }
            guard (200...299).contains(s) else { throw AiReplies.failure(status: s, body: text(d)) }
            return try AiReplies.parseGemini(text(d))
        case .claude:
            let (d, s) = try await call(request("POST", "/v1/messages", key: key, body: ["model": model, "max_tokens": maxTokens, "system": system, "messages": [["role": "user", "content": user]]]))
            guard (200...299).contains(s) else { throw AiReplies.failure(status: s, body: text(d)) }
            return try AiReplies.parseClaude(text(d))
        }
    }

    /// The models this key can use. Listing costs nothing, so it doubles as a free key check.
    func listModels(key: String) async throws -> [String] {
        func json(_ d: Data) -> [String: Any]? { (try? JSONSerialization.jsonObject(with: d)) as? [String: Any] }
        switch provider {
        case .gemini:
            var out: [String] = []; var token: String? = nil
            for _ in 0..<3 {
                let (d, s) = try await call(request("GET", "/models?pageSize=200" + (token.map { "&pageToken=\($0)" } ?? ""), key: key))
                guard (200...299).contains(s) else { throw AiReplies.failure(status: s, body: String(decoding: d, as: UTF8.self)) }
                guard let j = json(d) else { return out }
                for m in (j["models"] as? [[String: Any]]) ?? [] {
                    let methods = m["supportedGenerationMethods"] as? [String]
                    if (methods == nil || methods!.contains("generateContent")), let n = m["name"] as? String, !n.isEmpty { out.append(n) }
                }
                token = (j["nextPageToken"] as? String).flatMap { $0.isEmpty ? nil : $0 }
                if token == nil { return out }
            }
            return out
        case .claude:
            let (d, s) = try await call(request("GET", "/v1/models?limit=100", key: key))
            guard (200...299).contains(s) else { throw AiReplies.failure(status: s, body: String(decoding: d, as: UTF8.self)) }
            return ((json(d)?["data"] as? [[String: Any]]) ?? []).compactMap { $0["id"] as? String }
        default:
            let (d, s) = try await call(request("GET", "/models", key: key))
            guard (200...299).contains(s) else { throw AiReplies.failure(status: s, body: String(decoding: d, as: UTF8.self)) }
            return ((json(d)?["data"] as? [[String: Any]]) ?? []).compactMap { ($0["id"] as? String).flatMap { $0.isEmpty ? nil : $0 } }
        }
    }
}

/// The one place every AI request goes through: picks the service, keeps answers short in economy mode, refuses to pass the monthly limit,
/// remembers answers, and keeps this month's usage.
final class AiGatewayService {
    let settings: AiSettingsStore; let cache: AiCache
    private let make: (Provider, String) -> AiBackend
    private let day: Int64 = 86_400_000

    init(settings: AiSettingsStore, cache: AiCache, send: @escaping HttpSend = urlSessionSend) {
        self.settings = settings; self.cache = cache
        make = { p, base in AiBackend(provider: p, base: base, send: send) }
    }

    private func systemFor(_ s: String, _ kind: AiKind) -> String { settings.economy && kind != .translate ? s + "\nBe brief: use as few words as possible while staying accurate and useful." : s }

    func cachedAnswer(_ kind: AiKind, system: String, user: String, now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) -> AiCache.Entry? {
        if kind == .test || kind == .translate { return nil }
        let p = settings.provider
        guard let e = cache.get(AiGateway.hash(p, settings.model(p), systemFor(system, kind), user)) else { return nil }
        return now - e.time <= (kind == .plan ? day : 30 * day) ? e : nil
    }

    func ask(_ kind: AiKind, system: String, user: String, maxTokens: Int64, effort: AiEffort, now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) async throws -> AiResult {
        let p = settings.provider; let model = settings.model(p); let sys = systemFor(system, kind)
        if let e = cachedAnswer(kind, system: system, user: user, now: now) { settings.noteCacheHit(); return AiResult(text: e.answer, inputTokens: 0, outputTokens: 0, refused: false, cached: true) }
        guard let key = settings.apiKey(p) else { throw AiError("No API key saved for \(p.label). Add it in AI settings.") }
        if model.isEmpty { throw AiError("Choose a model for \(p.label) in AI settings.") }
        if p == .custom && !p.validBase(settings.customBase) { throw AiError("Enter the service's web address (it must start with https://) in AI settings.") }
        let max = AiGateway.effectiveMax(kind, requested: maxTokens, economy: settings.economy)
        if settings.usedTokensTotal() + Pricing.estimateTokens(sys + user) + max > settings.tokenCap { throw AiError("This could pass your monthly limit of \(settings.tokenCap / 1000)K tokens. Raise it in AI settings, or turn on economy mode.") }
        let r = try await make(p, settings.baseUrl(p)).ask(key: key, model: model, system: sys, user: user, maxTokens: max, effort: settings.economy ? .low : effort, economy: settings.economy)
        settings.record(p, r.inputTokens, r.outputTokens)
        if kind != .test && kind != .translate && !r.refused && !r.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            cache.put(AiCache.Entry(hash: AiGateway.hash(p, model, sys, user), kind: kind.rawValue, question: user, answer: r.text.trimmingCharacters(in: .whitespacesAndNewlines), time: now))
        }
        return r
    }

    func listModels(_ p: Provider? = nil) async throws -> [String] {
        let p = p ?? settings.provider
        guard let key = settings.apiKey(p) else { throw AiError("Save a key for \(p.label) first.") }
        if p == .custom && !p.validBase(settings.customBase) { throw AiError("Enter the web address first (it must start with https://).") }
        let ids = try await make(p, settings.baseUrl(p)).listModels(key: key)
        let chat = ModelPicker.chatModels(p, ids); return chat.isEmpty ? ids : chat
    }

    /// Removes saved answers older than 30 days. Called when the app opens.
    func tidy(now: Int64 = Int64(Date().timeIntervalSince1970 * 1000)) { cache.prune(before: now - 30 * day) }
}
