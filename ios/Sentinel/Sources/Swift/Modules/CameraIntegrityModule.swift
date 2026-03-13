import AVFoundation
import CoreMedia
import Foundation

internal struct CameraIntegrityModule: SecurityModule {
    let moduleId = "camera_integrity"
    let config: SecurityConfig

    var isEnabled: Bool { config.enableCameraCheck }

    func check() async -> Set<SecurityFlag> {
        var flags = Set<SecurityFlag>()
        if #available(iOS 17, *) {
            let session = AVCaptureDevice.DiscoverySession(
                deviceTypes: [.external],
                mediaType: .video,
                position: .unspecified
            )
            if !session.devices.isEmpty {
                flags.insert(.virtualCamera)
            }
        }
        return flags
    }

    /// Analyses presentation timestamps from sample buffers for anomalies.
    /// Returns `.cameraMetadataSuspicious` if timestamps are non-monotonic, constant,
    /// or have zero inter-frame variance. Requires ≥ 10 buffers; returns empty if fewer.
    internal func analyseSampleBuffers(_ buffers: [CMSampleBuffer]) -> Set<SecurityFlag> {
        let timestamps = buffers.map { CMSampleBufferGetPresentationTimeStamp($0).seconds }
        return analyseTimestamps(timestamps)
    }

    /// Analyses an array of presentation timestamps (in seconds) for anomalies.
    /// Extracted for testability — call this directly in unit tests.
    internal func analyseTimestamps(_ timestamps: [Double]) -> Set<SecurityFlag> {
        guard timestamps.count >= 10 else { return [] }

        // Non-monotonic: any timestamp not strictly greater than its predecessor
        for i in 1 ..< timestamps.count {
            if timestamps[i] <= timestamps[i - 1] {
                return [.cameraMetadataSuspicious]
            }
        }

        // Constant: all timestamps identical
        if Set(timestamps).count == 1 {
            return [.cameraMetadataSuspicious]
        }

        // Zero inter-frame variance: all intervals identical
        let intervals = (1 ..< timestamps.count).map { timestamps[$0] - timestamps[$0 - 1] }
        if Set(intervals).count == 1 {
            return [.cameraMetadataSuspicious]
        }

        return []
    }

    /// Evaluate a specific AVCaptureDevice — used by SecurityEvaluator.evaluateCamera().
    func evaluateSingle(_ device: AVCaptureDevice) -> Set<SecurityFlag> {
        var flags = Set<SecurityFlag>()
        // iOS 17+ external device type check
        if #available(iOS 17, *) {
            if device.deviceType == .external {
                flags.insert(.virtualCamera)
                return flags
            }
        }
        // Secondary heuristic: position == .unspecified suggests non-built-in camera
        if device.position == .unspecified {
            flags.insert(.virtualCamera)
        }
        return flags
    }
}
