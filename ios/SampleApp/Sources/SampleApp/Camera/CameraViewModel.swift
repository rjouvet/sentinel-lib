import AVFoundation
import Sentinel

@MainActor
final class CameraViewModel: ObservableObject {

    @Published var devices: [AVCaptureDevice] = []
    @Published var results: [String: Set<SecurityFlag>] = [:]
    @Published var evaluating: String? = nil  // uniqueID of device being evaluated

    private let evaluator = SecurityEvaluator(config: SecurityConfig(enableCameraCheck: true))

    init() {
        loadDevices()
    }

    private func loadDevices() {
        let session = AVCaptureDevice.DiscoverySession(
            deviceTypes: [.builtInWideAngleCamera, .builtInUltraWideCamera, .builtInTelephotoCamera],
            mediaType: .video,
            position: .unspecified
        )
        devices = session.devices
    }

    func evaluate(device: AVCaptureDevice) {
        evaluating = device.uniqueID
        let flags = evaluator.evaluateCamera(device)
        results[device.uniqueID] = flags
        evaluating = nil
    }
}
