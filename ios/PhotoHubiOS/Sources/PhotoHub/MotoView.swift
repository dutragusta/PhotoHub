import SwiftUI
import UIKit

/// Aba Moto (Fase 2): controle do PhotoHub no Moto pela API admin (Fase 1).
struct MotoView: View {
    @ObservedObject var store: PairingStore
    var isActive: Bool
    @StateObject private var model: MotoViewModel
    @Environment(\.scenePhase) private var scenePhase
    @Environment(\.openURL) private var openURL

    @State private var showScanner = false
    @State private var scanError: String?
    @State private var showCreateLink = false
    @State private var qrLink: AdminLink?
    @State private var linkToDelete: AdminLink?
    @State private var deviceToRename: AdminDevice?
    @State private var nicknameDraft = ""
    @State private var confirmServerOff = false
    @State private var confirmTunnelOff = false
    @State private var confirmUnpair = false
    @State private var showAllJobs = false
    @State private var pasteShareLink: AdminLink?
    @State private var pasteShareDraft = ""
    @State private var pasteShareError: String?
    /// Convite sendo compartilhado pelo swipe.
    @State private var shareInvite: ShareInviteItem?
    /// Setinhas de recolher/expandir (lembradas entre aberturas).
    @AppStorage("moto.recebidosExpandido") private var recebidosExpandido = true
    @AppStorage("moto.dispositivosExpandido") private var dispositivosExpandido = true

    init(store: PairingStore, isActive: Bool, popup: PopupCenter) {
        self.store = store
        self.isActive = isActive
        let model = MotoViewModel(store: store)
        model.popup = popup
        _model = StateObject(wrappedValue: model)
    }

    var body: some View {
        NavigationStack {
            ZStack {
                GlassBackdrop()
                if store.isPaired {
                    pairedContent
                } else {
                    pairingContent
                }
            }
            .navigationTitle("Moto")
            // Opção 9 do reel: título grande que encolhe para inline
            // ao rolar (comportamento nativo do NavigationStack/List),
            // combinando com a tab bar que minimiza.
            .navigationBarTitleDisplayMode(.large)
            .toolbar {
                if store.isPaired {
                    ToolbarItem(placement: .topBarTrailing) {
                        Menu {
                            Button("Escanear QR novo", systemImage: "qrcode.viewfinder") {
                                showScanner = true
                            }
                            Button("Desparear", systemImage: "link.badge.minus", role: .destructive) {
                                confirmUnpair = true
                            }
                        } label: {
                            Image(systemName: "ellipsis.circle")
                        }
                    }
                }
            }
        }
        .sheet(isPresented: $showScanner) { scannerSheet }
        .sheet(isPresented: $showCreateLink) { createLinkSheet }
        .sheet(item: $qrLink) { link in inviteQRSheet(link) }
        .sheet(item: $shareInvite) { item in
            ShareSheet(items: [item.text])
                .presentationDetents([.medium, .large])
        }
        .sheet(item: $pasteShareLink) { link in pasteShareSheet(link) }
        .alert("Excluir link?", isPresented: Binding(
            get: { linkToDelete != nil },
            set: { if !$0 { linkToDelete = nil } }
        )) {
            Button("Excluir", role: .destructive) {
                if let link = linkToDelete { model.scheduleDeleteLink(link) }
                linkToDelete = nil
            }
            Button("Cancelar", role: .cancel) { linkToDelete = nil }
        } message: {
            Text("O convite para de funcionar. As fotos já recebidas ficam salvas.")
        }
        .alert("Apelido do dispositivo", isPresented: Binding(
            get: { deviceToRename != nil },
            set: { if !$0 { deviceToRename = nil } }
        )) {
            TextField("Apelido", text: $nicknameDraft)
            Button("Salvar") {
                if let device = deviceToRename {
                    Task { await model.renameDevice(device, nickname: nicknameDraft) }
                }
                deviceToRename = nil
            }
            Button("Cancelar", role: .cancel) { deviceToRename = nil }
        } message: {
            Text("Como este aparelho aparece nos recebidos. Vazio volta ao nome detectado.")
        }
        // Confirmações em folha inferior nativa (UIAlertController
        // .actionSheet): o confirmationDialog do SwiftUI no iOS 26
        // vira popover de vidro ancorado no botão, cobrindo a lista
        // (prints do Gustavo) — a folha inferior é o comportamento
        // pedido, com as mesmas opções e textos.
        .background(NativeActionSheet(
            isPresented: $confirmServerOff,
            title: "Desligar o servidor?",
            message: "O portal de convidados e o túnel param. O controle pelo iPhone continua na rede local, então dá para religar daqui.",
            actions: [
                .init(title: "Desligar servidor e túnel", destructive: true) {
                    Task { await model.setServer(on: false) }
                },
            ]))
        .background(NativeActionSheet(
            isPresented: $confirmTunnelOff,
            title: "Desligar o túnel?",
            message: "Os links de convite param de abrir fora de casa até religar. O controle pelo iPhone continua pela rede local.",
            actions: [
                .init(title: "Desligar", destructive: true) {
                    Task { await model.setTunnel(on: false) }
                },
                .init(title: "Desligar e religar em 30 min") {
                    Task { await model.setTunnel(on: false, restartAfterMinutes: 30) }
                },
                .init(title: "Desligar e religar em 1 hora") {
                    Task { await model.setTunnel(on: false, restartAfterMinutes: 60) }
                },
            ]))
        .background(NativeActionSheet(
            isPresented: $confirmUnpair,
            title: "Desparear deste Moto?",
            message: "O token sai do Keychain deste iPhone. Para controlar de novo, escaneie o QR no Moto.",
            actions: [
                .init(title: "Desparear", destructive: true) {
                    model.stopPolling()
                    store.unpair()
                },
            ]))
        .onChange(of: isActive) { _, active in updatePolling(active: active) }
        .onChange(of: scenePhase) { _, _ in updatePolling(active: isActive) }
        .onChange(of: store.isPaired) { _, _ in updatePolling(active: isActive) }
        .onAppear { updatePolling(active: isActive) }
        .onDisappear { model.stopPolling() }
    }

    private func updatePolling(active: Bool) {
        if active && store.isPaired && scenePhase == .active {
            model.startPolling()
        } else {
            model.stopPolling()
        }
    }

    // MARK: - Pareamento

    private var pairingContent: some View {
        ScrollView {
            VStack(spacing: 24) {
                VStack(alignment: .leading, spacing: 12) {
                    Label("Parear com o Moto", systemImage: "qrcode.viewfinder")
                        .font(.headline)
                    Text("1. No Moto, abra o PhotoHub → Ajustes → Parear iPhone.\n2. Toque abaixo e aponte a câmera para o QR.\n3. Pronto: status, links e túnel passam a ser controlados daqui.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                    if let scanError {
                        Text(scanError)
                            .font(.subheadline)
                            .foregroundStyle(.red)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(20)
                .glassEffect(.regular, in: .rect(cornerRadius: 28))

                Button {
                    scanError = nil
                    showScanner = true
                } label: {
                    Label("Escanear QR do Moto", systemImage: "camera.viewfinder")
                        .padding(.horizontal, 8)
                }
                .buttonStyle(.glassProminent)
                .tint(.green)
            }
            .padding()
            .padding(.top, 24)
        }
    }

    private var scannerSheet: some View {
        NavigationStack {
            ZStack(alignment: .bottom) {
                QRScannerView { code in
                    showScanner = false
                    handleScanned(code)
                } onError: { message in
                    showScanner = false
                    scanError = message
                }
                .ignoresSafeArea()
                Text("Aponte para o QR em Ajustes → Parear iPhone no Moto")
                    .font(.subheadline.weight(.medium))
                    .padding(.horizontal, 16)
                    .padding(.vertical, 10)
                    .glassEffect(.regular, in: .capsule)
                    .padding(.bottom, 32)
            }
            .navigationTitle("Escanear QR")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancelar") { showScanner = false }
                }
            }
        }
    }

    private func handleScanned(_ code: String) {
        do {
            let payload = try PairingPayload.parse(code)
            store.save(Pairing(payload: payload))
            scanError = nil
            model.pairingRejected = false
            Task { await model.refresh() }
        } catch let error as PairingPayload.ParseError {
            scanError = error.message
        } catch {
            scanError = "Não consegui ler esse QR. Tente de novo."
        }
    }

    // MARK: - Conteúdo pareado

    /// A aba pareada é um `List` nativo (correção 0.2.7): o swipe
    /// customizado da 0.2.6 brigava com o ScrollView, deixava o
    /// texto atravessar os círculos e a pílula da lixeira alargava
    /// o card inteiro, deslocando a tela. Com List, o
    /// `.swipeActions` do iOS 26 cuida do gesto, do recorte e da
    /// animação (círculos/pílula no estilo Telefone), e a rolagem
    /// vertical é a do sistema. As seções viram linhas na mesma
    /// ordem e com o mesmo conteúdo de antes.
    private var pairedContent: some View {
        List {
            // Erro comum vira pop-up flutuante (paridade APK
            // 2.10.14); só o pareamento recusado mantém card, pelo
            // botão de escanear QR novo.
            if model.pairingRejected, let error = model.errorMessage {
                cardRow { errorCard(error) }
            }
            cardRow { statusCard }
            linksHeaderRow
            if model.links.isEmpty {
                cardRow {
                    Text(model.status == nil ? "Carregando…" : "Nenhum link ainda. Crie o primeiro para receber fotos.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(20)
                        .glassEffect(.regular, in: .rect(cornerRadius: 28))
                }
            } else {
                ForEach(model.links) { link in
                    linkListRow(link)
                }
            }
            cardRow { jobsSection }
            cardRow { devicesSection }
        }
        .listStyle(.plain)
        .scrollContentBackground(.hidden)
        .contentMargins(.top, 8, for: .scrollContent)
        .scrollEdgeEffectStyle(.soft, for: .top)
        .refreshable { await model.refresh() }
    }

    /// Linha de card no List: sem fundo/separador do sistema (o
    /// vidro é do próprio card) e com respiro igual ao layout
    /// anterior em ScrollView (margem 16, espaçamento ~20).
    private func cardRow<Content: View>(
        @ViewBuilder _ content: () -> Content
    ) -> some View {
        content()
            .listRowBackground(Color.clear)
            .listRowSeparator(.hidden)
            .listRowInsets(EdgeInsets(top: 10, leading: 16, bottom: 10, trailing: 16))
    }

    private func errorCard(_ message: String) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Label(model.pairingRejected ? "Pareamento recusado"
                    : model.contactOK ? "Algumas informações não carregaram"
                    : "Sem contato com o Moto",
                  systemImage: "exclamationmark.triangle.fill")
                .font(.headline)
                .foregroundStyle(.orange)
            Text(message)
                .font(.subheadline)
                .foregroundStyle(.secondary)
            if model.pairingRejected {
                Button("Escanear QR novo") { showScanner = true }
                    .buttonStyle(.glassProminent)
                    .tint(.green)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(20)
        .glassEffect(.regular, in: .rect(cornerRadius: 24))
    }

    private var statusCard: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack {
                Label(store.pairing?.name ?? "Moto", systemImage: "iphone.gen3.radiowaves.left.and.right")
                    .font(.headline)
                Spacer()
                if model.isRefreshing && model.status == nil {
                    ProgressView()
                }
            }
            if let s = model.status {
                statusRow(
                    icon: s.serverOn ? "checkmark.circle.fill" : "moon.zzz.fill",
                    color: s.serverOn ? .green : .secondary,
                    title: s.serverOn ? "Servidor ligado" : "Servidor desligado",
                    detail: s.portalError.isEmpty ? "Portal na porta \(s.portalPort)" : s.portalError)
                statusRow(
                    icon: s.tunnelOn ? "globe" : "globe.badge.chevron.backward",
                    color: s.tunnelOn ? .green : .secondary,
                    title: tunnelTitle(s),
                    detail: tunnelDetail(s))
                if s.tunnelOn && s.tunnelReady != false && !s.publicUrl.isEmpty {
                    HStack(spacing: 8) {
                        Text(s.publicUrl)
                            .font(.footnote.monospaced())
                            .lineLimit(1)
                            .truncationMode(.middle)
                        Spacer()
                        Button {
                            UIPasteboard.general.string = s.publicUrl
                        } label: { Image(systemName: "doc.on.doc") }
                        ShareLink(item: s.publicUrl) { Image(systemName: "square.and.arrow.up") }
                    }
                }
                Divider()
                infoRow("Conta Google", s.accountConnected && !s.account.isEmpty ? s.account : "não conectada")
                infoRow("Espaço livre no Moto", Format.bytes(s.freeBytes))
                infoRow("Fila", queueSummary(s.queue))
                Divider()
                // Par de botões iguais: metade da largura cada,
                // mesma altura, uma linha só (antes "Desligar
                // servidor" quebrava em duas linhas e desalinhava).
                HStack(spacing: 12) {
                    if s.serverOn {
                        Button { confirmServerOff = true } label: {
                            equalButtonLabel("Desligar servidor", systemImage: "power")
                        }
                        .buttonStyle(.glass)
                    } else {
                        Button {
                            Task { await model.setServer(on: true) }
                        } label: {
                            equalButtonLabel("Ligar servidor", systemImage: "power")
                        }
                        .buttonStyle(.glassProminent)
                        .tint(.green)
                    }
                    if s.tunnelOn || s.tunnelStarting {
                        Button { confirmTunnelOff = true } label: {
                            equalButtonLabel("Desligar túnel", systemImage: "globe")
                        }
                        .buttonStyle(.glass)
                    } else {
                        Button {
                            Task { await model.setTunnel(on: true) }
                        } label: {
                            equalButtonLabel("Ligar túnel", systemImage: "globe")
                        }
                        .buttonStyle(.glassProminent)
                        .tint(.green)
                    }
                }
                .disabled(model.busyAction)
            } else if model.errorMessage == nil {
                Text("Buscando o Moto na rede local…")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(20)
        .glassEffect(.regular, in: .rect(cornerRadius: 28))
    }

    /// Rótulo de botão que ocupa metade da linha: ícone + texto
    /// centralizados, uma linha, encolhe a fonte antes de truncar.
    private func equalButtonLabel(_ title: String, systemImage: String) -> some View {
        Label(title, systemImage: systemImage)
            .font(.subheadline.weight(.semibold))
            .lineLimit(1)
            .minimumScaleFactor(0.75)
            .frame(maxWidth: .infinity, minHeight: 28)
    }

    /// Cabeçalho de seção com setinha de recolher/expandir: toque
    /// em qualquer lugar do cabeçalho alterna, chevron gira.
    private func collapsibleHeader(
        _ title: String, systemImage: String, count: Int,
        expanded: Binding<Bool>
    ) -> some View {
        Button {
            withAnimation(.snappy) { expanded.wrappedValue.toggle() }
        } label: {
            HStack(spacing: 8) {
                Label(title, systemImage: systemImage)
                    .font(.headline)
                if !expanded.wrappedValue && count > 0 {
                    Text("· \(count)")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                Spacer()
                Image(systemName: "chevron.down")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(.secondary)
                    .rotationEffect(.degrees(expanded.wrappedValue ? 0 : -90))
            }
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(expanded.wrappedValue
            ? "Recolher \(title)" : "Mostrar \(title)")
    }

    private func tunnelTitle(_ s: AdminStatus) -> String {
        if s.tunnelStarting || (s.tunnelOn && s.tunnelReady == false) {
            return "Túnel ligando…"
        }
        if s.tunnelReconnecting { return "Túnel reconectando…" }
        return s.tunnelOn ? "Túnel ligado" : "Túnel desligado"
    }

    private func tunnelDetail(_ s: AdminStatus) -> String {
        if !s.tunnelError.isEmpty { return s.tunnelError }
        if let restart = s.tunnelRestartAt {
            return "Religa sozinho às \(Format.date(Date(timeIntervalSince1970: restart)))"
        }
        if s.tunnelOn && s.tunnelReady == false {
            return "Registrando a conexão com a Cloudflare… a URL aparece quando estiver pronta"
        }
        return s.tunnelOn ? "Links abrem de fora de casa" : "Links só abrem na rede local"
    }

    private func queueSummary(_ queue: [String: Int]) -> String {
        if queue.isEmpty { return "vazia" }
        let order = ["recebendo", "fila", "enviando", "confirmado", "duplicado", "revisar", "expirado", "cópia", "cancelado"]
        let parts = order.compactMap { state -> String? in
            guard let n = queue[state], n > 0 else { return nil }
            return "\(n) \(state)"
        }
        let extra = queue.keys.filter { !order.contains($0) }.sorted().map { "\(queue[$0] ?? 0) \($0)" }
        return (parts + extra).joined(separator: " · ")
    }

    private func statusRow(icon: String, color: Color, title: String, detail: String) -> some View {
        HStack(spacing: 12) {
            Image(systemName: icon)
                .foregroundStyle(color)
                .font(.title3)
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.subheadline.weight(.semibold))
                Text(detail).font(.footnote).foregroundStyle(.secondary)
            }
            Spacer()
        }
    }

    private func infoRow(_ label: String, _ value: String) -> some View {
        HStack {
            Text(label).font(.subheadline).foregroundStyle(.secondary)
            Spacer()
            Text(value).font(.subheadline.weight(.medium)).multilineTextAlignment(.trailing)
        }
    }

    // MARK: - Links

    private var linksHeaderRow: some View {
        HStack {
            Label("Links de convite", systemImage: "link")
                .font(.headline)
            Spacer()
            Button("Novo link", systemImage: "plus") { showCreateLink = true }
                .buttonStyle(.glassProminent)
                .tint(.green)
        }
        .padding(.horizontal, 4)
        .listRowBackground(Color.clear)
        .listRowSeparator(.hidden)
        .listRowInsets(EdgeInsets(top: 14, leading: 16, bottom: 2, trailing: 16))
    }

    /// Linha de link no List, cada uma no seu card de vidro, com o
    /// swipe nativo do iOS 26: arrastar da direita para a esquerda
    /// revela Compartilhar (verde), QR Code (azul) e Confirmar
    /// (lixeira vermelha na extrema direita). Arrastar tudo e
    /// soltar NÃO exclui (pedido do Gustavo, 01/01/2027): sem
    /// full swipe, soltar só deixa as ações reveladas e excluir
    /// exige tocar em Confirmar — aí entra o pop-up com Desfazer
    /// por 10s. No `.swipeActions` a primeira ação declarada é a
    /// da borda — por isso Confirmar vem primeiro no código e
    /// aparece por último na tela. O menu "..." continua igual.
    private func linkListRow(_ link: AdminLink) -> some View {
        linkRow(link)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, 16)
            .padding(.vertical, 12)
            .glassEffect(.regular, in: .rect(cornerRadius: 24))
            .listRowBackground(Color.clear)
            .listRowSeparator(.hidden)
            .listRowInsets(EdgeInsets(top: 5, leading: 16, bottom: 5, trailing: 16))
            .swipeActions(edge: .trailing, allowsFullSwipe: false) {
                Button(role: .destructive) {
                    model.scheduleDeleteLink(link)
                } label: {
                    Label("Confirmar", systemImage: "trash")
                }
                .tint(.red)
                Button {
                    qrLink = link
                } label: {
                    Label("QR Code", systemImage: "qrcode")
                }
                .tint(.blue)
                Button {
                    shareInvite = ShareInviteItem(text: inviteUrl(link))
                } label: {
                    Label("Compartilhar", systemImage: "square.and.arrow.up")
                }
                .tint(.green)
            }
    }

    /// Convite sempre com o host atual do túnel (ver InviteURL).
    private func inviteUrl(_ link: AdminLink) -> String {
        InviteURL.compose(link: link, status: model.status)
    }

    private func linkRow(_ link: AdminLink) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 8) {
                Text(link.title).font(.subheadline.weight(.semibold))
                stateChip(link)
                Spacer()
                Menu {
                    Button("QR do convite", systemImage: "qrcode") { qrLink = link }
                    ShareLink(item: inviteUrl(link)) {
                        Label("Compartilhar convite", systemImage: "square.and.arrow.up")
                    }
                    Button {
                        UIPasteboard.general.string = inviteUrl(link)
                    } label: {
                        Label("Copiar convite", systemImage: "doc.on.doc")
                    }
                    // Álbum no Google Fotos, separado do convite
                    // (link de enviar) acima. Abrir = URL privada do
                    // dono, para compartilhar; copiar = só o link
                    // público que o convidado vê.
                    if !link.album.trimmingCharacters(in: .whitespaces).isEmpty {
                        Section {
                            if !link.ownerAlbumUrl.isEmpty {
                                Button("Abrir álbum no Google Fotos (para compartilhar)",
                                       systemImage: "photo.on.rectangle.angled") {
                                    if let url = URL(string: link.ownerAlbumUrl) { openURL(url) }
                                }
                            }
                            Button("Colar link de compartilhamento",
                                   systemImage: "link.badge.plus") {
                                pasteShareDraft = link.publicAlbumUrl
                                pasteShareError = nil
                                pasteShareLink = link
                            }
                            if !link.publicAlbumUrl.isEmpty {
                                Button {
                                    UIPasteboard.general.string = link.publicAlbumUrl
                                } label: {
                                    Label("Copiar link do álbum", systemImage: "doc.on.doc")
                                }
                            }
                        }
                    }
                    if link.isUsable {
                        Button("Encerrar link", systemImage: "xmark.circle") {
                            Task { await model.setLinkActive(link, active: false) }
                        }
                    } else {
                        Button("Reativar link", systemImage: "arrow.counterclockwise") {
                            Task { await model.setLinkActive(link, active: true) }
                        }
                    }
                    Button("Excluir link", systemImage: "trash", role: .destructive) {
                        linkToDelete = link
                    }
                } label: {
                    Image(systemName: "ellipsis.circle")
                }
            }
            Text(linkDetail(link))
                .font(.footnote)
                .foregroundStyle(.secondary)
            albumStatusLine(link)
            if !link.notice.isEmpty {
                Text(link.notice)
                    .font(.footnote)
                    .foregroundStyle(.orange)
            }
        }
        .padding(.vertical, 4)
    }

    private func stateChip(_ link: AdminLink) -> some View {
        let (text, color): (String, Color) = link.expired
            ? ("expirado", .orange)
            : (link.active ? ("ativo", .green) : ("encerrado", .secondary))
        return Text(text)
            .font(.caption2.weight(.semibold))
            .padding(.horizontal, 8)
            .padding(.vertical, 3)
            .background(color.opacity(0.18), in: .capsule)
            .foregroundStyle(color)
    }

    private func linkDetail(_ link: AdminLink) -> String {
        var parts: [String] = []
        parts.append(link.album.isEmpty ? "biblioteca" : "álbum \(link.album)")
        parts.append("expira \(Format.day(link.expiresDate))")
        parts.append("\(link.confirmedFiles) salvas de \(link.usedFiles) recebidas")
        if link.pendingFiles > 0 { parts.append("\(link.pendingFiles) pendentes") }
        parts.append("\(Format.bytes(link.usedBytes)) de \(Format.bytes(link.capBytes))")
        return parts.joined(separator: " · ")
    }

    /// Linha discreta do álbum sob o detalhe do link. O polling de
    /// 5 s troca `model.links` por inteiro, então pending → ready /
    /// error aparece sozinho, sem reiniciar nem tocar em nada.
    @ViewBuilder
    private func albumStatusLine(_ link: AdminLink) -> some View {
        switch link.albumPresentation {
        case .hidden:
            EmptyView()
        case .pending:
            HStack(spacing: 6) {
                ProgressView().controlSize(.small)
                Text("Álbum sendo criado…")
            }
            .font(.footnote)
            .foregroundStyle(.secondary)
        case .unshared:
            Label("Álbum criado — falta colar o link público (menu do link)",
                  systemImage: "link.badge.plus")
                .font(.footnote)
                .foregroundStyle(.orange)
        case .ready:
            Label("Álbum pronto e compartilhado",
                  systemImage: "checkmark.circle.fill")
                .font(.footnote)
                .foregroundStyle(.green)
        case .error(let message):
            Label(message, systemImage: "exclamationmark.triangle.fill")
                .font(.footnote)
                .foregroundStyle(.orange)
                .lineLimit(2)
        }
    }

    /// Fluxo fácil de colar o link público do álbum: instrução
    /// curta + validação (URL /album/ privada é recusada).
    private func pasteShareSheet(_ snapshot: AdminLink) -> some View {
        let link = model.links.first(where: { $0.id == snapshot.id }) ?? snapshot
        return NavigationStack {
            Form {
                Section {
                    Text("1. Abra o álbum \"\(link.album)\" no Google Fotos (menu do link → \"Abrir álbum no Google Fotos (para compartilhar)\").")
                    Text("2. Toque em Compartilhar e crie o link.")
                    Text("3. Desative só Colaborações (comentários/reações e localização podem ficar ligados). Assim ninguém envia pelo Google Fotos: o envio é pela página do PhotoHub, sem consumir a cota da pessoa, e o álbum é só para ver.")
                    Text("4. Copie o link photos.app.goo.gl e cole aqui embaixo.")
                } header: {
                    Text("Compartilhar o álbum")
                }
                Section {
                    TextField("https://photos.app.goo.gl/…", text: $pasteShareDraft)
                        .keyboardType(.URL)
                        .textInputAutocapitalization(.never)
                        .autocorrectionDisabled()
                    if let pasteShareError {
                        Text(pasteShareError)
                            .font(.footnote)
                            .foregroundStyle(.red)
                    }
                } header: {
                    Text("Link público do álbum")
                }
            }
            .navigationTitle("Colar link de compartilhamento")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancelar") { pasteShareLink = nil }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Salvar") {
                        Task {
                            if let error = await model.setAlbumShareUrl(
                                link, shareUrl: pasteShareDraft) {
                                pasteShareError = error
                            } else {
                                pasteShareLink = nil
                            }
                        }
                    }
                }
            }
        }
        .presentationDetents([.large])
    }

    private var createLinkSheet: some View {
        CreateLinkView { title, album, days, gb in
            let created = await model.createLink(title: title, album: album, days: days, gb: gb)
            if let created { qrLink = created }
            return created != nil
        }
    }

    private func inviteQRSheet(_ snapshot: AdminLink) -> some View {
        // Link ao vivo da lista (não o snapshot da abertura): se o
        // álbum terminar de criar com a folha aberta, o polling de
        // 5 s atualiza esta tela também.
        let link = model.links.first(where: { $0.id == snapshot.id }) ?? snapshot
        return NavigationStack {
            VStack(spacing: 20) {
                Text(link.title).font(.headline)
                if let image = QRCodeImage.make(inviteUrl(link)) {
                    Image(uiImage: image)
                        .interpolation(.none)
                        .resizable()
                        .scaledToFit()
                        .frame(maxWidth: 280)
                        .padding(16)
                        .background(.white, in: .rect(cornerRadius: 20))
                }
                Text(inviteUrl(link))
                    .font(.footnote.monospaced())
                    .multilineTextAlignment(.center)
                    .textSelection(.enabled)
                VStack(spacing: 10) {
                    ShareLink(item: inviteUrl(link)) {
                        Label("Compartilhar convite", systemImage: "square.and.arrow.up")
                            .font(.subheadline)
                            .padding(.horizontal, 8)
                    }
                    .buttonStyle(.glassProminent)
                    .tint(.green)
                    Button("Copiar convite", systemImage: "doc.on.doc") {
                        UIPasteboard.general.string = inviteUrl(link)
                    }
                    .font(.subheadline)
                    .buttonStyle(.glass)
                }
                // Álbum (ver as fotos), distinto do convite (enviar).
                switch link.albumPresentation {
                case .hidden:
                    EmptyView()
                case .pending, .error:
                    albumStatusLine(link)
                case .unshared(let ownerUrl):
                    VStack(spacing: 10) {
                        albumStatusLine(link)
                        Text("O convidado ainda não vê botão de álbum. Compartilhe o álbum no Google Fotos (desative só Colaborações; comentários e localização podem ficar ligados) e cole o link photos.app.goo.gl.")
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                            .multilineTextAlignment(.center)
                        if !ownerUrl.isEmpty {
                            Button("Abrir álbum no Google Fotos (para compartilhar)",
                                   systemImage: "photo.on.rectangle.angled") {
                                if let url = URL(string: ownerUrl) { openURL(url) }
                            }
                            .font(.subheadline)
                            .buttonStyle(.glass)
                        }
                        Button("Colar link de compartilhamento",
                               systemImage: "link.badge.plus") {
                            pasteShareDraft = ""
                            pasteShareError = nil
                            pasteShareLink = link
                        }
                        .font(.subheadline)
                        .buttonStyle(.glass)
                    }
                case .ready(let albumUrl, let ownerUrl):
                    VStack(spacing: 10) {
                        albumStatusLine(link)
                        VStack(spacing: 10) {
                            if !ownerUrl.isEmpty {
                                Button("Abrir álbum no Google Fotos (para compartilhar)",
                                       systemImage: "photo.on.rectangle.angled") {
                                    if let url = URL(string: ownerUrl) { openURL(url) }
                                }
                                .font(.subheadline)
                                .buttonStyle(.glass)
                            }
                            Button("Copiar link do álbum", systemImage: "doc.on.doc") {
                                UIPasteboard.general.string = albumUrl
                            }
                            .font(.subheadline)
                            .buttonStyle(.glass)
                        }
                    }
                }
                Text("Quem abrir envia fotos direto para \(link.album.isEmpty ? "a biblioteca" : "o álbum \(link.album)") no Google Fotos, sem instalar nada.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
            }
            .padding()
            .navigationTitle("Convite")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Fechar") { qrLink = nil }
                }
            }
        }
        .presentationDetents([.large])
    }

    // MARK: - Recebidos e dispositivos

    private var jobsSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            collapsibleHeader("Recebidos", systemImage: "tray.and.arrow.down",
                              count: model.jobs.count,
                              expanded: $recebidosExpandido)
            if !recebidosExpandido {
                EmptyView()
            } else if model.jobs.isEmpty {
                Text(model.status == nil ? "Carregando…" : "Nada recebido ainda.")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            } else {
                let visible = showAllJobs ? model.jobs : Array(model.jobs.prefix(20))
                ForEach(visible) { job in
                    HStack(spacing: 10) {
                        Image(systemName: jobIcon(job.state))
                            .foregroundStyle(jobColor(job.state))
                        VStack(alignment: .leading, spacing: 2) {
                            Text(job.name).font(.subheadline).lineLimit(1)
                            Text("\(job.displayDevice) · \(Format.bytes(job.size)) · \(Format.date(job.updatedDate))")
                                .font(.footnote)
                                .foregroundStyle(.secondary)
                                .lineLimit(1)
                        }
                        Spacer()
                        Text(job.state)
                            .font(.caption2.weight(.semibold))
                            .foregroundStyle(jobColor(job.state))
                    }
                    .padding(.vertical, 2)
                }
                if model.jobs.count > 20 {
                    Button(showAllJobs ? "Mostrar menos" : "Mostrar todos (\(model.jobs.count))") {
                        showAllJobs.toggle()
                    }
                    .font(.subheadline)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(20)
        .glassEffect(.regular, in: .rect(cornerRadius: 28))
    }

    private func jobIcon(_ state: String) -> String {
        switch state {
        case "confirmado", "cópia", "duplicado": return "checkmark.circle.fill"
        case "recebendo": return "arrow.down.circle"
        case "fila", "enviando": return "clock.arrow.circlepath"
        case "falha", "revisar", "expirado": return "exclamationmark.triangle.fill"
        default: return "doc"
        }
    }

    private func jobColor(_ state: String) -> Color {
        switch state {
        case "confirmado", "cópia", "duplicado": return .green
        case "falha", "revisar", "expirado": return .orange
        case "cancelado": return .secondary
        default: return .blue
        }
    }

    private var devicesSection: some View {
        VStack(alignment: .leading, spacing: 12) {
            collapsibleHeader("Dispositivos", systemImage: "person.2",
                              count: model.devices.count,
                              expanded: $dispositivosExpandido)
            if !dispositivosExpandido {
                EmptyView()
            } else if model.devices.isEmpty {
                Text(model.status == nil ? "Carregando…" : "Nenhum dispositivo enviou ainda.")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            } else {
                ForEach(model.devices) { device in
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(device.displayName).font(.subheadline.weight(.medium))
                            if !device.nickname.isEmpty {
                                Text(device.name).font(.footnote).foregroundStyle(.secondary)
                            }
                        }
                        Spacer()
                        Button("Apelido", systemImage: "pencil") {
                            nicknameDraft = device.nickname
                            deviceToRename = device
                        }
                        .buttonStyle(.glass)
                    }
                    .padding(.vertical, 2)
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(20)
        .glassEffect(.regular, in: .rect(cornerRadius: 28))
    }
}

/// Formulário de novo link (defaults iguais aos do Android: 7 dias, 5 GiB).
struct CreateLinkView: View {
    var onCreate: (String, String, Int, Int) async -> Bool
    @Environment(\.dismiss) private var dismiss
    @State private var title = ""
    @State private var album = ""
    @State private var days = 7
    @State private var gb = 5
    @State private var creating = false

    var body: some View {
        NavigationStack {
            Form {
                Section("Convite") {
                    TextField("Título (ex.: Viagem)", text: $title)
                    TextField("Álbum no Google Fotos (vazio = biblioteca)", text: $album)
                }
                Section("Limites") {
                    Stepper("Validade: \(days) dias", value: $days, in: 1...365)
                    Stepper("Teto: \(gb) GiB", value: $gb, in: 1...100)
                }
            }
            .navigationTitle("Novo link")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancelar") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(creating ? "Criando…" : "Criar") {
                        creating = true
                        Task {
                            let ok = await onCreate(
                                title.trimmingCharacters(in: .whitespaces),
                                album.trimmingCharacters(in: .whitespaces),
                                days, gb)
                            creating = false
                            if ok { dismiss() }
                        }
                    }
                    .disabled(creating)
                }
            }
        }
        .presentationDetents([.medium, .large])
    }
}

/// Item da folha de compartilhamento do convite (swipe → Compartilhar).
struct ShareInviteItem: Identifiable {
    let id = UUID()
    let text: String
}

/// Folha de compartilhamento do sistema para o texto do convite.
struct ShareSheet: UIViewControllerRepresentable {
    var items: [Any]

    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }

    func updateUIViewController(_ controller: UIActivityViewController, context: Context) {}
}


/// Folha inferior nativa do iOS (UIAlertController .actionSheet).
/// Substitui o confirmationDialog do SwiftUI, que no iOS 26 é
/// apresentado como popover de vidro ancorado no botão e cobre a
/// lista. No iPhone o actionSheet sobe de baixo, padrão do sistema,
/// com Cancelar separado. Opções/textos são os mesmos de antes.
struct NativeActionSheet: UIViewControllerRepresentable {
    struct Action {
        var title: String
        var destructive = false
        var handler: () -> Void
    }

    @Binding var isPresented: Bool
    var title: String
    var message: String
    var actions: [Action]

    func makeCoordinator() -> Coordinator { Coordinator() }

    func makeUIViewController(context: Context) -> UIViewController {
        UIViewController()
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {
        let coordinator = context.coordinator
        if isPresented && coordinator.alert == nil {
            DispatchQueue.main.async {
                guard isPresented, coordinator.alert == nil,
                      let presenter = Self.topViewController() else { return }
                let alert = UIAlertController(
                    title: title, message: message, preferredStyle: .actionSheet)
                for action in actions {
                    alert.addAction(UIAlertAction(
                        title: action.title,
                        style: action.destructive ? .destructive : .default
                    ) { _ in
                        coordinator.alert = nil
                        isPresented = false
                        action.handler()
                    })
                }
                alert.addAction(UIAlertAction(title: "Cancelar", style: .cancel) { _ in
                    coordinator.alert = nil
                    isPresented = false
                })
                coordinator.alert = alert
                presenter.present(alert, animated: true)
            }
        } else if !isPresented, let alert = coordinator.alert {
            coordinator.alert = nil
            alert.dismiss(animated: true)
        }
    }

    private static func topViewController() -> UIViewController? {
        let scene = UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .first { $0.activationState == .foregroundActive }
        var top = scene?.keyWindow?.rootViewController
        while let presented = top?.presentedViewController {
            top = presented
        }
        return top
    }

    final class Coordinator {
        weak var alert: UIAlertController?
    }
}
