import SwiftUI
import AVFoundation
import Sentinel

struct CameraView: View {
    @StateObject private var vm = CameraViewModel()

    var body: some View {
        Group {
            if vm.devices.isEmpty {
                VStack(spacing: 16) {
                    Image(systemName: "video.slash")
                        .font(.system(size: 48))
                        .foregroundStyle(.secondary)
                    Text("No Cameras Found")
                        .font(.title3).bold()
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            } else {
                List(vm.devices, id: \.uniqueID) { device in
                    DeviceRow(device: device, vm: vm)
                }
            }
        }
        .navigationTitle("Camera Evaluation")
    }
}

private struct DeviceRow: View {
    let device: AVCaptureDevice
    @ObservedObject var vm: CameraViewModel

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                VStack(alignment: .leading) {
                    Text(device.localizedName)
                        .font(.subheadline)
                    Text(device.uniqueID)
                        .font(.system(.caption, design: .monospaced))
                        .foregroundStyle(.secondary)
                }
                Spacer()
                Button("Evaluate") { vm.evaluate(device: device) }
                    .buttonStyle(.bordered)
                    .disabled(vm.evaluating != nil)
            }

            if vm.evaluating == device.uniqueID {
                ProgressView()
            } else if let flags = vm.results[device.uniqueID] {
                if flags.isEmpty {
                    Text("No flags").foregroundStyle(.green).font(.caption)
                } else {
                    ForEach(Array(flags), id: \.self) { flag in
                        Text("• \(flag.rawValue)")
                            .font(.system(.caption, design: .monospaced))
                    }
                }
            }
        }
        .padding(.vertical, 4)
    }
}
