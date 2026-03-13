import Foundation
import Sentinel

@MainActor
final class PolicyViewModel: ObservableObject {

    @Published var blockLevel: RiskLevel = .high
    @Published var ignoredFlags: Set<SecurityFlag> = []
    @Published var customWeights: [SecurityFlag: Int] = PolicyViewModel.defaultWeights
    @Published var isBlocked: Bool?

    /// Hardcoded defaults matching ScoreEngine (ScoreEngine is internal — not importable)
    static let defaultWeights: [SecurityFlag: Int] = [
        .deviceJailbroken:              40,
        .appTampered:                   40,
        .fridaDetected:                 35,
        .livenessCheckFailed:           35,
        .substrateDetected:             30,
        .debuggerAttached:              30,
        .virtualCamera:                 30,
        .videoInjectionSuspected:       30,
        .deviceIntegrityFailed:         40,
        .userCaInstalled:               20,
        .sensorHardwareMissing:         20,
        .cameraMetadataSuspicious:      20,
        .screenCaptured:                20,
        .deviceSimulator:               25,
        .sensorStaticValues:            25,
        .deviceStationaryDuringCapture: 15,
        .proxyDetected:                 15,
        .overlayDetected:               15,
        .vpnActive:                     10,
        .accessibilityActive:           10,
        .xposedDetected:                30,
        .developmentBuild:              15,
        .usbDebuggingEnabled:           10,
        .bootloaderUnlocked:            25
    ]

    func apply(to report: SecurityReport) {
        let policy = SecurityPolicy(
            blockLevel: blockLevel,
            ignoredFlags: ignoredFlags,
            customWeights: customWeights
        )
        isBlocked = report.isBlocked(by: policy)
    }
}
