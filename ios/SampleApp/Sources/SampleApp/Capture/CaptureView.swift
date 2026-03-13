import SwiftUI
import Sentinel

struct CaptureView: View {
    @StateObject private var vm = CaptureViewModel()

    var body: some View {
        VStack(spacing: 24) {
            Text("startCaptureWindow() / stopCaptureWindow() demonstrate sensor-motion analysis during a face capture session.")
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
                .padding(.horizontal)

            Spacer()

            switch vm.state {
            case .idle:
                Button("Start Capture Window") { vm.start() }
                    .buttonStyle(.borderedProminent)

            case .capturing:
                VStack(spacing: 8) {
                    Text("Capturing…").font(.title3).foregroundStyle(.blue)
                    Text("\(vm.elapsedSeconds)s elapsed")
                        .font(.system(.largeTitle, design: .monospaced))
                    Text("Move the device to generate sensor data.")
                        .font(.caption).foregroundStyle(.secondary)
                }
                Button("Stop Capture Window") { vm.stop() }
                    .buttonStyle(.borderedProminent)
                    .tint(.red)
            }

            if let flags = vm.flags {
                Divider()
                VStack(alignment: .leading, spacing: 4) {
                    Text("Result:").font(.headline)
                    if flags.isEmpty {
                        Text("No flags detected").foregroundStyle(.green)
                    } else {
                        ForEach(Array(flags), id: \.self) { flag in
                            Text("• \(flag.rawValue)")
                                .font(.system(.body, design: .monospaced))
                        }
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal)
            }

            Spacer()
        }
        .navigationTitle("Capture Window")
        .padding()
    }
}
