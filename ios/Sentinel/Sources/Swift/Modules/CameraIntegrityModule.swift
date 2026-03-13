import AVFoundation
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
