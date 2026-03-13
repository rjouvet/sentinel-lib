import XCTest
@testable import Sentinel

final class SecurityPolicyTests: XCTestCase {

    func test_defaultPolicy_hasHighBlockLevel() {
        XCTAssertEqual(SecurityPolicy().blockLevel, .high)
    }

    func test_defaultPolicy_hasEmptyIgnoredFlags() {
        XCTAssertTrue(SecurityPolicy().ignoredFlags.isEmpty)
    }

    func test_defaultPolicy_hasEmptyCustomWeights() {
        XCTAssertTrue(SecurityPolicy().customWeights.isEmpty)
    }

    func test_isBlocked_trueWhenLevelMeetsBlockLevel() {
        let policy = SecurityPolicy(blockLevel: .high)
        let report = SecurityReport(level: .high, score: 30, flags: [], attestationToken: nil, timestamp: Date())
        XCTAssertTrue(report.isBlocked(by: policy))
    }

    func test_isBlocked_trueWhenLevelExceedsBlockLevel() {
        let policy = SecurityPolicy(blockLevel: .medium)
        let report = SecurityReport(level: .high, score: 30, flags: [], attestationToken: nil, timestamp: Date())
        XCTAssertTrue(report.isBlocked(by: policy))
    }

    func test_isBlocked_falseWhenLevelBelowBlockLevel() {
        let policy = SecurityPolicy(blockLevel: .critical)
        let report = SecurityReport(level: .high, score: 30, flags: [], attestationToken: nil, timestamp: Date())
        XCTAssertFalse(report.isBlocked(by: policy))
    }

    func test_isBlocked_defaultPolicyHighReportReturnsTrue() {
        let policy = SecurityPolicy()
        let report = SecurityReport(level: .high, score: 30, flags: [], attestationToken: nil, timestamp: Date())
        XCTAssertTrue(report.isBlocked(by: policy))
    }

    func test_isBlocked_defaultPolicyLowReportReturnsFalse() {
        let policy = SecurityPolicy()
        let report = SecurityReport(level: .low, score: 0, flags: [], attestationToken: nil, timestamp: Date())
        XCTAssertFalse(report.isBlocked(by: policy))
    }
}
