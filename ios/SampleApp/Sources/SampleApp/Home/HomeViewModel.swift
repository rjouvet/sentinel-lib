import Foundation
import Sentinel

@MainActor
final class HomeViewModel: ObservableObject {

    // Config toggles mirroring SecurityConfig fields
    @Published var enableJailbreakCheck = true
    @Published var enableSimulatorCheck = true
    @Published var enableTamperCheck = true
    @Published var enableCameraCheck = true
    @Published var enableNetworkCheck = true
    @Published var enableScreenCheck = true
    @Published var enableSensorCheck = true
    @Published var enableAttestation = false
    @Published var enableLiveness = false

    @Published var isLoading = false
    @Published var error: String?

    func runEvaluation() async -> SecurityReport? {
        isLoading = true
        error = nil
        defer { isLoading = false }

        let config = SecurityConfig(
            enableJailbreakCheck: enableJailbreakCheck,
            enableSimulatorCheck: enableSimulatorCheck,
            enableTamperCheck: enableTamperCheck,
            enableCameraCheck: enableCameraCheck,
            enableNetworkCheck: enableNetworkCheck,
            enableScreenCheck: enableScreenCheck,
            enableSensorCheck: enableSensorCheck,
            enableAttestation: enableAttestation,
            enableLiveness: enableLiveness
        )
        let evaluator = SecurityEvaluator(config: config)
        return await evaluator.evaluate()
    }
}
