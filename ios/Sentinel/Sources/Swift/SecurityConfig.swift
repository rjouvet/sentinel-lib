import Foundation

/// Fully immutable configuration value object.
/// All properties are `let` — SecurityConfig is immutable after construction.
public struct SecurityConfig {
    public let enableJailbreakCheck: Bool
    public let enableSimulatorCheck: Bool
    public let enableTamperCheck: Bool
    public let enableCameraCheck: Bool
    public let enableNetworkCheck: Bool
    public let enableScreenCheck: Bool
    public let enableSensorCheck: Bool
    public let enableAttestation: Bool
    public let pinnedCertificateSHA256: [String]
    public let attestationNonce: Data?
    public let enableLiveness: Bool
    public let livenessModelPath: String?

    public init(
        enableJailbreakCheck: Bool = true,
        enableSimulatorCheck: Bool = true,
        enableTamperCheck: Bool = true,
        enableCameraCheck: Bool = true,
        enableNetworkCheck: Bool = true,
        enableScreenCheck: Bool = true,
        enableSensorCheck: Bool = true,
        enableAttestation: Bool = false,
        pinnedCertificateSHA256: [String] = [],
        attestationNonce: Data? = nil,
        enableLiveness: Bool = false,
        livenessModelPath: String? = nil
    ) {
        self.enableJailbreakCheck = enableJailbreakCheck
        self.enableSimulatorCheck = enableSimulatorCheck
        self.enableTamperCheck = enableTamperCheck
        self.enableCameraCheck = enableCameraCheck
        self.enableNetworkCheck = enableNetworkCheck
        self.enableScreenCheck = enableScreenCheck
        self.enableSensorCheck = enableSensorCheck
        self.enableAttestation = enableAttestation
        self.pinnedCertificateSHA256 = pinnedCertificateSHA256
        self.attestationNonce = attestationNonce
        self.enableLiveness = enableLiveness
        self.livenessModelPath = livenessModelPath
    }
}
