import SwiftUI
import Sentinel

struct HomeView: View {
    var onReportReady: (SecurityReport) -> Void
    @StateObject private var vm = HomeViewModel()

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 12) {
                Text("Security Config")
                    .font(.title2).bold()
                Text("Toggle which checks to run, then tap Run Evaluation.")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)

                Divider()

                Group {
                    Toggle("Root / Jailbreak check",   isOn: $vm.enableJailbreakCheck)
                    Toggle("Simulator check",           isOn: $vm.enableSimulatorCheck)
                    Toggle("Tamper / Signature check",  isOn: $vm.enableTamperCheck)
                    Toggle("Camera integrity check",    isOn: $vm.enableCameraCheck)
                    Toggle("Network integrity check",   isOn: $vm.enableNetworkCheck)
                    Toggle("Screen capture check",      isOn: $vm.enableScreenCheck)
                    Toggle("Sensor integrity check",    isOn: $vm.enableSensorCheck)
                    Toggle("Platform attestation (opt-in)", isOn: $vm.enableAttestation)
                    Toggle("Liveness (opt-in)",         isOn: $vm.enableLiveness)
                }

                if let err = vm.error {
                    Text(err).foregroundStyle(.red).font(.caption)
                }

                Button(action: {
                    Task {
                        if let report = await vm.runEvaluation() {
                            onReportReady(report)
                        }
                    }
                }) {
                    if vm.isLoading {
                        ProgressView().frame(maxWidth: .infinity)
                    } else {
                        Text("Run Evaluation").frame(maxWidth: .infinity)
                    }
                }
                .buttonStyle(.borderedProminent)
                .disabled(vm.isLoading)
            }
            .padding()
        }
        .navigationTitle("Home")
    }
}
