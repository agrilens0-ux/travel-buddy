import SwiftUI
import VisionKit

/// Scans a QR code with the camera (the invitation to a group). Needs a real iPhone: the simulator has no camera, and then it says so.
struct QRScannerView: UIViewControllerRepresentable {
    let onFound: (String) -> Void

    static var available: Bool { DataScannerViewController.isSupported && DataScannerViewController.isAvailable }

    func makeUIViewController(context: Context) -> DataScannerViewController {
        let v = DataScannerViewController(recognizedDataTypes: [.barcode(symbologies: [.qr])], qualityLevel: .balanced, recognizesMultipleItems: false, isHighFrameRateTrackingEnabled: false, isHighlightingEnabled: true)
        v.delegate = context.coordinator
        try? v.startScanning()
        return v
    }
    func updateUIViewController(_ v: DataScannerViewController, context: Context) {}
    func makeCoordinator() -> Coordinator { Coordinator(onFound) }

    final class Coordinator: NSObject, DataScannerViewControllerDelegate {
        let onFound: (String) -> Void; private var done = false
        init(_ f: @escaping (String) -> Void) { onFound = f }
        func dataScanner(_ s: DataScannerViewController, didAdd items: [RecognizedItem], allItems: [RecognizedItem]) {
            guard !done else { return }
            for case .barcode(let b) in items { if let p = b.payloadStringValue, p.contains("TMG1.") { done = true; s.stopScanning(); onFound(p); return } }
        }
    }
}

struct ScanInviteSheet: View {
    @Environment(\.dismiss) private var dismiss
    let onFound: (String) -> Void
    var body: some View {
        NavigationStack {
            Group {
                if QRScannerView.available { QRScannerView { onFound($0); dismiss() }.ignoresSafeArea() }
                else { ContentUnavailableView("The camera is not available", systemImage: "camera.slash", description: Text("Allow the camera for Travel Buddy in Settings, or paste the invitation text instead.")) }
            }
            .navigationTitle("Scan the invitation").navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Cancel") { dismiss() } } }
        }
    }
}
