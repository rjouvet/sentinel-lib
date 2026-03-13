import SwiftUI
import Sentinel

/// Root tab navigation. Each tab is a root destination; switching resets its state.
/// `lastReport` flows from Home (produced) to Report (displayed) and Policy (applied).
struct AppRouter: View {
    @State private var lastReport: SecurityReport?
    @State private var selectedTab: Tab = .home

    enum Tab: Int {
        case home, report, camera, capture, liveness, policy
    }

    var body: some View {
        TabView(selection: $selectedTab) {
            NavigationStack {
                HomeView(onReportReady: { report in
                    lastReport = report
                    selectedTab = .report
                })
            }
            .tabItem { Label("Home", systemImage: "house") }
            .tag(Tab.home)

            NavigationStack {
                ReportView(report: lastReport)
            }
            .tabItem { Label("Report", systemImage: "chart.bar.doc.horizontal") }
            .tag(Tab.report)

            NavigationStack { CameraView() }
                .tabItem { Label("Camera", systemImage: "video") }
                .tag(Tab.camera)

            NavigationStack { CaptureView() }
                .tabItem { Label("Capture", systemImage: "record.circle") }
                .tag(Tab.capture)

            NavigationStack { LivenessView() }
                .tabItem { Label("Liveness", systemImage: "face.smiling") }
                .tag(Tab.liveness)

            NavigationStack { PolicyView(lastReport: lastReport) }
                .tabItem { Label("Policy", systemImage: "shield.lefthalf.filled") }
                .tag(Tab.policy)
        }
    }
}
