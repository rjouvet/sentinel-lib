import SwiftUI
import Sentinel

struct LivenessView: View {
    @StateObject private var vm = LivenessViewModel()

    var body: some View {
        List {
            Section {
                Text("Calls evaluateLiveness() with a blank 1x1 frame. A real integration passes an actual camera frame with a CoreML model path set in SecurityConfig.")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                Button(action: vm.simulatePassiveFrame) {
                    if vm.isRunning {
                        ProgressView().frame(maxWidth: .infinity)
                    } else {
                        Text("Simulate Frame").frame(maxWidth: .infinity)
                    }
                }
                .buttonStyle(.borderedProminent)
                .disabled(vm.isRunning)

                if let flags = vm.passiveFlags {
                    if flags.isEmpty {
                        Text("Result: empty (no model path configured)")
                            .font(.system(.caption, design: .monospaced))
                            .foregroundStyle(.green)
                    } else {
                        ForEach(Array(flags), id: \.self) { flag in
                            Text("• \(flag.rawValue)")
                                .font(.system(.caption, design: .monospaced))
                        }
                    }
                }
            } header: { Text("Passive Liveness") }

            Section {
                Text("Calls startLivenessChallenge() with an empty AsyncStream — times out. A real integration provides a live CMSampleBuffer camera stream.")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                Button(action: vm.startActiveChallenge) {
                    if vm.isRunning {
                        ProgressView().frame(maxWidth: .infinity)
                    } else {
                        Text("Start Challenge").frame(maxWidth: .infinity)
                    }
                }
                .buttonStyle(.borderedProminent)
                .disabled(vm.isRunning)

                if let result = vm.challengeResult {
                    Text(challengeText(result))
                        .font(.system(.body, design: .monospaced))
                }
            } header: { Text("Active Liveness Challenge") }
        }
        .navigationTitle("Liveness")
    }

    private func challengeText(_ result: ChallengeResult) -> String {
        switch result {
        case .success(let type): return "Success: \(type)"
        case .failure(let flag): return "Failure: \(flag)"
        case .timeout:           return "Timeout (expected with empty stream)"
        }
    }
}
