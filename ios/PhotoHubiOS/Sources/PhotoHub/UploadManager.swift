import CryptoKit
import Foundation
import Photos
import PhotosUI
import SwiftUI
import UIKit

enum PartState: Equatable {
    case pendente
    case preparando
    case verificando
    case enviando
    case salvandoGoogle
    case salvo(String)
    case erro(String)
    case cancelado

    var isFinal: Bool {
        switch self {
        case .salvo, .erro, .cancelado: return true
        default: return false
        }
    }
    var isSaved: Bool {
        if case .salvo = self { return true }
        return false
    }
}

struct UploadPart: Identifiable {
    let id = UUID()
    var fileURL: URL
    var name: String
    var size: Int64
    var jobId: String?
    var sentBytes: Int64 = 0
    var state: PartState = .pendente
}

struct UploadItem: Identifiable {
    let id = UUID()
    var assetId: String
    var title: String
    var isLivePhoto: Bool
    var thumbnail: UIImage?
    var parts: [UploadPart] = []
    var exportError: String?
    var deletedFromPhone = false

    var totalBytes: Int64 { parts.reduce(0) { $0 + $1.size } }
    var sentBytes: Int64 { parts.reduce(0) { $0 + $1.sentBytes } }
    var isSaved: Bool { !parts.isEmpty && parts.allSatisfy { $0.state.isSaved } }
    var isFinished: Bool {
        exportError != nil || (!parts.isEmpty && parts.allSatisfy { $0.state.isFinal })
    }
    var hasError: Bool {
        exportError != nil || parts.contains {
            if case .erro = $0.state { return true }
            return false
        }
    }
    var isActive: Bool { !isFinished }

    var statusText: String {
        if let exportError { return exportError }
        if deletedFromPhone && isSaved { return "✅ Salvo no Google Fotos e apagado do iPhone" }
        if isSaved {
            let notes = parts.compactMap { part -> String? in
                if case .salvo(let note) = part.state { return note }
                return nil
            }
            return notes.first ?? "✅ Salvo no Google Fotos — pode apagar do iPhone"
        }
        for part in parts {
            switch part.state {
            case .erro(let message): return "⚠️ \(message)"
            case .cancelado: return "Cancelado — não foi salvo"
            case .preparando: return "Preparando o arquivo original…"
            case .verificando: return "Verificando se já está salvo…"
            case .enviando:
                let pct = totalBytes > 0 ? Int(sentBytes * 100 / totalBytes) : 0
                return "Enviando… \(pct)% (\(Format.bytes(sentBytes)) de \(Format.bytes(totalBytes)))"
            case .salvandoGoogle: return "Recebido pelo Moto · salvando no Google Fotos…"
            case .pendente, .salvo: continue
            }
        }
        return "Na fila…"
    }
}

/// Fila de envio da aba Enviar. Destino: link próprio "Meu iPhone" criado
/// via API admin; os bytes sobem pelo portal de convidados na rede local
/// (mesmo protocolo da página web), com dedupe por SHA-256 e chunks 2 MiB.
@MainActor
final class UploadManager: ObservableObject {
    @Published var items: [UploadItem] = []
    @Published var destinationError: String?
    @Published var preparingDestination = false
    @Published var deleteError: String?
    @Published var deletingIds: Set<UUID> = []

    private let store: PairingStore
    private var portal: PortalClient?
    private var chunkSize: Int64 = 2 * 1024 * 1024
    private var running: [UUID: Task<Void, Never>] = [:]
    private let maxConcurrent = 2
    private let defaults = UserDefaults.standard

    init(store: PairingStore) {
        self.store = store
    }

    var isBusy: Bool { items.contains { $0.isActive } }
    var savedItems: [UploadItem] { items.filter { $0.isSaved && !$0.deletedFromPhone } }

    // MARK: - Seleção e exportação dos originais

    func add(pickerItems: [PhotosPickerItem]) async {
        for pickerItem in pickerItems {
            guard let assetId = pickerItem.itemIdentifier else { continue }
            if items.contains(where: { $0.assetId == assetId && !$0.isFinished }) { continue }
            let assets = PHAsset.fetchAssets(withLocalIdentifiers: [assetId], options: nil)
            guard let asset = assets.firstObject else {
                var item = UploadItem(assetId: assetId, title: "Foto", isLivePhoto: false)
                item.exportError = "Sem acesso a esta foto. Libere o acesso total em Ajustes → PhotoHub → Fotos."
                items.append(item)
                continue
            }
            var item = UploadItem(
                assetId: assetId,
                title: asset.mediaType == .video ? "Vídeo" : "Foto",
                isLivePhoto: asset.mediaSubtypes.contains(.photoLive))
            item.thumbnail = await Self.thumbnail(for: asset)
            items.append(item)
            Task { await self.exportAndEnqueue(itemId: item.id, asset: asset) }
        }
    }

    private func exportAndEnqueue(itemId: UUID, asset: PHAsset) async {
        update(itemId) { item in
            item.parts = [UploadPart(
                fileURL: URL(fileURLWithPath: "/dev/null"), name: "", size: 0, state: .preparando)]
        }
        do {
            let parts = try await Self.exportOriginals(asset: asset, itemId: itemId)
            update(itemId) { item in
                item.parts = parts
                item.title = parts.first?.name ?? item.title
                if parts.count > 1 { item.title += " (Live Photo)" }
            }
            schedule()
        } catch {
            update(itemId) { item in
                item.parts = []
                item.exportError = "Não consegui exportar o original: \(error.localizedDescription)"
            }
        }
    }

    /// Exporta o recurso original (sem recompressão). Live Photo = foto + MOV.
    private static func exportOriginals(asset: PHAsset, itemId: UUID) async throws -> [UploadPart] {
        let resources = PHAssetResource.assetResources(for: asset)
        func pick(_ types: [PHAssetResourceType]) -> PHAssetResource? {
            for type in types {
                if let found = resources.first(where: { $0.type == type }) { return found }
            }
            return nil
        }
        var chosen: [PHAssetResource] = []
        if asset.mediaType == .video {
            if let video = pick([.fullSizeVideo, .video]) { chosen = [video] }
        } else {
            if let photo = pick([.fullSizePhoto, .photo]) { chosen.append(photo) }
            if asset.mediaSubtypes.contains(.photoLive),
               let paired = pick([.fullSizePairedVideo, .pairedVideo]) {
                chosen.append(paired)
            }
        }
        guard !chosen.isEmpty else {
            throw NSError(domain: "PhotoHub", code: 1, userInfo: [
                NSLocalizedDescriptionKey: "recurso original não encontrado"])
        }

        let dir = FileManager.default.temporaryDirectory
            .appendingPathComponent("photohub-uploads/\(itemId.uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)

        var parts: [UploadPart] = []
        let photoBase = (chosen[0].originalFilename as NSString).deletingPathExtension
        for (index, resource) in chosen.enumerated() {
            var filename = resource.originalFilename
            if index > 0 {
                // Par da Live Photo com o mesmo nome-base da foto.
                let ext = (filename as NSString).pathExtension
                filename = ext.isEmpty ? photoBase : "\(photoBase).\(ext)"
            }
            let url = dir.appendingPathComponent(filename)
            if FileManager.default.fileExists(atPath: url.path) {
                try? FileManager.default.removeItem(at: url)
            }
            let options = PHAssetResourceRequestOptions()
            options.isNetworkAccessAllowed = true // original pode estar só no iCloud
            try await withCheckedThrowingContinuation { (cont: CheckedContinuation<Void, Error>) in
                PHAssetResourceManager.default().writeData(
                    for: resource, toFile: url, options: options
                ) { error in
                    if let error { cont.resume(throwing: error) }
                    else { cont.resume() }
                }
            }
            let size = (try? FileManager.default.attributesOfItem(atPath: url.path)[.size] as? NSNumber)?
                .int64Value ?? 0
            parts.append(UploadPart(fileURL: url, name: filename, size: size))
        }
        return parts
    }

    private static func thumbnail(for asset: PHAsset) async -> UIImage? {
        await withCheckedContinuation { cont in
            let options = PHImageRequestOptions()
            options.deliveryMode = .fastFormat
            options.isNetworkAccessAllowed = true
            // requestImage pode chamar o handler mais de uma vez
            // (miniatura degradada + final); resume duplo em
            // CheckedContinuation é crash. Só a primeira resposta vale.
            var resumed = false
            let lock = NSLock()
            PHImageManager.default().requestImage(
                for: asset,
                targetSize: CGSize(width: 160, height: 160),
                contentMode: .aspectFill,
                options: options
            ) { image, _ in
                lock.lock()
                let first = !resumed
                resumed = true
                lock.unlock()
                if first { cont.resume(returning: image) }
            }
        }
    }

    // MARK: - Destino (link próprio via admin)

    private func ensurePortal() async throws -> PortalClient {
        if let portal { return portal }
        guard let pairing = store.pairing else {
            throw PhotoHubError.server("Pareie com o Moto primeiro, na aba Moto.")
        }
        preparingDestination = true
        defer { preparingDestination = false }
        let admin = AdminClient(pairing: pairing)
        // Cada etapa nomeada no erro: "Resposta inesperada" sozinho não
        // dizia se era status, lista de links ou criação do link.
        func staged<T>(_ stage: String, _ work: () async throws -> T) async throws -> T {
            do { return try await work() }
            catch let error as PhotoHubError { throw error.withStage(stage) }
        }
        var status = try await staged("Consultando o Moto") {
            try await admin.status()
        }
        if !status.serverOn {
            _ = try await staged("Ligando o servidor do Moto") {
                try await admin.setServer(on: true)
            }
            for _ in 0..<10 {
                try await Task.sleep(nanoseconds: 1_000_000_000)
                status = try await staged("Consultando o Moto") {
                    try await admin.status()
                }
                if status.serverOn { break }
            }
            guard status.serverOn else {
                throw PhotoHubError.server("O servidor do Moto não ligou. Confira na aba Moto.")
            }
        }
        let links = try await staged("Procurando o link Meu iPhone") {
            try await admin.links()
        }
        var own = links.first { $0.id == pairing.ownLinkId && $0.isUsable }
            ?? links.first { $0.title == "Meu iPhone" && $0.isUsable }
        if own == nil {
            own = try await staged("Criando o link Meu iPhone") {
                try await admin.createLink(title: "Meu iPhone", album: "", days: 365, gb: 100)
            }
        }
        guard let link = own else { throw PhotoHubError.invalidResponse(nil) }
        store.updateOwnLinkId(link.id)
        let client = PortalClient(host: pairing.host, port: status.portalPort, linkId: link.id)
        if let info = try? await client.info(), info.chunk > 0 {
            chunkSize = Int64(info.chunk)
        }
        portal = client
        destinationError = nil
        return client
    }

    // MARK: - Fila

    private func schedule() {
        for item in items where running.count < maxConcurrent {
            guard item.isActive, running[item.id] == nil,
                  item.parts.contains(where: { $0.state == .pendente })
            else { continue }
            let itemId = item.id
            running[itemId] = Task { [weak self] in
                await self?.process(itemId: itemId)
                self?.running[itemId] = nil
                self?.schedule()
            }
        }
    }

    func cancel(itemId: UUID) {
        running[itemId]?.cancel()
        Task {
            if let portal, let item = items.first(where: { $0.id == itemId }) {
                for part in item.parts where part.jobId != nil && !part.state.isSaved {
                    try? await portal.cancel(jobId: part.jobId!)
                    forgetJob(item: item, part: part)
                }
            }
        }
        update(itemId) { item in
            for i in item.parts.indices where !item.parts[i].state.isFinal {
                item.parts[i].state = .cancelado
            }
        }
    }

    func retry(itemId: UUID) {
        portal = nil // relê destino: IP/porta/link podem ter mudado
        update(itemId) { item in
            item.exportError = nil
            for i in item.parts.indices {
                switch item.parts[i].state {
                case .erro, .cancelado:
                    item.parts[i].state = .pendente
                default:
                    break
                }
            }
        }
        schedule()
    }

    func clearFinished() {
        let finished = items.filter { $0.isFinished }
        for item in finished { cleanupFiles(item) }
        items.removeAll { $0.isFinished }
    }

    private func process(itemId: UUID) async {
        guard let item = items.first(where: { $0.id == itemId }) else { return }
        let portal: PortalClient
        do {
            portal = try await ensurePortal()
        } catch let error as PhotoHubError {
            destinationError = error.message
            update(itemId) { item in
                for i in item.parts.indices where item.parts[i].state == .pendente {
                    item.parts[i].state = .erro(error.message)
                }
            }
            return
        } catch {
            return
        }
        for part in item.parts where part.state == .pendente {
            if Task.isCancelled { return }
            await uploadPart(itemId: itemId, partId: part.id, portal: portal)
        }
        if let done = items.first(where: { $0.id == itemId }), done.isSaved {
            cleanupFiles(done)
        }
    }

    private func uploadPart(itemId: UUID, partId: UUID, portal: PortalClient) async {
        guard let item = items.first(where: { $0.id == itemId }),
              let part = item.parts.first(where: { $0.id == partId })
        else { return }
        let deviceId = store.deviceId
        let deviceName = "iPhone · app PhotoHub"
        do {
            // Retomada: job conhecido de uma tentativa anterior.
            if let savedJob = part.jobId ?? recalledJob(item: item, part: part) {
                if let st = try? await portal.status(jobId: savedJob), st.expired != true {
                    if st.isSaved {
                        markSaved(itemId: itemId, partId: partId, jobId: savedJob, status: st)
                        return
                    }
                    if !st.isProblem {
                        try await sendChunks(
                            itemId: itemId, partId: partId, portal: portal,
                            jobId: savedJob, from: st.off ?? 0)
                        try await waitConfirmation(
                            itemId: itemId, partId: partId, portal: portal, jobId: savedJob)
                        return
                    }
                }
                forgetJob(item: item, part: part)
            }

            // Dedupe por SHA-256 antes de subir qualquer byte.
            setPartState(itemId: itemId, partId: partId, .verificando)
            let hash = try await Self.sha256(of: part.fileURL)
            if Task.isCancelled { throw CancellationError() }
            let checked = try await portal.check(
                name: part.name, size: part.size, hash: hash,
                deviceId: deviceId, deviceName: deviceName)
            if checked.duplicate, let dupId = checked.id {
                updatePart(itemId: itemId, partId: partId) { p in
                    p.jobId = dupId
                    p.sentBytes = p.size
                    p.state = .salvo("✅ Já estava salvo no Google Fotos — pode apagar do iPhone")
                }
                return
            }

            let jobId = try await portal.start(
                name: part.name, size: part.size,
                deviceId: deviceId, deviceName: deviceName)
            rememberJob(item: item, part: part, jobId: jobId)
            updatePart(itemId: itemId, partId: partId) { $0.jobId = jobId }
            try await sendChunks(
                itemId: itemId, partId: partId, portal: portal, jobId: jobId, from: 0)
            try await waitConfirmation(
                itemId: itemId, partId: partId, portal: portal, jobId: jobId)
        } catch is CancellationError {
            setPartState(itemId: itemId, partId: partId, .cancelado)
        } catch let error as PhotoHubError {
            if error == .unauthorized { portal0Reset() }
            setPartState(itemId: itemId, partId: partId, .erro(error.message))
        } catch {
            setPartState(itemId: itemId, partId: partId,
                         .erro("Falha no envio. Toque em Tentar novamente para retomar."))
        }
    }

    private func portal0Reset() { portal = nil }

    private func sendChunks(
        itemId: UUID, partId: UUID, portal: PortalClient, jobId: String, from startOffset: Int64
    ) async throws {
        guard let item = items.first(where: { $0.id == itemId }),
              let part = item.parts.first(where: { $0.id == partId })
        else { return }
        setPartState(itemId: itemId, partId: partId, .enviando)
        let handle = try FileHandle(forReadingFrom: part.fileURL)
        defer { try? handle.close() }
        var offset = startOffset
        var failures = 0
        updatePart(itemId: itemId, partId: partId) { $0.sentBytes = offset }
        while offset < part.size {
            if Task.isCancelled { throw CancellationError() }
            try handle.seek(toOffset: UInt64(offset))
            let length = min(chunkSize, part.size - offset)
            let data = handle.readData(ofLength: Int(length))
            guard !data.isEmpty else {
                throw PhotoHubError.server("O arquivo temporário sumiu. Selecione a foto de novo.")
            }
            do {
                offset = try await portal.part(jobId: jobId, offset: offset, data: data)
                failures = 0
                updatePart(itemId: itemId, partId: partId) { $0.sentBytes = offset }
            } catch let error as PhotoHubError {
                // Erro de validação/link não melhora com retry.
                if case .server = error { throw error }
                failures += 1
                if failures > 5 { throw error }
                try await Task.sleep(nanoseconds: UInt64(1 << failures) * 1_000_000_000)
                if let st = try? await portal.status(jobId: jobId), let off = st.off {
                    offset = off
                    updatePart(itemId: itemId, partId: partId) { $0.sentBytes = offset }
                }
            }
        }
    }

    private func waitConfirmation(
        itemId: UUID, partId: UUID, portal: PortalClient, jobId: String
    ) async throws {
        setPartState(itemId: itemId, partId: partId, .salvandoGoogle)
        updatePart(itemId: itemId, partId: partId) { $0.sentBytes = $0.size }
        let deadline = Date().addingTimeInterval(30 * 60)
        while Date() < deadline {
            if Task.isCancelled { throw CancellationError() }
            do {
                let st = try await portal.status(jobId: jobId)
                if st.isSaved {
                    markSaved(itemId: itemId, partId: partId, jobId: jobId, status: st)
                    return
                }
                if st.isProblem {
                    throw PhotoHubError.server(
                        "Ainda não confirmado no Google Fotos (\(st.state)) — não apague do iPhone ainda.")
                }
            } catch let error as PhotoHubError {
                if case .server = error { throw error }
                // Rede caiu durante a espera: continua tentando até o prazo.
            }
            try await Task.sleep(nanoseconds: 3_000_000_000)
        }
        throw PhotoHubError.server(
            "Ainda salvando no Google Fotos… não apague do iPhone até confirmar na aba Moto.")
    }

    private func markSaved(itemId: UUID, partId: UUID, jobId: String, status: PortalStatus) {
        let note: String
        if status.note == "já estava no Google Fotos" || status.state != "confirmado" {
            note = "✅ Já estava salvo no Google Fotos — pode apagar do iPhone"
        } else if let album = status.album, !album.isEmpty {
            note = "✅ Salvo no álbum \(album) — pode apagar do iPhone"
        } else {
            note = "✅ Salvo no Google Fotos — pode apagar do iPhone"
        }
        updatePart(itemId: itemId, partId: partId) { p in
            p.jobId = jobId
            p.sentBytes = p.size
            p.state = .salvo(note)
        }
        if let item = items.first(where: { $0.id == itemId }),
           let part = item.parts.first(where: { $0.id == partId }) {
            forgetJob(item: item, part: part)
        }
    }

    // MARK: - Apagar do iPhone (só após confirmação)

    func deleteFromPhone(itemIds: [UUID]) async {
        // Sem reentrância: toque duplo ou botão + "apagar salvos" ao mesmo
        // tempo disparava dois performChanges para o mesmo asset.
        let targets = items.filter {
            itemIds.contains($0.id) && $0.isSaved && !$0.deletedFromPhone
                && !deletingIds.contains($0.id)
        }
        guard !targets.isEmpty else { return }
        deletingIds.formUnion(targets.map { $0.id })
        defer { deletingIds.subtract(targets.map { $0.id }) }
        deleteError = nil

        // 1) Permissão de escrita antes de qualquer mudança. O PhotosPicker
        //    não exige permissão, mas apagar exige readWrite; sem checar, o
        //    performChanges era o primeiro contato com o TCC.
        var auth = PHPhotoLibrary.authorizationStatus(for: .readWrite)
        if auth == .notDetermined {
            auth = await withCheckedContinuation { cont in
                PHPhotoLibrary.requestAuthorization(for: .readWrite) {
                    cont.resume(returning: $0)
                }
            }
        }

        // 2) Rebusca os assets agora (não reutiliza objeto antigo) e só
        //    apaga quem o iOS diz que pode ser apagado — deleteAssets com
        //    asset de álbum compartilhado/sem permissão pode derrubar o
        //    app com exceção em vez de devolver erro (crash de 30/12/2026).
        let fetched = PHAsset.fetchAssets(
            withLocalIdentifiers: targets.map { $0.assetId }, options: nil)
        var byId: [String: PHAsset] = [:]
        fetched.enumerateObjects { asset, _, _ in byId[asset.localIdentifier] = asset }

        var deletable: [PHAsset] = []
        var firstProblem: String?
        for item in targets {
            let asset = byId[item.assetId]
            let decision = DeleteGate.decide(
                authorization: auth.rawValue,
                assetFound: asset != nil,
                canDelete: asset?.canPerform(.delete) ?? false)
            switch decision {
            case .proceed:
                if let asset { deletable.append(asset) }
            default:
                if firstProblem == nil {
                    firstProblem = DeleteGate.message(for: decision)
                }
            }
        }
        guard !deletable.isEmpty else {
            deleteError = firstProblem
                ?? "Não consegui apagar do iPhone. A foto continua salva no Google Fotos."
            return
        }

        // 3) performChangesAndWait fora da main: erro vira exceção Swift
        //    tratável (inclusive o usuário cancelar o diálogo do sistema),
        //    nunca crash silencioso. O diálogo de confirmação é do iOS.
        let toDelete = deletable
        do {
            try await Task.detached(priority: .userInitiated) {
                try PHPhotoLibrary.shared().performChangesAndWait {
                    PHAssetChangeRequest.deleteAssets(toDelete as NSArray)
                }
            }.value
        } catch {
            let nsError = error as NSError
            // 3072 = usuário cancelou o diálogo de exclusão do sistema.
            deleteError = nsError.code == 3072
                ? "Exclusão cancelada — a foto continua no iPhone e salva no Google Fotos."
                : "Não consegui apagar do iPhone (\(nsError.localizedDescription)). A foto continua salva no Google Fotos."
            return
        }

        // 4) Só marca apagado o que realmente sumiu da biblioteca.
        let remaining = PHAsset.fetchAssets(
            withLocalIdentifiers: deletable.map { $0.localIdentifier }, options: nil)
        var remainingIds: Set<String> = []
        remaining.enumerateObjects { asset, _, _ in remainingIds.insert(asset.localIdentifier) }
        for item in targets where byId[item.assetId] != nil && !remainingIds.contains(item.assetId) {
            update(item.id) { $0.deletedFromPhone = true }
        }
        if let firstProblem { deleteError = firstProblem }
    }

    // MARK: - Utilidades

    private func update(_ itemId: UUID, _ change: (inout UploadItem) -> Void) {
        guard let index = items.firstIndex(where: { $0.id == itemId }) else { return }
        change(&items[index])
    }

    private func updatePart(itemId: UUID, partId: UUID, _ change: (inout UploadPart) -> Void) {
        update(itemId) { item in
            guard let index = item.parts.firstIndex(where: { $0.id == partId }) else { return }
            change(&item.parts[index])
        }
    }

    private func setPartState(itemId: UUID, partId: UUID, _ state: PartState) {
        updatePart(itemId: itemId, partId: partId) { $0.state = state }
    }

    private func jobKey(item: UploadItem, part: UploadPart) -> String {
        "job:\(item.assetId)|\(part.name)|\(part.size)"
    }

    private func rememberJob(item: UploadItem, part: UploadPart, jobId: String) {
        defaults.set(jobId, forKey: jobKey(item: item, part: part))
    }

    private func recalledJob(item: UploadItem, part: UploadPart) -> String? {
        defaults.string(forKey: jobKey(item: item, part: part))
    }

    private func forgetJob(item: UploadItem, part: UploadPart) {
        defaults.removeObject(forKey: jobKey(item: item, part: part))
    }

    private func cleanupFiles(_ item: UploadItem) {
        for part in item.parts {
            try? FileManager.default.removeItem(at: part.fileURL)
        }
    }

    private static func sha256(of url: URL) async throws -> String {
        try await Task.detached(priority: .userInitiated) {
            let handle = try FileHandle(forReadingFrom: url)
            defer { try? handle.close() }
            var hasher = SHA256()
            while true {
                let data = handle.readData(ofLength: 4 * 1024 * 1024)
                if data.isEmpty { break }
                hasher.update(data: data)
            }
            return hasher.finalize().map { String(format: "%02x", $0) }.joined()
        }.value
    }
}
