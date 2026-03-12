import AVFoundation
import Foundation

/// Concrete implementation of SecurityEvaluating.
public final class SecurityEvaluator: SecurityEvaluating {
    private let config: SecurityConfig

    public init(config: SecurityConfig = SecurityConfig()) {
        self.config = config
    }

    public func evaluate() async -> SecurityReport {
        // Stub — aggregation engine wired in S-003
        return SecurityReport(
            level: .low,
            score: 0,
            flags: [],
            attestationToken: nil,
            timestamp: Date()
        )
    }

    public func evaluateCamera(_ device: AVCaptureDevice) -> Set<SecurityFlag> {
        // Stub — CameraIntegrityModule wired in S-017
        return []
    }

    public func startCaptureWindow() {
        // Stub — SensorIntegrityModule capture window wired in S-030
    }

    public func stopCaptureWindow() -> Set<SecurityFlag> {
        // Stub — SensorIntegrityModule capture window wired in S-030
        return []
    }
}
