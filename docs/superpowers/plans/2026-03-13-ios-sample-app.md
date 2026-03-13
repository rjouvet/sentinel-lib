# iOS Sample App Implementation Plan

> **For agentic workers:** REQUIRED: Use superpowers:subagent-driven-development (if subagents available) or superpowers:executing-plans to implement this plan. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a standalone SwiftUI iOS sample app that demonstrates every public API surface of the Sentinel security library.

**Architecture:** Flat MVVM — one `@MainActor ObservableObject` ViewModel per screen. Each ViewModel creates its own `SecurityEvaluator` with a screen-appropriate `SecurityConfig` (e.g. CaptureViewModel enables `enableSensorCheck`, LivenessViewModel enables `enableLiveness`). This intentionally deviates from the spec's "one instance in SampleApp" note: since each screen needs a *different* config, per-ViewModel construction is both cleaner and more illustrative. No shared singleton.

**Tech Stack:** Swift 5.9, SwiftUI, iOS 16+, XcodeGen (for reproducible Xcode project generation), local Sentinel Swift Package dependency

**Spec:** `docs/superpowers/specs/2026-03-13-sample-apps-design.md`

**Library source:** `ios/` (the `Sentinel` Swift Package at `ios/Package.swift`)

**Prerequisites:** Install XcodeGen: `brew install xcodegen`

---

## Chunk 1: Xcode Project Scaffold, App Entry, Theme

### Task 1: XcodeGen project scaffold

**Files:**
- Create: `ios/SampleApp/project.yml`
- Create: `ios/SampleApp/Sources/SampleApp/Info.plist`

XcodeGen generates a reproducible `SentinelSample.xcodeproj` from a YAML spec, avoiding manual Xcode project file management.

- [ ] **Step 1: Create `ios/SampleApp/project.yml`**

```yaml
name: SentinelSample
options:
  bundleIdPrefix: io.idnow.sentinel
  deploymentTarget:
    iOS: "16.0"
  xcodeVersion: "16.0"
  createIntermediateGroups: true

packages:
  Sentinel:
    path: ..   # ios/SampleApp/../ = ios/ which contains Package.swift

targets:
  SentinelSample:
    type: application
    platform: iOS
    deploymentTarget: "16.0"
    sources:
      - path: Sources/SampleApp
    settings:
      base:
        PRODUCT_BUNDLE_IDENTIFIER: io.idnow.sentinel.sample
        SWIFT_VERSION: "5.9"
        INFOPLIST_FILE: Sources/SampleApp/Info.plist
        DEVELOPMENT_TEAM: ""          # fill in if signing needed for device
        CODE_SIGN_IDENTITY: ""
        CODE_SIGNING_REQUIRED: "NO"
    dependencies:
      - package: Sentinel
        product: Sentinel
```

- [ ] **Step 2: Create `ios/SampleApp/Sources/SampleApp/Info.plist`**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
    <key>CFBundleDisplayName</key>
    <string>Sentinel Sample</string>
    <key>UILaunchScreen</key>
    <dict/>
    <key>NSCameraUsageDescription</key>
    <string>Camera list is used to demonstrate evaluateCamera() API</string>
</dict>
</plist>
```

- [ ] **Step 3: Generate the Xcode project**

```bash
cd ios/SampleApp
xcodegen generate
```

Expected output:
```
⚙️  Loading project.yml
🔦  Resolving packages: Sentinel
✅  Generated: SentinelSample.xcodeproj
```

Verify the project opened cleanly:
```bash
xcodebuild -project SentinelSample.xcodeproj -scheme SentinelSample -destination 'platform=iOS Simulator,name=iPhone 16,OS=latest' build 2>&1 | tail -5
```

Expected: `BUILD SUCCEEDED` (with empty source folder, or "no sources" warning — that is OK at this stage)

- [ ] **Step 4: Commit**

```bash
git add ios/SampleApp/project.yml ios/SampleApp/Sources/ ios/SampleApp/SentinelSample.xcodeproj/
git commit -m "build(ios-sample): XcodeGen scaffold with local Sentinel dependency"
```

---

### Task 2: App entry point and navigation shell

**Files:**
- Create: `ios/SampleApp/Sources/SampleApp/App/SentinelSampleApp.swift`
- Create: `ios/SampleApp/Sources/SampleApp/App/AppRouter.swift`

- [ ] **Step 1: Create `SentinelSampleApp.swift`**

```swift
import SwiftUI
import Sentinel

@main
struct SentinelSampleApp: App {
    var body: some Scene {
        WindowGroup {
            AppRouter()
        }
    }
}
```

- [ ] **Step 2: Create `AppRouter.swift`**

The router owns a shared `lastReport` binding passed to Policy and pre-navigated to Report after a Home evaluation.

```swift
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
```

- [ ] **Step 3: Create stub views so the project compiles**

Create one file per screen with a bare `Text` stub:

`ios/SampleApp/Sources/SampleApp/Home/HomeView.swift`:
```swift
import SwiftUI
import Sentinel
struct HomeView: View {
    var onReportReady: (SecurityReport) -> Void = { _ in }
    var body: some View { Text("Home") }
}
```

`ios/SampleApp/Sources/SampleApp/Report/ReportView.swift`:
```swift
import SwiftUI
import Sentinel
struct ReportView: View {
    var report: SecurityReport?
    var body: some View { Text("Report") }
}
```

`ios/SampleApp/Sources/SampleApp/Camera/CameraView.swift`:
```swift
import SwiftUI
struct CameraView: View { var body: some View { Text("Camera") } }
```

`ios/SampleApp/Sources/SampleApp/Capture/CaptureView.swift`:
```swift
import SwiftUI
struct CaptureView: View { var body: some View { Text("Capture") } }
```

`ios/SampleApp/Sources/SampleApp/Liveness/LivenessView.swift`:
```swift
import SwiftUI
struct LivenessView: View { var body: some View { Text("Liveness") } }
```

`ios/SampleApp/Sources/SampleApp/Policy/PolicyView.swift`:
```swift
import SwiftUI
import Sentinel
struct PolicyView: View {
    var lastReport: SecurityReport?
    var body: some View { Text("Policy") }
}
```

- [ ] **Step 4: Build to verify stubs compile**

```bash
xcodebuild -project SentinelSample.xcodeproj -scheme SentinelSample \
  -destination 'platform=iOS Simulator,name=iPhone 16,OS=latest' build \
  2>&1 | tail -5
```

Expected: `BUILD SUCCEEDED`

- [ ] **Step 5: Commit**

```bash
git add ios/SampleApp/Sources/
git commit -m "feat(ios-sample): app entry point, TabView navigation, screen stubs"
```

---

### Task 3: Theme helper

**Files:**
- Create: `ios/SampleApp/Sources/SampleApp/Shared/RiskLevel+Color.swift`

- [ ] **Step 1: Create `RiskLevel+Color.swift`**

```swift
import SwiftUI
import Sentinel

extension RiskLevel {
    /// Semantic display color for risk level badges.
    var color: Color {
        switch self {
        case .low:      return Color(.systemGreen)
        case .medium:   return Color(.systemOrange)
        case .high:     return Color(.systemRed)
        case .critical: return Color(red: 0.72, green: 0.0, blue: 0.0)
        }
    }
}

extension SecurityFlag {
    /// One-line plain-English description shown in the Report screen.
    var description: String {
        switch self {
        case .deviceJailbroken:              return "Device jailbreak detected"
        case .deviceSimulator:               return "Running in an iOS Simulator"
        case .appTampered:                   return "Code signature invalid — binary tampered"
        case .fridaDetected:                 return "Frida instrumentation framework active"
        case .substrateDetected:             return "Cydia Substrate / libhooker detected"
        case .debuggerAttached:              return "Debugger attached to process"
        case .virtualCamera:                 return "Virtual/software camera detected"
        case .cameraMetadataSuspicious:      return "Frame timestamp anomaly in camera feed"
        case .proxyDetected:                 return "HTTP proxy configured on device"
        case .vpnActive:                     return "VPN connection active"
        case .userCaInstalled:               return "User-installed certificate authority present"
        case .screenCaptured:                return "Screen recording or cast active"
        case .overlayDetected:               return "Screen overlay detected"
        case .accessibilityActive:           return "Accessibility service with screen access enabled"
        case .sensorHardwareMissing:         return "Gyroscope or accelerometer absent"
        case .sensorStaticValues:            return "Sensor reports constant values (emulated)"
        case .deviceStationaryDuringCapture: return "Device did not move during face capture"
        case .xposedDetected:                return "Xposed framework detected"
        case .videoInjectionSuspected:       return "Face movement with stationary device — injection suspected"
        case .deviceIntegrityFailed:         return "App Attest: device integrity not met"
        case .livenessCheckFailed:           return "Passive liveness score below threshold"
        @unknown default:                    return rawValue.replacingOccurrences(of: "_", with: " ").lowercased()
        }
    }
}
```

Note: `SecurityFlag` on iOS uses camelCase enum cases (e.g. `.deviceJailbroken`), not ALL_CAPS. Verify the full case list against `ios/Sentinel/Sources/Swift/SecurityFlag.swift` — add any cases that are missing from the switch above.

- [ ] **Step 2: Build to verify it compiles**

```bash
xcodebuild -project SentinelSample.xcodeproj -scheme SentinelSample \
  -destination 'platform=iOS Simulator,name=iPhone 16,OS=latest' build \
  2>&1 | grep -E "error:|BUILD"
```

Expected: `BUILD SUCCEEDED` (no errors)

- [ ] **Step 3: Commit**

```bash
git add ios/SampleApp/Sources/SampleApp/Shared/
git commit -m "feat(ios-sample): RiskLevel+Color theme + SecurityFlag descriptions"
```

---

## Chunk 2: Home, Report, Camera Screens

### Task 4: Home screen

**Files:**
- Create: `ios/SampleApp/Sources/SampleApp/Home/HomeViewModel.swift`
- Modify: `ios/SampleApp/Sources/SampleApp/Home/HomeView.swift`

- [ ] **Step 1: Create `HomeViewModel.swift`**

```swift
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
```

- [ ] **Step 2: Replace `HomeView.swift` stub**

```swift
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
```

- [ ] **Step 3: Build to verify**

```bash
xcodebuild -project SentinelSample.xcodeproj -scheme SentinelSample \
  -destination 'platform=iOS Simulator,name=iPhone 16,OS=latest' build \
  2>&1 | grep -E "error:|BUILD"
```

Expected: `BUILD SUCCEEDED`

- [ ] **Step 4: Commit**

```bash
git add ios/SampleApp/Sources/SampleApp/Home/
git commit -m "feat(ios-sample): Home screen — config toggles + run evaluation"
```

---

### Task 5: Report screen

**Files:**
- Modify: `ios/SampleApp/Sources/SampleApp/Report/ReportView.swift`

No ViewModel needed — `SecurityReport` is passed directly as a parameter from `AppRouter`.

- [ ] **Step 1: Replace `ReportView.swift` stub**

```swift
import SwiftUI
import Sentinel

struct ReportView: View {
    let report: SecurityReport?

    var body: some View {
        Group {
            if let report {
                reportContent(report)
            } else {
                ContentUnavailableView(
                    "No Evaluation Yet",
                    systemImage: "chart.bar.doc.horizontal",
                    description: Text("Go to Home and tap Run Evaluation.")
                )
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
                        Text(report.level.rawValue.uppercased())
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
```

Note: `SecurityFlag` must conform to `Hashable` (it does — it's an enum) and have a `rawValue` (String). Verify `SecurityFlag.swift` uses `enum SecurityFlag: String` or adjust the `rawValue` usage accordingly. If it does not have `rawValue`, use `"\(flag)"` instead.

- [ ] **Step 2: Build to verify**

```bash
xcodebuild -project SentinelSample.xcodeproj -scheme SentinelSample \
  -destination 'platform=iOS Simulator,name=iPhone 16,OS=latest' build \
  2>&1 | grep -E "error:|BUILD"
```

Expected: `BUILD SUCCEEDED`

- [ ] **Step 3: Commit**

```bash
git add ios/SampleApp/Sources/SampleApp/Report/
git commit -m "feat(ios-sample): Report screen — risk badge, score, flag list"
```

---

### Task 6: Camera screen

**Files:**
- Create: `ios/SampleApp/Sources/SampleApp/Camera/CameraViewModel.swift`
- Modify: `ios/SampleApp/Sources/SampleApp/Camera/CameraView.swift`

- [ ] **Step 1: Create `CameraViewModel.swift`**

```swift
import AVFoundation
import Sentinel

@MainActor
final class CameraViewModel: ObservableObject {

    @Published var devices: [AVCaptureDevice] = []
    @Published var results: [String: Set<SecurityFlag>] = [:]
    @Published var evaluating: String? = nil  // uniqueID of device being evaluated

    private let evaluator = SecurityEvaluator(config: SecurityConfig(enableCameraCheck: true))

    init() {
        loadDevices()
    }

    private func loadDevices() {
        let session = AVCaptureDevice.DiscoverySession(
            deviceTypes: [.builtInWideAngleCamera, .builtInUltraWideCamera, .builtInTelephotoCamera],
            mediaType: .video,
            position: .unspecified
        )
        devices = session.devices
    }

    func evaluate(device: AVCaptureDevice) {
        evaluating = device.uniqueID
        let flags = evaluator.evaluateCamera(device)
        results[device.uniqueID] = flags
        evaluating = nil
    }
}
```

- [ ] **Step 2: Replace `CameraView.swift` stub**

```swift
import SwiftUI
import AVFoundation
import Sentinel

struct CameraView: View {
    @StateObject private var vm = CameraViewModel()

    var body: some View {
        Group {
            if vm.devices.isEmpty {
                ContentUnavailableView("No Cameras Found", systemImage: "video.slash")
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
```

- [ ] **Step 3: Build to verify**

```bash
xcodebuild -project SentinelSample.xcodeproj -scheme SentinelSample \
  -destination 'platform=iOS Simulator,name=iPhone 16,OS=latest' build \
  2>&1 | grep -E "error:|BUILD"
```

Expected: `BUILD SUCCEEDED`

- [ ] **Step 4: Commit**

```bash
git add ios/SampleApp/Sources/SampleApp/Camera/
git commit -m "feat(ios-sample): Camera screen — evaluateCamera() per AVCaptureDevice"
```

---

## Chunk 3: Capture, Liveness, Policy Screens

### Task 7: Capture window screen

**Files:**
- Create: `ios/SampleApp/Sources/SampleApp/Capture/CaptureViewModel.swift`
- Modify: `ios/SampleApp/Sources/SampleApp/Capture/CaptureView.swift`

- [ ] **Step 1: Create `CaptureViewModel.swift`**

```swift
import Foundation
import Sentinel

@MainActor
final class CaptureViewModel: ObservableObject {

    enum CaptureState { case idle, capturing }

    @Published var state: CaptureState = .idle
    @Published var elapsedSeconds = 0
    @Published var flags: Set<SecurityFlag>?

    private let evaluator = SecurityEvaluator(config: SecurityConfig(enableSensorCheck: true))
    private var timerTask: Task<Void, Never>?

    func start() {
        flags = nil
        elapsedSeconds = 0
        state = .capturing
        evaluator.startCaptureWindow()
        timerTask = Task {
            while !Task.isCancelled {
                try? await Task.sleep(nanoseconds: 1_000_000_000)
                elapsedSeconds += 1
            }
        }
    }

    func stop() {
        timerTask?.cancel()
        timerTask = nil
        flags = evaluator.stopCaptureWindow()
        state = .idle
    }
}
```

- [ ] **Step 2: Replace `CaptureView.swift` stub**

```swift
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
```

- [ ] **Step 3: Build to verify**

```bash
xcodebuild -project SentinelSample.xcodeproj -scheme SentinelSample \
  -destination 'platform=iOS Simulator,name=iPhone 16,OS=latest' build \
  2>&1 | grep -E "error:|BUILD"
```

Expected: `BUILD SUCCEEDED`

- [ ] **Step 4: Commit**

```bash
git add ios/SampleApp/Sources/SampleApp/Capture/
git commit -m "feat(ios-sample): Capture screen — startCaptureWindow/stopCaptureWindow"
```

---

### Task 8: Liveness screen

**Files:**
- Create: `ios/SampleApp/Sources/SampleApp/Liveness/LivenessViewModel.swift`
- Modify: `ios/SampleApp/Sources/SampleApp/Liveness/LivenessView.swift`

- [ ] **Step 1: Create `LivenessViewModel.swift`**

```swift
import CoreVideo
import CoreMedia
import Sentinel

@MainActor
final class LivenessViewModel: ObservableObject {

    @Published var passiveFlags: Set<SecurityFlag>?
    @Published var challengeResult: ChallengeResult?
    @Published var isRunning = false

    private let evaluator = SecurityEvaluator(config: SecurityConfig(enableLiveness: true))

    /// Calls evaluateLiveness() with a blank 1×1 CVPixelBuffer.
    /// With no model path set, the library returns empty set (no LIVENESS_CHECK_FAILED).
    /// A real integration passes an actual camera frame with a CoreML model loaded.
    func simulatePassiveFrame() {
        Task {
            isRunning = true
            defer { isRunning = false }

            var pixelBuffer: CVPixelBuffer?
            CVPixelBufferCreate(
                kCFAllocatorDefault, 1, 1,
                kCVPixelFormatType_32BGRA,
                nil, &pixelBuffer
            )
            guard let buffer = pixelBuffer else { return }
            passiveFlags = await evaluator.evaluateLiveness(buffer)
        }
    }

    /// Calls startLivenessChallenge() with an immediately-finishing AsyncStream.
    /// The empty stream causes the challenge to time out — demonstrating the timeout result.
    /// A real integration provides a live CMSampleBuffer stream from the camera.
    func startActiveChallenge() {
        Task {
            isRunning = true
            defer { isRunning = false }

            let emptyStream = AsyncStream<CMSampleBuffer> { $0.finish() }
            challengeResult = await evaluator.startLivenessChallenge(frameStream: emptyStream)
        }
    }
}
```

- [ ] **Step 2: Replace `LivenessView.swift` stub**

```swift
import SwiftUI
import Sentinel

struct LivenessView: View {
    @StateObject private var vm = LivenessViewModel()

    var body: some View {
        List {
            Section {
                Text("Calls evaluateLiveness() with a blank 1×1 frame. A real integration passes an actual camera frame with a CoreML model path set in SecurityConfig.")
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
```

- [ ] **Step 3: Build to verify**

```bash
xcodebuild -project SentinelSample.xcodeproj -scheme SentinelSample \
  -destination 'platform=iOS Simulator,name=iPhone 16,OS=latest' build \
  2>&1 | grep -E "error:|BUILD"
```

Expected: `BUILD SUCCEEDED`

- [ ] **Step 4: Commit**

```bash
git add ios/SampleApp/Sources/SampleApp/Liveness/
git commit -m "feat(ios-sample): Liveness screen — passive frame + active challenge"
```

---

### Task 9: Policy screen

**Files:**
- Create: `ios/SampleApp/Sources/SampleApp/Policy/PolicyViewModel.swift`
- Modify: `ios/SampleApp/Sources/SampleApp/Policy/PolicyView.swift`

- [ ] **Step 1: Create `PolicyViewModel.swift`**

```swift
import Foundation
import Sentinel

@MainActor
final class PolicyViewModel: ObservableObject {

    @Published var blockLevel: RiskLevel = .high
    @Published var ignoredFlags: Set<SecurityFlag> = []
    @Published var customWeights: [SecurityFlag: Int] = [:]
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
        .bootloaderUnlocked:            25,
        .sensorStaticValues:            25,
        .developmentBuild:              15,
        .deviceStationaryDuringCapture: 15,
        .proxyDetected:                 15,
        .overlayDetected:               15,
        .usbDebuggingEnabled:           10,
        .vpnActive:                     10,
        .accessibilityActive:           10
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
```

- [ ] **Step 2: Replace `PolicyView.swift` stub**

```swift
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
```

Note: `RiskLevel.allCases` requires `RiskLevel: CaseIterable`. Verify in `ios/Sentinel/Sources/Swift/RiskLevel.swift`. If not conforming, replace with an explicit array `[.low, .medium, .high, .critical]`. Same for `SecurityFlag.allCases`.

- [ ] **Step 3: Full build verification**

```bash
xcodebuild -project SentinelSample.xcodeproj -scheme SentinelSample \
  -destination 'platform=iOS Simulator,name=iPhone 16,OS=latest' build \
  2>&1 | grep -E "error:|BUILD"
```

Expected: `BUILD SUCCEEDED`

- [ ] **Step 4: Commit**

```bash
git add ios/SampleApp/Sources/SampleApp/Policy/
git commit -m "feat(ios-sample): Policy screen — blockLevel, ignoredFlags, apply to report"
```

---

### Task 10: Final build and run verification

- [ ] **Step 1: Full build**

```bash
cd ios/SampleApp
xcodebuild -project SentinelSample.xcodeproj -scheme SentinelSample \
  -destination 'platform=iOS Simulator,name=iPhone 16,OS=latest' build \
  2>&1 | tail -3
```

Expected: `BUILD SUCCEEDED`

- [ ] **Step 2: Regenerate project if source files were added**

If any new `.swift` files were added after the initial `xcodegen generate`, re-run:
```bash
xcodegen generate
```

XcodeGen uses the `sources: - path: Sources/SampleApp` glob which auto-includes all `.swift` files under that directory. No manual file registration needed.

- [ ] **Step 3: Final commit**

```bash
git commit --allow-empty -m "feat(ios-sample): complete iOS sample app"
```
