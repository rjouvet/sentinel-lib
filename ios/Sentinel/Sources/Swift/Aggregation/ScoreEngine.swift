import Foundation

internal enum ScoreEngine {

    /// Default flag weights per architecture §6.3.
    /// Temporary location — will move to native layer per ADR-007.
    static let defaultWeights: [SecurityFlag: Int] = [
        .deviceJailbroken: 40,
        .appTampered: 40,
        .fridaDetected: 35,
        .livenessCheckFailed: 35,
        .xposedDetected: 30,
        .substrateDetected: 30,
        .debuggerAttached: 30,
        .virtualCamera: 30,
        .videoInjectionSuspected: 30,
        .deviceIntegrityFailed: 40,
        .userCaInstalled: 20,
        .sensorHardwareMissing: 20,
        .cameraMetadataSuspicious: 20,
        .screenCaptured: 20,
        .deviceSimulator: 25,
        .bootloaderUnlocked: 25,
        .sensorStaticValues: 25,
        .developmentBuild: 15,
        .deviceStationaryDuringCapture: 15,
        .proxyDetected: 15,
        .overlayDetected: 15,
        .usbDebuggingEnabled: 10,
        .vpnActive: 10,
        .accessibilityActive: 10
    ]

    private static let criticalOverrideFlags: Set<SecurityFlag> = [.appTampered]
    private static let highOverrideFlags: Set<SecurityFlag> = [.fridaDetected, .deviceIntegrityFailed]

    static func compute(
        activeFlags: Set<SecurityFlag>,
        policy: SecurityPolicy
    ) -> (score: Int, level: RiskLevel) {
        var effectiveWeights = defaultWeights
        policy.customWeights.forEach { effectiveWeights[$0.key] = $0.value }

        let score = min(activeFlags.reduce(0) { $0 + (effectiveWeights[$1] ?? 0) }, 100)
        let level = levelFromScore(score, activeFlags: activeFlags)
        return (score, level)
    }

    private static func levelFromScore(_ score: Int, activeFlags: Set<SecurityFlag>) -> RiskLevel {
        // Critical override
        if !criticalOverrideFlags.isDisjoint(with: activeFlags) { return .critical }

        let base: RiskLevel
        switch score {
        case 55...: base = .critical
        case 30...: base = .high
        case 15...: base = .medium
        default:    base = .low
        }

        // HIGH overrides
        if base < .high && !highOverrideFlags.isDisjoint(with: activeFlags) {
            return .high
        }
        if base < .high && activeFlags.contains(.virtualCamera) && activeFlags.count > 1 {
            return .high
        }

        return base
    }
}
