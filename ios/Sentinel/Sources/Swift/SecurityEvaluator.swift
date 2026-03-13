import AVFoundation
import Foundation

public final class SecurityEvaluator: SecurityEvaluating {
    private let config: SecurityConfig
    private let policy: SecurityPolicy

    public init(
        config: SecurityConfig = SecurityConfig(),
        policy: SecurityPolicy = SecurityPolicy()
    ) {
        self.config = config
        self.policy = policy
        // Prevent debugger attachment after evaluator is instantiated
        #if !DEBUG
        // PT_DENY_ATTACH prevents debugger attachment after this point.
        // Only active in release builds — development builds skip this to allow debugging.
        sec_deny_attach()
        #endif
    }

    public func evaluate() async -> SecurityReport {
        let modules: [any SecurityModule] = buildModuleList()
        let aggregator = SignalAggregator(modules: modules)
        let rawFlags = await aggregator.aggregate()
        return PolicyEvaluator.evaluate(rawFlags: rawFlags, policy: policy)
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

    /// Builds the list of enabled security modules for this evaluation.
    /// Each module implementation checks `SecurityConfig` via its `isEnabled` property.
    /// Modules are added story by story (S-007 onwards).
    private func buildModuleList() -> [any SecurityModule] {
        return [
            DeviceIntegrityModule(config: config)
            // Additional modules registered story by story
        ]
    }
}
