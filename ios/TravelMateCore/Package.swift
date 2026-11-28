// swift-tools-version:5.9
import PackageDescription

let package = Package(
    name: "TravelMateCore",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [.library(name: "TravelMateCore", targets: ["TravelMateCore"])],
    targets: [
        .target(name: "TravelMateCore"),
        .testTarget(name: "TravelMateCoreTests", dependencies: ["TravelMateCore"]),
    ]
)
