# Sample Apps Design — Sentinel Security Library

**Date**: 2026-03-13
**Status**: Approved
**Scope**: Android (Jetpack Compose) and iOS (SwiftUI) sample applications for the Sentinel security library

---

## 1. Purpose

Two standalone sample applications — one per platform — that serve dual purpose:

1. **Developer reference**: minimal, well-commented code showing how to integrate Sentinel correctly, readable in under 10 minutes
2. **Internal demo/test tool**: rich enough to demonstrate all library capabilities to QA teams and B2B clients

---

## 2. Architecture

**Pattern**: Flat MVVM. One ViewModel per screen. No use case layer — the library itself is the domain. `SecurityEvaluator` is passed to each ViewModel at construction time (constructor injection on both platforms). No DI framework.

**Rationale**: The library already encapsulates domain logic cleanly. Adding a use case layer would introduce fictional abstractions and obscure how the library is actually used. Flat MVVM keeps the integration path obvious and readable.

**iOS injection note**: `SecurityEvaluator` is a `final class`. It is instantiated once in `SampleApp.swift` and passed to each ViewModel constructor directly — not via `@EnvironmentObject`. ViewModels are not in the SwiftUI view hierarchy and do not receive environment objects automatically; constructor injection avoids this ambiguity.

---

## 3. Project Structure

### 3.1 Android (`android/sample-app/`)

Standalone Gradle project. References `security-lib` via Gradle composite build (`includeBuild`).

```
sample-app/
├── settings.gradle.kts          # includeBuild("../security-lib"), include(":app")
├── build.gradle.kts             # root build config
└── app/
    ├── build.gradle.kts         # depends on security-lib, Compose, Material3
    └── src/main/
        └── io/idnow/sentinel/sample/
            ├── MainActivity.kt          # single Activity, NavHost host
            ├── navigation/
            │   └── AppNavGraph.kt       # NavHost + bottom nav destinations
            ├── ui/
            │   ├── home/
            │   │   ├── HomeScreen.kt
            │   │   └── HomeViewModel.kt
            │   ├── report/
            │   │   ├── ReportScreen.kt
            │   │   └── ReportViewModel.kt
            │   ├── camera/
            │   │   ├── CameraScreen.kt
            │   │   └── CameraViewModel.kt
            │   ├── capture/
            │   │   ├── CaptureScreen.kt
            │   │   └── CaptureViewModel.kt
            │   ├── liveness/
            │   │   ├── LivenessScreen.kt
            │   │   └── LivenessViewModel.kt
            │   └── policy/
            │       ├── PolicyScreen.kt
            │       └── PolicyViewModel.kt
            └── theme/
                └── Theme.kt             # Material3 + risk level color mapping
```

`SecurityEvaluator` is instantiated once in `MainActivity` with a default `SecurityConfig` and passed to each ViewModel constructor.

### 3.2 iOS (`ios/SampleApp/`)

Standalone Swift Package. References `Sentinel` as a local package dependency.

```
SampleApp/
├── Package.swift                # local dep: ../Sentinel
└── Sources/SampleApp/
    ├── App/
    │   ├── SampleApp.swift      # @main entry point, creates SecurityEvaluator
    │   └── AppRouter.swift      # TabView root
    ├── Home/
    │   ├── HomeView.swift
    │   └── HomeViewModel.swift
    ├── Report/
    │   ├── ReportView.swift
    │   └── ReportViewModel.swift
    ├── Camera/
    │   ├── CameraView.swift
    │   └── CameraViewModel.swift
    ├── Capture/
    │   ├── CaptureView.swift
    │   └── CaptureViewModel.swift
    ├── Liveness/
    │   ├── LivenessView.swift
    │   └── LivenessViewModel.swift
    └── Policy/
        ├── PolicyView.swift
        └── PolicyViewModel.swift
```

`SecurityEvaluator` is instantiated once in `SampleApp.swift` and passed to each ViewModel constructor.

---

## 4. Navigation

**Pattern**: Bottom navigation bar with 6 tabs. Each tab is a root destination. Switching tabs resets that tab's state (no saved state).

```
[ Home | Report | Camera | Capture | Liveness | Policy ]
```

**Cross-tab flow**: Home → "Run Evaluation" → evaluates → navigates to Report tab with result. All other tabs are self-contained.

- **Android**: `NavHost` + `NavigationBar` + `NavigationBarItem`. Each tab is a top-level named route. `NavController` must be configured with `saveState = false` and `restoreState = false` so tab state resets on switch.
- **iOS**: `TabView` with 6 tabs. `NavigationStack` within each tab for any drill-down.

---

## 5. Screen Specifications

### 5.1 Home
**Purpose**: Config toggles + trigger evaluation

Toggle list — **platform-specific property names**:

| Toggle label | Android property | iOS property |
|---|---|---|
| Root / Jailbreak check | `enableRootCheck` | `enableJailbreakCheck` |
| Emulator / Simulator check | `enableEmulatorCheck` | `enableSimulatorCheck` |
| Tamper check | `enableTamperCheck` | `enableTamperCheck` |
| Camera check | `enableCameraCheck` | `enableCameraCheck` |
| Network check | `enableNetworkCheck` | `enableNetworkCheck` |
| Screen check | `enableScreenCheck` | `enableScreenCheck` |
| Sensor check | `enableSensorCheck` | `enableSensorCheck` |
| Attestation | `enableAttestation` | `enableAttestation` |
| Liveness | `enableLiveness` | `enableLiveness` |

"Run Evaluation" button: builds a `SecurityConfig` from the current toggles, calls `evaluator.evaluate()`, shows loading state, navigates to Report on completion.

Error state: shows inline error message if evaluation throws.

**ViewModel state**: toggle values (`Map<String, Boolean>` on Android / `[String: Bool]` on iOS) + `isLoading: Boolean/Bool` + `error: String?`

### 5.2 Report
**Purpose**: Display `SecurityReport`

- Risk level badge: coloured chip (LOW=green, MEDIUM=amber, HIGH=red, CRITICAL=red+bold)
- Numeric score (0–100)
- Scrollable flag list: each active flag shown with its name (monospaced) and a one-line plain-English description
- `attestationToken` shown if present:
  - **Android**: `attestationToken: String?` — truncate to first 40 chars + "…"
  - **iOS**: `attestationToken: Data?` — convert to Base64 string, truncate to 40 chars + "…"
- Read-only — no actions

**ViewModel state**: `SecurityReport?`

### 5.3 Camera
**Purpose**: Demonstrate camera evaluation API

**Android**: Lists available camera IDs (`String`) via `CameraManager.getCameraIdList()`. Tapping an ID calls `evaluator.evaluateCamera(cameraId: String)` and shows returned flags inline.

**iOS**: Lists available `AVCaptureDevice` objects via `AVCaptureDevice.DiscoverySession`. Displays each device's `localizedName`. Tapping a device calls `evaluator.evaluateCamera(_ device: AVCaptureDevice)` and shows returned flags inline. Result map is keyed by `device.uniqueID`.

No camera preview needed on either platform.

**ViewModel state**:
- Android: `List<String>` of camera IDs + `Map<String, Set<SecurityFlag>>` of results
- iOS: `[AVCaptureDevice]` + `[String: Set<SecurityFlag>]` keyed by `uniqueID`

### 5.4 Capture Window
**Purpose**: Demonstrate `startCaptureWindow()` / `stopCaptureWindow()`

- "Start" button: calls `startCaptureWindow()`, transitions to capturing state
- Capturing state: elapsed timer (seconds, driven by a `Timer`/`Task.sleep` loop in the ViewModel), placeholder frame counter incremented by the ViewModel (library internals are not accessible from outside the module)
- "Stop" button: calls `stopCaptureWindow()`, shows returned flags
- Stop button disabled until Start has been tapped

**ViewModel state**: `CaptureState { IDLE, CAPTURING }` + `elapsedSeconds: Int` + `flags: Set<SecurityFlag>?`

### 5.5 Liveness
**Purpose**: Demonstrate passive liveness and active challenge APIs

Two sections:

**Passive**: "Simulate Frame" button calls `evaluateLiveness()` with a minimal blank frame:
- Android: a 1×1 `Bitmap` (`Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)`)
- iOS: a 1×1 `CVPixelBuffer` (created via `CVPixelBufferCreate`)

Shows returned flags. A note in the UI explains that a real integration would pass an actual camera frame.

**Active**:
- Android: "Start Challenge" calls `startLivenessChallenge(frameProvider = { null })`. The `null` frame provider causes the challenge to time out, demonstrating the `Timeout` result.
- iOS: "Start Challenge" calls `startLivenessChallenge(frameStream:)` with an immediately-finishing `AsyncStream<CMSampleBuffer>` (created via `AsyncStream<CMSampleBuffer> { $0.finish() }`). The empty stream causes the challenge to time out, demonstrating the `timeout` result.

Shows `ChallengeResult` (success/failure/timeout). Note in UI explains real integration requires a live camera frame stream.

**ViewModel state**: `passiveFlags: Set<SecurityFlag>?` + `challengeResult: ChallengeResult?` + `isRunning: Boolean`

### 5.6 Policy
**Purpose**: Demonstrate `SecurityPolicy` — blockLevel, ignoredFlags, customWeights

- `blockLevel` picker: LOW / MEDIUM / HIGH / CRITICAL
- `ignoredFlags` multi-select list of all `SecurityFlag` values
- `customWeights` list: each flag with a stepper (0–40). Default values are hardcoded in the sample app matching the library's documented defaults (not read from `ScoreEngine` which is internal)
- "Apply to Last Report" button:
  - Android: `report.isBlocked(policy)`
  - iOS: `report.isBlocked(by: policy)`
  - Shows BLOCKED / ALLOWED badge
- Greyed out with "Run an evaluation first" if no report exists

**ViewModel state**: `SecurityPolicy` (mutable mirror) + `lastReport: SecurityReport?` + `isBlocked: Boolean?`

---

## 6. Theme & Visual Style

### 6.1 Android
- Material 3, dynamic color, dark/light follows system
- Risk level colors via `MaterialTheme.colorScheme`: `error` for CRITICAL/HIGH, `tertiary` for MEDIUM, `primary` for LOW
- Monospaced font (`RobotoMono` or system monospace) for flag names, token output, score
- Icons: Material Icons Extended (no custom icons)
- Single `Theme.kt` with `fun riskLevelColor(level: RiskLevel): Color`

### 6.2 iOS
- SF Symbols throughout
- `Color.accentColor` for primary actions
- Risk level colors: `Color(.systemRed)` for CRITICAL/HIGH, `Color(.systemOrange)` for MEDIUM, `Color(.systemGreen)` for LOW
- `Font.system(.body, design: .monospaced)` for flag names and report values
- Plain `List` and `Form` — no custom layouts
- `RiskLevel+Color.swift` extension: `extension RiskLevel { var color: Color { … } }`

No splash screen, no onboarding, no animations beyond platform defaults.

---

## 7. Out of Scope

- Unit tests for the sample app (it is itself a test/demo harness)
- Real camera preview or live video feed
- Network calls or backend integration
- Accessibility beyond what SwiftUI/Compose provides by default
- Localization
