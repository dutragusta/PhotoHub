import XCTest
@testable import PhotoHubModels

final class ModelsTests: XCTestCase {
    let token = String(repeating: "ab", count: 32)

    func testParsePairingQRValido() throws {
        let json = """
        {"v":1,"type":"photohub-admin","name":"moto g(9) play","host":"192.168.0.10","port":8798,"token":"\(token)"}
        """
        let payload = try PairingPayload.parse(json)
        XCTAssertEqual(payload.host, "192.168.0.10")
        XCTAssertEqual(payload.port, 8798)
        XCTAssertEqual(payload.token, token)
    }

    func testParsePairingQRInvalido() {
        XCTAssertThrowsError(try PairingPayload.parse("https://exemplo.com")) {
            XCTAssertEqual($0 as? PairingPayload.ParseError, .notJSON)
        }
        XCTAssertThrowsError(try PairingPayload.parse(
            #"{"v":2,"type":"photohub-admin","name":"x","host":"1.2.3.4","port":8798,"token":"\#(token)"}"#)) {
            XCTAssertEqual($0 as? PairingPayload.ParseError, .unsupportedVersion)
        }
        XCTAssertThrowsError(try PairingPayload.parse(
            #"{"v":1,"type":"outro","name":"x","host":"1.2.3.4","port":8798,"token":"\#(token)"}"#)) {
            XCTAssertEqual($0 as? PairingPayload.ParseError, .wrongType)
        }
        XCTAssertThrowsError(try PairingPayload.parse(
            #"{"v":1,"type":"photohub-admin","name":"x","host":"1.2.3.4","port":8798,"token":"curto"}"#)) {
            XCTAssertEqual($0 as? PairingPayload.ParseError, .invalidToken)
        }
        XCTAssertThrowsError(try PairingPayload.parse(
            #"{"v":1,"type":"photohub-admin","name":"x","host":"1.2.3.4","port":99999,"token":"\#(token)"}"#)) {
            XCTAssertEqual($0 as? PairingPayload.ParseError, .invalidPort)
        }
    }

    func testDecodeAdminStatus() throws {
        let json = """
        {"serverOn":true,"serverPreferenceOn":true,"portalPort":8787,"portalError":"",
         "adminPort":8798,"tunnelOn":true,"tunnelStarting":false,"tunnelReconnecting":false,
         "publicUrl":"https://exemplo.trycloudflare.com","tunnelError":"","tunnelRestartAt":null,
         "account":"conta@example.com","accountConnected":true,"freeBytes":12345678901,
         "queue":{"recebendo":1,"confirmado":42},"inviteBaseUrl":"https://exemplo.trycloudflare.com"}
        """
        let status = try JSONDecoder().decode(AdminStatus.self, from: Data(json.utf8))
        XCTAssertTrue(status.serverOn)
        XCTAssertEqual(status.queue["confirmado"], 42)
        XCTAssertNil(status.tunnelRestartAt)
    }

    func testDecodeAdminLinkEUsable() throws {
        let json = """
        {"links":[{"id":"abc","title":"Viagem","album":"Maceió","shareUrl":"",
         "effectiveShareUrl":"","expires":1799000000,"capBytes":5368709120,"active":true,
         "expired":false,"url":"https://exemplo.trycloudflare.com/#abc","notice":"",
         "usedFiles":12,"usedBytes":345,"confirmedFiles":10,"devices":3,
         "savedBytes":300,"lastUploadAt":1798000000,"pendingFiles":2}]}
        """
        let links = try JSONDecoder().decode(LinksResponse.self, from: Data(json.utf8)).links
        XCTAssertEqual(links.count, 1)
        XCTAssertTrue(links[0].isUsable)
        XCTAssertEqual(links[0].pendingFiles, 2)
    }

    // Regressão do teste real de 30/12/2026: o Android emite
    // "lastUploadAt": null para link que nunca recebeu envio
    // (AdminServer.linkMap: history[3] == 0 ? null : history[3], e o
    // AdminJson escreve null explícito). Link recém-criado — inclusive
    // o "Meu iPhone" da aba Enviar — sempre vem assim.
    func testDecodeLinkNovoSemEnvioLastUploadAtNull() throws {
        let json = """
        {"links":[{"id":"abc","title":"Meu iPhone","album":"","shareUrl":"",
         "effectiveShareUrl":"","expires":1830000000,"capBytes":107374182400,
         "active":true,"expired":false,
         "url":"https://exemplo.trycloudflare.com/#abc","notice":"",
         "usedFiles":0,"usedBytes":0,"confirmedFiles":0,"devices":0,
         "savedBytes":0,"lastUploadAt":null,"pendingFiles":0}]}
        """
        let links = try JSONDecoder().decode(LinksResponse.self, from: Data(json.utf8)).links
        XCTAssertEqual(links.count, 1)
        XCTAssertTrue(links[0].isUsable)
        XCTAssertNil(links[0].lastUploadAt)
    }

    func testDecodeCreateLinkResponseLastUploadAtNull() throws {
        // Resposta do POST /admin/v1/links (201 {"link": ...}).
        let json = """
        {"link":{"id":"abc","title":"Meu iPhone","album":"","shareUrl":"",
         "effectiveShareUrl":"","expires":1830000000,"capBytes":107374182400,
         "active":true,"expired":false,
         "url":"http://192.168.0.10:8787/#abc","notice":"",
         "usedFiles":0,"usedBytes":0,"confirmedFiles":0,"devices":0,
         "savedBytes":0,"lastUploadAt":null,"pendingFiles":0}}
        """
        let link = try JSONDecoder().decode(LinkResponse.self, from: Data(json.utf8)).link
        XCTAssertEqual(link.title, "Meu iPhone")
        XCTAssertNil(link.lastUploadAt)
    }

    // Jobs antigos (antes das colunas device_id/device_name) têm
    // device_id NULL no banco; o AdminServer emite "deviceId": null
    // (deviceName/note são normalizados no HubDb.readJob, deviceId não).
    func testDecodeJobAntigoDeviceIdNull() throws {
        let json = """
        {"jobs":[{"id":"job1.jpg","linkId":"abc","name":"IMG_0001.JPG",
         "size":3456789,"receivedBytes":3456789,"state":"confirmado",
         "note":"","tries":0,"updated":1798000000,
         "deviceId":null,"deviceName":"Dispositivo desconhecido",
         "deviceNickname":""}]}
        """
        let jobs = try JSONDecoder().decode(JobsResponse.self, from: Data(json.utf8)).jobs
        XCTAssertEqual(jobs.count, 1)
        XCTAssertNil(jobs[0].deviceId)
        XCTAssertEqual(jobs[0].displayDevice, "Dispositivo desconhecido")
    }

    func testDecodeAdminStatusTunnelReady() throws {
        // APK novo manda tunnelReady; antigo não manda (nil).
        let novo = """
        {"serverOn":true,"tunnelOn":true,"tunnelReady":false,
         "publicUrl":"","queue":{}}
        """
        let statusNovo = try JSONDecoder().decode(
            AdminStatus.self, from: Data(novo.utf8))
        XCTAssertEqual(statusNovo.tunnelReady, false)

        let antigo = """
        {"serverOn":true,"tunnelOn":true,
         "publicUrl":"https://exemplo.trycloudflare.com","queue":{}}
        """
        let statusAntigo = try JSONDecoder().decode(
            AdminStatus.self, from: Data(antigo.utf8))
        XCTAssertNil(statusAntigo.tunnelReady)
    }

    func testDecodePortal() throws {
        let check = try JSONDecoder().decode(
            PortalCheck.self, from: Data(#"{"duplicate":true,"id":"job1"}"#.utf8))
        XCTAssertTrue(check.duplicate)
        XCTAssertEqual(check.id, "job1")

        let status = try JSONDecoder().decode(
            PortalStatus.self,
            from: Data(#"{"state":"confirmado","off":10,"size":10,"album":"","note":""}"#.utf8))
        XCTAssertTrue(status.isSaved)
        XCTAssertFalse(status.isProblem)

        let falha = try JSONDecoder().decode(
            PortalStatus.self, from: Data(#"{"state":"revisar"}"#.utf8))
        XCTAssertTrue(falha.isProblem)
    }

    func testPairingCodableSemTokenNoTexto() throws {
        // Round-trip do que vai para o Keychain.
        let payload = PairingPayload(
            v: 1, type: "photohub-admin", name: "moto",
            host: "192.168.0.10", port: 8798, token: token)
        var pairing = Pairing(payload: payload)
        pairing.ownLinkId = "link123"
        let data = try JSONEncoder().encode(pairing)
        let back = try JSONDecoder().decode(Pairing.self, from: data)
        XCTAssertEqual(back, pairing)
    }

    func testDeleteGate() {
        // authorized/limited + asset apagável = prossegue
        XCTAssertEqual(DeleteGate.decide(authorization: 3, assetFound: true, canDelete: true), .proceed)
        XCTAssertEqual(DeleteGate.decide(authorization: 4, assetFound: true, canDelete: true), .proceed)
        // sem permissão nunca chega no PhotoKit
        XCTAssertEqual(DeleteGate.decide(authorization: 0, assetFound: true, canDelete: true), .needsAuthorization)
        XCTAssertEqual(DeleteGate.decide(authorization: 2, assetFound: true, canDelete: true), .denied)
        XCTAssertEqual(DeleteGate.decide(authorization: 1, assetFound: true, canDelete: true), .denied)
        // asset sumiu / não apagável: mensagem, sem performChanges
        XCTAssertEqual(DeleteGate.decide(authorization: 3, assetFound: false, canDelete: false), .assetNotFound)
        XCTAssertEqual(DeleteGate.decide(authorization: 4, assetFound: true, canDelete: false), .cannotDelete)
        XCTAssertNotNil(DeleteGate.message(for: .denied))
        XCTAssertNotNil(DeleteGate.message(for: .assetNotFound))
        XCTAssertNotNil(DeleteGate.message(for: .cannotDelete))
        XCTAssertNil(DeleteGate.message(for: .proceed))
    }

    func testInviteUrlUsaHostAtualDoTunel() throws {
        // Regressão 30/12/2026: link lido com host antigo do túnel,
        // status já com host novo — convite tem que sair com o novo.
        let link = try JSONDecoder().decode(AdminLink.self, from: Data(
            #"{"id":"abc123","title":"maceió","url":"https://velho-nships.trycloudflare.com/#abc123"}"#.utf8))
        let status = try JSONDecoder().decode(AdminStatus.self, from: Data(
            #"{"tunnelOn":true,"tunnelReady":true,"publicUrl":"https://charged-novo.trycloudflare.com","inviteBaseUrl":"https://charged-novo.trycloudflare.com","queue":{}}"#.utf8))
        XCTAssertEqual(InviteURL.compose(link: link, status: status),
                       "https://charged-novo.trycloudflare.com/#abc123")

        // Túnel ligando (não pronto): cai para a base local atual,
        // nunca para o host morto gravado na leitura do link.
        let ligando = try JSONDecoder().decode(AdminStatus.self, from: Data(
            #"{"tunnelOn":true,"tunnelReady":false,"publicUrl":"","inviteBaseUrl":"http://192.168.101.13:8787","queue":{}}"#.utf8))
        XCTAssertEqual(InviteURL.compose(link: link, status: ligando),
                       "http://192.168.101.13:8787/#abc123")

        // Sem status, mantém a URL que veio do Moto.
        XCTAssertEqual(InviteURL.compose(link: link, status: nil), link.url)
    }

    // Álbum criado já na criação do link: contrato novo do admin
    // (albumShareUrl/albumState/albumError em cada link).
    func testDecodeAlbumReadyPendingError() throws {
        let json = """
        {"links":[
         {"id":"pronto","title":"Viagem","album":"Maceió","active":true,
          "url":"https://exemplo.trycloudflare.com/#pronto",
          "albumShareUrl":"https://photos.app.goo.gl/abc123",
          "albumState":"ready","albumError":""},
         {"id":"criando","title":"Festa","album":"Aniversário","active":true,
          "albumShareUrl":"","albumState":"pending","albumError":""},
         {"id":"falhou","title":"Show","album":"Show 2026","active":true,
          "albumShareUrl":"","albumState":"error",
          "albumError":"Sem conexão com o Google Fotos."},
         {"id":"biblioteca","title":"Meu iPhone","album":"","active":true,
          "albumShareUrl":"","albumState":"none","albumError":""}]}
        """
        let links = try JSONDecoder().decode(LinksResponse.self, from: Data(json.utf8)).links
        XCTAssertEqual(links.count, 4)

        XCTAssertEqual(links[0].albumState, .ready)
        XCTAssertEqual(links[0].albumShareUrl, "https://photos.app.goo.gl/abc123")
        XCTAssertEqual(links[0].albumPresentation,
                       .ready(url: "https://photos.app.goo.gl/abc123", ownerUrl: "https://photos.app.goo.gl/abc123"))
        // Convite continua sendo outro link, intocado.
        XCTAssertEqual(links[0].url, "https://exemplo.trycloudflare.com/#pronto")

        XCTAssertEqual(links[1].albumState, .pending)
        XCTAssertEqual(links[1].albumPresentation, .pending)

        XCTAssertEqual(links[2].albumState, .error)
        XCTAssertEqual(links[2].albumPresentation,
                       .error(message: "Álbum não criado: Sem conexão com o Google Fotos."))

        XCTAssertEqual(links[3].albumState, .none)
        XCTAssertEqual(links[3].albumPresentation, .hidden)
    }

    func testDecodeAlbumRespostaDeCriacaoJaReady() throws {
        // POST /admin/v1/links devolvendo o álbum já pronto: a lista
        // e a folha do QR refletem sem reiniciar (createLink insere
        // a resposta e o polling mantém).
        let json = """
        {"link":{"id":"novo","title":"Viagem","album":"Maceió","active":true,
         "url":"http://192.168.0.10:8787/#novo","lastUploadAt":null,
         "albumShareUrl":"https://photos.app.goo.gl/xyz789",
         "albumState":"ready","albumError":""}}
        """
        let link = try JSONDecoder().decode(LinkResponse.self, from: Data(json.utf8)).link
        XCTAssertEqual(link.albumPresentation,
                       .ready(url: "https://photos.app.goo.gl/xyz789", ownerUrl: "https://photos.app.goo.gl/xyz789"))
    }

    func testDecodeAlbumApkAntigoSemCampos() throws {
        // APK antigo não manda albumShareUrl/albumState/albumError:
        // decode não quebra e nada de álbum aparece (nem "criando…"
        // eterno em link com álbum, nem mudança em biblioteca).
        let json = """
        {"links":[
         {"id":"velho","title":"Viagem","album":"Maceió","active":true,
          "url":"https://exemplo.trycloudflare.com/#velho","lastUploadAt":null},
         {"id":"semalbum","title":"Meu iPhone","album":"","active":true,
          "lastUploadAt":null}]}
        """
        let links = try JSONDecoder().decode(LinksResponse.self, from: Data(json.utf8)).links
        XCTAssertEqual(links[0].albumShareUrl, "")
        XCTAssertEqual(links[0].albumState, .none)
        XCTAssertEqual(links[0].albumError, "")
        XCTAssertEqual(links[0].albumPresentation, .hidden)
        XCTAssertEqual(links[1].albumState, .none)
        XCTAssertEqual(links[1].albumPresentation, .hidden)
    }

    func testDecodeAlbumNullDesconhecidoETipoErrado() throws {
        let json = """
        {"links":[
         {"id":"nulos","album":"Maceió","albumShareUrl":null,
          "albumState":null,"albumError":null},
         {"id":"futuro","album":"Maceió",
          "albumShareUrl":"https://photos.app.goo.gl/futuro",
          "albumState":"estado-que-nao-existe","albumError":""},
         {"id":"futuro-sem-url","album":"Maceió","albumShareUrl":"",
          "albumState":"estado-que-nao-existe","albumError":""},
         {"id":"tipos","album":"Maceió","albumShareUrl":true,
          "albumState":123,"albumError":["x"]},
         {"id":"ready-sem-url","album":"Maceió","albumShareUrl":"  ",
          "albumState":"ready","albumError":""}]}
        """
        let links = try JSONDecoder().decode(LinksResponse.self, from: Data(json.utf8)).links
        XCTAssertEqual(links.count, 5)
        XCTAssertEqual(links[0].albumState, .none)
        XCTAssertEqual(links[0].albumPresentation, .hidden)
        // Estado desconhecido com URL: a URL manda, álbum utilizável.
        XCTAssertEqual(links[1].albumState, .ready)
        XCTAssertEqual(links[1].albumPresentation,
                       .ready(url: "https://photos.app.goo.gl/futuro", ownerUrl: "https://photos.app.goo.gl/futuro"))
        XCTAssertEqual(links[2].albumState, .none)
        XCTAssertEqual(links[2].albumPresentation, .hidden)
        // Tipo errado nos campos novos não derruba a lista.
        XCTAssertEqual(links[3].albumShareUrl, "")
        XCTAssertEqual(links[3].albumState, .none)
        XCTAssertEqual(links[3].albumPresentation, .hidden)
        // Ready ainda sem URL lê como "criando" para o usuário.
        XCTAssertEqual(links[4].albumPresentation, .pending)
    }

    func testAlbumErrorLongoEhCortado() throws {
        let longo = String(repeating: "falha de rede ao criar o álbum ", count: 10)
        let json = """
        {"links":[{"id":"erro","album":"Maceió","albumShareUrl":"",
         "albumState":"error","albumError":"\(longo)"}]}
        """
        let link = try JSONDecoder().decode(LinksResponse.self, from: Data(json.utf8)).links[0]
        guard case .error(let message) = link.albumPresentation else {
            return XCTFail("esperava .error, veio \(link.albumPresentation)")
        }
        XCTAssertTrue(message.hasPrefix("Álbum não criado: falha de rede"))
        XCTAssertTrue(message.hasSuffix("…"))
        XCTAssertLessThanOrEqual(message.count, 140)

        // Erro sem motivo ganha texto padrão.
        let semMotivo = """
        {"links":[{"id":"erro2","album":"Maceió","albumState":"error"}]}
        """
        let link2 = try JSONDecoder().decode(LinksResponse.self, from: Data(semMotivo.utf8)).links[0]
        XCTAssertEqual(link2.albumPresentation,
                       .error(message: "Não foi possível criar o álbum no Google Fotos."))
    }

    // Correção 31/12/2026: URL /album/... é privada (404 para o
    // convidado). Só link público vira ready/botão; álbum criado
    // sem link público é unshared, com a URL privada só para o dono.
    func testClassificacaoLinkDoAlbum() {
        XCTAssertEqual(AlbumShareLink.classify("https://photos.app.goo.gl/abc123"), .public)
        XCTAssertEqual(AlbumShareLink.classify("https://photos.google.com/share/AF1QipX?key=abc"), .public)
        XCTAssertEqual(AlbumShareLink.classify("https://photos.google.com/u/0/share/AF1QipX?key=abc"), .public)
        XCTAssertEqual(AlbumShareLink.classify("https://photos.google.com/share/AF1QipX"), .invalid)
        XCTAssertEqual(AlbumShareLink.classify("https://photos.google.com/share/AF1QipX?key="), .invalid)
        XCTAssertEqual(AlbumShareLink.classify("https://photos.google.com/album/AF1QipX"), .privateAlbum)
        XCTAssertEqual(AlbumShareLink.classify("https://photos.google.com/u/0/album/AF1QipX"), .privateAlbum)
        XCTAssertEqual(AlbumShareLink.classify("não é url"), .invalid)
        XCTAssertEqual(AlbumShareLink.classify(""), .invalid)
        XCTAssertEqual(AlbumShareLink.classify("http://photos.app.goo.gl/abc"), .invalid)
        XCTAssertEqual(AlbumShareLink.classify("https://example.com/share/AF1QipX?key=abc"), .invalid)
        XCTAssertNil(AlbumShareLink.pasteError(" https://photos.app.goo.gl/abc123 "))
        XCTAssertTrue(AlbumShareLink.pasteError("https://photos.google.com/album/AF1QipX")?.contains("privado") == true)
        XCTAssertTrue(AlbumShareLink.pasteError("https://photos.google.com/album/AF1QipX")?.contains("Colaborações") == true)
        XCTAssertNotNil(AlbumShareLink.pasteError("qualquer coisa"))
        XCTAssertNotNil(AlbumShareLink.pasteError(""))
    }

    func testDecodeAlbumUnsharedEApkAntigoPrivado() throws {
        let json = """
        {"links":[
         {"id":"maceio","title":"maceió","album":"maceió","active":true,
          "shareUrl":"https://photos.google.com/album/AF1QipPrivado",
          "effectiveShareUrl":"",
          "albumShareUrl":"",
          "albumOwnerUrl":"https://photos.google.com/album/AF1QipPrivado",
          "albumState":"unshared","albumError":""},
         {"id":"pronto","title":"Viagem","album":"Maceió","active":true,
          "shareUrl":"https://photos.app.goo.gl/abc123",
          "effectiveShareUrl":"https://photos.app.goo.gl/abc123",
          "albumShareUrl":"https://photos.app.goo.gl/abc123",
          "albumOwnerUrl":"https://photos.google.com/album/AF1QipPrivado",
          "albumState":"ready","albumError":""},
         {"id":"antigo","title":"Velho","album":"maceió","active":true,
          "shareUrl":"",
          "effectiveShareUrl":"https://photos.google.com/album/AF1QipPrivado",
          "albumShareUrl":"https://photos.google.com/album/AF1QipPrivado",
          "albumState":"ready","albumError":""},
         {"id":"antigo-sem-estado","title":"Velho2","album":"maceió","active":true,
          "albumShareUrl":"https://photos.google.com/album/AF1QipPrivado"}]}
        """
        let links = try JSONDecoder().decode(LinksResponse.self, from: Data(json.utf8)).links
        XCTAssertEqual(links.count, 4)
        // Novo contrato: unshared, sem link público, dono abre a privada.
        XCTAssertEqual(links[0].albumState, .unshared)
        XCTAssertEqual(links[0].publicAlbumUrl, "")
        XCTAssertEqual(links[0].ownerAlbumUrl, "https://photos.google.com/album/AF1QipPrivado")
        XCTAssertEqual(links[0].albumPresentation,
                       .unshared(ownerUrl: "https://photos.google.com/album/AF1QipPrivado"))
        // Ready de verdade: público para copiar, privada para o dono.
        XCTAssertEqual(links[1].albumState, .ready)
        XCTAssertEqual(links[1].publicAlbumUrl, "https://photos.app.goo.gl/abc123")
        XCTAssertEqual(links[1].albumPresentation,
                       .ready(url: "https://photos.app.goo.gl/abc123",
                              ownerUrl: "https://photos.google.com/album/AF1QipPrivado"))
        // APK antigo: "ready" com URL privada lê unshared, nunca botão.
        XCTAssertEqual(links[2].publicAlbumUrl, "")
        XCTAssertEqual(links[2].albumPresentation,
                       .unshared(ownerUrl: "https://photos.google.com/album/AF1QipPrivado"))
        // APK antigo sem albumState, só URL privada: unshared.
        XCTAssertEqual(links[3].albumState, .unshared)
        XCTAssertEqual(links[3].albumPresentation,
                       .unshared(ownerUrl: "https://photos.google.com/album/AF1QipPrivado"))
    }

    // MARK: - Exclusão adiada com desfazer + pop-up (0.2.10)

    func testExclusaoAdiadaDesfazerCancela() {
        var queue = DeferredDeletionQueue()
        XCTAssertNil(queue.schedule("a"))
        XCTAssertTrue(queue.isPending("a"))
        XCTAssertTrue(queue.undo("a"))
        XCTAssertFalse(queue.isPending)
        // Janela vencida depois do desfazer não exclui.
        XCTAssertFalse(queue.expire("a"))
    }

    func testExclusaoAdiadaExpiraConfirmaUmaVez() {
        var queue = DeferredDeletionQueue()
        XCTAssertNil(queue.schedule("a"))
        XCTAssertTrue(queue.expire("a"))
        XCTAssertFalse(queue.expire("a"))
        XCTAssertFalse(queue.undo("a"))
    }

    func testExcluirOutroConfirmaAnteriorNaHora() {
        var queue = DeferredDeletionQueue()
        XCTAssertNil(queue.schedule("a"))
        // Segundo link no meio da janela: o anterior confirma já.
        XCTAssertEqual(queue.schedule("b"), "a")
        XCTAssertTrue(queue.isPending("b"))
        XCTAssertFalse(queue.isPending("a"))
        // Desfazer só vale para o pendente atual.
        XCTAssertFalse(queue.undo("a"))
        XCTAssertTrue(queue.undo("b"))
    }

    func testReagendarMesmoLinkNaoConfirmaEleMesmo() {
        var queue = DeferredDeletionQueue()
        XCTAssertNil(queue.schedule("a"))
        XCTAssertNil(queue.schedule("a"))
        XCTAssertTrue(queue.isPending("a"))
    }

    func testPopupTiming() {
        XCTAssertEqual(PopupTiming.undoWindowSeconds, 10)
        // Erro persistente nunca some sozinho.
        XCTAssertNil(PopupTiming.autoDismissSeconds(
            text: "Sem contato com o Moto", persistent: true))
        // Mensagem comum: entre 4 e 10s, proporcional ao texto.
        let short = PopupTiming.autoDismissSeconds(text: "Ok", persistent: false)!
        let long = PopupTiming.autoDismissSeconds(
            text: String(repeating: "x", count: 500), persistent: false)!
        XCTAssertGreaterThanOrEqual(short, 4)
        XCTAssertEqual(long, 10)
        XCTAssertLessThan(short, long)
    }
}
