// swift-tools-version: 6.0
import PackageDescription

// Testes dos modelos puros rodáveis em Linux, sem SDK iOS.
// Sources/PhotoHubModels/Models.swift é symlink para o arquivo do app
// (SwiftPM não aceita path fora da raiz do pacote) — sem cópia divergente.
let package = Package(
    name: "PhotoHubModelsTests",
    targets: [
        .target(name: "PhotoHubModels"),
        .testTarget(name: "ModelsTests", dependencies: ["PhotoHubModels"], path: "ModelsTests"),
    ]
)
