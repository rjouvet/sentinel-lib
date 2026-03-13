import XCTest
@testable import Sentinel

final class SecurityEvaluatorCaptureWindowTests: XCTestCase {

    // MARK: - variance() unit tests (internal access via @testable)

    func test_variance_uniform_values_returns_zero() {
        let evaluator = SecurityEvaluator()
        let result = evaluator.variance([1.0, 1.0, 1.0, 1.0])
        XCTAssertEqual(result, 0.0, accuracy: 1e-15)
    }

    func test_variance_varying_values_returns_nonzero() {
        let evaluator = SecurityEvaluator()
        let result = evaluator.variance([0.0, 1.0, 2.0, 3.0])
        XCTAssertGreaterThan(result, 0.0)
    }

    func test_variance_single_value_returns_greatestFiniteMagnitude() {
        let evaluator = SecurityEvaluator()
        let result = evaluator.variance([1.0])
        XCTAssertEqual(result, .greatestFiniteMagnitude)
    }

    func test_variance_empty_returns_greatestFiniteMagnitude() {
        let evaluator = SecurityEvaluator()
        let result = evaluator.variance([])
        XCTAssertEqual(result, .greatestFiniteMagnitude)
    }

    func test_variance_two_identical_values_returns_zero() {
        let evaluator = SecurityEvaluator()
        let result = evaluator.variance([5.0, 5.0])
        XCTAssertEqual(result, 0.0, accuracy: 1e-15)
    }

    // MARK: - start/stop cycle smoke tests

    func test_stopCaptureWindow_immediately_after_start_returns_empty_insufficient_samples() {
        // With no real gyro samples available in test environment, sample count < 30
        let evaluator = SecurityEvaluator()
        evaluator.startCaptureWindow()
        let flags = evaluator.stopCaptureWindow()
        XCTAssertTrue(flags.isEmpty, "Expected empty flags when sample count < 30")
    }

    func test_stopCaptureWindow_after_start_with_sensor_check_enabled() {
        let config = SecurityConfig(enableSensorCheck: true)
        let evaluator = SecurityEvaluator(config: config)
        evaluator.startCaptureWindow()
        let flags = evaluator.stopCaptureWindow()
        // No real gyro in test host — not enough samples, so flags must be empty
        XCTAssertTrue(flags.isEmpty)
    }

    func test_startCaptureWindow_resets_previous_state() {
        let evaluator = SecurityEvaluator()
        // Start twice — second call should reset without crashing
        evaluator.startCaptureWindow()
        evaluator.stopCaptureWindow()
        evaluator.startCaptureWindow()
        let flags = evaluator.stopCaptureWindow()
        XCTAssertTrue(flags.isEmpty)
    }

    func test_stopCaptureWindow_with_30_static_samples_returns_stationary_flag() {
        let evaluator = SecurityEvaluator()
        // Call evaluateCaptureBuffer directly — no state machine dependency
        let samples: [(x: Double, y: Double, z: Double)] = Array(repeating: (x: 0.0, y: 0.0, z: 0.0), count: 30)
        let flags = evaluator.evaluateCaptureBuffer(gyroSamples: samples, faceCentroids: [])
        XCTAssertTrue(flags.contains(.deviceStationaryDuringCapture),
            "Expected .deviceStationaryDuringCapture for perfectly static gyro samples")
    }

    func test_stopCaptureWindow_with_30_varying_samples_returns_empty() {
        let evaluator = SecurityEvaluator()
        // Call evaluateCaptureBuffer directly — no state machine dependency
        var samples: [(x: Double, y: Double, z: Double)] = []
        for i in 0..<30 { samples.append((x: Double(i) * 0.1, y: Double(i) * 0.2, z: Double(i) * 0.3)) }
        let flags = evaluator.evaluateCaptureBuffer(gyroSamples: samples, faceCentroids: [])
        XCTAssertTrue(flags.isEmpty,
            "Expected no flags for clearly varying gyro samples")
    }

    func test_stopCaptureWindow_with_29_samples_returns_empty_insufficient() {
        let evaluator = SecurityEvaluator()
        // Call evaluateCaptureBuffer directly — no state machine dependency
        let samples: [(x: Double, y: Double, z: Double)] = Array(repeating: (x: 0.0, y: 0.0, z: 0.0), count: 29)
        let flags = evaluator.evaluateCaptureBuffer(gyroSamples: samples, faceCentroids: [])
        XCTAssertTrue(flags.isEmpty,
            "Expected no flags when fewer than 30 samples collected")
    }
}
