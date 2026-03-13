import CoreVideo
import CoreMedia
import Sentinel

@MainActor
final class LivenessViewModel: ObservableObject {

    @Published var passiveFlags: Set<SecurityFlag>?
    @Published var challengeResult: ChallengeResult?
    @Published var isRunning = false

    private let evaluator = SecurityEvaluator(config: SecurityConfig(enableLiveness: true))

    /// Calls evaluateLiveness() with a blank 1x1 CVPixelBuffer.
    /// With no model path set, the library returns empty set (no LIVENESS_CHECK_FAILED).
    /// A real integration passes an actual camera frame with a CoreML model loaded.
    func simulatePassiveFrame() {
        Task {
            isRunning = true
            defer { isRunning = false }

            var pixelBuffer: CVPixelBuffer?
            CVPixelBufferCreate(
                kCFAllocatorDefault, 1, 1,
                kCVPixelFormatType_32BGRA,
                nil, &pixelBuffer
            )
            guard let buffer = pixelBuffer else { return }
            passiveFlags = await evaluator.evaluateLiveness(buffer)
        }
    }

    /// Calls startLivenessChallenge() with an immediately-finishing AsyncStream.
    /// The empty stream causes the challenge to time out — demonstrating the timeout result.
    /// A real integration provides a live CMSampleBuffer stream from the camera.
    func startActiveChallenge() {
        Task {
            isRunning = true
            defer { isRunning = false }

            let emptyStream = AsyncStream<CMSampleBuffer> { $0.finish() }
            challengeResult = await evaluator.startLivenessChallenge(frameStream: emptyStream)
        }
    }
}
