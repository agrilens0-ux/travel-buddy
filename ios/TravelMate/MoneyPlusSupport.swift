import SwiftUI
import UIKit
import Vision
import Network
import PhotosUI
import Observation
import TravelMateCore

// Pieces shared by Money, Home and the Offline Center: private receipt photos, the on-phone text reader, the number pad, the Wi-Fi check.

/// Receipt photos kept on the phone, one small JPEG per expense (`e<id>.jpg`, at most 1600 px). They live in the app's private folder next to the
/// expenses, are excluded from backups and from the Photos library, are deleted with the expense and with Erase all data, and are never in a backup file.
final class ReceiptStore {
    private let dir: URL
    init(directory: URL) {
        dir = directory
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        var u = dir; var v = URLResourceValues(); v.isExcludedFromBackup = true; try? u.setResourceValues(v)
    }

    private func url(_ id: Int64) -> URL { dir.appendingPathComponent("e\(id).jpg") }
    func has(_ id: Int64) -> Bool { FileManager.default.fileExists(atPath: url(id).path) }
    func image(_ id: Int64) -> UIImage? { UIImage(contentsOfFile: url(id).path) }

    /// Keeps a downsized copy of `image` for expense `id`. Returns false when the file could not be written.
    @discardableResult
    func save(_ image: UIImage, for id: Int64) -> Bool {
        let small = Self.downscale(image, maxSide: 1600)
        guard let data = small.jpegData(compressionQuality: 0.8) else { return false }
        do { try data.write(to: url(id), options: [.atomic, .completeFileProtection]); return true } catch { return false }
    }

    func remove(_ id: Int64) { try? FileManager.default.removeItem(at: url(id)) }

    func removeAll() {
        for f in (try? FileManager.default.contentsOfDirectory(at: dir, includingPropertiesForKeys: nil)) ?? [] { try? FileManager.default.removeItem(at: f) }
    }

    /// Bytes the photos take on disk (for the Offline Center).
    var bytes: Int64 { DiskUsage.bytes(of: dir) }
    var count: Int { ((try? FileManager.default.contentsOfDirectory(atPath: dir.path)) ?? []).filter { $0.hasSuffix(".jpg") }.count }

    static func downscale(_ image: UIImage, maxSide: CGFloat) -> UIImage {
        let longest = max(image.size.width, image.size.height)
        if longest <= maxSide || longest == 0 { return image }
        let k = maxSide / longest
        let size = CGSize(width: image.size.width * k, height: image.size.height * k)
        let f = UIGraphicsImageRendererFormat(); f.scale = 1
        return UIGraphicsImageRenderer(size: size, format: f).image { _ in image.draw(in: CGRect(origin: .zero, size: size)) }
    }
}

enum DiskUsage {
    /// The real size of a file or of everything below a folder.
    static func bytes(of url: URL) -> Int64 {
        let fm = FileManager.default
        var isDir: ObjCBool = false
        guard fm.fileExists(atPath: url.path, isDirectory: &isDir) else { return 0 }
        if !isDir.boolValue { return Int64((try? fm.attributesOfItem(atPath: url.path)[.size] as? NSNumber)?.int64Value ?? 0) }
        var total: Int64 = 0
        if let it = fm.enumerator(at: url, includingPropertiesForKeys: [.fileSizeKey, .isRegularFileKey]) {
            for case let f as URL in it {
                let v = try? f.resourceValues(forKeys: [.fileSizeKey, .isRegularFileKey])
                if v?.isRegularFile == true { total += Int64(v?.fileSize ?? 0) }
            }
        }
        return total
    }

    static func freeBytes() -> Int64 {
        let v = try? URL(fileURLWithPath: NSHomeDirectory()).resourceValues(forKeys: [.volumeAvailableCapacityForImportantUsageKey])
        return v?.volumeAvailableCapacityForImportantUsage ?? 0
    }
}

/// The trip that is active right now, as Home and Money need it. The Trip area owns the real trip list; until it plugs a source in here,
/// nothing is active and Home shows "NO TRIP YET".
struct ActiveTripInfo: Equatable {
    var name: String
    var countryIso: String
    var startDay: Int64?
    var endDay: Int64?
    var plannedDays: Int
    /// The expense heading of the trip.
    var ledger: String
    var zoneId: String
    var readyPercent: Int
    var readyTotal: Int
}
protocol ActiveTripSource: AnyObject { func active(today: Int64) -> ActiveTripInfo? }
final class NoTripSource: ActiveTripSource { func active(today: Int64) -> ActiveTripInfo? { nil } }
enum ActiveTripBridge {
    static var source: ActiveTripSource = NoTripSource()
}

/// The readiness summary of the active trip, filled by the Home hero (same checks as the Trip page) and read by `TripsModelSource`.
enum ReadinessCache { static var value: [String: ReadySummary] = [:] }

/// The real active trip (Core `TripStore` through `TripsModel`) for Home, Money and Insights. Installed when the stores open.
final class TripsModelSource: ActiveTripSource {
    let trips: TripsModel
    init(_ t: TripsModel) { trips = t }
    func active(today: Int64) -> ActiveTripInfo? {
        guard let t = trips.active(today: today) else { return nil }
        let r = ReadinessCache.value[t.id]
        return ActiveTripInfo(name: t.name, countryIso: t.country, startDay: t.hasDates ? t.startDay : nil, endDay: t.hasDates ? t.endDay : nil, plannedDays: t.plannedDays,
                              ledger: t.ledger, zoneId: t.tz, readyPercent: r?.percent ?? 0, readyTotal: r?.total ?? 0)
    }
}

/// The Wi-Fi only choice of the Offline Center, read where a download starts (default on). Saved in `TripSettings.wifiOnly`.
enum OfflinePrefs {
    static var wifiOnly: Bool { UserDefaults.standard.object(forKey: "tm_offline_wifi_only") as? Bool ?? true }
}

/// Reads text from a picture on the phone with Apple's Vision text recogniser. Nothing leaves the phone.
enum PriceReader {
    private final class Once: @unchecked Sendable {
        private let lock = NSLock(); private var done = false
        func run(_ f: () -> Void) { lock.lock(); let first = !done; done = true; lock.unlock(); if first { f() } }
    }

    static func text(from image: UIImage) async -> String {
        guard let cg = image.cgImage else { return "" }
        let orientation = CGImagePropertyOrientation(image.imageOrientation)
        return await withCheckedContinuation { (cont: CheckedContinuation<String, Never>) in
            let once = Once()
            let req = VNRecognizeTextRequest { r, _ in
                let lines = (r.results as? [VNRecognizedTextObservation])?.compactMap { $0.topCandidates(1).first?.string } ?? []
                once.run { cont.resume(returning: lines.joined(separator: "\n")) }
            }
            req.recognitionLevel = .accurate; req.usesLanguageCorrection = false
            DispatchQueue.global(qos: .userInitiated).async {
                do { try VNImageRequestHandler(cgImage: cg, orientation: orientation).perform([req]) } catch { once.run { cont.resume(returning: "") } }
            }
        }
    }

    /// The best guess of a receipt: the biggest amount found (usually the total) and the first line with letters (usually the shop).
    static func receipt(_ text: String) -> (total: Double?, shop: String) {
        let total = Prices.extract(text, max: 12).max()
        let shop = text.components(separatedBy: "\n").map { $0.trimmingCharacters(in: .whitespaces) }.first { $0.count >= 3 && $0.contains { $0.isLetter } } ?? ""
        return (total, String(shop.prefix(40)))
    }
}


/// The phone camera for one picture. The picture is only used to read text and is not saved unless the person chose to keep a receipt photo.
struct MoneyCameraPicker: UIViewControllerRepresentable {
    let onImage: (UIImage?) -> Void
    static var available: Bool { UIImagePickerController.isSourceTypeAvailable(.camera) }
    func makeCoordinator() -> Coordinator { Coordinator(onImage) }
    func makeUIViewController(context: Context) -> UIImagePickerController {
        let p = UIImagePickerController(); p.sourceType = .camera; p.delegate = context.coordinator; return p
    }
    func updateUIViewController(_ vc: UIImagePickerController, context: Context) {}
    final class Coordinator: NSObject, UIImagePickerControllerDelegate, UINavigationControllerDelegate {
        let onImage: (UIImage?) -> Void
        init(_ f: @escaping (UIImage?) -> Void) { onImage = f }
        func imagePickerController(_ picker: UIImagePickerController, didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]) { onImage(info[.originalImage] as? UIImage) }
        func imagePickerControllerDidCancel(_ picker: UIImagePickerController) { onImage(nil) }
    }
}

/// The 1 to 9, point, 0 and Del pad (`Keypad.press`). Keys are 48 pt or more.
struct NumberPad: View {
    @Binding var text: String
    var maxDecimals = 2
    private let rows = [["1", "2", "3"], ["4", "5", "6"], ["7", "8", "9"], [".", "0", "<"]]
    var body: some View {
        VStack(spacing: Space.s) {
            ForEach(rows, id: \.self) { row in
                HStack(spacing: Space.s) {
                    ForEach(row, id: \.self) { k in
                        Button { text = Keypad.press(text, k, maxDecimals: maxDecimals) } label: {
                            Text(k == "<" ? "Del" : k).font(.title2.weight(.semibold)).foregroundStyle(Brand.gold)
                                .frame(maxWidth: .infinity, minHeight: 52)
                                .overlay(Capsule().stroke(Brand.gold.opacity(0.35), lineWidth: 1)).contentShape(Capsule())
                        }.buttonStyle(.plain).accessibilityLabel(k == "<" ? "Delete" : k == "." ? "Point" : k).accessibilityIdentifier("pad-" + (k == "<" ? "del" : k == "." ? "point" : k))
                    }
                }
            }
        }
    }
}

/// Whether the phone is online and on a connection that costs nothing (Wi-Fi, not mobile data, not Low Data Mode). Used for "Wi-Fi only".
@Observable
final class NetworkGate {
    static let shared = NetworkGate()
    private(set) var online = true
    private(set) var unmetered = true
    private let monitor = NWPathMonitor()
    init() {
        monitor.pathUpdateHandler = { [weak self] path in
            let on = path.status == .satisfied
            let free = !path.isExpensive && !path.isConstrained
            DispatchQueue.main.async { self?.online = on; self?.unmetered = free }
        }
        monitor.start(queue: DispatchQueue(label: "tm.network.gate"))
    }
    /// A plain sentence when a download must not start now, or nil when it may (see `OfflineLogic.blockedReason`).
    func blockedReason(wifiOnly: Bool) -> String? { OfflineLogic.blockedReason(wifiOnly: wifiOnly, online: online, unmetered: unmetered) }
}
