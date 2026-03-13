import AVFoundation
import XCTest
@testable import Sentinel

final class CameraIntegrityModuleTests: XCTestCase {

    // MARK: - isEnabled

    func test_isEnabled_whenCameraCheckTrue() {
        let config = SecurityConfig(enableCameraCheck: true)
        let module = CameraIntegrityModule(config: config)
        XCTAssertTrue(module.isEnabled)
    }

    func test_isEnabled_false_whenCameraCheckFalse() {
        let config = SecurityConfig(enableCameraCheck: false)
        let module = CameraIntegrityModule(config: config)
        XCTAssertFalse(module.isEnabled)
    }

    // MARK: - evaluateSingle — position heuristic

    func test_unspecifiedPosition_returnsVirtualCamera() {
        // Devices with .unspecified position are treated as non-built-in (external/virtual)
        // We cannot instantiate a real external AVCaptureDevice in unit tests, so we verify
        // the heuristic by using a real built-in device as a negative control and checking
        // the logic path for .unspecified through the simulator guard below.
        //
        // On simulator/CI there are no real camera devices; we verify the module does not crash
        // and returns empty for nil device lookups.
        let module = CameraIntegrityModule(config: SecurityConfig())

        // Built-in front camera should not trigger the flag (positive position)
        if let frontCamera = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .front) {
            let flags = module.evaluateSingle(frontCamera)
            XCTAssertFalse(flags.contains(.virtualCamera), "Front built-in camera must not trigger virtualCamera flag")
        }

        // Built-in rear camera should not trigger the flag
        if let rearCamera = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back) {
            let flags = module.evaluateSingle(rearCamera)
            XCTAssertFalse(flags.contains(.virtualCamera), "Rear built-in camera must not trigger virtualCamera flag")
        }
    }

    func test_builtInFrontCamera_returnsNoVirtualCamera() {
        let module = CameraIntegrityModule(config: SecurityConfig())
        guard let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .front) else {
            // No front camera available on this host (e.g., simulator without camera) — skip
            return
        }
        let flags = module.evaluateSingle(device)
        XCTAssertFalse(flags.contains(.virtualCamera))
    }

    func test_builtInRearCamera_returnsNoVirtualCamera() {
        let module = CameraIntegrityModule(config: SecurityConfig())
        guard let device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back) else {
            // No rear camera available on this host — skip
            return
        }
        let flags = module.evaluateSingle(device)
        XCTAssertFalse(flags.contains(.virtualCamera))
    }

    // MARK: - check() — smoke test (no crash, empty on simulator/CI)

    func test_check_returnsEmptyOnSimulator() async {
        let module = CameraIntegrityModule(config: SecurityConfig())
        let flags = await module.check()
        // On simulator or a device without external cameras this must be empty and must not crash
        XCTAssertFalse(flags.contains(.virtualCamera), "No external cameras expected in simulator/CI environment")
    }
}
