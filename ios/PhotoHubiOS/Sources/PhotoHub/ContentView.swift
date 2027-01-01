import SwiftUI

/// Raiz do app: 3 abas (Moto / Enviar / Hospedar), pareamento compartilhado.
/// A tab bar ganha Liquid Glass automaticamente ao compilar com o SDK do iOS 26.
struct ContentView: View {
    @StateObject private var store = PairingStore()
    /// Pop-up flutuante de mensagens (paridade APK 2.10.14).
    @StateObject private var popup = PopupCenter()
    @State private var selection = 0
    /// Gatilho do "ícone que anima" (opção 5 do reel do @jorgedaweb):
    /// cada troca de aba incrementa só o contador da aba nova, e o
    /// `symbolEffect(.bounce, value:)` dela dispara uma vez.
    @State private var iconBounce = [0, 0, 0]
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        TabView(selection: $selection) {
            Tab(value: 0) {
                MotoView(store: store, isActive: selection == 0, popup: popup)
            } label: {
                tabLabel("Moto",
                         systemImage: "iphone.gen3.radiowaves.left.and.right",
                         bounce: iconBounce[0])
            }
            Tab(value: 1) {
                EnviarView(store: store, goToMoto: { selection = 0 }, popup: popup)
            } label: {
                tabLabel("Enviar",
                         systemImage: "photo.on.rectangle.angled",
                         bounce: iconBounce[1])
            }
            Tab(value: 2) {
                HospedarView()
            } label: {
                tabLabel("Hospedar",
                         systemImage: "antenna.radiowaves.left.and.right",
                         bounce: iconBounce[2])
            }
        }
        .overlay { PopupOverlay(center: popup) }
        .tint(.green)
        // iOS 26 nativo: a tab bar encolhe ao rolar para baixo e
        // volta ao rolar para cima (opção 1 do reel, pedido do Gustavo).
        .tabBarMinimizeBehavior(.onScrollDown)
        .onChange(of: selection) { _, newValue in
            // Reduzir Movimento ligado: troca de aba sem animação.
            guard !reduceMotion, iconBounce.indices.contains(newValue) else { return }
            iconBounce[newValue] += 1
        }
    }

    /// Rótulo da aba com o símbolo animado nativo do SF Symbols:
    /// bounce curto e sutil só na aba recém-selecionada.
    private func tabLabel(_ title: String, systemImage: String, bounce: Int) -> some View {
        Label {
            Text(title)
        } icon: {
            Image(systemName: systemImage)
                .symbolEffect(.bounce, value: bounce)
        }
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
