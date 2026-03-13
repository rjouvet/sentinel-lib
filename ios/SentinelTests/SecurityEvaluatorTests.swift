import XCTest
@testable import Sentinel

final class SecurityEvaluatorTests: XCTestCase {

    func testProtocolConformance() {
        // Verify SecurityEvaluator conforms to SecurityEvaluating
        let evaluator: SecurityEvaluating = SecurityEvaluator()
        XCTAssertNotNil(evaluator)
    }

    func testSecurityConfigDefaultInit() {
        // Verify SecurityConfig() no-arg compiles and has correct defaults
        let config = SecurityConfig()
        XCTAssertTrue(config.enableJailbreakCheck)
        XCTAssertTrue(config.enableSimulatorCheck)
        XCTAssertTrue(config.enableTamperCheck)
        XCTAssertTrue(config.enableCameraCheck)
        XCTAssertTrue(config.enableNetworkCheck)
        XCTAssertTrue(config.enableScreenCheck)
        XCTAssertTrue(config.enableSensorCheck)
        XCTAssertFalse(config.enableAttestation)
        XCTAssertTrue(config.pinnedCertificateSHA256.isEmpty)
        XCTAssertNil(config.attestationNonce)
    }

    func testSecurityFlagCount() {
        // Verify all 24 SecurityFlag cases exist
        XCTAssertEqual(SecurityFlag.allCases.count, 24)
    }

    func testRiskLevelOrdering() {
        XCTAssertLessThan(RiskLevel.low, RiskLevel.medium)
        XCTAssertLessThan(RiskLevel.medium, RiskLevel.high)
        XCTAssertLessThan(RiskLevel.high, RiskLevel.critical)
    }

    func testSecurityReportIsBlocked() {
        let report = SecurityReport(level: .high, score: 30, flags: [], timestamp: Date())
        let highPolicy = SecurityPolicy(blockLevel: .high)
        let criticalPolicy = SecurityPolicy(blockLevel: .critical)
        XCTAssertTrue(report.isBlocked(by: highPolicy))
        XCTAssertFalse(report.isBlocked(by: criticalPolicy))
    }

    func testEvaluateWithAllChecksDisabledReturnsLowRisk() async {
        // All module checks disabled — evaluate() must return a clean report regardless of environment.
        let config = SecurityConfig(
            enableJailbreakCheck: false,
            enableSimulatorCheck: false,
            enableTamperCheck: false,
            enableCameraCheck: false,
            enableNetworkCheck: false,
            enableScreenCheck: false,
            enableSensorCheck: false,
            enableAttestation: false
        )
        let evaluator = SecurityEvaluator(config: config)
        let report = await evaluator.evaluate()
        XCTAssertEqual(report.level, .low)
        XCTAssertEqual(report.score, 0)
        XCTAssertTrue(report.flags.isEmpty)
    }
}
