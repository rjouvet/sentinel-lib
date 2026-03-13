import XCTest
@testable import Sentinel

final class SecurityEvaluatorCorrelationTests: XCTestCase {

    // 30 static gyro samples — near-zero variance (stationary device)
    private let stationarySamples: [(x: Double, y: Double, z: Double)] =
        Array(repeating: (x: 0.0, y: 0.0, z: 0.0), count: 30)

    // 30 varying gyro samples — high variance (moving device)
    private let movingSamples: [(x: Double, y: Double, z: Double)] = {
        var result: [(x: Double, y: Double, z: Double)] = []
        for i in 0..<30 { result.append((x: Double(i) * 0.1, y: Double(i) * 0.2, z: Double(i) * 0.3)) }
        return result
    }()

    // 10 moving face centroids — high variance in normalized coords
    private let movingFace: [(cx: Double, cy: Double)] = {
        var result: [(cx: Double, cy: Double)] = []
        for i in 0..<10 { result.append((cx: Double(i) * 0.05, cy: Double(i) * 0.04)) }
        return result
    }()

    // 10 static face centroids — zero variance
    private let staticFace: [(cx: Double, cy: Double)] =
        Array(repeating: (cx: 0.5, cy: 0.5), count: 10)

    func test_moving_face_on_stationary_device_returns_videoInjectionSuspected() {
        let evaluator = SecurityEvaluator()
        let flags = evaluator.evaluateCaptureBuffer(gyroSamples: stationarySamples, faceCentroids: movingFace)
        XCTAssertTrue(flags.contains(.videoInjectionSuspected))
    }

    func test_moving_face_on_moving_device_returns_no_injection_flag() {
        let evaluator = SecurityEvaluator()
        let flags = evaluator.evaluateCaptureBuffer(gyroSamples: movingSamples, faceCentroids: movingFace)
        XCTAssertFalse(flags.contains(.videoInjectionSuspected))
    }

    func test_static_face_on_stationary_device_returns_no_injection_flag() {
        let evaluator = SecurityEvaluator()
        let flags = evaluator.evaluateCaptureBuffer(gyroSamples: stationarySamples, faceCentroids: staticFace)
        XCTAssertFalse(flags.contains(.videoInjectionSuspected))
        // S-030 flag should still fire
        XCTAssertTrue(flags.contains(.deviceStationaryDuringCapture))
    }

    func test_fewer_than_10_centroids_returns_no_injection_flag() {
        let evaluator = SecurityEvaluator()
        var fewCentroids: [(cx: Double, cy: Double)] = []
        for i in 0..<9 { fewCentroids.append((cx: Double(i) * 0.05, cy: Double(i) * 0.04)) }
        let flags = evaluator.evaluateCaptureBuffer(gyroSamples: stationarySamples, faceCentroids: fewCentroids)
        XCTAssertFalse(flags.contains(.videoInjectionSuspected))
    }

    func test_no_face_centroids_returns_no_injection_flag() {
        let evaluator = SecurityEvaluator()
        let flags = evaluator.evaluateCaptureBuffer(gyroSamples: stationarySamples, faceCentroids: [])
        XCTAssertFalse(flags.contains(.videoInjectionSuspected))
    }

    func test_both_stationary_flags_fire_when_conditions_overlap() {
        let evaluator = SecurityEvaluator()
        let flags = evaluator.evaluateCaptureBuffer(gyroSamples: stationarySamples, faceCentroids: movingFace)
        XCTAssertTrue(flags.contains(.deviceStationaryDuringCapture))
        XCTAssertTrue(flags.contains(.videoInjectionSuspected))
    }

    func test_no_gyro_samples_returns_no_flags() {
        let evaluator = SecurityEvaluator()
        let flags = evaluator.evaluateCaptureBuffer(gyroSamples: [], faceCentroids: movingFace)
        XCTAssertTrue(flags.isEmpty)
    }
}
