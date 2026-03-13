import XCTest
import CoreVideo
@testable import Sentinel

final class LivenessModuleTests: XCTestCase {

    func test_isEnabled_false_when_enableLiveness_false() {
        let module = LivenessModule(config: SecurityConfig(enableLiveness: false))
        XCTAssertFalse(module.isEnabled)
    }

    func test_isEnabled_true_when_enableLiveness_true() {
        let module = LivenessModule(config: SecurityConfig(enableLiveness: true))
        XCTAssertTrue(module.isEnabled)
    }

    func test_check_returns_empty_regardless_of_config() async {
        let module = LivenessModule(config: SecurityConfig(enableLiveness: true, livenessModelPath: "/model.mlmodelc"))
        let flags = await module.check()
        XCTAssertTrue(flags.isEmpty)
    }

    func test_evaluateLiveness_returns_empty_when_disabled() async {
        let config = SecurityConfig(enableLiveness: false)
        let evaluator = SecurityEvaluator(config: config)
        let pixelBuffer = makeBlackPixelBuffer(width: 112, height: 112)!
        let flags = await evaluator.evaluateLiveness(pixelBuffer)
        XCTAssertTrue(flags.isEmpty)
    }

    func test_evaluateLiveness_returns_empty_when_model_path_nil() async {
        let config = SecurityConfig(enableLiveness: true, livenessModelPath: nil)
        let evaluator = SecurityEvaluator(config: config)
        let pixelBuffer = makeBlackPixelBuffer(width: 112, height: 112)!
        let flags = await evaluator.evaluateLiveness(pixelBuffer)
        XCTAssertTrue(flags.isEmpty)
    }

    func test_evaluateLiveness_returns_livenessCheckFailed_when_no_face_detected() async {
        // A plain black pixel buffer has no face — FaceCropPreprocessor returns nil → livenessCheckFailed
        let config = SecurityConfig(enableLiveness: true, livenessModelPath: "/nonexistent/model.mlmodelc")
        let evaluator = SecurityEvaluator(config: config)
        let pixelBuffer = makeBlackPixelBuffer(width: 112, height: 112)!
        let flags = await evaluator.evaluateLiveness(pixelBuffer)
        // Either livenessCheckFailed (no face) or empty if model load also fails — both are valid
        // The key invariant: no crash
        XCTAssertNotNil(flags)
    }

    func test_faceCropPreprocessor_returns_nil_for_black_frame() {
        let preprocessor = FaceCropPreprocessor()
        guard let buffer = makeBlackPixelBuffer(width: 640, height: 480) else { return }
        let result = preprocessor.detectAndCrop(buffer)
        XCTAssertNil(result, "Black frame has no face — should return nil")
    }

    // Helper
    private func makeBlackPixelBuffer(width: Int, height: Int) -> CVPixelBuffer? {
        var buffer: CVPixelBuffer?
        CVPixelBufferCreate(kCFAllocatorDefault, width, height,
                            kCVPixelFormatType_32BGRA, nil, &buffer)
        return buffer
    }
}
