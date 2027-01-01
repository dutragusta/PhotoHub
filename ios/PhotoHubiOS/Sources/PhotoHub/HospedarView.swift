import SwiftUI

/// Aba Hospedar (Fase 3, beta): o iPhone vira o servidor do portal.
/// Limite assumido: só em primeiro plano, com a tela acesa.
/// Fase 0: placeholder com morphing glass ligado/desligado.
struct HospedarView: View {
    @State private var hosting = false
    @Namespace private var glassNamespace

    var body: some View {
        NavigationStack {
            ZStack {
                GlassBackdrop()

                VStack(spacing: 24) {
                    GlassEffectContainer(spacing: 16) {
                        if hosting {
                            card(
                                title: "Hospedando neste iPhone",
                                detail: "Mantenha o app aberto e a tela acesa. Minimizar pausa o portal.",
                                symbol: "antenna.radiowaves.left.and.right"
                            )
                            .glassEffect(.regular.tint(.green.opacity(0.35)),
                                         in: .rect(cornerRadius: 28))
                            .glassEffectID("host", in: glassNamespace)
                        } else {
                            card(
                                title: "Hospedagem desligada",
                                detail: "O Moto continua sendo o servidor permanente.",
                                symbol: "moon.zzz.fill"
                            )
                            .glassEffect(.regular, in: .rect(cornerRadius: 28))
                            .glassEffectID("host", in: glassNamespace)
                        }
                    }
                    .padding(.horizontal)

                    Button {
                        withAnimation(.bouncy) { hosting.toggle() }
                    } label: {
                        Label(
                            hosting ? "Parar de hospedar" : "Hospedar aqui",
                            systemImage: "power"
                        )
                        .padding(.horizontal, 8)
                    }
                    .buttonStyle(.glass)
                }
            }
            .navigationTitle("Hospedar")
        }
    }

    private func card(title: String, detail: String, symbol: String) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            Label(title, systemImage: symbol)
                .font(.headline)
            Text(detail)
                .font(.subheadline)
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(20)
    }
}
