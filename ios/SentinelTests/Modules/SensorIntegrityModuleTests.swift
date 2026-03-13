import XCTest
@testable import Sentinel

// MARK: - Test doubles

private struct MockMotionBridge: MotionBridging {
    var gyroAvailable: Bool = true
    var accelerometerAvailable: Bool = true
    var samplesToReturn: [Double] = []

    var isGyroAvailable: Bool { gyroAvailable }
    var isAccelerometerAvailable: Bool { accelerometerAvailable }

    func collectGyroSamples(count: Int, intervalSeconds: Double) async -> [Double] {
        return samplesToReturn
    }
}

// MARK: - Tests

final class SensorIntegrityModuleTests: XCTestCase {

    // S-028: Hardware presence

    func test_missingGyroscope_returnsSensorHardwareMissing() async {
        let bridge = MockMotionBridge(gyroAvailable: false, accelerometerAvailable: true)
        let module = SensorIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertTrue(flags.contains(.sensorHardwareMissing))
    }

    func test_missingAccelerometer_returnsSensorHardwareMissing() async {
        let bridge = MockMotionBridge(gyroAvailable: true, accelerometerAvailable: false)
        let module = SensorIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertTrue(flags.contains(.sensorHardwareMissing))
    }

    func test_bothSensorsPresent_returnsNoHardwareMissingFlag() async {
        let bridge = MockMotionBridge(gyroAvailable: true, accelerometerAvailable: true, samplesToReturn: [])
        let module = SensorIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertFalse(flags.contains(.sensorHardwareMissing))
    }

    func test_isEnabled_whenSensorCheckTrue() {
        let config = SecurityConfig(enableSensorCheck: true)
        let module = SensorIntegrityModule(config: config)
        XCTAssertTrue(module.isEnabled)
    }

    func test_isEnabled_false_whenSensorCheckFalse() {
        let config = SecurityConfig(enableSensorCheck: false)
        let module = SensorIntegrityModule(config: config)
        XCTAssertFalse(module.isEnabled)
    }

    // S-029: Static variance detection (tested via isStaticVariance directly)

    func test_isStaticVariance_trueForIdenticalZeroValues() {
        let module = SensorIntegrityModule(config: SecurityConfig())
        XCTAssertTrue(module.isStaticVariance(Array(repeating: 0.0, count: 20)))
    }

    func test_isStaticVariance_trueForConstantNonZeroValues() {
        let module = SensorIntegrityModule(config: SecurityConfig())
        XCTAssertTrue(module.isStaticVariance(Array(repeating: 0.05, count: 20)))
    }

    func test_isStaticVariance_falseForVaryingValues() {
        let module = SensorIntegrityModule(config: SecurityConfig())
        let varying = [0.01, -0.05, 0.03, -0.02, 0.07,
                       -0.03, 0.04, -0.01, 0.06, -0.04,
                       0.02, -0.06, 0.05, -0.03, 0.01,
                       -0.07, 0.08, -0.02, 0.03, -0.05]
        XCTAssertFalse(module.isStaticVariance(varying))
    }

    func test_isStaticVariance_falseForSingleValue() {
        let module = SensorIntegrityModule(config: SecurityConfig())
        XCTAssertFalse(module.isStaticVariance([0.0]))
    }

    func test_staticSamples_returnsSensorStaticValuesFlag() async {
        let staticSamples = Array(repeating: 0.0, count: 20)
        let bridge = MockMotionBridge(gyroAvailable: true, accelerometerAvailable: true,
                                      samplesToReturn: staticSamples)
        let module = SensorIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertTrue(flags.contains(.sensorStaticValues))
    }

    func test_varyingSamples_returnsNoSensorStaticValuesFlag() async {
        let varying = [0.01, -0.05, 0.03, -0.02, 0.07,
                       -0.03, 0.04, -0.01, 0.06, -0.04,
                       0.02, -0.06, 0.05, -0.03, 0.01,
                       -0.07, 0.08, -0.02, 0.03, -0.05]
        let bridge = MockMotionBridge(gyroAvailable: true, accelerometerAvailable: true,
                                      samplesToReturn: varying)
        let module = SensorIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertFalse(flags.contains(.sensorStaticValues))
    }

    func test_fewerThan20Samples_returnsNoStaticFlag() async {
        // Only 5 samples — insufficient, should not flag
        let bridge = MockMotionBridge(gyroAvailable: true, accelerometerAvailable: true,
                                      samplesToReturn: Array(repeating: 0.0, count: 5))
        let module = SensorIntegrityModule(config: SecurityConfig(), bridge: bridge)
        let flags = await module.check()
        XCTAssertFalse(flags.contains(.sensorStaticValues))
    }
}
