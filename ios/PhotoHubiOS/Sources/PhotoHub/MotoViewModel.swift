import Foundation

@MainActor
final class MotoViewModel: ObservableObject {
    @Published var status: AdminStatus?
    @Published var links: [AdminLink] = []
    @Published var jobs: [AdminJob] = []
    @Published var devices: [AdminDevice] = []
    @Published var errorMessage: String?
    @Published var pairingRejected = false
    /// Houve contato com o Moto na última atualização (alguma seção
    /// carregou) — o banner não diz "Sem contato" nesse caso.
    @Published var contactOK = false
    @Published var isRefreshing = false
    @Published var busyAction = false

    private let store: PairingStore
    private var pollTask: Task<Void, Never>?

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
                case "links": links = value as? [AdminLink] ?? links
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
        _ action: @escaping (AdminClient) async throws -> Void
    ) async {
        guard let client, !busyAction else { return }
        busyAction = true
        defer { busyAction = false }
        do {
            try await action(client)
            errorMessage = nil
            await refresh()
        } catch let error as PhotoHubError {
            if error == .unauthorized { pairingRejected = true }
            errorMessage = error.withStage(stage).message
        } catch {
            errorMessage = PhotoHubError.unreachable.withStage(stage).message
        }
    }

    func setServer(on: Bool) async {
        await run(on ? "Ligando o servidor" : "Desligando o servidor") {
            client in _ = try await client.setServer(on: on)
        }
    }

    func setTunnel(on: Bool, restartAfterMinutes: Int? = nil) async {
        await run(on ? "Ligando o túnel" : "Desligando o túnel") { client in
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
        await run(active ? "Reativando o link" : "Encerrando o link") {
            client in _ = try await client.patchLink(id: link.id, body: ["active": active])
        }
    }

    func deleteLink(_ link: AdminLink) async {
        await run("Excluindo o link") { client in
            try await client.deleteLink(id: link.id)
        }
    }

    func renameDevice(_ device: AdminDevice, nickname: String) async {
        await run("Salvando o apelido") { client in
            try await client.patchDevice(id: device.id, nickname: nickname)
        }
    }
}
