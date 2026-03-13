// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "Sentinel",
    platforms: [
        .iOS(.v14)
    ],
    products: [
        .library(
            name: "Sentinel",
            targets: ["Sentinel"]
        )
    ],
    targets: [
        .target(
            name: "SentinelObjC",
            path: "Sentinel/Sources/ObjC",
            publicHeadersPath: "."
        ),
        .target(
            name: "Sentinel",
            dependencies: ["SentinelObjC"],
            path: "Sentinel/Sources/Swift",
            linkerSettings: [.linkedFramework("Security")]
        ),
        .testTarget(
            name: "SentinelTests",
            dependencies: ["Sentinel"],
            path: "SentinelTests"
        )
    ]
)
