import Foundation

/// Passive liveness detection module.
/// Requires SecurityConfig.enableLiveness = true and a non-null livenessModelPath.
/// check() always returns empty — actual evaluation is via SecurityEvaluator.evaluateLiveness(_:).
internal struct LivenessModule: SecurityModule {
    let moduleId = "liveness"
    let config: SecurityConfig
    var isEnabled: Bool { config.enableLiveness }

    func check() async -> Set<SecurityFlag> {
        // No frame available via generic evaluate() path
        return []
    }
}
