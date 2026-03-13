import SwiftUI
import Sentinel

struct PolicyView: View {
    let lastReport: SecurityReport?
    @StateObject private var vm = PolicyViewModel()

    var body: some View {
        List {
            Section("Block Level") {
                // RiskLevel is not CaseIterable — enumerate explicitly
                Picker("Block Level", selection: $vm.blockLevel) {
                    ForEach([RiskLevel.low, .medium, .high, .critical], id: \.self) { level in
                        Text("\(level)".capitalized).tag(level)
                    }
                }
                .pickerStyle(.segmented)
            }

            Section("Ignored Flags") {
                ForEach(SecurityFlag.allCases, id: \.self) { flag in
                    Toggle(isOn: Binding(
                        get: { vm.ignoredFlags.contains(flag) },
                        set: { on in
                            if on { vm.ignoredFlags.insert(flag) }
                            else  { vm.ignoredFlags.remove(flag) }
                        }
                    )) {
                        Text(flag.rawValue)
                            .font(.system(.subheadline, design: .monospaced))
                    }
                }
            }

            Section("Custom Weights") {
                ForEach(SecurityFlag.allCases, id: \.self) { flag in
                    HStack {
                        Text(flag.rawValue)
                            .font(.system(.subheadline, design: .monospaced))
                        Spacer()
                        Stepper(
                            value: Binding(
                                get: { vm.customWeights[flag, default: PolicyViewModel.defaultWeights[flag] ?? 10] },
                                set: { vm.customWeights[flag] = $0 }
                            ),
                            in: 0...40
                        ) {
                            Text("\(vm.customWeights[flag, default: PolicyViewModel.defaultWeights[flag] ?? 10])")
                                .font(.system(.body, design: .monospaced))
                                .frame(minWidth: 30, alignment: .trailing)
                        }
                    }
                }
            }

            Section {
                if let report = lastReport {
                    Button("Apply to Last Report") { vm.apply(to: report) }
                        .frame(maxWidth: .infinity)
                        .buttonStyle(.borderedProminent)
                } else {
                    Text("Run an evaluation first (Home tab).")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }

                if let isBlocked = vm.isBlocked {
                    HStack {
                        Image(systemName: isBlocked ? "xmark.shield.fill" : "checkmark.shield.fill")
                            .foregroundStyle(isBlocked ? .red : .green)
                        Text(isBlocked ? "BLOCKED" : "ALLOWED")
                            .font(.title3).bold()
                            .foregroundStyle(isBlocked ? .red : .green)
                    }
                }
            } header: { Text("Apply Policy") }
        }
        .navigationTitle("Policy")
    }
}
