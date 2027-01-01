import Photos
import PhotosUI
import SwiftUI
import UIKit

/// Aba Enviar (Fase 2): fotos/vídeos do iPhone para o Google Fotos via Moto,
/// qualidade original, dedupe por hash e confirmação antes de apagar.
struct EnviarView: View {
    @ObservedObject var store: PairingStore
    var goToMoto: () -> Void
    var popup: PopupCenter
    @StateObject private var manager: UploadManager
    @State private var pickerSelection: [PhotosPickerItem] = []
    @State private var showPicker = false
    @State private var photoAccessMessage: String?

    // Verde escuro: branco sobre o vidro claro ficava sem contraste
    // (print da Fase 0, 30/12/2026 — correção preservada).
    private let darkGreen = Color(red: 0.02, green: 0.35, blue: 0.16)

    init(store: PairingStore, goToMoto: @escaping () -> Void, popup: PopupCenter) {
        self.store = store
        self.goToMoto = goToMoto
        self.popup = popup
        _manager = StateObject(wrappedValue: UploadManager(store: store))
    }

    var body: some View {
        NavigationStack {
            ZStack {
                GlassBackdrop()
                if store.isPaired {
                    pairedContent
                } else {
                    unpairedContent
                }
            }
            .navigationTitle("Enviar")
            // Opção 9 do reel: título grande que encolhe para inline
            // ao rolar (comportamento nativo do NavigationStack),
            // combinando com a tab bar que minimiza.
            .navigationBarTitleDisplayMode(.large)
        }
        .photosPicker(
            isPresented: $showPicker,
            selection: $pickerSelection,
            maxSelectionCount: nil,
            matching: .any(of: [.images, .videos]),
            photoLibrary: .shared()
        )
        .onChange(of: pickerSelection) { _, newValue in
            guard !newValue.isEmpty else { return }
            let chosen = newValue
            pickerSelection = []
            Task { await manager.add(pickerItems: chosen) }
        }
        // Erro vira pop-up flutuante persistente (paridade APK
        // 2.10.14); o texto inline continua como registro na tela.
        .onChange(of: manager.deleteError) { _, message in
            if let message { popup.showError(message) }
        }
        .onChange(of: manager.destinationError) { _, message in
            if let message { popup.showError(message) }
        }
        .onChange(of: photoAccessMessage) { _, message in
            if let message { popup.showError(message) }
        }
        .onChange(of: manager.isBusy) { _, busy in
            UIApplication.shared.isIdleTimerDisabled = busy
        }
        .onDisappear {
            UIApplication.shared.isIdleTimerDisabled = false
        }
    }

    private var unpairedContent: some View {
        ScrollView {
            VStack(spacing: 24) {
                VStack(spacing: 16) {
                    Image(systemName: "photo.stack")
                        .font(.system(size: 56))
                        .foregroundStyle(darkGreen)
                    Text("Pareie com o Moto primeiro")
                        .font(.headline)
                        .foregroundStyle(darkGreen)
                    Text("O envio usa o PhotoHub do Moto como ponte para o Google Fotos. Escaneie o QR de pareamento na aba Moto e volte aqui.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                }
                .padding(32)
                .glassEffect(.regular.interactive(), in: .rect(cornerRadius: 32))

                Button {
                    goToMoto()
                } label: {
                    Label("Ir para a aba Moto", systemImage: "qrcode.viewfinder")
                        .padding(.horizontal, 8)
                }
                .buttonStyle(.glassProminent)
                .tint(.green)
            }
            .padding()
            .padding(.top, 24)
        }
    }

    private var pairedContent: some View {
        ScrollView {
            VStack(spacing: 20) {
                headerCard
                if let message = photoAccessMessage ?? manager.deleteError ?? manager.destinationError {
                    Text(message)
                        .font(.subheadline)
                        .foregroundStyle(.orange)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(16)
                        .glassEffect(.regular, in: .rect(cornerRadius: 20))
                }
                if manager.items.isEmpty {
                    emptyCard
                } else {
                    ForEach(manager.items) { item in
                        itemCard(item)
                    }
                    footerButtons
                }
            }
            .padding()
        }
        .scrollEdgeEffectStyle(.soft, for: .top)
    }

    private var headerCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            Label("Enviar para o Google Fotos", systemImage: "paperplane.fill")
                .font(.headline)
            Text("Qualidade original, sem consumir cota. Live Photo vai com foto + movimento. Só marque como salvo depois da confirmação — aí dá para apagar do iPhone.")
                .font(.subheadline)
                .foregroundStyle(.secondary)
            Button {
                Task { await openPicker() }
            } label: {
                Label("Selecionar fotos e vídeos", systemImage: "plus")
                    .padding(.horizontal, 8)
            }
            .buttonStyle(.glassProminent)
            .tint(.green)
            if manager.preparingDestination {
                Label("Preparando o destino no Moto…", systemImage: "hourglass")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(20)
        .glassEffect(.regular, in: .rect(cornerRadius: 28))
    }

    private var emptyCard: some View {
        VStack(spacing: 16) {
            Image(systemName: "photo.stack")
                .font(.system(size: 56))
                .foregroundStyle(darkGreen)
            Text("Nenhuma foto selecionada")
                .font(.headline)
                .foregroundStyle(darkGreen)
        }
        .frame(maxWidth: .infinity)
        .padding(32)
        .glassEffect(.regular.interactive(), in: .rect(cornerRadius: 32))
    }

    private func itemCard(_ item: UploadItem) -> some View {
        HStack(alignment: .top, spacing: 14) {
            if let thumb = item.thumbnail {
                Image(uiImage: thumb)
                    .resizable()
                    .scaledToFill()
                    .frame(width: 56, height: 56)
                    .clipShape(.rect(cornerRadius: 12))
            } else {
                Image(systemName: item.isLivePhoto ? "livephoto" : "photo")
                    .font(.title)
                    .frame(width: 56, height: 56)
                    .foregroundStyle(darkGreen)
            }
            VStack(alignment: .leading, spacing: 6) {
                Text(item.title)
                    .font(.subheadline.weight(.semibold))
                    .lineLimit(1)
                Text(item.statusText)
                    .font(.footnote)
                    .foregroundStyle(item.hasError ? .orange : .secondary)
                if item.isActive && item.totalBytes > 0 {
                    ProgressView(
                        value: Double(item.sentBytes),
                        total: Double(max(item.totalBytes, 1)))
                        .tint(.green)
                }
                HStack(spacing: 10) {
                    if item.isActive {
                        Button("Cancelar", systemImage: "xmark") {
                            manager.cancel(itemId: item.id)
                        }
                        .buttonStyle(.glass)
                    }
                    if item.hasError || item.parts.contains(where: { $0.state == .cancelado }) {
                        Button("Tentar novamente", systemImage: "arrow.counterclockwise") {
                            manager.retry(itemId: item.id)
                        }
                        .buttonStyle(.glassProminent)
                        .tint(.green)
                    }
                    if item.isSaved && !item.deletedFromPhone {
                        Button(
                            manager.deletingIds.contains(item.id)
                                ? "Apagando…" : "Apagar do iPhone",
                            systemImage: "trash"
                        ) {
                            Task { await manager.deleteFromPhone(itemIds: [item.id]) }
                        }
                        .buttonStyle(.glass)
                        .disabled(manager.deletingIds.contains(item.id))
                    }
                }
                .font(.footnote)
            }
            Spacer()
        }
        .padding(16)
        .glassEffect(.regular, in: .rect(cornerRadius: 24))
    }

    private var footerButtons: some View {
        HStack(spacing: 12) {
            if !manager.savedItems.isEmpty {
                Button {
                    Task {
                        await manager.deleteFromPhone(
                            itemIds: manager.savedItems.map { $0.id })
                    }
                } label: {
                    Label("Apagar salvos do iPhone (\(manager.savedItems.count))",
                          systemImage: "trash")
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                        .frame(maxWidth: .infinity, minHeight: 28)
                }
                .buttonStyle(.glassProminent)
                .tint(.green)
                .disabled(!manager.deletingIds.isEmpty)
            }
            if manager.items.contains(where: { $0.isFinished }) {
                Button {
                    manager.clearFinished()
                } label: {
                    Label("Limpar lista", systemImage: "eraser")
                        .lineLimit(1)
                        .minimumScaleFactor(0.7)
                        .frame(maxWidth: .infinity, minHeight: 28)
                }
                .buttonStyle(.glass)
            }
        }
        .font(.subheadline)
    }

    private func openPicker() async {
        let status = await withCheckedContinuation { cont in
            PHPhotoLibrary.requestAuthorization(for: .readWrite) { cont.resume(returning: $0) }
        }
        switch status {
        case .authorized, .limited:
            photoAccessMessage = status == .limited
                ? "Acesso limitado às fotos: só as permitidas podem ser enviadas. Para liberar tudo, Ajustes → PhotoHub → Fotos → Todas as Fotos."
                : nil
            showPicker = true
        default:
            photoAccessMessage = "Sem acesso às fotos não dá para enviar. Libere em Ajustes → PhotoHub → Fotos."
        }
    }
}
