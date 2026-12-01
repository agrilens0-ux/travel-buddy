import Foundation

// Swift port of logic/CameraOverlay.kt: the maths behind the live camera overlay (following text blocks from frame to frame, keeping their
// translation, placing the translated text over each block). Pure, no camera code. Colours are ARGB in an Int (0xFFRRGGBB).
// Proven by the cases of Android's CameraOverlayTest (see CameraOverlayTests.swift).

/// One piece of text the reader found in a frame: its centre, size and tilt in the upright picture (pixels).
public struct Det: Equatable {
    public var text: String, cx: Float, cy: Float, w: Float, h: Float, angle: Float, bg: Int?
    public init(_ text: String, cx: Float, cy: Float, w: Float, h: Float, angle: Float = 0, bg: Int? = nil) { self.text = text; self.cx = cx; self.cy = cy; self.w = w; self.h = h; self.angle = angle; self.bg = bg }
}

/// A text block followed from frame to frame. Box values are smoothed so the overlay does not jitter.
public struct Track: Equatable {
    public var id: Int64, text: String, cx: Float, cy: Float, w: Float, h: Float, angle: Float, bg: Int?, translated: String?, lastSeen: Int64, visible: Bool
    public init(id: Int64, text: String, cx: Float, cy: Float, w: Float, h: Float, angle: Float, bg: Int?, translated: String?, lastSeen: Int64, visible: Bool) {
        self.id = id; self.text = text; self.cx = cx; self.cy = cy; self.w = w; self.h = h; self.angle = angle; self.bg = bg; self.translated = translated; self.lastSeen = lastSeen; self.visible = visible
    }
}

public enum CameraOverlay {
    /// How long a block stays on screen after the reader stops seeing it (so a missed frame does not flicker).
    public static let graceMs: Int64 = 700

    static let ws = "[ \\t\\n\\x{0B}\\x{0C}\\r]+"
    public static func normalize(_ text: String) -> String { text.trimmingCharacters(in: .whitespacesAndNewlines).replacingOccurrences(of: ws, with: " ", options: .regularExpression) }

    /// The cache key for a translation: same text and same language pair always give the same key.
    public static func cacheKey(_ text: String, from: String, to: String) -> String { "\(from)>\(to)\u{00}\(normalize(text))" }

    /// Edit distance between two short strings (case-sensitive), counted in UTF-16 units like Android.
    public static func distance(_ a: String, _ b: String) -> Int {
        if a == b { return 0 }
        let x = Array(a.utf16), y = Array(b.utf16)
        if x.isEmpty { return y.count }
        if y.isEmpty { return x.count }
        var prev = Array(0...y.count), cur = [Int](repeating: 0, count: y.count + 1)
        for i in 1...x.count {
            cur[0] = i
            for j in 1...y.count { cur[j] = min(min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (x[i - 1] == y[j - 1] ? 0 : 1)) }
            swap(&prev, &cur)
        }
        return prev[y.count]
    }

    /// True when two readings are the same text apart from a letter or two the reader got wrong this frame (no new translation needed).
    public static func sameText(_ a: String, _ b: String) -> Bool {
        let x = normalize(a), y = normalize(b)
        if x == y { return true }
        let longest = max(x.utf16.count, y.utf16.count)
        if longest == 0 { return true }
        return Float(distance(x, y)) / Float(longest) <= 0.15
    }

    /// Overlap of two boxes (axis-aligned, from centre and size), 0..1.
    public static func overlap(_ a: Track, _ b: Det) -> Float {
        let ix = max(0, min(a.cx + a.w / 2, b.cx + b.w / 2) - max(a.cx - a.w / 2, b.cx - b.w / 2))
        let iy = max(0, min(a.cy + a.h / 2, b.cy + b.h / 2) - max(a.cy - a.h / 2, b.cy - b.h / 2))
        let inter = ix * iy
        let union = a.w * a.h + b.w * b.h - inter
        return union <= 0 ? 0 : inter / union
    }

    public static func lerp(_ old: Float, _ new: Float, _ k: Float) -> Float { old + (new - old) * k }

    public static func lerpAngle(_ old: Float, _ new: Float, _ k: Float) -> Float {
        var d = (new - old).truncatingRemainder(dividingBy: 360)
        if d > 180 { d -= 360 }
        if d < -180 { d += 360 }
        return old + d * k
    }

    public static func lerpColor(_ old: Int?, _ new: Int?, _ k: Float) -> Int? {
        guard let o = old else { return new }
        guard let n = new else { return old }
        func ch(_ shift: Int) -> Int { min(max(Int(lerp(Float((o >> shift) & 0xFF), Float((n >> shift) & 0xFF), k)), 0), 255) }
        return (0xFF << 24) | (ch(16) << 16) | (ch(8) << 8) | ch(0)
    }

    /// Angle in degrees of the text baseline from two corner points. Tiny tilts are ignored: they only make text look wobbly.
    public static func angleOf(_ x0: Float, _ y0: Float, _ x1: Float, _ y1: Float) -> Float {
        let a = Float(atan2(Double(y1 - y0), Double(x1 - x0)) * 180 / Double.pi)
        return abs(a) < 1.5 ? 0 : a
    }

    /// Builds a Det from four corner points (x,y pairs: top-left, top-right, bottom-right, bottom-left), or nil if they are not 8 numbers.
    public static func detFromCorners(_ text: String, _ c: [Float], bg: Int? = nil) -> Det? {
        if c.count < 8 { return nil }
        let w = hypot(c[2] - c[0], c[3] - c[1]), h = hypot(c[6] - c[0], c[7] - c[1])
        if w <= 0 || h <= 0 { return nil }
        return Det(text, cx: (c[0] + c[2] + c[4] + c[6]) / 4, cy: (c[1] + c[3] + c[5] + c[7]) / 4, w: w, h: h, angle: angleOf(c[0], c[1], c[2], c[3]), bg: bg)
    }

    public struct Fit: Equatable { public let scale: Float, dx: Float, dy: Float }
    /// Where the upright picture (pw x ph) lands in a view (vw x vh) when it is scaled to fill and centred (what the preview does).
    public static func fillCenter(_ pw: Float, _ ph: Float, _ vw: Float, _ vh: Float, contain: Bool = false) -> Fit {
        if pw <= 0 || ph <= 0 { return Fit(scale: 1, dx: 0, dy: 0) }
        let s = contain ? min(vw / pw, vh / ph) : max(vw / pw, vh / ph)
        return Fit(scale: s, dx: (vw - pw * s) / 2, dy: (vh - ph * s) / 2)
    }

    /// Biggest text size that lets `chars` letters fit in a w x h box, wrapping onto lines; at least `minSize`.
    public static func fitSize(_ chars: Int, _ w: Float, _ h: Float, minSize: Float = 6, maxSize: Float = 64, charWidth: Float = 0.55, lineHeight: Float = 1.2) -> Float {
        if chars <= 0 || w <= 0 || h <= 0 { return minSize }
        var s = maxSize
        while s > minSize {
            let perLine = max(1, Int(w / (s * charWidth)))
            let lines = Int((Double(chars) / Double(perLine)).rounded(.up))
            if Float(lines) * s * lineHeight <= h { return s }
            s -= 0.5
        }
        return minSize
    }

    /// Black or white text, whichever reads better on this background (ARGB).
    public static func textColorFor(_ bg: Int) -> Int {
        let r = (bg >> 16) & 0xFF, g = (bg >> 8) & 0xFF, b = bg & 0xFF
        let lum = 0.299 * Double(r) + 0.587 * Double(g) + 0.114 * Double(b)
        return lum > 150 ? 0xFF111111 : 0xFFFFFFFF
    }

    /// Median colour of the pixels sampled in a ring just outside a box: where the text sits on its background.
    public static func sampleBackground(_ d: Det, _ pw: Int, _ ph: Int, pixel: (Int, Int) -> Int?) -> Int? {
        let m = max(2, d.h * 0.2)
        let hw = d.w / 2 + m, hh = d.h / 2 + m
        let pts: [(Float, Float)] = [(-1, -1), (0, -1), (1, -1), (-1, 0), (1, 0), (-1, 1), (0, 1), (1, 1)]
        let rad = Double(d.angle) * Double.pi / 180
        let cs = Float(cos(rad)), sn = Float(sin(rad))
        var rs: [Int] = [], gs: [Int] = [], bs: [Int] = []
        for (ux, uy) in pts {
            let lx = ux * hw, ly = uy * hh
            let x = Int(d.cx + lx * cs - ly * sn), y = Int(d.cy + lx * sn + ly * cs)
            if x < 0 || y < 0 || x >= pw || y >= ph { continue }
            guard let c = pixel(x, y) else { continue }
            rs.append((c >> 16) & 0xFF); gs.append((c >> 8) & 0xFF); bs.append(c & 0xFF)
        }
        if rs.count < 3 { return nil }
        func med(_ l: [Int]) -> Int { l.sorted()[l.count / 2] }
        return (0xFF << 24) | (med(rs) << 16) | (med(gs) << 8) | med(bs)
    }

    /// Where a point of the upright picture sits in the raw sensor image (rotation 0, 90, 180 or 270).
    public static func uprightToRaw(_ x: Int, _ y: Int, _ uprightW: Int, _ uprightH: Int, rotation: Int) -> (Int, Int) {
        switch ((rotation % 360) + 360) % 360 {
        case 90: return (y, uprightW - 1 - x)
        case 180: return (uprightW - 1 - x, uprightH - 1 - y)
        case 270: return (uprightH - 1 - y, x)
        default: return (x, y)
        }
    }

    /// One YUV pixel (BT.601, full range) as ARGB.
    public static func yuvToArgb(_ y: Int, _ u: Int, _ v: Int) -> Int {
        let yy = Float(y), uu = Float(u) - 128, vv = Float(v) - 128
        func c(_ f: Float) -> Int { min(max(Int(f), 0), 255) }
        return (0xFF << 24) | (c(yy + 1.402 * vv) << 16) | (c(yy - 0.344 * uu - 0.714 * vv) << 8) | c(yy + 1.772 * uu)
    }
}

/// Follows text blocks from frame to frame. A new reading is matched to an existing block by position (or by equal text nearby), the block
/// moves smoothly, the translation is kept while the text is unchanged, and a block that is no longer seen stays for `graceMs` before it goes.
public final class BlockTracker {
    private let smooth: Float
    private var nextId: Int64 = 1
    private var tracks: [Track] = []
    public init(smooth: Float = 0.5) { self.smooth = smooth }

    public func current() -> [Track] { tracks }
    public func clear() { tracks = [] }

    /// Feeds the blocks read in one frame at time `now` (ms). Returns the blocks to draw.
    @discardableResult
    public func update(now: Int64, dets: [Det], translations: (String) -> String?) -> [Track] {
        var used = [Bool](repeating: false, count: tracks.count)
        var fresh: [Track] = []
        for d in dets {
            if CameraOverlay.normalize(d.text).isEmpty { continue }
            var best = -1; var bestScore: Float = 0
            for i in tracks.indices {
                if used[i] { continue }
                var s = CameraOverlay.overlap(tracks[i], d)
                if s < 0.3 && CameraOverlay.sameText(tracks[i].text, d.text) {
                    let dist = hypot(tracks[i].cx - d.cx, tracks[i].cy - d.cy)
                    if dist < max(tracks[i].h, d.h) * 3 { s = 0.3 }
                }
                if s >= 0.3 && s > bestScore { best = i; bestScore = s }
            }
            if best >= 0 {
                used[best] = true
                var o = tracks[best]
                let same = CameraOverlay.sameText(o.text, d.text)
                let text = same ? o.text : d.text
                let tr = same ? (o.translated ?? translations(text)) : translations(text)
                o.text = text
                o.cx = CameraOverlay.lerp(o.cx, d.cx, smooth); o.cy = CameraOverlay.lerp(o.cy, d.cy, smooth)
                o.w = CameraOverlay.lerp(o.w, d.w, smooth); o.h = CameraOverlay.lerp(o.h, d.h, smooth)
                o.angle = CameraOverlay.lerpAngle(o.angle, d.angle, smooth)
                o.bg = CameraOverlay.lerpColor(o.bg, d.bg, smooth)
                o.translated = tr; o.lastSeen = now; o.visible = true
                tracks[best] = o
            } else {
                fresh.append(Track(id: nextId, text: d.text, cx: d.cx, cy: d.cy, w: d.w, h: d.h, angle: d.angle, bg: d.bg, translated: translations(d.text), lastSeen: now, visible: true))
                nextId += 1
            }
        }
        var kept: [Track] = []
        for i in tracks.indices {
            var t = tracks[i]
            if i < used.count && used[i] { kept.append(t) }
            else if now - t.lastSeen <= CameraOverlay.graceMs { t.visible = false; kept.append(t) }
        }
        tracks = kept + fresh
        return tracks
    }

    /// A translation arrived: give it to every block whose text is the same.
    public func setTranslation(_ text: String, _ translated: String) {
        for i in tracks.indices where CameraOverlay.sameText(tracks[i].text, text) { tracks[i].translated = translated }
    }

    /// Drops blocks that have been gone longer than the grace time even if no new frame arrives.
    @discardableResult
    public func expire(now: Int64) -> [Track] { tracks.removeAll { now - $0.lastSeen > CameraOverlay.graceMs }; return tracks }
}

/// What to do about a language that was detected (or chosen) for the text on the camera.
public enum LangPlan: Equatable {
    case unknown
    case sameAsTarget(String)
    case unsupported(String)
    case ready(String)
    case needPack(String, missing: [String])
}

public enum CameraLang {
    public static let auto = "auto"

    /// Decides what can be done for text in `source` translated to `target`. `downloaded` are the languages on the phone (English is always there).
    public static func plan(source: String?, target: String, downloaded: Set<String>, supported: (String) -> Bool) -> LangPlan {
        guard let s = source, !s.trimmingCharacters(in: .whitespaces).isEmpty, s != "und", s != auto else { return .unknown }
        if s == target { return .sameAsTarget(s) }
        if !supported(s) || !supported(target) { return .unsupported(!supported(s) ? s : target) }
        var missing: [String] = []
        for c in [s, target] where c != "en" && !downloaded.contains(c) && !missing.contains(c) { missing.append(c) }
        return missing.isEmpty ? .ready(s) : .needPack(s, missing: missing)
    }

    /// Language identification answers like "zh-Hans" or "hi-Latn"; this gives the plain code the app knows ("iw" is old Hebrew).
    public static func fromIdentified(_ code: String?) -> String? {
        guard let c = code, !c.trimmingCharacters(in: .whitespaces).isEmpty, c != "und" else { return nil }
        if c == "iw" { return "he" }
        if c.contains("-") { return String(c.split(separator: "-", omittingEmptySubsequences: false)[0]) }
        return c
    }
}

/// Keeps the language that won most of the last few frames, so one wrong guess does not flip the page.
public final class LangVote {
    private let window: Int, needed: Int
    private var last: [String?] = []
    public init(window: Int = 4, needed: Int = 2) { self.window = window; self.needed = needed }
    public func add(_ code: String?) -> String? {
        last.append(code); while last.count > window { last.removeFirst() }
        var counts: [String: Int] = [:]
        var order: [String] = []
        for c in last { if let c = c { if counts[c] == nil { order.append(c) }; counts[c, default: 0] += 1 } }
        guard let top = order.max(by: { counts[$0]! < counts[$1]! }) else { return nil }
        return counts[top]! >= needed ? top : nil
    }
    public func reset() { last = [] }
}

/// When the source language is "Auto", the text reader must pick a script before it knows the language. This steps through the scripts
/// (Latin first) when a frame gives no usable language, and stays on a script once a language was found.
public final class AutoScript<T: Hashable> {
    private let order: [T], patience: Int
    private var idx = 0, misses = 0
    private var off = Set<T>()
    public init(_ order: [T], patience: Int = 2) { self.order = order; self.patience = patience }
    public var current: T { order[idx] }
    public func report(found: Bool) {
        if found { misses = 0; return }
        misses += 1
        if misses >= patience { misses = 0; step() }
    }
    private func step() { for i in 1...order.count { let n = (idx + i) % order.count; if !off.contains(order[n]) { idx = n; return } } }
    public func lock(_ item: T) { if !off.contains(item) { idx = max(order.firstIndex(of: item) ?? 0, 0) }; misses = 0 }
    public func disable(_ item: T) { if order.count - off.count > 1 { off.insert(item) }; if off.contains(current) { step() } }
    public func enabled(_ item: T) -> Bool { !off.contains(item) }
}
