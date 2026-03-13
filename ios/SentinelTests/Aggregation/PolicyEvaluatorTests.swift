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

    func test_customWeights_reducesScoreForFlag() {
        let policy = SecurityPolicy(customWeights: [.vpnActive: 0])
        let report = PolicyEvaluator.evaluate(rawFlags: [.vpnActive], policy: policy)
        XCTAssertEqual(report.score, 0)
        XCTAssertEqual(report.level, .low)
        // Flag still present in report even with 0 weight
        XCTAssertTrue(report.flags.contains(.vpnActive))
    }

    func test_ignoredFlags_removesFlagFromReportAndScore() {
        let policy = SecurityPolicy(ignoredFlags: [.accessibilityActive])
        let report = PolicyEvaluator.evaluate(rawFlags: [.accessibilityActive], policy: policy)
        XCTAssertEqual(report.score, 0)
        XCTAssertFalse(report.flags.contains(.accessibilityActive))
    }

    func test_ignoredFlags_removesOnlySpecifiedFlag() {
        let policy = SecurityPolicy(ignoredFlags: [.accessibilityActive])
        let report = PolicyEvaluator.evaluate(rawFlags: [.accessibilityActive, .vpnActive], policy: policy)
        XCTAssertEqual(report.score, 10) // vpnActive = 10pts
        XCTAssertFalse(report.flags.contains(.accessibilityActive))
        XCTAssertTrue(report.flags.contains(.vpnActive))
    }

    func test_customWeights_appTampered_zero_stillCritical() {
        let policy = SecurityPolicy(customWeights: [.appTampered: 0])
        let report = PolicyEvaluator.evaluate(rawFlags: [.appTampered], policy: policy)
        XCTAssertEqual(report.score, 0)
        XCTAssertEqual(report.level, .critical) // critical override non-suppressible
    }

    func test_fridaDetected_alone_forcesHighLevel() {
        let policy = SecurityPolicy()
        let report = PolicyEvaluator.evaluate(rawFlags: [.fridaDetected], policy: policy)
        XCTAssertGreaterThanOrEqual(report.level, .high)
    }

    func test_emptyFlags_returnsLowLevelZeroScore() {
        let report = PolicyEvaluator.evaluate(rawFlags: [], policy: SecurityPolicy())
        XCTAssertEqual(report.score, 0)
        XCTAssertEqual(report.level, .low)
    }

    func test_multipleFlags_scoreCapAt100() {
        let flags: Set<SecurityFlag> = [.deviceJailbroken, .appTampered, .fridaDetected]
        let report = PolicyEvaluator.evaluate(rawFlags: flags, policy: SecurityPolicy())
        XCTAssertEqual(report.score, 100)
        XCTAssertEqual(report.level, .critical)
    }
}
