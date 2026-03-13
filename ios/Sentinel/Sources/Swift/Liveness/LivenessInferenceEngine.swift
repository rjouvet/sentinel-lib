import CoreML
import Vision
import Foundation

/// CoreML-based liveness inference engine.
/// Loads a .mlmodel (compiled to .mlmodelc) from a file URL.
/// Returns 0.5 (neutral) on any error or if the model cannot be loaded.
internal final class LivenessInferenceEngine {
    private let vnModel: VNCoreMLModel

    /// Throws if the model cannot be loaded.
    init(modelURL: URL) throws {
        let config = MLModelConfiguration()
        config.computeUnits = .all  // Use Neural Engine when available
        let mlModel = try MLModel(contentsOf: modelURL, configuration: config)
        self.vnModel = try VNCoreMLModel(for: mlModel)
    }

    /// Run inference on a 112×112 CVPixelBuffer.
    /// Returns score in [0.0, 1.0]. Returns 0.5 on timeout or error.
    func runInference(pixelBuffer: CVPixelBuffer) async -> Double {
        return await withTaskGroup(of: Double.self) { group in
            group.addTask {
                do {
                    return try await self.infer(pixelBuffer: pixelBuffer)
                } catch {
                    return 0.5
                }
            }
            // 5-second timeout
            group.addTask {
                try? await Task.sleep(nanoseconds: 5_000_000_000)
                return 0.5
            }
            let result = await group.next() ?? 0.5
            group.cancelAll()
            return result
        }
    }

    private func infer(pixelBuffer: CVPixelBuffer) async throws -> Double {
        return try await withCheckedThrowingContinuation { continuation in
            let request = VNCoreMLRequest(model: self.vnModel) { request, error in
                if let error = error {
                    continuation.resume(throwing: error)
                    return
                }
                // Extract confidence from the first classification result
                if let results = request.results as? [VNClassificationObservation],
                   let liveResult = results.first(where: { $0.identifier == "live" }) {
                    continuation.resume(returning: Double(liveResult.confidence))
                } else if let results = request.results as? [VNCoreMLFeatureValueObservation],
                          let value = results.first?.featureValue.multiArrayValue {
                    // Regression model: single float output
                    continuation.resume(returning: Double(truncating: value[0]))
                } else {
                    continuation.resume(returning: 0.5)
                }
            }
            let handler = VNImageRequestHandler(cvPixelBuffer: pixelBuffer, options: [:])
            do {
                try handler.perform([request])
            } catch {
                continuation.resume(throwing: error)
            }
        }
    }
}
