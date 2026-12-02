import SwiftUI
import PhotosUI
import AVFoundation
import Vision
import NaturalLanguage
import Translation
import TravelMateCore

// Camera: live translation over the text the camera sees (AVFoundation + Vision text recognition + Apple's on-device translator), and
// capture / gallery with one summary box. Live frames are NEVER sent anywhere: they are translated by the phone's own translator only.
// A captured photo may use the user's own AI key when the translation quality is Better or Auto (or the phone's translator lacks the language).

/// Reads text blocks with their boxes from a picture or a camera frame.
enum LiveText2 {
    /// Boxes in picture pixels (top-left origin) plus the joined text.
    static func read(_ pb: CVPixelBuffer, sampleColours: Bool) -> (dets: [Det], text: String, w: Int, h: Int) {
        let w = CVPixelBufferGetWidth(pb), h = CVPixelBufferGetHeight(pb)
        let req = VNRecognizeTextRequest(); req.recognitionLevel = .accurate; req.usesLanguageCorrection = true; req.automaticallyDetectsLanguage = true
        do { try VNImageRequestHandler(cvPixelBuffer: pb, orientation: .up, options: [:]).perform([req]) } catch { return ([], "", w, h) }
        return build(req.results ?? [], w, h, pixel: sampleColours ? pixelReader(pb) : nil)
    }
    static func read(_ cg: CGImage) -> (dets: [Det], text: String, w: Int, h: Int) {
        let req = VNRecognizeTextRequest(); req.recognitionLevel = .accurate; req.usesLanguageCorrection = true; req.automaticallyDetectsLanguage = true
        do { try VNImageRequestHandler(cgImage: cg, orientation: .up, options: [:]).perform([req]) } catch { return ([], "", cg.width, cg.height) }
        return build(req.results ?? [], cg.width, cg.height, pixel: nil)
    }
    private static func build(_ obs: [VNRecognizedTextObservation], _ w: Int, _ h: Int, pixel: ((Int, Int) -> Int?)?) -> (dets: [Det], text: String, w: Int, h: Int) {
        var dets: [Det] = []; var texts: [String] = []
        for o in obs {
            guard let t = o.topCandidates(1).first?.string, !t.trimmingCharacters(in: .whitespaces).isEmpty else { continue }
            func p(_ q: CGPoint) -> [Float] { [Float(q.x) * Float(w), (1 - Float(q.y)) * Float(h)] }
            guard var d = CameraOverlay.detFromCorners(t, p(o.topLeft) + p(o.topRight) + p(o.bottomRight) + p(o.bottomLeft)) else { continue }
            if let px = pixel { d.bg = CameraOverlay.sampleBackground(d, w, h, pixel: px) }
            dets.append(d); texts.append(t)
        }
        return (dets, texts.joined(separator: "\n"), w, h)
    }
    /// Reads colours out of a BGRA frame.
    private static func pixelReader(_ pb: CVPixelBuffer) -> (Int, Int) -> Int? {
        CVPixelBufferLockBaseAddress(pb, .readOnly)
        let base = CVPixelBufferGetBaseAddress(pb), bpr = CVPixelBufferGetBytesPerRow(pb), w = CVPixelBufferGetWidth(pb), h = CVPixelBufferGetHeight(pb)
        let bgra = CVPixelBufferGetPixelFormatType(pb) == kCVPixelFormatType_32BGRA
        // copy the few pixels that may be asked for is not possible up front, so keep the lock until the closure is dropped
        final class Holder { let pb: CVPixelBuffer; init(_ p: CVPixelBuffer) { pb = p }; deinit { CVPixelBufferUnlockBaseAddress(pb, .readOnly) } }
        let holder = Holder(pb)
        return { x, y in
            _ = holder
            guard bgra, let base, x >= 0, y >= 0, x < w, y < h else { return nil }
            let px = base.advanced(by: y * bpr + x * 4).assumingMemoryBound(to: UInt8.self)
            return (0xFF << 24) | (Int(px[2]) << 16) | (Int(px[1]) << 8) | Int(px[0])
        }
    }
    static func language(_ text: String) -> String? {
        let r = NLLanguageRecognizer(); r.processString(text)
        return CameraLang.fromIdentified(r.dominantLanguage?.rawValue)
    }
}

extension UIImage {
    /// The picture with its rotation baked in, so text recognition sees it upright.
    func upright() -> UIImage {
        if imageOrientation == .up { return self }
        let r = UIGraphicsImageRenderer(size: size); return r.image { _ in draw(in: CGRect(origin: .zero, size: size)) }
    }
}

/// Receives camera frames on its own queue, reads the text a few times a second and hands the blocks to the model.
final class FrameSink: NSObject, AVCaptureVideoDataOutputSampleBufferDelegate {
    var handler: (([Det], String, Int, Int) -> Void)?
    private var last = Date.distantPast
    func captureOutput(_ output: AVCaptureOutput, didOutput sb: CMSampleBuffer, from connection: AVCaptureConnection) {
        guard Date().timeIntervalSince(last) >= 0.35, let pb = CMSampleBufferGetImageBuffer(sb) else { return }
        last = Date()
        let r = LiveText2.read(pb, sampleColours: true)
        handler?(r.dets, r.text, r.w, r.h)
    }
}

/// The capture session and the queue it runs on (kept away from the screen's thread).
final class CamSession: @unchecked Sendable {
    let session = AVCaptureSession()
    private let q = DispatchQueue(label: "tm.camera.session")
    private var configured = false
    func run(sink: FrameSink) {
        q.async { [self] in
            if !configured {
                session.beginConfiguration(); session.sessionPreset = .hd1280x720
                if let dev = AVCaptureDevice.default(for: .video), let input = try? AVCaptureDeviceInput(device: dev), session.canAddInput(input) { session.addInput(input) }
                let out = AVCaptureVideoDataOutput(); out.alwaysDiscardsLateVideoFrames = true
                out.videoSettings = [kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA]
                out.setSampleBufferDelegate(sink, queue: DispatchQueue(label: "tm.camera.frames"))
                if session.canAddOutput(out) { session.addOutput(out) }
                if let c = out.connection(with: .video), c.isVideoRotationAngleSupported(90) { c.videoRotationAngle = 90 }
                session.commitConfiguration(); configured = true
            }
            if !session.isRunning { session.startRunning() }
        }
    }
    func stop() { q.async { [self] in if session.isRunning { session.stopRunning() } } }
}

/// Live camera state: the session, the followed blocks and the translation of each.
@available(iOS 18.0, *)
@MainActor @Observable
final class LiveCamera {
    private let cs = CamSession()
    var session: AVCaptureSession { cs.session }
    private let sink = FrameSink()
    private(set) var available = false
    private(set) var denied = false
    private(set) var tracks: [Track] = []
    private(set) var picW: Float = 0
    private(set) var picH: Float = 0
    private(set) var detected: String?
    private(set) var plan: LangPlan = .unknown
    private(set) var torch = false
    var config: TranslationSession.Configuration?
    var source = CameraLang.auto
    var target = "hi"
    private let tracker = BlockTracker()
    private var cache: [String: String] = [:]; private var pending = Set<String>()
    private var pair: (String, String)?
    private var cont: AsyncStream<String>.Continuation?; private var stream: AsyncStream<String>?
    private let vote = LangVote()

    var anyTranslated: Bool { tracks.contains { $0.visible && $0.translated != nil } }

    func start() async {
        #if targetEnvironment(simulator)
        available = false; return
        #else
        let ok = await AVCaptureDevice.requestAccess(for: .video)
        guard ok else { denied = true; return }
        guard AVCaptureDevice.default(for: .video) != nil else { return }
        available = true
        sink.handler = { [weak self] dets, text, w, h in
            let lang = LiveText2.language(text)
            Task { @MainActor in self?.ingest(dets, lang, w, h) }
        }
        cs.run(sink: sink)
        #endif
    }

    func stop() { cs.stop(); setTorch(false); tracker.clear(); tracks = [] }

    func setTorch(_ on: Bool) {
        torch = on
        #if !targetEnvironment(simulator)
        guard let d = AVCaptureDevice.default(for: .video), d.hasTorch else { return }
        try? d.lockForConfiguration(); d.torchMode = on ? .on : .off; d.unlockForConfiguration()
        #endif
    }

    /// A new reading of the frame: follow the blocks, vote on the language, and ask for translations that are missing.
    func ingest(_ dets: [Det], _ lang: String?, _ w: Int, _ h: Int) {
        picW = Float(w); picH = Float(h)
        let v = vote.add(lang)
        if source == CameraLang.auto { detected = v ?? detected }
        let src = source == CameraLang.auto ? detected : source
        plan = CameraLang.plan(source: src, target: target, downloaded: Set(AppleLang.codes), supported: AppleLang.supported)
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        guard case .ready(let s) = plan else { tracks = tracker.update(now: now, dets: dets, translations: { _ in nil }); return }
        if pair?.0 != s || pair?.1 != target { newPair(s, target) }
        tracks = tracker.update(now: now, dets: dets) { self.cache[CameraOverlay.cacheKey($0, from: s, to: self.target)] }
        for t in tracks where t.translated == nil {
            let k = CameraOverlay.cacheKey(t.text, from: s, to: target)
            if pending.insert(k).inserted { cont?.yield(t.text) }
        }
    }

    private func newPair(_ s: String, _ t: String) {
        pair = (s, t); pending = []
        let (st, c) = AsyncStream<String>.makeStream(); stream = st; cont = c
        config = .init(source: Locale.Language(identifier: AppleLang.code(s)), target: Locale.Language(identifier: AppleLang.code(t)))
    }

    /// Runs for as long as the screen is open and the language pair stays the same: translates each new block with the phone's translator.
    func runLoop(_ session: TranslationSession) async {
        guard let pr = pair, let st = stream else { return }
        let s = pr.0, t = pr.1
        try? await session.prepareTranslation()
        for await text in st {
            if Task.isCancelled { break }
            let k = CameraOverlay.cacheKey(text, from: s, to: t)
            if let r = try? await session.translate(text) { cache[k] = r.targetText; tracker.setTranslation(text, r.targetText); tracks = tracker.current() }
            pending.remove(k)
        }
    }

    func swap() {
        let old = source == CameraLang.auto ? (detected ?? "en") : source
        source = target; target = old == target ? "en" : old
        tracker.clear(); tracks = []; vote.reset(); detected = nil; pair = nil
    }
}

struct CameraPreview: UIViewRepresentable {
    let session: AVCaptureSession
    final class V: UIView { override class var layerClass: AnyClass { AVCaptureVideoPreviewLayer.self } }
    func makeUIView(context: Context) -> V {
        let v = V(); let l = v.layer as! AVCaptureVideoPreviewLayer; l.session = session; l.videoGravity = .resizeAspectFill; return v
    }
    func updateUIView(_ v: V, context: Context) {}
}

/// Green outline and translated text over each block (the translated text drawn over the original block, in a colour that reads on its background).
struct BlockOverlay: View {
    let tracks: [Track]; let picW: Float; let picH: Float; var contain = false
    var body: some View {
        GeometryReader { g in
            let fit = CameraOverlay.fillCenter(picW, picH, Float(g.size.width), Float(g.size.height), contain: contain)
            ZStack {
                ForEach(tracks.filter { $0.visible }, id: \.id) { t in
                    let w = CGFloat(t.w * fit.scale) + 8, h = CGFloat(t.h * fit.scale) + 6
                    let bg = t.bg.map { Color(red: Double(($0 >> 16) & 0xFF) / 255, green: Double(($0 >> 8) & 0xFF) / 255, blue: Double($0 & 0xFF) / 255) } ?? Color.black.opacity(0.7)
                    let fg = t.bg.map { CameraOverlay.textColorFor($0) == 0xFFFFFFFF ? Color.white : Color(white: 0.07) } ?? Color.white
                    ZStack {
                        RoundedRectangle(cornerRadius: 4).fill(t.translated == nil ? Color.clear : bg.opacity(0.92))
                        RoundedRectangle(cornerRadius: 4).stroke(Color.green, lineWidth: 2)
                        if let tr = t.translated {
                            Text(tr).font(.system(size: CGFloat(CameraOverlay.fitSize(tr.utf16.count, Float(w), Float(h), minSize: 8, maxSize: 40)), weight: .semibold)).foregroundStyle(fg)
                                .minimumScaleFactor(0.3).multilineTextAlignment(.center).padding(2)
                        }
                    }
                    .frame(width: w, height: h).rotationEffect(.degrees(Double(t.angle)))
                    .position(x: CGFloat(t.cx * fit.scale + fit.dx), y: CGFloat(t.cy * fit.scale + fit.dy))
                }
            }
        }.allowsHitTesting(false).accessibilityHidden(true)
    }
}

/// The last translations done from photos (text only; the picture is not kept).
@Observable final class CameraHistory {
    static let shared = CameraHistory()
    struct Item: Codable, Identifiable, Equatable { var id = UUID(); var orig: String, trans: String, from: String, to: String, time: Int64 }
    private(set) var items: [Item] = []
    private init() { if let d = UserDefaults.standard.data(forKey: "tr_cam_hist"), let v = try? JSONDecoder().decode([Item].self, from: d) { items = v } }
    private func save() { if let d = try? JSONEncoder().encode(items) { UserDefaults.standard.set(d, forKey: "tr_cam_hist") } }
    func add(_ i: Item) { items.insert(i, at: 0); items = Array(items.prefix(30)); save() }
    func remove(_ i: Item) { items.removeAll { $0.id == i.id }; save() }
    func clear() { items = []; save() }
}

@available(iOS 18.0, *)
struct CameraTranslateView: View {
    @Environment(NotesStore.self) private var notes
    @Environment(AiSettingsStore.self) private var ai
    @Environment(\.scenePhase) private var phase
    @State private var cam = LiveCamera()
    @State private var pt = PageTranslator()
    @State private var speech = SpeechService()
    @State private var history = CameraHistory.shared
    @State private var picked: PhotosPickerItem?
    @State private var still: UIImage?
    @State private var stillDets: [Det] = []; @State private var stillW: Float = 0; @State private var stillH: Float = 0
    @State private var orig = ""; @State private var trans = ""; @State private var origLang = "en"; @State private var badge: String?
    @State private var busy = false; @State private var problem = ""; @State private var full = false; @State private var showHistory = false
    @State private var place = ""; @State private var savedKey = ""

    private var targetName: String { LangData.name(cam.target) }

    var body: some View {
        ScrollView {
            VStack(spacing: Space.between) {
                previewBox
                resultCard
                if !full {
                    Button { showHistory = true } label: {
                        HStack { Image(systemName: "clock.arrow.circlepath").foregroundStyle(Brand.gold); Text("Translation History").foregroundStyle(Brand.ivory); Spacer(); Image(systemName: "chevron.right").foregroundStyle(Brand.muted) }
                            .padding(.horizontal, Space.l).frame(minHeight: 56).background(Capsule().stroke(Brand.gold.opacity(0.4), lineWidth: 1))
                    }.accessibilityIdentifier("cam-history")
                    Text("Live translation uses the phone's own translator (iOS 18 and later, works offline once a language is downloaded) and never sends the camera picture anywhere. Photos you capture can also use your own AI key if Better or Auto translation is on (HQ microphone at the top). Not every script can be read: Apple's text reader covers fewer languages than Android's.").font(.caption).foregroundStyle(Brand.muted)
                }
            }.padding(Space.screen)
        }
        .scrollDisabled(full)
        .background(Brand.obsidian.ignoresSafeArea())
        .translationTask(cam.config) { session in await cam.runLoop(session) }
        .translationTask(pt.bridge.configuration) { session in await pt.bridge.run(session) }
        .task { await cam.start() }
        .onDisappear { cam.stop() }
        .onChange(of: phase) { _, p in if p != .active { cam.stop() } else if still == nil { Task { await cam.start() } } }
        .onChange(of: picked) { _, item in Task { if let d = try? await item?.loadTransferable(type: Data.self), let img = UIImage(data: d) { await process(img) } } }
        .onChange(of: cam.target) { _, _ in if still != nil { reprocess() } }
        .sheet(isPresented: $showHistory) { CameraHistorySheet(history: history, speech: speech) { showHistory = false } }
    }

    // MARK: preview with controls

    private var previewBox: some View {
        ZStack {
            Color.black
            if let img = still {
                Image(uiImage: img).resizable().scaledToFit()
                BlockOverlay(tracks: stillDets.enumerated().map { Track(id: Int64($0.offset), text: $0.element.text, cx: $0.element.cx, cy: $0.element.cy, w: $0.element.w, h: $0.element.h, angle: $0.element.angle, bg: nil, translated: nil, lastSeen: 0, visible: true) }, picW: stillW, picH: stillH, contain: true)
            } else if cam.available {
                CameraPreview(session: cam.session)
                BlockOverlay(tracks: cam.tracks, picW: cam.picW, picH: cam.picH)
            } else { unavailable }
            VStack {
                HStack(spacing: Space.xs) {
                    HStack(spacing: 0) {
                        LangPill(code: Binding(get: { cam.source }, set: { cam.source = $0; if $0 != CameraLang.auto { cam.swapReset() } }), allowAuto: true, id: "cam-from")
                        SwapButton { cam.swap() }
                        LangPill(code: Binding(get: { cam.target }, set: { cam.target = $0 }), id: "cam-to")
                    }.padding(Space.xs).background(.black.opacity(0.55), in: Capsule()).overlay(Capsule().stroke(Brand.gold.opacity(0.4), lineWidth: 1))
                    Button { cam.setTorch(!cam.torch) } label: { Image(systemName: cam.torch ? "bolt.fill" : "bolt.slash.fill").foregroundStyle(cam.torch ? Brand.gold : Brand.ivory).frame(width: Space.minTouch, height: Space.minTouch).background(.black.opacity(0.55), in: Circle()) }
                        .accessibilityLabel("Flash").accessibilityIdentifier("cam-flash").disabled(!cam.available)
                }
                if still == nil, cam.source == CameraLang.auto, let d = cam.detected { Text("Detected: \(LangData.name(d))").font(.caption).foregroundStyle(Brand.ivory).padding(.horizontal, Space.s).padding(.vertical, 2).background(.black.opacity(0.55), in: Capsule()) }
                Spacer()
                statusPill
                controls
            }.padding(Space.s)
        }
        .frame(height: full ? 560 : 430).clipShape(RoundedRectangle(cornerRadius: 28)).overlay(RoundedRectangle(cornerRadius: 28).stroke(Brand.gold.opacity(0.35), lineWidth: 1))
    }

    @ViewBuilder private var unavailable: some View {
        #if targetEnvironment(simulator)
        GeometryReader { g in
            let w = g.size.width, h = g.size.height
            ZStack {
                LinearGradient(colors: [Color(red: 0.2, green: 0.4, blue: 0.25), Color(red: 0.5, green: 0.6, blue: 0.7)], startPoint: .top, endPoint: .bottom)
                RoundedRectangle(cornerRadius: 6).fill(Color(red: 0.07, green: 0.33, blue: 0.7)).frame(width: w * 0.8, height: h * 0.32).position(x: w / 2, y: h * 0.42)
                VStack(spacing: 6) { Text("मुंबई  \u{2191}").font(.system(size: 34, weight: .bold)); Text("Mumbai  \u{2191}").font(.system(size: 34, weight: .bold)) }.foregroundStyle(.white).position(x: w / 2, y: h * 0.42)
                BlockOverlay(tracks: [Track(id: 1, text: "मुंबई", cx: Float(w) / 2, cy: Float(h) * 0.355, w: Float(w) * 0.5, h: 38, angle: 0, bg: 0xFF1250B3, translated: "Mumbai", lastSeen: 0, visible: true),
                                      Track(id: 2, text: "Mumbai", cx: Float(w) / 2, cy: Float(h) * 0.47, w: Float(w) * 0.5, h: 38, angle: 0, bg: 0xFF1250B3, translated: "मुंबई", lastSeen: 0, visible: true)], picW: Float(w), picH: Float(h))
                Text("Sample picture. This simulator has no camera.").font(.caption).foregroundStyle(.white).padding(4).background(.black.opacity(0.6), in: Capsule()).position(x: w / 2, y: h * 0.6)
            }
        }
        #else
        VStack(spacing: Space.s) {
            Image(systemName: "camera.fill").font(.largeTitle).foregroundStyle(Brand.muted)
            Text(cam.denied ? "Camera access is off for Travel Buddy." : "No camera is available on this device.").foregroundStyle(Brand.ivory).multilineTextAlignment(.center)
            if cam.denied { Button("Open Settings") { if let u = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(u) } }.buttonStyle(GoldButtonStyle()).frame(maxWidth: 220) }
            Text("You can still choose a photo from the gallery.").font(.footnote).foregroundStyle(Brand.muted)
        }.padding()
        #endif
    }

    private var statusPill: some View {
        let (text, ok): (String, Bool) = {
            if busy { return ("Translating...", false) }
            if still != nil { return (trans.isEmpty ? "No text found" : "Translated Successfully", !trans.isEmpty) }
            if cam.anyTranslated { return ("Translated Successfully", true) }
            switch cam.plan {
            case .unknown: return (cam.available ? "Point at some text" : "Choose a photo", false)
            case .sameAsTarget(let c): return ("Already in \(LangData.name(c))", false)
            case .unsupported(let c): return ("The phone's translator does not cover \(LangData.name(c))", false)
            case .ready, .needPack: return ("Translating...", false)
            }
        }()
        return HStack(spacing: 6) { Image(systemName: ok ? "checkmark.circle.fill" : "text.viewfinder").foregroundStyle(ok ? Color.green : Brand.ivory); Text(text).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory) }
            .padding(.horizontal, Space.m).frame(minHeight: 36).background(.black.opacity(0.65), in: Capsule()).overlay(Capsule().stroke(ok ? Color.green : Brand.gold.opacity(0.4), lineWidth: 1))
            .accessibilityIdentifier("cam-status")
    }

    private var controls: some View {
        HStack(alignment: .bottom) {
            VStack(spacing: 4) {
                PhotosPicker(selection: $picked, matching: .images) { Image(systemName: "photo").font(.title3).foregroundStyle(Brand.gold).frame(width: 56, height: 56).background(.black.opacity(0.6), in: Circle()).overlay(Circle().stroke(Brand.gold.opacity(0.5), lineWidth: 1)) }.accessibilityLabel("Gallery").accessibilityIdentifier("cam-gallery")
                Text("Gallery").font(.footnote).foregroundStyle(Brand.ivory)
            }.frame(maxWidth: .infinity)
            VStack(spacing: 4) {
                Button { capture() } label: { Image(systemName: still == nil ? "camera.fill" : "arrow.counterclockwise").font(.title).foregroundStyle(Brand.ink).frame(width: 72, height: 72).background(Brand.goldGradient, in: Circle()).overlay(Circle().stroke(Brand.goldBright.opacity(0.6), lineWidth: 3)) }
                    .accessibilityLabel(still == nil ? "Capture" : "Back to live").accessibilityIdentifier("cam-capture")
                Text(still == nil ? "Capture" : "Live").font(.footnote).foregroundStyle(Brand.ivory)
            }.frame(maxWidth: .infinity)
            VStack(spacing: 4) {
                Button { full.toggle() } label: { Image(systemName: full ? "arrow.down.right.and.arrow.up.left" : "viewfinder").font(.title3).foregroundStyle(Brand.gold).frame(width: 56, height: 56).background(.black.opacity(0.6), in: Circle()).overlay(Circle().stroke(Brand.gold.opacity(0.5), lineWidth: 1)) }.accessibilityLabel("Scan full screen").accessibilityIdentifier("cam-scan")
                Text("Scan").font(.footnote).foregroundStyle(Brand.ivory)
            }.frame(maxWidth: .infinity)
        }
    }

    // MARK: result card

    private var liveOriginal: String { cam.tracks.filter { $0.visible && $0.translated != nil }.map { $0.text }.joined(separator: "\n") }
    private var liveTrans: String { cam.tracks.filter { $0.visible && $0.translated != nil }.compactMap { $0.translated }.joined(separator: "\n") }

    @ViewBuilder private var resultCard: some View {
        let o = still != nil ? orig : liveOriginal, t = still != nil ? trans : liveTrans
        let oLang = still != nil ? origLang : (cam.source == CameraLang.auto ? (cam.detected ?? "en") : cam.source)
        if !full {
            VStack(alignment: .leading, spacing: Space.s) {
                HStack(alignment: .top) {
                    VStack(alignment: .leading, spacing: Space.m) {
                        row(LangData.name(oLang), o.isEmpty ? "Text from the camera appears here" : o, lang: oLang, muted: o.isEmpty)
                        Divider().overlay(Brand.gold.opacity(0.3))
                        row(targetName, t.isEmpty ? "The translation appears here" : t, lang: cam.target, muted: t.isEmpty)
                    }
                    VStack(spacing: Space.s) {
                        ChipButton(title: "Copy", icon: "doc.on.doc") { TranslateClip.copy(t) }.disabled(t.isEmpty).accessibilityIdentifier("cam-copy")
                        if t.isEmpty { ChipButton(title: "Share", icon: "square.and.arrow.up") {}.disabled(true) }
                        else { ShareLink(item: o + "\n" + t) { Label("Share", systemImage: "square.and.arrow.up").font(.subheadline.weight(.semibold)).foregroundStyle(Brand.ivory).padding(.horizontal, Space.m).frame(minHeight: Space.minTouch).background(Capsule().stroke(Brand.gold.opacity(0.5), lineWidth: 1)) } }
                    }
                }
                if let b = badge, still != nil { Text(b).font(.footnote).foregroundStyle(Brand.muted) }
                if !problem.isEmpty { Text(problem).font(.footnote).foregroundStyle(Brand.danger) }
                if still != nil && !t.isEmpty {
                    TextField("Place for notes (optional), e.g. Hotel Sol restaurant", text: Binding(get: { place }, set: { place = String($0.prefix(80)) })).textFieldStyle(.roundedBorder)
                    Button(savedKey == o + "\u{0}" + t ? "Saved to Notes (Menu > Notes)" : "Save to Notes") { saveNote(o, t, oLang) }.buttonStyle(NotesLinkStyle()).disabled(savedKey == o + "\u{0}" + t)
                }
            }
            .padding(Space.l).background(Brand.card, in: RoundedRectangle(cornerRadius: 24)).overlay(RoundedRectangle(cornerRadius: 24).stroke(Brand.gold.opacity(0.3), lineWidth: 1))
        }
    }

    private func row(_ title: String, _ text: String, lang: String, muted: Bool) -> some View {
        HStack(alignment: .top, spacing: Space.m) {
            Rectangle().fill(Brand.gold).frame(width: 3)
            VStack(alignment: .leading, spacing: 4) {
                HStack(spacing: 6) {
                    Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(Brand.gold)
                    Button { speech.speak(text, language: lang) } label: { Image(systemName: "speaker.wave.2.fill").foregroundStyle(Brand.gold).frame(width: 32, height: 32) }.disabled(muted).accessibilityLabel("Speak \(title)")
                }
                Text(text).font(muted ? .subheadline : .title3.weight(.semibold)).foregroundStyle(muted ? Brand.muted : Brand.ivory).lineLimit(6).textSelection(.enabled)
            }
        }
    }

    // MARK: actions

    private func capture() {
        if still != nil { still = nil; stillDets = []; orig = ""; trans = ""; problem = ""; badge = nil; Task { await cam.start() }; return }
        guard cam.available else { problem = "No camera here. Use Gallery to choose a photo."; return }
        problem = ""
        cam.snapshot { img in if let img { Task { await process(img) } } else { problem = "The camera picture could not be taken. Try again." } }
    }

    private func reprocess() { if let img = still { Task { await process(img) } } }

    /// A captured or chosen photo: read ALL its text accurately, show it as one summary, translate it with the saved quality choice.
    private func process(_ img: UIImage) async {
        let up = img.upright()
        guard let cg = up.cgImage else { return }
        busy = true; problem = ""; trans = ""; orig = ""; badge = nil; still = up
        let r = await Task.detached { LiveText2.read(cg) }.value
        stillDets = r.dets; stillW = Float(r.w); stillH = Float(r.h)
        let blocks = r.text.split(separator: "\n").map(String.init)
        orig = CameraSummary.joinOriginal(blocks)
        if orig.isEmpty { problem = "No text was found. Try again closer, with more light."; busy = false; return }
        let detected = LiveText2.language(orig)
        let src = cam.source == CameraLang.auto ? (detected ?? "en") : cam.source
        origLang = src
        var parts: [String] = []; var last: Translated?
        for chunk in CameraSummary.chunks(blocks) {
            let (t, prob) = await pt.translate(chunk, from: src, to: cam.target, ai: ai)
            guard let t else { problem = prob; busy = false; return }
            parts.append(t.text); last = t
        }
        trans = CameraSummary.joinTranslated(parts); badge = engineBadge(last); busy = false
        history.add(.init(orig: orig, trans: trans, from: src, to: cam.target, time: TranslateClip.now))
    }

    private func saveNote(_ o: String, _ t: String, _ lang: String) {
        let n = ConvSummary.cameraNote(original: o, english: t, langName: LangData.name(lang), whenText: NotesFmt.dateTime(TranslateClip.now), place: place)
        notes.add(title: n.title, body: n.body, kind: .camera)
        savedKey = o + "\u{0}" + t
    }
}

@available(iOS 18.0, *)
extension LiveCamera {
    /// Used when a language is picked by hand: forget what the old guess was.
    func swapReset() { /* the next frames vote again */ }

    /// The newest camera picture as a photo (taken from the preview frames).
    func snapshot(_ done: @escaping (UIImage?) -> Void) {
        final class Grab: NSObject, AVCapturePhotoCaptureDelegate {
            let done: (UIImage?) -> Void; var keep: Grab?
            init(_ d: @escaping (UIImage?) -> Void) { done = d }
            func photoOutput(_ output: AVCapturePhotoOutput, didFinishProcessingPhoto photo: AVCapturePhoto, error: Error?) {
                let img = photo.fileDataRepresentation().flatMap { UIImage(data: $0) }
                DispatchQueue.main.async { self.done(img); self.keep = nil }
            }
        }
        let out = AVCapturePhotoOutput()
        guard session.canAddOutput(out) else { done(nil); return }
        session.beginConfiguration(); session.addOutput(out); session.commitConfiguration()
        let g = Grab { [session] img in session.beginConfiguration(); session.removeOutput(out); session.commitConfiguration(); done(img) }
        g.keep = g
        out.capturePhoto(with: AVCapturePhotoSettings(), delegate: g)
    }
}

struct CameraHistorySheet: View {
    let history: CameraHistory; let speech: SpeechService; let close: () -> Void
    var body: some View {
        NavigationStack {
            List {
                if history.items.isEmpty { Text("Photos you translate are listed here (the text only; the picture is not kept).").foregroundStyle(Brand.muted).listRowBackground(Brand.card) }
                ForEach(history.items) { i in
                    VStack(alignment: .leading, spacing: 4) {
                        Text(i.trans).font(.headline).foregroundStyle(Brand.ivory).lineLimit(4)
                        Text(i.orig).font(.footnote).foregroundStyle(Brand.muted).lineLimit(3)
                        Text("\(LangData.name(i.from)) to \(LangData.name(i.to)) \u{2022} \(TranslateClip.time(i.time))").font(.caption).foregroundStyle(Brand.muted)
                        HStack { Button("Speak") { speech.speak(i.trans, language: i.to) }; Button("Copy") { TranslateClip.copy(i.trans) } }.buttonStyle(NotesLinkStyle())
                    }.listRowBackground(Brand.card).swipeActions { Button("Delete", role: .destructive) { history.remove(i) } }
                }
            }
            .scrollContentBackground(.hidden).background(Brand.obsidian.ignoresSafeArea()).navigationTitle("Translation History").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .topBarLeading) { Button("Clear all", role: .destructive) { history.clear() }.disabled(history.items.isEmpty) }; ToolbarItem(placement: .topBarTrailing) { Button("Done", action: close) } }
        }.preferredColorScheme(.dark)
    }
}
