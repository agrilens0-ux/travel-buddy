import Foundation

// Swift port of the request building in ai/Backends.kt, ai/GuidePhoto.kt and logic/CameraSummary.kt.
// Proven by the cases of Android's AiRequestsTest (see AiRequestsTests.swift).

public enum AiRequests {
    static func json(_ o: [String: Any]) -> String { String(decoding: (try? JSONSerialization.data(withJSONObject: o, options: [.sortedKeys])) ?? Data(), as: UTF8.self) }
    static func bare(_ model: String) -> String { model.hasPrefix("models/") ? String(model.dropFirst(7)) : model }

    /// The model used when the user has not chosen one.
    public static func defaultModel(_ p: Provider, economy: Bool) -> String {
        switch p {
        case .claude: return economy ? "claude-haiku-5-5" : Pricing.defaultModel
        case .openai: return "gpt-5-mini"
        case .gemini: return "gemini-flash-latest"   // always points at the current Flash
        case .custom: return ""
        }
    }

    // MARK: Gemini

    /// The request web address. The key goes in the x-goog-api-key header, never in the address.
    public static func geminiUrl(base: String, model: String) -> String {
        var b = base; while b.hasSuffix("/") { b.removeLast() }
        return "\(b)/models/\(bare(model)):generateContent"
    }

    /// Only the 2.5 flash family accepts "thinkingBudget: 0". Other models are left alone so they never reject the request.
    public static func geminiCanSkipThinking(model: String, economy: Bool, low: Bool) -> Bool {
        (economy || low) && bare(model).hasPrefix("gemini-2.5") && !model.contains("pro")
    }

    public static func geminiBody(system: String, user: String, jpeg: Data?, maxTokens: Int64, noThinking: Bool) -> String {
        var parts: [[String: Any]] = [["text": user]]
        if let j = jpeg { parts.append(["inline_data": ["mime_type": "image/jpeg", "data": j.base64EncodedString()]]) }
        // Newer models think silently and that counts against the limit, so leave room for it.
        var gen: [String: Any] = ["maxOutputTokens": noThinking ? maxTokens : max(maxTokens, 1024)]
        if noThinking { gen["thinkingConfig"] = ["thinkingBudget": 0] }
        return json(["systemInstruction": ["parts": [["text": system]]], "contents": [["role": "user", "parts": parts]], "generationConfig": gen])
    }

    // MARK: OpenAI and compatible

    public static func openAiImageBody(model: String, system: String, user: String, jpeg: Data, maxTokens: Int64, official: Bool) -> String {
        let content: [[String: Any]] = [["type": "text", "text": user], ["type": "image_url", "image_url": ["url": "data:image/jpeg;base64," + jpeg.base64EncodedString()]]]
        return json(["model": model,
                     "messages": [["role": "system", "content": system], ["role": "user", "content": content]],
                     (official ? "max_completion_tokens" : "max_tokens"): max(maxTokens, 1500)])
    }

    // MARK: Claude

    public static func claudeImageBody(model: String, system: String, user: String, jpeg: Data, maxTokens: Int64) -> String {
        let content: [[String: Any]] = [["type": "image", "source": ["type": "base64", "media_type": "image/jpeg", "data": jpeg.base64EncodedString()]], ["type": "text", "text": user]]
        return json(["model": model, "max_tokens": maxTokens, "system": system, "messages": [["role": "user", "content": content]]])
    }
}

/// Pure helpers for the Guide's camera option (photograph a monument, place, object or sign and have it explained).
public enum GuidePhoto {
    public static let maxEdge = 1280
    public static let maxTokens: Int64 = 1500

    public static let system = """
    You are the pocket guide inside a private travel app. The traveller sends you ONE photo of a monument, building, place, object, artwork, dish or sign.
    Explain it in plain, friendly language. Use exactly these short headings:
    What it is: the name if you can tell, and what kind of thing it is.
    History: the main facts about its past, in a few sentences.
    Why it matters: why people care about it.
    Visiting tips: practical tips (best time, dress or behaviour rules, tickets, safety) if it is a place; how to use or respect it if it is an object.
    Rules: if you are not sure what it is, say so clearly and describe what you can see, then say what would help (a closer photo, a sign with a name). Never invent a name or a date.
    If the photo shows readable text, translate the important part into English.
    Do not identify real people from their faces; if the photo is mostly a person, say you cannot identify people and describe the setting instead.
    Remind the traveller to check opening hours, prices and rules locally. Keep it under 300 words.
    """

    public static func question(_ where_: String) -> String {
        where_.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "What is this? Please explain it." : "I took this photo in \(where_). What is this? Please explain it."
    }

    /// The size to shrink a photo to so it uploads quickly and costs few tokens. Never enlarges.
    public static func targetSize(_ width: Int, _ height: Int, maxEdge: Int = GuidePhoto.maxEdge) -> (Int, Int) {
        if width <= 0 || height <= 0 { return (1, 1) }
        let big = max(width, height)
        if big <= maxEdge { return (width, height) }
        let s = Double(maxEdge) / Double(big)
        func r(_ v: Int) -> Int { max(1, Int((Double(v) * s + 0.5).rounded(.down))) }   // Kotlin Math.round: half up
        return (r(width), r(height))
    }

    /// Power-of-two decode factor, so a huge photo is never fully loaded into memory.
    public static func sampleSize(_ width: Int, _ height: Int, maxEdge: Int = GuidePhoto.maxEdge) -> Int {
        var n = 1, big = max(width, height)
        while big / 2 >= maxEdge { big /= 2; n *= 2 }
        return n
    }

    /// What the offline fallback shows: only the text found on the phone, with an honest explanation.
    public static func offlineText(_ blocks: [String]) -> String {
        let text = blocks.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }.joined(separator: "\n")
        if text.isEmpty { return "No readable text was found in this photo. Without the internet and your AI key, the app cannot recognise what the photo shows." }
        return "Text found in the photo (read on this phone):\n\(text)\n\nWithout the internet the app cannot recognise what the photo shows. It can only read writing. Connect to the internet to get the full explanation."
    }

    /// One-line statement shown before sending, so nobody is surprised.
    public static func sendNotice(_ providerLabel: String) -> String {
        "Tap Send and this photo is uploaded to \(providerLabel) (the AI service you chose) with your key. Travel Buddy has no server and does not keep a copy."
    }
}

/// Pure helpers for showing a photo's text as ONE summary instead of one box per line.
public enum CameraSummary {
    static func tidy(_ blocks: [String]) -> [String] { blocks.map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty } }

    /// All the text of the photo, in reading order, as one text.
    public static func joinOriginal(_ blocks: [String]) -> String { tidy(blocks).joined(separator: "\n") }

    /// Splits the blocks into a few big pieces (each up to `max` UTF-16 units, never cutting a block in the middle unless one block alone is longer).
    public static func chunks(_ blocks: [String], max limit: Int = 1500) -> [String] {
        var out: [String] = []; var cur: [UInt16] = []
        func flush() { if !cur.isEmpty { out.append(String(decoding: cur, as: UTF16.self)); cur = [] } }
        for b in tidy(blocks) {
            let u = Array(b.utf16)
            if u.count > limit {
                flush()
                var i = 0
                while i < u.count { out.append(String(decoding: u[i..<min(i + limit, u.count)], as: UTF16.self)); i += limit }
                continue
            }
            if !cur.isEmpty && cur.count + 1 + u.count > limit { flush() }
            if !cur.isEmpty { cur.append(10) }
            cur.append(contentsOf: u)
        }
        flush()
        return out
    }

    /// Joins translated pieces back into the single translation text.
    public static func joinTranslated(_ parts: [String]) -> String { joinOriginal(parts) }
}
