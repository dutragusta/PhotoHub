// swift-tools-version: 6.0

import PackageDescription

let package = Package(
    name: "PhotoHub",
    platforms: [
        // Liquid Glass real exige iOS 26 (APIs .glassEffect / .glassProminent).
        .iOS("26.0"),
    ],
    products: [
        // Um projeto xtool tem exatamente um produto library: o app principal.
        .library(
            name: "PhotoHub",
            targets: ["PhotoHub"]
        ),
    ],
    targets: [
        .target(
            name: "PhotoHub"
        ),
    ]
)
