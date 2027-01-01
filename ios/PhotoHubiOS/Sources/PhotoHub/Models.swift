import Foundation

// Modelos puros (só Foundation) para poder testar em Linux:
// payload do QR de pareamento, API admin (Fase 1) e portal de convidados.

struct PairingPayload: Codable, Equatable {
    var v: Int
    var type: String
    var name: String
    var host: String
    var port: Int
    var token: String

    enum ParseError: Error, Equatable {
        case notJSON
        case unsupportedVersion
        case wrongType
        case invalidHost
        case invalidPort
        case invalidToken

        var message: String {
            switch self {
            case .notJSON: return "Esse QR não é um código de pareamento do PhotoHub."
            case .unsupportedVersion: return "QR de pareamento de uma versão não suportada. Atualize o PhotoHub do Moto."
            case .wrongType: return "Esse QR não é de pareamento do PhotoHub."
            case .invalidHost, .invalidPort: return "QR de pareamento com endereço inválido. Gere um QR novo no Moto."
            case .invalidToken: return "QR de pareamento incompleto. Gere um QR novo no Moto."
            }
        }
    }

    static func parse(_ text: String) throws -> PairingPayload {
        guard let data = text.data(using: .utf8),
              let payload = try? JSONDecoder().decode(PairingPayload.self, from: data)
        else { throw ParseError.notJSON }
        guard payload.v == 1 else { throw ParseError.unsupportedVersion }
        guard payload.type == "photohub-admin" else { throw ParseError.wrongType }
        guard !payload.host.isEmpty,
              payload.host.rangeOfCharacter(from: .whitespacesAndNewlines) == nil
        else { throw ParseError.invalidHost }
        guard (1...65535).contains(payload.port) else { throw ParseError.invalidPort }
        let hex = CharacterSet(charactersIn: "0123456789abcdefABCDEF")
        guard payload.token.count == 64,
              payload.token.unicodeScalars.allSatisfy({ hex.contains($0) })
        else { throw ParseError.invalidToken }
        return payload
    }
}

/// Pareamento guardado no Keychain (host/porta/token + link próprio do Enviar).
struct Pairing: Codable, Equatable {
    var name: String
    var host: String
    var port: Int
    var token: String
    var ownLinkId: String?

    init(payload: PairingPayload) {
        name = payload.name
        host = payload.host
        port = payload.port
        token = payload.token
        ownLinkId = nil
    }
}

// Decodificação tolerante: o Android emite null explícito em campos
// opcionais (ex.: lastUploadAt de link que nunca recebeu envio,
// deviceId de job antigo) e campos novos podem surgir. Campo ausente
// ou null vira o default; tipo errado de verdade continua erro.
// Só `id` é obrigatório — sem ele o item não é utilizável.
private extension KeyedDecodingContainer {
    func tolerantString(forKey key: Key) throws -> String {
        try decodeIfPresent(String.self, forKey: key) ?? ""
    }
    func tolerantBool(forKey key: Key) throws -> Bool {
        try decodeIfPresent(Bool.self, forKey: key) ?? false
    }
    func tolerantInt(forKey key: Key) throws -> Int {
        try decodeIfPresent(Int.self, forKey: key) ?? 0
    }
    func tolerantInt64(forKey key: Key) throws -> Int64 {
        try decodeIfPresent(Int64.self, forKey: key) ?? 0
    }
    func tolerantDouble(forKey key: Key) throws -> Double {
        try decodeIfPresent(Double.self, forKey: key) ?? 0
    }
    /// Para campos novos do contrato (álbum): nem tipo errado quebra
    /// o decode da lista inteira — vira "" e a UI só não mostra nada.
    func lenientString(forKey key: Key) -> String {
        do { return try decodeIfPresent(String.self, forKey: key) ?? "" }
        catch { return "" }
    }
}

struct AdminStatus: Decodable, Equatable {
    var serverOn: Bool
    var serverPreferenceOn: Bool
    var portalPort: Int
    var portalError: String
    var adminPort: Int
    var tunnelOn: Bool
    /// Conexão registrada com a borda. Opcional: APK antigo não manda
    /// o campo (nil = confiar no tunnelOn); false = URL ainda não
    /// resolve, não exibir/compartilhar.
    var tunnelReady: Bool?
    var tunnelStarting: Bool
    var tunnelReconnecting: Bool
    var publicUrl: String
    var tunnelError: String
    var tunnelRestartAt: Double?
    var account: String
    var accountConnected: Bool
    var freeBytes: Int64
    var queue: [String: Int]
    var inviteBaseUrl: String

    private enum CodingKeys: String, CodingKey {
        case serverOn, serverPreferenceOn, portalPort, portalError, adminPort
        case tunnelOn, tunnelReady, tunnelStarting, tunnelReconnecting, publicUrl
        case tunnelError, tunnelRestartAt, account, accountConnected
        case freeBytes, queue, inviteBaseUrl
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        serverOn = try c.tolerantBool(forKey: .serverOn)
        serverPreferenceOn = try c.tolerantBool(forKey: .serverPreferenceOn)
        portalPort = try c.tolerantInt(forKey: .portalPort)
        portalError = try c.tolerantString(forKey: .portalError)
        adminPort = try c.tolerantInt(forKey: .adminPort)
        tunnelOn = try c.tolerantBool(forKey: .tunnelOn)
        tunnelReady = try c.decodeIfPresent(Bool.self, forKey: .tunnelReady)
        tunnelStarting = try c.tolerantBool(forKey: .tunnelStarting)
        tunnelReconnecting = try c.tolerantBool(forKey: .tunnelReconnecting)
        publicUrl = try c.tolerantString(forKey: .publicUrl)
        tunnelError = try c.tolerantString(forKey: .tunnelError)
        tunnelRestartAt = try c.decodeIfPresent(Double.self, forKey: .tunnelRestartAt)
        account = try c.tolerantString(forKey: .account)
        accountConnected = try c.tolerantBool(forKey: .accountConnected)
        freeBytes = try c.tolerantInt64(forKey: .freeBytes)
        queue = try c.decodeIfPresent([String: Int].self, forKey: .queue) ?? [:]
        inviteBaseUrl = try c.tolerantString(forKey: .inviteBaseUrl)
    }
}

/// Estado do álbum do link no Google Fotos. O Moto cria o álbum já
/// na criação do link (com nome de álbum) e reporta o andamento:
/// none = sem álbum, pending = criando, error = falhou (motivo
/// curto em `albumError`), unshared = álbum criado, ainda sem link
/// público (convidado não vê botão de álbum), ready = álbum criado
/// E link público disponível.
enum AlbumState: String, Equatable {
    case none, pending, ready, error, unshared
}

/// O que a aba Moto mostra do álbum de um link (decisão pura,
/// testável em Linux; a view só renderiza).
enum AlbumPresentation: Equatable {
    case hidden
    case pending
    /// Álbum existe, falta o link público. `ownerUrl` é a URL
    /// privada para o dono abrir e compartilhar ("" se não houver).
    case unshared(ownerUrl: String)
    /// Link público disponível. `url` é o link público (convidado/
    /// copiar); `ownerUrl` é a URL privada do dono (pode ser "").
    case ready(url: String, ownerUrl: String)
    case error(message: String)
}

/// Classificação da URL do álbum (31/12/2026): só link PÚBLICO de
/// compartilhamento vai para o convidado — photos.app.goo.gl/<algo>
/// ou photos.google.com/share/<algo> com key=. A URL
/// /album/AF1Qip... é PRIVADA (só abre para o dono logado; o
/// convidado sem login recebe 404) e nunca é tratada como link do
/// convidado aqui, mesmo se um APK antigo a mandar em
/// albumShareUrl/effectiveShareUrl.
enum AlbumShareLink {
    enum Kind: Equatable { case `public`, privateAlbum, invalid }

    static func classify(_ raw: String) -> Kind {
        let value = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !value.isEmpty, value.count <= 500,
              value.rangeOfCharacter(from: .whitespacesAndNewlines) == nil,
              let components = URLComponents(string: value),
              components.scheme?.lowercased() == "https",
              components.user == nil, components.password == nil,
              let host = components.host?.lowercased()
        else { return .invalid }
        let path = components.path
        if host == "photos.app.goo.gl" {
            return path.count > 1 && !path.dropFirst().contains("/")
                ? .public : .invalid
        }
        guard host == "photos.google.com" else { return .invalid }
        let rest = stripUserPrefix(path)
        if rest.hasPrefix("/share/"), rest.count > 7,
           !rest.dropFirst(7).contains("/") {
            let key = components.queryItems?
                .first(where: { $0.name == "key" })?.value ?? ""
            return key.isEmpty ? .invalid : .public
        }
        if rest.hasPrefix("/album/"), rest.count > 7,
           !rest.dropFirst(7).contains("/") {
            return .privateAlbum
        }
        return .invalid
    }

    static func isPublic(_ raw: String) -> Bool {
        classify(raw) == .public
    }

    /// Validação do fluxo "Colar link de compartilhamento":
    /// nil = aceito (link público); senão, mensagem clara.
    static func pasteError(_ raw: String) -> String? {
        let value = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if value.isEmpty {
            return "Cole o link de compartilhamento do álbum (photos.app.goo.gl/…)."
        }
        switch classify(value) {
        case .public:
            return nil
        case .privateAlbum:
            return "Esse é o endereço privado do álbum (photos.google.com/album/…): ele só abre para você logado e dá erro para o convidado. No Google Fotos, abra o álbum → Compartilhar → criar link, desative só Colaborações (comentários e localização podem ficar ligados), copie o link photos.app.goo.gl e cole aqui."
        case .invalid:
            return "Esse link não parece um link público de compartilhamento do Google Fotos. Copie o link photos.app.goo.gl gerado em Compartilhar no álbum e cole aqui."
        }
    }

    private static func stripUserPrefix(_ path: String) -> String {
        // /u/<n>/album/... -> /album/...
        let parts = path.split(separator: "/", omittingEmptySubsequences: false)
        // parts: ["", "u", "0", "album", ...]
        if parts.count > 3, parts[1] == "u",
           !parts[2].isEmpty, parts[2].allSatisfy({ $0.isNumber }) {
            return "/" + parts.dropFirst(3).joined(separator: "/")
        }
        return path
    }
}

struct AdminLink: Decodable, Identifiable, Equatable {
    var id: String
    var title: String
    var album: String
    /// Link PÚBLICO do álbum ("" se ainda não houver): é o que o
    /// convidado vê e o que "Copiar link do álbum" copia. Não
    /// confundir com o convite (`url` / InviteURL), que é o link
    /// de envio dos convidados. APK antigo pode mandar a URL
    /// privada aqui — `publicAlbumUrl` filtra.
    var albumShareUrl: String
    /// URL privada para o dono abrir o álbum e compartilhar
    /// (albumOwnerUrl do admin; "" em APK antigo).
    var albumOwnerUrl: String
    var albumState: AlbumState
    /// Motivo curto quando albumState == .error ("" nos demais).
    var albumError: String
    var shareUrl: String
    var effectiveShareUrl: String
    var expires: Double
    var capBytes: Int64
    var active: Bool
    var expired: Bool
    var url: String
    var notice: String
    var usedFiles: Int
    var usedBytes: Int64
    var confirmedFiles: Int
    var devices: Int
    var savedBytes: Int64
    /// null no Android enquanto o link nunca recebeu envio.
    var lastUploadAt: Double?
    var pendingFiles: Int

    var isUsable: Bool { active && !expired }
    var expiresDate: Date { Date(timeIntervalSince1970: expires) }

    /// Link público do álbum, de onde quer que ele tenha vindo
    /// (albumShareUrl/shareUrl/effectiveShareUrl), ou "".
    var publicAlbumUrl: String {
        for candidate in [albumShareUrl, shareUrl, effectiveShareUrl] {
            let value = candidate.trimmingCharacters(in: .whitespaces)
            if AlbumShareLink.isPublic(value) { return value }
        }
        return ""
    }

    /// URL para o dono abrir o álbum e compartilhar: a privada do
    /// admin; sem ela (APK antigo), a privada que tiver vindo nos
    /// outros campos; senão o próprio link público; senão "".
    var ownerAlbumUrl: String {
        let owner = albumOwnerUrl.trimmingCharacters(in: .whitespaces)
        if AlbumShareLink.classify(owner) == .privateAlbum
            || AlbumShareLink.isPublic(owner) {
            return owner
        }
        for candidate in [albumShareUrl, effectiveShareUrl, shareUrl] {
            let value = candidate.trimmingCharacters(in: .whitespaces)
            if AlbumShareLink.classify(value) == .privateAlbum {
                return value
            }
        }
        return publicAlbumUrl
    }

    /// Sem álbum (biblioteca) nada muda na UI. `ready`/`unshared`
    /// são refinados pela classificação real das URLs (APK antigo
    /// mandava a URL privada como "ready": aqui isso lê unshared,
    /// nunca botão para o convidado). Erro sem motivo ganha texto
    /// padrão e motivo longo é cortado para caber numa linha.
    var albumPresentation: AlbumPresentation {
        guard !album.trimmingCharacters(in: .whitespaces).isEmpty else {
            return .hidden
        }
        switch albumState {
        case .none:
            return .hidden
        case .pending:
            return .pending
        case .ready, .unshared:
            if !publicAlbumUrl.isEmpty {
                return .ready(url: publicAlbumUrl, ownerUrl: ownerAlbumUrl)
            }
            if albumState == .unshared || !ownerAlbumUrl.isEmpty {
                return .unshared(ownerUrl: ownerAlbumUrl)
            }
            return .pending
        case .error:
            let reason = albumError
                .split(whereSeparator: { $0.isWhitespace })
                .joined(separator: " ")
            if reason.isEmpty {
                return .error(message: "Não foi possível criar o álbum no Google Fotos.")
            }
            let short = reason.count > 120
                ? String(reason.prefix(119)) + "…"
                : reason
            return .error(message: "Álbum não criado: \(short)")
        }
    }

    private enum CodingKeys: String, CodingKey {
        case id, title, album, albumShareUrl, albumOwnerUrl
        case albumState, albumError
        case shareUrl, effectiveShareUrl, expires, capBytes
        case active, expired, url, notice, usedFiles, usedBytes
        case confirmedFiles, devices, savedBytes, lastUploadAt, pendingFiles
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(String.self, forKey: .id)
        title = try c.tolerantString(forKey: .title)
        album = try c.tolerantString(forKey: .album)
        // Contrato novo do admin. APK antigo não manda os campos:
        // albumShareUrl/albumError viram "" e albumState vira .none
        // (escolha deliberada: derivar .pending de álbum não-vazio
        // mostraria "Álbum sendo criado…" para sempre num APK que
        // nem cria álbum na criação do link; .none mantém a tela
        // exatamente como era). Estado desconhecido também não
        // quebra: com URL presente vale .ready (a URL é o sinal
        // mais forte), sem URL vale .none.
        albumShareUrl = c.lenientString(forKey: .albumShareUrl)
        albumOwnerUrl = c.lenientString(forKey: .albumOwnerUrl)
        albumError = c.lenientString(forKey: .albumError)
        shareUrl = try c.tolerantString(forKey: .shareUrl)
        effectiveShareUrl = try c.tolerantString(forKey: .effectiveShareUrl)
        if let parsed = AlbumState(rawValue: c.lenientString(forKey: .albumState)) {
            albumState = parsed
        } else if AlbumShareLink.isPublic(albumShareUrl)
            || AlbumShareLink.isPublic(shareUrl)
            || AlbumShareLink.isPublic(effectiveShareUrl) {
            // Estado desconhecido/ausente com link público: a URL
            // pública é o sinal mais forte.
            albumState = .ready
        } else if AlbumShareLink.classify(albumShareUrl) == .privateAlbum
            || AlbumShareLink.classify(albumOwnerUrl) == .privateAlbum
            || AlbumShareLink.classify(effectiveShareUrl) == .privateAlbum {
            // APK antigo sem albumState, só com a URL privada:
            // álbum existe, falta compartilhar (unshared) — nunca
            // ready com URL que dá 404 para o convidado.
            albumState = .unshared
        } else {
            albumState = .none
        }
        expires = try c.tolerantDouble(forKey: .expires)
        capBytes = try c.tolerantInt64(forKey: .capBytes)
        active = try c.tolerantBool(forKey: .active)
        expired = try c.tolerantBool(forKey: .expired)
        url = try c.tolerantString(forKey: .url)
        notice = try c.tolerantString(forKey: .notice)
        usedFiles = try c.tolerantInt(forKey: .usedFiles)
        usedBytes = try c.tolerantInt64(forKey: .usedBytes)
        confirmedFiles = try c.tolerantInt(forKey: .confirmedFiles)
        devices = try c.tolerantInt(forKey: .devices)
        savedBytes = try c.tolerantInt64(forKey: .savedBytes)
        lastUploadAt = try c.decodeIfPresent(Double.self, forKey: .lastUploadAt)
        pendingFiles = try c.tolerantInt(forKey: .pendingFiles)
    }
}

/// Convite montado na hora de copiar/compartilhar/QR, nunca da
/// `link.url` congelada numa leitura anterior: o quick tunnel troca
/// de host a cada restart e convite com host antigo nasce morto
/// (sintoma 30/12/2026: app mostrava charged-… e o convite colado
/// era …nships). Base = publicUrl atual se o túnel está pronto;
/// senão inviteBaseUrl atual (rede local); link.url só sem status.
enum InviteURL {
    static func compose(link: AdminLink, status: AdminStatus?) -> String {
        guard let status else { return link.url }
        if status.tunnelReady != false, !status.publicUrl.isEmpty {
            return trimmed(status.publicUrl) + "/#" + link.id
        }
        if !status.inviteBaseUrl.isEmpty {
            return trimmed(status.inviteBaseUrl) + "/#" + link.id
        }
        return link.url
    }

    private static func trimmed(_ base: String) -> String {
        base.hasSuffix("/") ? String(base.dropLast()) : base
    }
}

struct AdminJob: Decodable, Identifiable, Equatable {
    var id: String
    var linkId: String
    var name: String
    var size: Int64
    var receivedBytes: Int64
    var state: String
    var note: String
    var tries: Int
    var updated: Double
    /// null em jobs antigos, de antes do rastreio de dispositivo.
    var deviceId: String?
    var deviceName: String
    var deviceNickname: String

    var displayDevice: String {
        deviceNickname.isEmpty ? deviceName : deviceNickname
    }
    var updatedDate: Date { Date(timeIntervalSince1970: updated) }

    private enum CodingKeys: String, CodingKey {
        case id, linkId, name, size, receivedBytes, state, note, tries
        case updated, deviceId, deviceName, deviceNickname
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(String.self, forKey: .id)
        linkId = try c.tolerantString(forKey: .linkId)
        name = try c.tolerantString(forKey: .name)
        size = try c.tolerantInt64(forKey: .size)
        receivedBytes = try c.tolerantInt64(forKey: .receivedBytes)
        state = try c.tolerantString(forKey: .state)
        note = try c.tolerantString(forKey: .note)
        tries = try c.tolerantInt(forKey: .tries)
        updated = try c.tolerantDouble(forKey: .updated)
        deviceId = try c.decodeIfPresent(String.self, forKey: .deviceId)
        deviceName = try c.tolerantString(forKey: .deviceName)
        deviceNickname = try c.tolerantString(forKey: .deviceNickname)
    }
}

struct AdminDevice: Decodable, Identifiable, Equatable {
    var id: String
    var name: String
    var nickname: String
    var updated: Double

    var displayName: String { nickname.isEmpty ? name : nickname }

    private enum CodingKeys: String, CodingKey {
        case id, name, nickname, updated
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(String.self, forKey: .id)
        name = try c.tolerantString(forKey: .name)
        nickname = try c.tolerantString(forKey: .nickname)
        updated = try c.tolerantDouble(forKey: .updated)
    }
}

struct LinksResponse: Decodable { var links: [AdminLink] }
struct LinkResponse: Decodable { var link: AdminLink }
struct JobsResponse: Decodable { var jobs: [AdminJob] }
struct DevicesResponse: Decodable { var devices: [AdminDevice] }
struct APIErrorBody: Decodable { var error: String }

// Portal de convidados (mesmo protocolo da página web do convidado).
struct PortalInfo: Decodable {
    var title: String
    var album: String
    var shareUrl: String?
    var chunk: Int

    private enum CodingKeys: String, CodingKey {
        case title, album, shareUrl, chunk
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        title = try c.tolerantString(forKey: .title)
        album = try c.tolerantString(forKey: .album)
        shareUrl = try c.decodeIfPresent(String.self, forKey: .shareUrl)
        chunk = try c.tolerantInt(forKey: .chunk)
    }
}

struct PortalCheck: Decodable {
    var duplicate: Bool
    var id: String?
    var shareUrl: String?
}

struct PortalStart: Decodable { var id: String }
struct PortalPart: Decodable { var off: Int64 }

struct PortalStatus: Decodable {
    var state: String
    var off: Int64?
    var size: Int64?
    var album: String?
    var shareUrl: String?
    var note: String?
    var expired: Bool?

    var isSaved: Bool { ["confirmado", "cópia", "duplicado"].contains(state) }
    var isProblem: Bool { ["falha", "revisar", "expirado", "cancelado"].contains(state) }
}

enum Format {
    static func bytes(_ n: Int64) -> String {
        let f = ByteCountFormatter()
        f.countStyle = .file
        f.allowedUnits = [.useKB, .useMB, .useGB]
        return f.string(fromByteCount: n)
    }

    static func date(_ d: Date) -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "pt_BR")
        f.dateStyle = .medium
        f.timeStyle = .short
        return f.string(from: d)
    }

    static func day(_ d: Date) -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "pt_BR")
        f.dateStyle = .medium
        f.timeStyle = .none
        return f.string(from: d)
    }
}

/// Decisão pura do apagar do iPhone (testável em Linux, sem PhotoKit).
/// O crash de 30/12/2026 ao tocar em "Apagar do iPhone" veio do caminho
/// de exclusão sem nenhuma checagem prévia: asset não encontrado, sem
/// permissão de escrita ou asset que não pode ser apagado (ex.: álbum
/// compartilhado) iam direto para o PHAssetChangeRequest, que pode
/// derrubar o app com exceção em vez de devolver erro.
enum DeleteGate {
    enum Decision: Equatable {
        case proceed
        case needsAuthorization
        case denied
        case assetNotFound
        case cannotDelete
    }

    /// - authorization: rawValue de PHAuthorizationStatus
    ///   (0 notDetermined, 1 restricted, 2 denied, 3 authorized, 4 limited)
    static func decide(authorization: Int, assetFound: Bool, canDelete: Bool) -> Decision {
        switch authorization {
        case 0: return .needsAuthorization
        case 3, 4: break // authorized / limited: segue para as checagens do asset
        default: return .denied
        }
        if !assetFound { return .assetNotFound }
        if !canDelete { return .cannotDelete }
        return .proceed
    }

    static func message(for decision: Decision) -> String? {
        switch decision {
        case .proceed, .needsAuthorization:
            return nil
        case .denied:
            return "Sem permissão para apagar. Libere em Ajustes → PhotoHub → Fotos → Todas as Fotos e tente de novo. A foto continua salva no Google Fotos."
        case .assetNotFound:
            return "Não encontrei esta foto na biblioteca (pode já ter sido apagada ou o acesso é limitado). Nada foi apagado pelo app."
        case .cannotDelete:
            return "O iOS não permite apagar esta foto pelo app (ex.: álbum compartilhado). Apague manualmente no app Fotos — ela já está salva no Google Fotos."
        }
    }
}

/// Pop-up flutuante de mensagens (paridade com o APK 2.10.14):
/// lógica pura de tempo — mensagem comum some sozinha com tempo
/// proporcional ao texto; erro fica até dispensar.
enum PopupTiming {
    /// Janela para desfazer a exclusão de link (pedido do Gustavo).
    static let undoWindowSeconds = 10

    /// Segundos até sumir sozinho, ou nil se fica até dispensar.
    static func autoDismissSeconds(text: String, persistent: Bool) -> Double? {
        if persistent { return nil }
        // 4s base + leitura, teto de 10s (igual ao Android).
        return min(10, max(4, 3 + Double(text.count) / 25))
    }
}

/// Exclusão adiada com desfazer: confirmar no swipe tira a linha
/// da lista, mas a exclusão de verdade na API só acontece ao fim
/// da janela. Desfazer dentro da janela cancela. Excluir outro
/// link no meio-tempo confirma o anterior na hora (fila de um),
/// sem perder nenhum dos dois. Lógica pura/testável; o relógio e
/// a chamada de API ficam no view model.
struct DeferredDeletionQueue {
    private(set) var pendingID: String?

    var isPending: Bool { pendingID != nil }

    func isPending(_ id: String) -> Bool { pendingID == id }

    /// Agenda a exclusão de `id`. Retorna o id anterior que deve
    /// ser confirmado imediatamente, se havia outro pendente.
    mutating func schedule(_ id: String) -> String? {
        let previous = pendingID == id ? nil : pendingID
        pendingID = id
        return previous
    }

    /// Desfazer: cancela se `id` é o pendente. True se cancelou.
    mutating func undo(_ id: String) -> Bool {
        guard pendingID == id else { return false }
        pendingID = nil
        return true
    }

    /// Janela vencida: confirma se `id` ainda é o pendente.
    /// True se deve excluir de verdade agora.
    mutating func expire(_ id: String) -> Bool {
        guard pendingID == id else { return false }
        pendingID = nil
        return true
    }
}
