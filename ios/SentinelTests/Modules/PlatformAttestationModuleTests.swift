import CryptoKit
import XCTest
@testable import Sentinel

// MARK: - Mock bridge

private struct MockAppAttestBridge: AppAttestBridging {
    var isSupported: Bool
    var generateKeyResult: Result<String, Error>
    var attestKeyResult: Result<Data, Error>

    func generateKey() async throws -> String {
        return try generateKeyResult.get()
    }

    func attestKey(_ keyId: String, clientDataHash: Data) async throws -> Data {
        return try attestKeyResult.get()
    }
}

// MARK: - Tests

final class PlatformAttestationModuleTests: XCTestCase {

    func test_isEnabled_false_when_enableAttestation_false() {
        let config = SecurityConfig(enableAttestation: false)
        let module = PlatformAttestationModule(config: config)
        XCTAssertFalse(module.isEnabled)
    }

    func test_isEnabled_true_when_enableAttestation_true() {
        let config = SecurityConfig(enableAttestation: true)
        let module = PlatformAttestationModule(config: config)
        XCTAssertTrue(module.isEnabled)
    }

    func test_check_returns_empty_when_nonce_nil() async {
        let config = SecurityConfig(enableAttestation: true, attestationNonce: nil)
        let module = PlatformAttestationModule(config: config)
        let flags = await module.check()
        XCTAssertTrue(flags.isEmpty)
        XCTAssertNil(module.lastToken)
    }

    func test_check_returns_empty_when_disabled_regardless_of_nonce() async {
        let nonce = Data("test-nonce".utf8)
        let config = SecurityConfig(enableAttestation: false, attestationNonce: nonce)
        let bridge = MockAppAttestBridge(
            isSupported: true,
            generateKeyResult: .success("some-key-id"),
            attestKeyResult: .success(Data("token".utf8))
        )
        let module = PlatformAttestationModule(config: config, bridge: bridge)
        let flags = await module.check()
        XCTAssertTrue(flags.isEmpty)
        XCTAssertNil(module.lastToken)
    }

    func test_check_populates_lastToken_on_success() async {
        let nonce = Data("test-nonce".utf8)
        let config = SecurityConfig(enableAttestation: true, attestationNonce: nonce)
        let fakeToken = Data("fake-attest-token".utf8)
        let bridge = MockAppAttestBridge(
            isSupported: true,
            generateKeyResult: .success("fake-key-id"),
            attestKeyResult: .success(fakeToken)
        )
        let module = PlatformAttestationModule(config: config, bridge: bridge)
        let flags = await module.check()
        XCTAssertTrue(flags.isEmpty)
        XCTAssertEqual(module.lastToken, fakeToken)
    }

    func test_check_returns_empty_on_generateKey_error() async {
        let nonce = Data("test-nonce".utf8)
        let config = SecurityConfig(enableAttestation: true, attestationNonce: nonce)
        let bridge = MockAppAttestBridge(
            isSupported: false,
            generateKeyResult: .failure(NSError(domain: "DCAppAttestError", code: 1)),
            attestKeyResult: .failure(NSError(domain: "DCAppAttestError", code: 2))
        )
        let module = PlatformAttestationModule(config: config, bridge: bridge)
        let flags = await module.check()
        XCTAssertTrue(flags.isEmpty)
        XCTAssertNil(module.lastToken)
    }

    func test_check_returns_empty_on_attestKey_error() async {
        let nonce = Data("test-nonce".utf8)
        let config = SecurityConfig(enableAttestation: true, attestationNonce: nonce)
        let bridge = MockAppAttestBridge(
            isSupported: true,
            generateKeyResult: .success("fake-key-id"),
            attestKeyResult: .failure(NSError(domain: "DCAppAttestError", code: 3))
        )
        let module = PlatformAttestationModule(config: config, bridge: bridge)
        let flags = await module.check()
        XCTAssertTrue(flags.isEmpty)
        XCTAssertNil(module.lastToken)
    }

    func test_check_uses_clientDataHash_of_nonce() async {
        // Verify the bridge receives SHA-256(nonce) as clientDataHash — not the raw nonce.
        // We do this by capturing what clientDataHash was passed.
        let nonce = Data("hello-nonce".utf8)
        let config = SecurityConfig(enableAttestation: true, attestationNonce: nonce)

        var capturedHash: Data?
        let capturingBridge = CapturingAttestBridge { hash in
            capturedHash = hash
        }
        let module = PlatformAttestationModule(config: config, bridge: capturingBridge)
        _ = await module.check()

        // Compute the expected hash independently
        let expectedHash = Data(SHA256.hash(data: nonce))
        XCTAssertEqual(capturedHash, expectedHash,
            "clientDataHash must be SHA256(nonce), not the raw nonce or any other value")
    }
}

// MARK: - Capturing bridge helper

private final class CapturingAttestBridge: AppAttestBridging {
    var isSupported: Bool = true
    private let onAttest: (Data) -> Void

    init(onAttest: @escaping (Data) -> Void) {
        self.onAttest = onAttest
    }

    func generateKey() async throws -> String { "captured-key-id" }

    func attestKey(_ keyId: String, clientDataHash: Data) async throws -> Data {
        onAttest(clientDataHash)
        return Data("captured-token".utf8)
    }
}
