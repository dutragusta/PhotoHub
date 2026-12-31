import SwiftUI

/// Raiz do app: 3 abas (Moto / Enviar / Hospedar), pareamento compartilhado.
/// A tab bar ganha Liquid Glass automaticamente ao compilar com o SDK do iOS 26.
struct ContentView: View {
    @StateObject private var store = PairingStore()
    @State private var selection = 0

    var body: some View {
        TabView(selection: $selection) {
            Tab("Moto", systemImage: "iphone.gen3.radiowaves.left.and.right", value: 0) {
                MotoView(store: store, isActive: selection == 0)
            }
            Tab("Enviar", systemImage: "photo.on.rectangle.angled", value: 1) {
                EnviarView(store: store, goToMoto: { selection = 0 })
            }
            Tab("Hospedar", systemImage: "antenna.radiowaves.left.and.right", value: 2) {
                HospedarView()
            }
        }
        .tint(.green)
    }
}

/// Fundo colorido atrás dos controles: é o conteúdo que o Liquid Glass
/// refrata. Sem conteúdo atrás, o vidro não aparece.
struct GlassBackdrop: View {
    var body: some View {
        LinearGradient(
            colors: [.green.opacity(0.55), .teal.opacity(0.45), .blue.opacity(0.5)],
            startPoint: .topLeading,
            endPoint: .bottomTrailing
        )
        .ignoresSafeArea()
    }
}
