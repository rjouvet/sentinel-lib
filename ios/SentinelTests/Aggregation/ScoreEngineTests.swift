import XCTest
@testable import Sentinel

final class ScoreEngineTests: XCTestCase {

    func testScoreCapAt100() {
        let flags: Set<SecurityFlag> = [
            .developmentBuild, .proxyDetected, .overlayDetected,
            .usbDebuggingEnabled, .vpnActive, .accessibilityActive,
            .cameraMetadataSuspicious, .screenCaptured, .userCaInstalled,
            .sensorHardwareMissing
        ]
        let (score, _) = ScoreEngine.compute(activeFlags: flags, policy: SecurityPolicy())
        XCTAssertEqual(score, 100)
    }

    func testAppTamperedAlwaysCritical() {
        let (_, level) = ScoreEngine.compute(activeFlags: [.appTampered], policy: SecurityPolicy())
        XCTAssertEqual(level, .critical)
    }

    func testEmptyFlagsIsLow() {
        let (score, level) = ScoreEngine.compute(activeFlags: [], policy: SecurityPolicy())
        XCTAssertEqual(score, 0)
        XCTAssertEqual(level, .low)
    }

    func testFridaDetectedForcesAtLeastHigh() {
        let (_, level) = ScoreEngine.compute(activeFlags: [.fridaDetected], policy: SecurityPolicy())
        XCTAssertGreaterThanOrEqual(level, .high)
    }

    func testUsbDebuggingPlusVpnIsMedium() {
        let flags: Set<SecurityFlag> = [.usbDebuggingEnabled, .vpnActive]
        let (score, level) = ScoreEngine.compute(activeFlags: flags, policy: SecurityPolicy())
        XCTAssertEqual(score, 20)
        XCTAssertEqual(level, .medium)
    }

    func testCustomWeightCanZeroAFlagButFlagStaysInActiveSet() {
        let activeFlags: Set<SecurityFlag> = [.vpnActive]
        let policy = SecurityPolicy(customWeights: [.vpnActive: 0])
        let (score, _) = ScoreEngine.compute(activeFlags: activeFlags, policy: policy)
        XCTAssertEqual(score, 0)
        // ScoreEngine does not remove flags; the caller (PolicyEvaluator) owns the flags set
        XCTAssertTrue(activeFlags.contains(.vpnActive))
    }

    func testCustomWeightCannotSuppressCriticalOverride() {
        let policy = SecurityPolicy(customWeights: [.appTampered: 0])
        let (_, level) = ScoreEngine.compute(activeFlags: [.appTampered], policy: policy)
        XCTAssertEqual(level, .critical)
    }
}
