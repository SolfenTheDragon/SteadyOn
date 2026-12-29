// swift-tools-version: 6.0
import PackageDescription

// The watch's protocol, queue and calculations. Foundation only, so the tests also run on Linux.
let package = Package(
    name: "WatchCore",
    platforms: [.watchOS(.v11), .macOS(.v15)],
    products: [.library(name: "WatchCore", targets: ["WatchCore"])],
    targets: [
        .target(name: "WatchCore"),
        .testTarget(name: "WatchCoreTests", dependencies: ["WatchCore"]),
    ]
)
