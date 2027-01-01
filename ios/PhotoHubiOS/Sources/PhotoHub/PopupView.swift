import SwiftUI

/// Pop-up flutuante de mensagens dentro do app (paridade com o
/// APK 2.10.14, pedido do Gustavo): vidro flutuando acima da tab
/// bar, sem empurrar conteúdo. Mensagem comum some sozinha; erro
/// fica até tocar no ×; exclusão de link mostra Desfazer com a
/// contagem dos 10 segundos. Uma mensagem por vez, com fila.
@MainActor
final class PopupCenter: ObservableObject {
    enum Kind {
        case info
        case error
        case undo
    }

    struct Item: Identifiable {
        let id = UUID()
        var text: String
        var kind: Kind
        var actionTitle: String?
        var action: (() -> Void)?
        /// Segundos restantes (só no pop-up de desfazer).
        var countdown: Int?
    }

    @Published private(set) var current: Item?
    private var queue: [Item] = []
    private var timerTask: Task<Void, Never>?

    /// Mensagem comum: some sozinha (tempo proporcional ao texto).
    func showInfo(_ text: String) {
        enqueue(Item(text: text, kind: .info))
    }

    /// Erro: fica até dispensar no × (ou até a condição sumir e
    /// `dismissError` ser chamado pelo polling).
    func showError(_ text: String) {
        enqueue(Item(text: text, kind: .error))
    }

    /// "Link excluído" com Desfazer e contagem regressiva. Tem
    /// prioridade: substitui o pop-up atual (o anterior da fila de
    /// exclusão já foi confirmado pelo view model).
    func showUndo(text: String, seconds: Int, undo: @escaping () -> Void) {
        timerTask?.cancel()
        current = Item(text: text, kind: .undo,
                       actionTitle: "Desfazer", action: undo,
                       countdown: seconds)
        startCountdown(seconds: seconds)
    }

    /// Dispensa o pop-up atual (× ou toque) e mostra o próximo.
    func dismiss() {
        timerTask?.cancel()
        timerTask = nil
        current = nil
        showNext()
    }

    /// A condição de erro sumiu (polling ok): tira o erro da tela
    /// sem mexer num pop-up de desfazer/info.
    func dismissError() {
        queue.removeAll { $0.kind == .error }
        if current?.kind == .error { dismiss() }
    }

    private func enqueue(_ item: Item) {
        // Mesmo erro repetido pelo polling não empilha.
        if current?.text == item.text && current?.kind == item.kind { return }
        if queue.contains(where: { $0.text == item.text && $0.kind == item.kind }) {
            return
        }
        // Erro substitui info na tela; atrás de desfazer/erro, espera.
        if item.kind == .error, current?.kind == .info {
            timerTask?.cancel()
            current = item
            return
        }
        if current == nil {
            current = item
            startAutoDismiss(for: item)
        } else {
            queue.append(item)
        }
    }

    private func showNext() {
        guard current == nil, !queue.isEmpty else { return }
        let next = queue.removeFirst()
        current = next
        startAutoDismiss(for: next)
    }

    private func startAutoDismiss(for item: Item) {
        guard let seconds = PopupTiming.autoDismissSeconds(
            text: item.text, persistent: item.kind == .error) else { return }
        timerTask?.cancel()
        timerTask = Task { [weak self] in
            try? await Task.sleep(nanoseconds: UInt64(seconds * 1_000_000_000))
            guard !Task.isCancelled else { return }
            if self?.current?.id == item.id { self?.dismiss() }
        }
    }

    private func startCountdown(seconds: Int) {
        timerTask = Task { [weak self] in
            var remaining = seconds
            while remaining > 0 {
                try? await Task.sleep(nanoseconds: 1_000_000_000)
                guard !Task.isCancelled, let self,
                      self.current?.kind == .undo else { return }
                remaining -= 1
                self.current?.countdown = remaining
            }
            // Fim da janela: o view model confirma a exclusão pelo
            // relógio dele; aqui o pop-up só sai da tela.
            if self?.current?.kind == .undo { self?.dismiss() }
        }
    }
}

/// Camada do pop-up sobre o TabView: flutua acima da tab bar
/// (inclusive minimizada), entra/sai deslizando de baixo.
struct PopupOverlay: View {
    @ObservedObject var center: PopupCenter
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        VStack {
            Spacer()
            if let item = center.current {
                popup(item)
                    .transition(reduceMotion
                        ? .opacity
                        : .move(edge: .bottom).combined(with: .opacity))
            }
        }
        .padding(.horizontal, 16)
        // Acima da tab bar de vidro (expandida ou minimizada).
        .padding(.bottom, 84)
        .animation(reduceMotion ? nil : .snappy, value: center.current?.id)
        .allowsHitTesting(center.current != nil)
    }

    private func popup(_ item: PopupCenter.Item) -> some View {
        HStack(spacing: 12) {
            Image(systemName: icon(for: item.kind))
                .foregroundStyle(color(for: item.kind))
            VStack(alignment: .leading, spacing: 2) {
                Text(item.text)
                    .font(.subheadline.weight(.medium))
                    .lineLimit(3)
                if let countdown = item.countdown {
                    Text("Desfazer em \(countdown)s")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .monospacedDigit()
                }
            }
            Spacer(minLength: 4)
            if let title = item.actionTitle, let action = item.action {
                Button(title) {
                    action()
                    center.dismiss()
                }
                .font(.subheadline.weight(.bold))
                .buttonStyle(.glassProminent)
                .tint(.green)
            }
            Button {
                center.dismiss()
            } label: {
                Image(systemName: "xmark")
                    .font(.caption.weight(.bold))
                    .foregroundStyle(.secondary)
                    .padding(6)
                    .contentShape(.circle)
            }
            .accessibilityLabel("Dispensar mensagem")
        }
        .padding(.horizontal, 16)
        .padding(.vertical, 12)
        .glassEffect(.regular, in: .rect(cornerRadius: 24))
        .shadow(color: .black.opacity(0.18), radius: 16, y: 6)
    }

    private func icon(for kind: PopupCenter.Kind) -> String {
        switch kind {
        case .info: return "checkmark.circle.fill"
        case .error: return "exclamationmark.triangle.fill"
        case .undo: return "trash.fill"
        }
    }

    private func color(for kind: PopupCenter.Kind) -> Color {
        switch kind {
        case .info: return .green
        case .error: return .orange
        case .undo: return .red
        }
    }
}
