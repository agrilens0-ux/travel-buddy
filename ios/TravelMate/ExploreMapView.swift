import SwiftUI
import MapLibre
import TravelMateCore

/// Something the page asks the map to do (zoom, move). The id changes with every request so the same request can be made twice.
struct MapCommand: Equatable {
    enum Kind: Equatable { case none, zoomIn, zoomOut, center(lat: Double, lon: Double, zoom: Double) }
    var id = 0
    var kind = Kind.none
}

/// The large MapLibre map of the Maps page: free OpenFreeMap styles, saved places (hotel red, others blue), a gold marker where you tapped, the saved route,
/// your position (blue dot from the system), and the camera reported back so the page can draw the scale bar.
struct ExploreMapView: UIViewRepresentable {
    var style: MapStyleChoice
    var pins: [Pin]
    var route: [LatLon]
    var dropped: LatLon?
    var command: MapCommand
    var onCamera: (_ center: CLLocationCoordinate2D, _ zoom: Double, _ bounds: MLNCoordinateBounds) -> Void
    var onTap: (LatLon) -> Void

    final class PinAnno: MLNPointAnnotation { var hotel = false }
    final class DropAnno: MLNPointAnnotation {}
    final class RouteLine: MLNPolyline {}

    func makeUIView(context: Context) -> MLNMapView {
        let m = MLNMapView(frame: .zero, styleURL: style.url)
        m.delegate = context.coordinator; m.showsUserLocation = true; m.logoView.isHidden = false
        m.attributionButton.isHidden = false
        m.setCenter(CLLocationCoordinate2D(latitude: 21.0285, longitude: 105.8542), zoomLevel: 2, animated: false)
        let tap = UITapGestureRecognizer(target: context.coordinator, action: #selector(Coordinator.tapped(_:)))
        for g in m.gestureRecognizers ?? [] where g is UITapGestureRecognizer { tap.require(toFail: g) }
        m.addGestureRecognizer(tap)
        context.coordinator.map = m; context.coordinator.styleName = style.rawValue
        return m
    }

    func updateUIView(_ m: MLNMapView, context: Context) {
        let c = context.coordinator
        c.onCamera = onCamera; c.onTap = onTap
        if c.styleName != style.rawValue { c.styleName = style.rawValue; m.styleURL = style.url }
        // annotations
        if let old = m.annotations { m.removeAnnotations(old) }
        for p in pins { let a = PinAnno(); a.coordinate = CLLocationCoordinate2D(latitude: p.lat, longitude: p.lon); a.title = p.name; a.subtitle = SafePlaces.kindLabel(p.kind); a.hotel = p.kind == "hotel" || p.home; m.addAnnotation(a) }
        if let d = dropped { let a = DropAnno(); a.coordinate = CLLocationCoordinate2D(latitude: d.lat, longitude: d.lon); a.title = "Dropped marker"; m.addAnnotation(a) }
        if route.count >= 2 { var cs = route.map { CLLocationCoordinate2D(latitude: $0.lat, longitude: $0.lon) }; m.addAnnotation(RouteLine(coordinates: &cs, count: UInt(cs.count))) }
        // commands
        if c.lastCommand != command.id {
            c.lastCommand = command.id
            switch command.kind {
            case .none: break
            case .zoomIn: m.setZoomLevel(min(m.zoomLevel + 1, 18), animated: true)
            case .zoomOut: m.setZoomLevel(max(m.zoomLevel - 1, 0), animated: true)
            case .center(let la, let lo, let z): m.setCenter(CLLocationCoordinate2D(latitude: la, longitude: lo), zoomLevel: z, animated: true)
            }
        }
    }

    func makeCoordinator() -> Coordinator { Coordinator() }

    final class Coordinator: NSObject, MLNMapViewDelegate {
        var onCamera: (CLLocationCoordinate2D, Double, MLNCoordinateBounds) -> Void = { _, _, _ in }
        var onTap: (LatLon) -> Void = { _ in }
        var lastCommand = 0
        var styleName = ""
        weak var map: MLNMapView?

        @objc func tapped(_ g: UITapGestureRecognizer) {
            guard let m = map else { return }
            let c = m.convert(g.location(in: m), toCoordinateFrom: m)
            onTap(LatLon(c.latitude, c.longitude))
        }
        func report(_ m: MLNMapView) { onCamera(m.centerCoordinate, m.zoomLevel, m.visibleCoordinateBounds) }
        func mapView(_ mapView: MLNMapView, regionIsChangingWith reason: MLNCameraChangeReason) { report(mapView) }
        func mapView(_ mapView: MLNMapView, regionDidChangeAnimated animated: Bool) { report(mapView) }
        func mapView(_ mapView: MLNMapView, didFinishLoading style: MLNStyle) { report(mapView) }
        func mapView(_ mapView: MLNMapView, imageFor annotation: MLNAnnotation) -> MLNAnnotationImage? {
            let kind = annotation is DropAnno ? "drop" : ((annotation as? PinAnno)?.hotel == true ? "hotel" : "pin")
            if let img = mapView.dequeueReusableAnnotationImage(withIdentifier: kind) { return img }
            let color: UIColor = kind == "drop" ? UIColor(red: 0.85, green: 0.72, blue: 0.41, alpha: 1) : (kind == "hotel" ? .systemRed : .systemBlue)
            return MLNAnnotationImage(image: dotImage(color, size: kind == "drop" ? 24 : 20), reuseIdentifier: kind)
        }
        func mapView(_ mapView: MLNMapView, annotationCanShowCallout annotation: MLNAnnotation) -> Bool { true }
        func mapView(_ mapView: MLNMapView, strokeColorForShapeAnnotation annotation: MLNShape) -> UIColor { .systemBlue }
        func mapView(_ mapView: MLNMapView, lineWidthForPolylineAnnotation annotation: MLNPolyline) -> CGFloat { 5 }
        func mapView(_ mapView: MLNMapView, alphaForShapeAnnotation annotation: MLNShape) -> CGFloat { 0.9 }
    }
}

/// The system share sheet, for the GPX and KML files.
struct ActivityView: UIViewControllerRepresentable {
    let items: [Any]
    func makeUIViewController(context: Context) -> UIActivityViewController { UIActivityViewController(activityItems: items, applicationActivities: nil) }
    func updateUIViewController(_ vc: UIActivityViewController, context: Context) {}
}
