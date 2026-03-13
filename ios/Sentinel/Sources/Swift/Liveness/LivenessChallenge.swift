import Vision
import CoreMedia
import Foundation

/// Active liveness challenge controller.
/// Processes CMSampleBuffer frames from the host SDK's camera session.
/// Uses SystemRandomNumberGenerator for challenge selection.
internal struct LivenessChallenge {

    /// Pick 2 non-repeating challenges using SystemRandomNumberGenerator.
    static func randomChallenges() -> [ChallengeType] {
        var rng = SystemRandomNumberGenerator()
        var all = ChallengeType.allCases
        // Fisher-Yates shuffle using SystemRandomNumberGenerator
        for i in stride(from: all.count - 1, through: 1, by: -1) {
            let j = Int.random(in: 0...i, using: &rng)
            all.swapAt(i, j)
        }
        return Array(all.prefix(2))
    }

    /// Execute the challenge sequence against an AsyncStream of sample buffers.
    func execute(
        frameStream: AsyncStream<CMSampleBuffer>,
        challengeTypes: [ChallengeType] = randomChallenges()
    ) async -> ChallengeResult {
        guard !challengeTypes.isEmpty else { return .success(.blink) }
        for challenge in challengeTypes {
            let result = await runChallenge(challenge, frameStream: frameStream)
            if case .success = result { continue }
            return result
        }
        return .success(challengeTypes.last ?? .blink)
    }

    private func runChallenge(
        _ type: ChallengeType,
        frameStream: AsyncStream<CMSampleBuffer>
    ) async -> ChallengeResult {
        return await withTaskGroup(of: ChallengeResult.self) { group in
            group.addTask {
                for await buffer in frameStream {
                    guard let pixelBuffer = CMSampleBufferGetImageBuffer(buffer) else { continue }
                    if await self.checkChallenge(type, pixelBuffer: pixelBuffer) {
                        return .success(type)
                    }
                }
                return .timeout
            }
            group.addTask {
                try? await Task.sleep(nanoseconds: 5_000_000_000)
                return .timeout
            }
            let result = await group.next() ?? .timeout
            group.cancelAll()
            return result
        }
    }

    private func checkChallenge(_ type: ChallengeType, pixelBuffer: CVPixelBuffer) async -> Bool {
        // VNDetectFaceLandmarksRequest for face detection with landmarks
        let request = VNDetectFaceLandmarksRequest()
        let handler = VNImageRequestHandler(cvPixelBuffer: pixelBuffer, options: [:])
        guard (try? handler.perform([request])) != nil,
              let observation = request.results?.first else { return false }

        switch type {
        case .blink:
            // Check eye closure using landmark positions
            guard let landmarks = observation.landmarks,
                  let leftEye = landmarks.leftEye,
                  let rightEye = landmarks.rightEye else { return false }
            let leftAspect = eyeAspectRatio(leftEye.normalizedPoints)
            let rightAspect = eyeAspectRatio(rightEye.normalizedPoints)
            return leftAspect < 0.2 && rightAspect < 0.2
        case .turnLeft:
            guard let yaw = observation.yaw else { return false }
            return yaw.doubleValue < -0.35  // ~-20 degrees in radians
        case .turnRight:
            guard let yaw = observation.yaw else { return false }
            return yaw.doubleValue > 0.35
        case .smile:
            // Use outer lips landmark spread as a smile proxy
            guard let landmarks = observation.landmarks,
                  let outerLips = landmarks.outerLips else { return false }
            let points = outerLips.normalizedPoints
            guard let maxX = points.map({ $0.x }).max(),
                  let minX = points.map({ $0.x }).min(),
                  let maxY = points.map({ $0.y }).max(),
                  let minY = points.map({ $0.y }).min() else { return false }
            let width = maxX - minX
            let height = maxY - minY
            // A smile widens the mouth: width/height > threshold
            return height > 0 && Double(width / height) > 2.0  // wide mouth = smile
        }
    }

    // Eye Aspect Ratio: height / width of eye landmark polygon
    private func eyeAspectRatio(_ points: [CGPoint]) -> Double {
        guard points.count >= 4 else { return 1.0 }
        guard let maxX = points.map({ $0.x }).max(),
              let minX = points.map({ $0.x }).min(),
              let maxY = points.map({ $0.y }).max(),
              let minY = points.map({ $0.y }).min() else { return 1.0 }
        let width = Double(maxX - minX)
        let height = Double(maxY - minY)
        return width > 0 ? height / width : 1.0
    }
}
