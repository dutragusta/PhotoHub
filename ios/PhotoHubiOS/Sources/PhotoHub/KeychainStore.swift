import Foundation
import Security

/// Keychain genérico (senha genérica) para o pareamento e a identidade
/// do dispositivo. Token nunca vai para UserDefaults nem para log.
enum KeychainStore {
    private static let service = "com.dutragusta.photohub"

    static func save(_ data: Data, account: String) {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
        ]
        SecItemDelete(query as CFDictionary)
        var attrs = query
        attrs[kSecValueData as String] = data
        attrs[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        SecItemAdd(attrs as CFDictionary, nil)
    }

    static func load(account: String) -> Data? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne,
        ]
        var item: CFTypeRef?
        guard SecItemCopyMatching(query as CFDictionary, &item) == errSecSuccess else { return nil }
        return item as? Data
    }

    static func delete(account: String) {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
        ]
        SecItemDelete(query as CFDictionary)
    }
}

/// Estado do pareamento compartilhado entre as abas Moto e Enviar.
@MainActor
final class PairingStore: ObservableObject {
    @Published private(set) var pairing: Pairing?
    private let account = "admin-pairing"
    private let deviceAccount = "device-id"

    init() {
        if let data = KeychainStore.load(account: account) {
            pairing = try? JSONDecoder().decode(Pairing.self, from: data)
        }
    }

    var isPaired: Bool { pairing != nil }

    func save(_ newPairing: Pairing) {
        pairing = newPairing
        persist()
    }

    func updateOwnLinkId(_ id: String?) {
        guard var p = pairing else { return }
        p.ownLinkId = id
        pairing = p
        persist()
    }

    func unpair() {
        pairing = nil
        KeychainStore.delete(account: account)
    }

    private func persist() {
        guard let pairing, let data = try? JSONEncoder().encode(pairing) else { return }
        KeychainStore.save(data, account: account)
    }

    /// Identidade estável deste iPhone no portal (sobrevive a reinstalar,
    /// porque o Keychain fica). Formato aceito pelo PortalServer.
    var deviceId: String {
        if let data = KeychainStore.load(account: deviceAccount),
           let existing = String(data: data, encoding: .utf8), !existing.isEmpty {
            return existing
        }
        let created = "iphone-" + UUID().uuidString.lowercased()
        KeychainStore.save(Data(created.utf8), account: deviceAccount)
        return created
    }
}
