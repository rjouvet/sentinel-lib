import XCTest
@testable import Sentinel

final class PolicyEvaluatorTests: XCTestCase {

    func testIgnoredFlagsRemovedFromScoreAndFlagsSet() {
        let rawFlags: Set<SecurityFlag> = [.vpnActive, .accessibilityActive]
        let policy = SecurityPolicy(ignoredFlags: [.vpnActive])
        let report = PolicyEvaluator.evaluate(rawFlags: rawFlags, policy: policy)
        XCTAssertFalse(report.flags.contains(.vpnActive))
        XCTAssertEqual(report.score, 10) // Only accessibilityActive (10) counted
    }

    func testCustomWeightsOverrideLowersScore() {
        let rawFlags: Set<SecurityFlag> = [.vpnActive]
        let policy = SecurityPolicy(customWeights: [.vpnActive: 0])
        let report = PolicyEvaluator.evaluate(rawFlags: rawFlags, policy: policy)
        XCTAssertTrue(report.flags.contains(.vpnActive))
        XCTAssertEqual(report.score, 0)
        XCTAssertEqual(report.level, .low)
    }

    func testCustomWeightsCannotSuppressAppTamperedCritical() {
        let rawFlags: Set<SecurityFlag> = [.appTampered]
        let policy = SecurityPolicy(customWeights: [.appTampered: 0])
        let report = PolicyEvaluator.evaluate(rawFlags: rawFlags, policy: policy)
        XCTAssertEqual(report.level, .critical)
    }

    func testTimestampIsRecent() {
        let before = Date()
        let report = PolicyEvaluator.evaluate(rawFlags: [], policy: SecurityPolicy())
        let after = Date()
        XCTAssertGreaterThanOrEqual(report.timestamp, before)
        XCTAssertLessThanOrEqual(report.timestamp, after)
    }

    func testBlockedByPolicyLevel() {
        let rawFlags: Set<SecurityFlag> = [.virtualCamera, .vpnActive]
        let report = PolicyEvaluator.evaluate(rawFlags: rawFlags, policy: SecurityPolicy())
        // VIRTUAL_CAMERA (30) + VPN_ACTIVE (10) = 40 → HIGH; plus VIRTUAL_CAMERA+other = HIGH override
        XCTAssertTrue(report.isBlocked(by: SecurityPolicy(blockLevel: .high)))
        XCTAssertFalse(report.isBlocked(by: SecurityPolicy(blockLevel: .critical)))
    }
}
