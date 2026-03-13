import CryptoKit
import DeviceCheck
import Foundation

// MARK: - App Attest bridge (for testability)

internal protocol AppAttestBridging {
    var isSupported: Bool { get }
    func generateKey() async throws -> String
    func attestKey(_ keyId: String, clientDataHash: Data) async throws -> Data
}

internal struct LiveAppAttestBridge: AppAttestBridging {
    var isSupported: Bool { DCAppAttestService.shared.isSupported }

    func generateKey() async throws -> String {
        try await DCAppAttestService.shared.generateKey()
    }

    func attestKey(_ keyId: String, clientDataHash: Data) async throws -> Data {
        try await DCAppAttestService.shared.attestKey(keyId, clientDataHash: clientDataHash)
    }
}

// MARK: - Keychain helper

private enum KeychainHelper {
    static let keyIdAccount = "SentinelAttestKeyId"
    static let service = "io.idnow.sentinel"

    static func saveKeyId(_ keyId: String) {
        let data = Data(keyId.utf8)
        let searchQuery: [CFString: Any] = [
            kSecClass: kSecClassGenericPassword,
            kSecAttrService: service,
            kSecAttrAccount: keyIdAccount
        ]
        let attributes: [CFString: Any] = [kSecValueData: data]

        // Try update first; if item doesn't exist, add it
        let updateStatus = SecItemUpdate(searchQuery as CFDictionary, attributes as CFDictionary)
        if updateStatus == errSecItemNotFound {
            var addQuery = searchQuery
            addQuery[kSecValueData] = data
            SecItemAdd(addQuery as CFDictionary, nil)
        }
    }

    static func loadKeyId() -> String? {
        let query: [CFString: Any] = [
            kSecClass: kSecClassGenericPassword,
            kSecAttrService: service,
            kSecAttrAccount: keyIdAccount,
            kSecReturnData: true,
            kSecMatchLimit: kSecMatchLimitOne
        ]
        var result: AnyObject?
        let status = SecItemCopyMatching(query as CFDictionary, &result)
        guard status == errSecSuccess, let data = result as? Data else { return nil }
        return String(data: data, encoding: .utf8)
    }
}

// MARK: - Module

internal final class PlatformAttestationModule: SecurityModule {
    let moduleId = "platform_attestation"
    let config: SecurityConfig
    private let bridge: AppAttestBridging

    /// Set after check() completes — read by SecurityEvaluator to populate SecurityReport.
    internal private(set) var lastToken: Data? = nil

    init(config: SecurityConfig, bridge: AppAttestBridging = LiveAppAttestBridge()) {
        self.config = config
        self.bridge = bridge
    }

    var isEnabled: Bool { config.enableAttestation }

    func check() async -> Set<SecurityFlag> {
        guard isEnabled, let nonce = config.attestationNonce else { return [] }
        do {
            let token = try await performAttestation(nonce: nonce)
            lastToken = token
        } catch {
            // Graceful degradation — attestation failure does not raise a flag;
            // the backend validates the token presence independently.
        }
        return []
    }

    private func performAttestation(nonce: Data) async throws -> Data {
        // Get or generate the persisted key ID
        let keyId: String
        if let savedId = KeychainHelper.loadKeyId() {
            keyId = savedId
        } else {
            let newId = try await bridge.generateKey()
            KeychainHelper.saveKeyId(newId)
            keyId = newId
        }

        // clientDataHash = SHA-256(nonce) as required by DCAppAttestService
        let clientDataHash = Data(SHA256.hash(data: nonce))

        // Attest the key and return the DER-encoded attestation object
        return try await bridge.attestKey(keyId, clientDataHash: clientDataHash)
    }
}
