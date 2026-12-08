import Foundation
import Security

protocol SecretStore {
    func read(_ key: String) -> String?
    func write(_ key: String, value: String?)
}

struct KeychainStore: SecretStore {
    var service = "com.jiitsphere.app"

    private func query(_ key: String) -> [String: Any] {
        [kSecClass as String: kSecClassGenericPassword,
         kSecAttrService as String: service,
         kSecAttrAccount as String: key]
    }

    func read(_ key: String) -> String? {
        var q = query(key)
        q[kSecReturnData as String] = true
        q[kSecMatchLimit as String] = kSecMatchLimitOne
        var out: AnyObject?
        guard SecItemCopyMatching(q as CFDictionary, &out) == errSecSuccess, let data = out as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }

    func write(_ key: String, value: String?) {
        SecItemDelete(query(key) as CFDictionary)
        guard let value, let data = value.data(using: .utf8) else { return }
        var q = query(key)
        q[kSecValueData as String] = data
        q[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlock
        SecItemAdd(q as CFDictionary, nil)
    }
}

final class MemoryStore: SecretStore {
    private var values: [String: String] = [:]
    func read(_ key: String) -> String? { values[key] }
    func write(_ key: String, value: String?) { values[key] = value }
}

struct SavedLogin: Equatable {
    let token: String
    let userId: String
    let isDemo: Bool
}

/// Signed-in state, persisted in the Keychain so a launch restores the portal.
@MainActor
final class AuthState: ObservableObject {
    enum Phase: Equatable { case signedOut, signedIn(SavedLogin) }

    @Published private(set) var phase: Phase
    let store: SecretStore
    let api: APIClient

    init(store: SecretStore = KeychainStore(), api: APIClient = APIClient()) {
        self.store = store
        self.api = api
        if ProcessInfo.processInfo.arguments.contains("-resetSession") {
            ["token", "userId", "demo"].forEach { store.write($0, value: nil) }
        }
        if let token = store.read("token"), let userId = store.read("userId") {
            phase = .signedIn(SavedLogin(token: token, userId: userId, isDemo: store.read("demo") == "1"))
        } else {
            phase = .signedOut
        }
    }

    var login: SavedLogin? { if case .signedIn(let l) = phase { return l }; return nil }

    func signIn(token: String, userId: String, isDemo: Bool) {
        store.write("token", value: token)
        store.write("userId", value: userId)
        store.write("demo", value: isDemo ? "1" : "0")
        phase = .signedIn(SavedLogin(token: token, userId: userId, isDemo: isDemo))
    }

    func signOut() {
        store.write("token", value: nil)
        store.write("userId", value: nil)
        store.write("demo", value: nil)
        phase = .signedOut
    }

    func renew(token: String) {
        guard let login else { return }
        signIn(token: token, userId: login.userId, isDemo: login.isDemo)
    }

    /// Validates the restored token and keeps its sliding window alive.
    func validateRestoredSession() async {
        guard let login else { return }
        do {
            let me = try await api.json("auth/me", token: login.token)
            if let renewed = me["token"].string { renew(token: renewed) }
        } catch APIError.sessionExpired {
            signOut()
        } catch {}
    }

    func targetKey() -> String { "attendanceTarget:\(login?.userId.lowercased() ?? "default")" }
}
