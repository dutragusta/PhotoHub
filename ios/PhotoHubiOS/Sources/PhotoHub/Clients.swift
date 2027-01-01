import Foundation

enum PhotoHubError: Error, Equatable {
    case unauthorized          // 401: pareamento recusado
    case server(String)        // mensagem pt-BR vinda do Moto
    case unreachable           // sem resposta (IP mudou, Moto desligado, fora do Wi-Fi)
    case invalidResponse(String?) // detalhe seguro (ex.: nome do campo), nunca token

    var message: String {
        switch self {
        case .unauthorized:
            return "O Moto recusou o pareamento. Gere um QR novo em Ajustes → Parear iPhone e escaneie de novo."
        case .server(let text):
            return text
        case .unreachable:
            return "Não consegui falar com o Moto. Confira se ele está ligado e no mesmo Wi-Fi; se o IP dele mudou, escaneie um QR novo."
        case .invalidResponse(let detail):
            if let detail, !detail.isEmpty {
                return "Resposta inesperada do Moto (\(detail)). Tente de novo."
            }
            return "Resposta inesperada do Moto. Tente de novo."
        }
    }

    /// Prefixa a etapa que falhou (ex.: "criando o link Meu iPhone"),
    /// sem esconder o erro original nem vazar token.
    func withStage(_ stage: String) -> PhotoHubError {
        .server("\(stage): \(message)")
    }
}

private func perform<T: Decodable>(
    _ request: URLRequest, session: URLSession, as type: T.Type
) async throws -> T {
    let data: Data
    let response: URLResponse
    do {
        (data, response) = try await session.data(for: request)
    } catch let error as URLError where error.code == .cancelled {
        throw CancellationError()
    } catch {
        throw PhotoHubError.unreachable
    }
    guard let http = response as? HTTPURLResponse else { throw PhotoHubError.invalidResponse(nil) }
    if http.statusCode == 401 { throw PhotoHubError.unauthorized }
    if !(200..<300).contains(http.statusCode) {
        if let body = try? JSONDecoder().decode(APIErrorBody.self, from: data), !body.error.isEmpty {
            throw PhotoHubError.server(body.error)
        }
        throw PhotoHubError.server("O Moto respondeu com erro (\(http.statusCode)).")
    }
    do {
        return try JSONDecoder().decode(T.self, from: data)
    } catch let error as DecodingError {
        // Só o caminho do campo (ex.: "links.lastUploadAt") — seguro
        // para mostrar e suficiente para diagnosticar sem o payload.
        let context: DecodingError.Context?
        switch error {
        case .typeMismatch(_, let c), .valueNotFound(_, let c),
             .keyNotFound(_, let c), .dataCorrupted(let c):
            context = c
        @unknown default:
            context = nil
        }
        let path = context?.codingPath
            .map { $0.intValue.map { "[\($0)]" } ?? $0.stringValue }
            .joined(separator: ".")
            .replacingOccurrences(of: ".[", with: "[")
        throw PhotoHubError.invalidResponse(
            path.flatMap { $0.isEmpty ? nil : "campo \($0)" })
    } catch {
        throw PhotoHubError.invalidResponse(nil)
    }
}

private func makeSession(timeout: TimeInterval) -> URLSession {
    let config = URLSessionConfiguration.ephemeral
    config.timeoutIntervalForRequest = timeout
    config.timeoutIntervalForResource = timeout * 6
    config.waitsForConnectivity = false
    return URLSession(configuration: config)
}

/// Cliente da API de administração da Fase 1 (porta 8798, Bearer token).
struct AdminClient {
    let pairing: Pairing
    private let session = makeSession(timeout: 5)

    private var base: String { "http://\(pairing.host):\(pairing.port)/admin/v1" }

    private func request(_ method: String, _ path: String, body: [String: Any]? = nil) -> URLRequest {
        var req = URLRequest(url: URL(string: base + path)!)
        req.httpMethod = method
        req.setValue("Bearer \(pairing.token)", forHTTPHeaderField: "Authorization")
        if let body {
            req.httpBody = try? JSONSerialization.data(withJSONObject: body)
            req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        }
        return req
    }

    func status() async throws -> AdminStatus {
        try await perform(request("GET", "/status"), session: session, as: AdminStatus.self)
    }

    func links() async throws -> [AdminLink] {
        try await perform(request("GET", "/links"), session: session, as: LinksResponse.self).links
    }

    func createLink(title: String, album: String, days: Int, gb: Int) async throws -> AdminLink {
        let body: [String: Any] = ["title": title, "album": album, "days": days, "gb": gb]
        return try await perform(request("POST", "/links", body: body), session: session, as: LinkResponse.self).link
    }

    func patchLink(id: String, body: [String: Any]) async throws -> AdminLink {
        try await perform(request("PATCH", "/links/\(id)", body: body), session: session, as: LinkResponse.self).link
    }

    /// Salva o link público do álbum (fluxo "Colar link de
    /// compartilhamento"): PATCH parcial só com shareUrl — o
    /// AdminServer mantém título/álbum/validade/cota atuais.
    func patchShareUrl(id: String, shareUrl: String) async throws -> AdminLink {
        try await patchLink(id: id, body: ["shareUrl": shareUrl])
    }

    func deleteLink(id: String) async throws {
        struct Deleted: Decodable { var deleted: Bool }
        _ = try await perform(request("DELETE", "/links/\(id)"), session: session, as: Deleted.self)
    }

    func jobs() async throws -> [AdminJob] {
        try await perform(request("GET", "/jobs"), session: session, as: JobsResponse.self).jobs
    }

    func devices() async throws -> [AdminDevice] {
        try await perform(request("GET", "/devices"), session: session, as: DevicesResponse.self).devices
    }

    func patchDevice(id: String, nickname: String) async throws {
        struct Updated: Decodable { var updated: Bool }
        _ = try await perform(
            request("PATCH", "/devices/\(id)", body: ["nickname": nickname]),
            session: session, as: Updated.self)
    }

    func setServer(on: Bool) async throws -> AdminStatus {
        try await perform(request("POST", "/server", body: ["on": on]), session: session, as: AdminStatus.self)
    }

    func setTunnel(on: Bool, restartAfterMinutes: Int? = nil) async throws -> AdminStatus {
        var body: [String: Any] = ["on": on]
        if let restartAfterMinutes { body["restartAfterMinutes"] = restartAfterMinutes }
        return try await perform(request("POST", "/tunnel", body: body), session: session, as: AdminStatus.self)
    }
}

/// Cliente do portal de convidados — mesmo protocolo da página web:
/// POST /info /check /start /part /status /cancel com X-PH/X-Link/X-Id/X-Offset.
struct PortalClient {
    let host: String
    let port: Int
    let linkId: String
    private let session = makeSession(timeout: 30)

    private func request(_ path: String, jobId: String = "", offset: Int64 = 0, body: Data) -> URLRequest {
        var req = URLRequest(url: URL(string: "http://\(host):\(port)/\(path)")!)
        req.httpMethod = "POST"
        req.setValue("1", forHTTPHeaderField: "X-PH")
        req.setValue(linkId, forHTTPHeaderField: "X-Link")
        req.setValue(jobId, forHTTPHeaderField: "X-Id")
        req.setValue(String(offset), forHTTPHeaderField: "X-Offset")
        req.httpBody = body
        return req
    }

    private func jsonBody(_ dict: [String: Any]) -> Data {
        (try? JSONSerialization.data(withJSONObject: dict)) ?? Data("{}".utf8)
    }

    func info() async throws -> PortalInfo {
        try await perform(request("info", body: jsonBody([:])), session: session, as: PortalInfo.self)
    }

    func check(name: String, size: Int64, hash: String, deviceId: String, deviceName: String) async throws -> PortalCheck {
        let body = jsonBody([
            "name": name, "size": size, "hash": hash,
            "deviceId": deviceId, "deviceName": deviceName,
        ])
        return try await perform(request("check", body: body), session: session, as: PortalCheck.self)
    }

    func start(name: String, size: Int64, deviceId: String, deviceName: String) async throws -> String {
        let body = jsonBody([
            "name": name, "size": size,
            "deviceId": deviceId, "deviceName": deviceName,
        ])
        return try await perform(request("start", body: body), session: session, as: PortalStart.self).id
    }

    func part(jobId: String, offset: Int64, data: Data) async throws -> Int64 {
        try await perform(request("part", jobId: jobId, offset: offset, body: data),
                          session: session, as: PortalPart.self).off
    }

    func status(jobId: String) async throws -> PortalStatus {
        try await perform(request("status", jobId: jobId, body: jsonBody([:])),
                          session: session, as: PortalStatus.self)
    }

    func cancel(jobId: String) async throws {
        struct AnyBody: Decodable {}
        // /cancel pode responder 409 se já confirmou; tratamos no chamador.
        _ = try await perform(request("cancel", jobId: jobId, body: jsonBody([:])),
                              session: session, as: AnyBody.self)
    }
}
