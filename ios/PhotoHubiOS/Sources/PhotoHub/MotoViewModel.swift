import Foundation

@MainActor
final class MotoViewModel: ObservableObject {
    @Published var status: AdminStatus?
    @Published var links: [AdminLink] = []
    @Published var jobs: [AdminJob] = []
    @Published var devices: [AdminDevice] = []
    @Published var errorMessage: String? {
        didSet {
            // Erro vira pop-up flutuante persistente (paridade APK
            // 2.10.14); quando o polling volta a carregar, sai.
            if let errorMessage {
                popup?.showError(errorMessage)
            } else {
                popup?.dismissError()
            }
        }
    }
    /// Pop-up de mensagens (injetado pela ContentView).
    weak var popup: PopupCenter?
    @Published var pairingRejected = false
    /// Houve contato com o Moto na última atualização (alguma seção
    /// carregou) — o banner não diz "Sem contato" nesse caso.
    @Published var contactOK = false
    @Published var isRefreshing = false
    @Published var busyAction = false

    private let store: PairingStore
    private var pollTask: Task<Void, Never>?
    /// Exclusão adiada com desfazer (10s): a linha sai na hora, o
    /// polling não a traz de volta, e a API só é chamada no fim
    /// da janela — ou na hora, se outro link for excluído antes.
    private var deletionQueue = DeferredDeletionQueue()
    private var pendingDeletion: (link: AdminLink, index: Int)?
    private var deletionTask: Task<Void, Never>?

    init(store: PairingStore) {
        self.store = store
    }

    var client: AdminClient? {
        store.pairing.map { AdminClient(pairing: $0) }
    }

    func startPolling() {
        guard pollTask == nil else { return }
        pollTask = Task { [weak self] in
            while !Task.isCancelled {
                await self?.refresh()
                try? await Task.sleep(nanoseconds: 5_000_000_000)
            }
        }
    }

    func stopPolling() {
        pollTask?.cancel()
        pollTask = nil
    }

    /// Cada seção carrega isolada: se links falhar, status/recebidos/
    /// dispositivos continuam atualizando e o banner diz qual seção
    /// falhou (antes, um decode ruim derrubava a tela inteira).
    func refresh() async {
        guard let client else { return }
        if status == nil { isRefreshing = true }
        defer { isRefreshing = false }

        func attempt<T>(_ work: @escaping () async throws -> T) async -> Result<T, Error> {
            do { return .success(try await work()) }
            catch { return .failure(error) }
        }

        async let s = attempt { try await client.status() }
        async let l = attempt { try await client.links() }
        async let j = attempt { try await client.jobs() }
        async let d = attempt { try await client.devices() }
        let results: [(section: String, result: Result<Any, Error>)] = [
            ("status", await s.map { $0 as Any }),
            ("links", await l.map { $0 as Any }),
            ("recebidos", await j.map { $0 as Any }),
            ("dispositivos", await d.map { $0 as Any }),
        ]
        if Task.isCancelled { return }

        var failures: [(section: String, error: Error)] = []
        var anySuccess = false
        for (section, result) in results {
            switch result {
            case .success(let value):
                anySuccess = true
                switch section {
                case "status": status = value as? AdminStatus
                case "links":
                    if let fetched = value as? [AdminLink] {
                        links = fetched.filter { !deletionQueue.isPending($0.id) }
                    }
                case "recebidos": jobs = value as? [AdminJob] ?? jobs
                case "dispositivos": devices = value as? [AdminDevice] ?? devices
                default: break
                }
            case .failure(let error):
                if !(error is CancellationError) {
                    failures.append((section, error))
                }
            }
        }
        contactOK = anySuccess
        pairingRejected = failures.contains {
            ($0.error as? PhotoHubError) == .unauthorized
        }
        if failures.isEmpty {
            errorMessage = nil
        } else if pairingRejected {
            errorMessage = PhotoHubError.unauthorized.message
        } else if !anySuccess {
            // Nada carregou: uma mensagem só, sem listar seções.
            errorMessage = message(for: failures[0].error)
        } else {
            let sections = failures.map(\.section).joined(separator: ", ")
            errorMessage = "Não carregou: \(sections). "
                + message(for: failures[0].error)
        }
    }

    private func message(for error: Error) -> String {
        (error as? PhotoHubError)?.message
            ?? PhotoHubError.unreachable.message
    }

    private func run(
        _ stage: String,
        success: String? = nil,
        _ action: @escaping (AdminClient) async throws -> Void
    ) async {
        guard let client, !busyAction else { return }
        busyAction = true
        defer { busyAction = false }
        do {
            try await action(client)
            errorMessage = nil
            if let success { popup?.showInfo(success) }
            await refresh()
        } catch let error as PhotoHubError {
            if error == .unauthorized { pairingRejected = true }
            errorMessage = error.withStage(stage).message
        } catch {
            errorMessage = PhotoHubError.unreachable.withStage(stage).message
        }
    }

    func setServer(on: Bool) async {
        await run(on ? "Ligando o servidor" : "Desligando o servidor",
                  success: on ? "Servidor ligado" : "Servidor desligado") {
            client in _ = try await client.setServer(on: on)
        }
    }

    func setTunnel(on: Bool, restartAfterMinutes: Int? = nil) async {
        await run(on ? "Ligando o túnel" : "Desligando o túnel",
                  success: on ? "Ligando o túnel…" : "Túnel desligado") { client in
            _ = try await client.setTunnel(on: on, restartAfterMinutes: restartAfterMinutes)
        }
        // A URL do túnel aparece em segundos: acelera as próximas leituras.
        if on {
            for _ in 0..<6 {
                try? await Task.sleep(nanoseconds: 2_000_000_000)
                await refresh()
                if status?.tunnelOn == true, !(status?.publicUrl.isEmpty ?? true) { break }
            }
        }
    }

    func createLink(title: String, album: String, days: Int, gb: Int) async -> AdminLink? {
        guard let client else { return nil }
        busyAction = true
        defer { busyAction = false }
        do {
            let link = try await client.createLink(title: title, album: album, days: days, gb: gb)
            // Reflete já na lista o que a resposta trouxe (inclusive
            // albumShareUrl/albumState, se o álbum já nasceu pronto),
            // sem depender do refresh seguinte; o polling de 5 s
            // mantém pending → ready/error atualizado depois.
            if let index = links.firstIndex(where: { $0.id == link.id }) {
                links[index] = link
            } else {
                links.insert(link, at: 0)
            }
            await refresh()
            return links.first(where: { $0.id == link.id }) ?? link
        } catch let error as PhotoHubError {
            if error == .unauthorized { pairingRejected = true }
            errorMessage = error.withStage("Criando o link").message
            return nil
        } catch {
            errorMessage = PhotoHubError.unreachable
                .withStage("Criando o link").message
            return nil
        }
    }

    /// Salva o link público colado e reflete na lista na hora.
    /// Retorna mensagem de erro, ou nil se salvou.
    func setAlbumShareUrl(_ link: AdminLink, shareUrl: String) async -> String? {
        guard let client else { return "Sem pareamento com o Moto." }
        if let pasteError = AlbumShareLink.pasteError(shareUrl) {
            return pasteError
        }
        busyAction = true
        defer { busyAction = false }
        do {
            let updated = try await client.patchShareUrl(
                id: link.id,
                shareUrl: shareUrl.trimmingCharacters(in: .whitespacesAndNewlines))
            if let index = links.firstIndex(where: { $0.id == updated.id }) {
                links[index] = updated
            }
            await refresh()
            return nil
        } catch let error as PhotoHubError {
            if error == .unauthorized { pairingRejected = true }
            return error.withStage("Salvando o link do álbum").message
        } catch {
            return PhotoHubError.unreachable
                .withStage("Salvando o link do álbum").message
        }
    }

    func setLinkActive(_ link: AdminLink, active: Bool) async {
        await run(active ? "Reativando o link" : "Encerrando o link",
                  success: active ? "Link reativado" : "Link encerrado") {
            client in _ = try await client.patchLink(id: link.id, body: ["active": active])
        }
    }

    /// Confirmar a exclusão (swipe → Confirmar, ou menu): a linha
    /// some e aparece "Link excluído" com Desfazer por 10s. A
    /// exclusão de verdade na API só acontece no fim da janela;
    /// desfazer cancela e a linha volta na posição original.
    /// Excluir outro link nesse meio-tempo confirma o anterior
    /// na hora, sem perder nenhum dos dois.
    func scheduleDeleteLink(_ link: AdminLink) {
        guard client != nil, !deletionQueue.isPending(link.id) else { return }
        let index = links.firstIndex(where: { $0.id == link.id }) ?? links.count
        if let previousID = deletionQueue.schedule(link.id),
           let previous = pendingDeletion, previous.link.id == previousID {
            deletionTask?.cancel()
            Task { await commitDelete(previous.link, index: previous.index) }
        }
        pendingDeletion = (link, index)
        links.removeAll { $0.id == link.id }
        popup?.showUndo(
            text: "Link excluído",
            seconds: PopupTiming.undoWindowSeconds
        ) { [weak self] in
            self?.undoDeleteLink(link)
        }
        deletionTask?.cancel()
        deletionTask = Task { [weak self] in
            try? await Task.sleep(
                nanoseconds: UInt64(PopupTiming.undoWindowSeconds) * 1_000_000_000)
            guard !Task.isCancelled, let self,
                  self.deletionQueue.expire(link.id) else { return }
            self.pendingDeletion = nil
            await self.commitDelete(link, index: index)
        }
    }

    private func undoDeleteLink(_ link: AdminLink) {
        guard deletionQueue.undo(link.id) else { return }
        deletionTask?.cancel()
        deletionTask = nil
        let index = pendingDeletion?.index ?? links.count
        pendingDeletion = nil
        if !links.contains(where: { $0.id == link.id }) {
            links.insert(link, at: min(index, links.count))
        }
        popup?.showInfo("Exclusão desfeita")
    }

    /// Exclusão de verdade na API. Se falhar, a linha volta à
    /// posição original e o erro aparece no pop-up persistente.
    private func commitDelete(_ link: AdminLink, index: Int) async {
        guard let client else { return }
        do {
            try await client.deleteLink(id: link.id)
            errorMessage = nil
            await refresh()
        } catch let error as PhotoHubError {
            restore(link, index: index)
            if error == .unauthorized { pairingRejected = true }
            errorMessage = error.withStage("Excluindo o link").message
        } catch {
            restore(link, index: index)
            errorMessage = PhotoHubError.unreachable
                .withStage("Excluindo o link").message
        }
    }

    private func restore(_ link: AdminLink, index: Int) {
        if !links.contains(where: { $0.id == link.id }) {
            links.insert(link, at: min(index, links.count))
        }
    }

    func renameDevice(_ device: AdminDevice, nickname: String) async {
        await run("Salvando o apelido") { client in
            try await client.patchDevice(id: device.id, nickname: nickname)
        }
    }
}
