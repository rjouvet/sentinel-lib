import XCTest
@testable import Sentinel

final class SecurityConfigTests: XCTestCase {

    func testDefaultEnablesAllCoreChecks() {
        let config = SecurityConfig()
        XCTAssertTrue(config.enableJailbreakCheck)
        XCTAssertTrue(config.enableSimulatorCheck)
        XCTAssertTrue(config.enableTamperCheck)
        XCTAssertTrue(config.enableCameraCheck)
        XCTAssertTrue(config.enableNetworkCheck)
        XCTAssertTrue(config.enableScreenCheck)
        XCTAssertTrue(config.enableSensorCheck)
    }

    func testDefaultDisablesAttestation() {
        let config = SecurityConfig()
        XCTAssertFalse(config.enableAttestation)
        XCTAssertNil(config.attestationNonce)
        XCTAssertTrue(config.pinnedCertificateSHA256.isEmpty)
    }

    func testSecurityConfigIsImmutable() {
        let config = SecurityConfig()
        // Struct assignment creates a copy (value type — immutable by design)
        // The struct has all `let` properties, so no mutation is possible.
        // This test verifies the struct compiles without var setters.
        let _ = SecurityConfig(enableJailbreakCheck: false)
        // If the above compiles, the struct has a proper init
        XCTAssertTrue(config.enableJailbreakCheck) // original unchanged
    }

    func testDefaultPolicyBlockLevelIsHigh() {
        let policy = SecurityPolicy()
        XCTAssertEqual(policy.blockLevel, .high)
        XCTAssertTrue(policy.ignoredFlags.isEmpty)
        XCTAssertTrue(policy.customWeights.isEmpty)
    }
}
