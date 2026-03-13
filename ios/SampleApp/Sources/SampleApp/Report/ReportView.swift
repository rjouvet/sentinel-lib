import SwiftUI
import Sentinel

struct ReportView: View {
    let report: SecurityReport?

    var body: some View {
        Group {
            if let report {
                reportContent(report)
            } else {
                VStack(spacing: 16) {
                    Image(systemName: "chart.bar.doc.horizontal")
                        .font(.system(size: 48))
                        .foregroundStyle(.secondary)
                    Text("No Evaluation Yet")
                        .font(.title3).bold()
                    Text("Go to Home and tap Run Evaluation.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
        .navigationTitle("Report")
    }

    @ViewBuilder
    private func reportContent(_ report: SecurityReport) -> some View {
        List {
            // Risk level badge
            Section {
                HStack {
                    VStack(alignment: .leading) {
                        Text("Risk Level")
                            .font(.caption).foregroundStyle(.secondary)
                        Text("\(report.level)".uppercased())
                            .font(.title2).bold()
                            .foregroundStyle(report.level.color)
                    }
                    Spacer()
                    Text("\(report.score) / 100")
                        .font(.system(.body, design: .monospaced))
                        .foregroundStyle(.secondary)
                }
            }

            // Attestation token
            if let tokenData = report.attestationToken {
                Section("Attestation Token") {
                    let b64 = tokenData.base64EncodedString()
                    Text(b64.prefix(40) + (b64.count > 40 ? "…" : ""))
                        .font(.system(.caption, design: .monospaced))
                        .foregroundStyle(.secondary)
                }
            }

            // Flags
            Section(report.flags.isEmpty ? "No flags detected" : "\(report.flags.count) flag(s) detected") {
                ForEach(Array(report.flags), id: \.self) { flag in
                    VStack(alignment: .leading, spacing: 2) {
                        Text(flag.rawValue)
                            .font(.system(.subheadline, design: .monospaced))
                        Text(flag.description)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                }
            }
        }
    }
}
