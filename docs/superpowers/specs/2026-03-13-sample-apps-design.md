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

**Pattern**: Flat MVVM. One ViewModel per screen. No use case layer — the library itself is the domain. Constructor injection of `SecurityEvaluator` — no DI framework.

**Rationale**: The library already encapsulates domain logic cleanly. Adding a use case layer would introduce fictional abstractions and obscure how the library is actually used. Flat MVVM keeps the integration path obvious and readable.

---

## 3. Project Structure

### 3.1 Android (`android/sample-app/`)

Standalone Gradle project. References `security-lib` via Gradle composite build (`includeBuild`).

```
sample-app/
├── settings.gradle.kts          # includeBuild("../security-lib")
├── build.gradle.kts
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

`SecurityEvaluator` instantiated once at app entry point and injected into each ViewModel via `@EnvironmentObject`.

---

## 4. Navigation

**Pattern**: Bottom navigation bar with 6 tabs. Each tab is a root destination. Switching tabs resets that tab's state. No deep linking required.

```
[ Home | Report | Camera | Capture | Liveness | Policy ]
```

**Cross-tab flow**: Home → "Run Evaluation" → evaluates → navigates to Report tab with result. All other tabs are self-contained.

- **Android**: `NavHost` + `NavigationBar` + `NavigationBarItem`. Each tab is a top-level named route.
- **iOS**: `TabView` with 6 tabs. `NavigationStack` within each tab for any drill-down.

---

## 5. Screen Specifications

### 5.1 Home
**Purpose**: Config toggles + trigger evaluation

- One toggle per `SecurityConfig` boolean check (`enableRootCheck`, `enableEmulatorCheck`, `enableTamperCheck`, `enableCameraCheck`, `enableNetworkCheck`, `enableScreenCheck`, `enableSensorCheck`, `enableAttestation`, `enableLiveness`)
- "Run Evaluation" button: calls `evaluator.evaluate()`, shows loading state, navigates to Report on completion
- Error state: shows inline error message if evaluation throws

**ViewModel state**: `Map<String, Boolean>` of config toggles + `isLoading: Boolean` + `error: String?`

### 5.2 Report
**Purpose**: Display `SecurityReport`

- Risk level badge: coloured chip (LOW=green, MEDIUM=amber, HIGH=red, CRITICAL=red+bold)
- Numeric score (0–100)
- Scrollable flag list: each active flag shown with its name (monospaced) and a one-line plain-English description
- `attestationToken` shown if present (truncated, monospaced)
- Read-only — no actions

**ViewModel state**: `SecurityReport?`

### 5.3 Camera
**Purpose**: Demonstrate `evaluateCamera(cameraId)`

- Lists available camera IDs retrieved from the system (`CameraManager` / `AVCaptureDevice`)
- Tapping a camera ID calls `evaluator.evaluateCamera(cameraId)` and shows returned flags inline
- No camera preview needed

**ViewModel state**: `List<String>` of camera IDs + `Map<String, Set<SecurityFlag>>` of results per camera

### 5.4 Capture Window
**Purpose**: Demonstrate `startCaptureWindow()` / `stopCaptureWindow()`

- "Start" button: calls `startCaptureWindow()`, transitions to capturing state
- Capturing state: elapsed timer (seconds), live gyro sample count (read from evaluator internals if accessible, otherwise a placeholder counter)
- "Stop" button: calls `stopCaptureWindow()`, shows returned flags
- Error guard: Stop button disabled until Start has been tapped

**ViewModel state**: `CaptureState { IDLE, CAPTURING }` + `elapsedSeconds: Int` + `flags: Set<SecurityFlag>?`

### 5.5 Liveness
**Purpose**: Demonstrate passive liveness and active challenge APIs

Two sections:

**Passive**: "Simulate Frame" button calls `evaluateLiveness()` with a blank `Bitmap`/`CVPixelBuffer` (1×1 pixel). Shows returned flags. A note in the UI explains that a real integration would pass an actual camera frame.

**Active**: "Start Challenge" button calls `startLivenessChallenge()` with a mock frame stream that emits null frames. Shows `ChallengeResult` (Success/Failure/Timeout). Same caveat note.

**ViewModel state**: `passiveFlags: Set<SecurityFlag>?` + `challengeResult: ChallengeResult?` + `isRunning: Boolean`

### 5.6 Policy
**Purpose**: Demonstrate `SecurityPolicy` — blockLevel, ignoredFlags, customWeights

- `blockLevel` picker: LOW / MEDIUM / HIGH / CRITICAL
- `ignoredFlags` multi-select list of all `SecurityFlag` values
- `customWeights` list: each flag with a stepper (0–40, default from `ScoreEngine.defaultWeights`)
- "Apply to Last Report" button: takes the most recent `SecurityReport.flags`, runs them through the current policy via `report.isBlocked(policy)`, shows BLOCKED / ALLOWED badge
- Greyed out with "Run an evaluation first" message if no report exists yet

**ViewModel state**: `SecurityPolicy` (mutable copy) + `lastReport: SecurityReport?` + `isBlocked: Boolean?`

---

## 6. Theme & Visual Style

### 6.1 Android
- Material 3, dynamic color, dark/light follows system
- Risk level colors via `MaterialTheme.colorScheme`: `error` for CRITICAL/HIGH, `tertiary` for MEDIUM, `primary` for LOW
- Monospaced font (`RobotoMono` or system monospace) for flag names, token output, score
- Icons: Material Icons Extended (no custom icons)
- Single `Theme.kt` defining `riskLevelColor(level: RiskLevel): Color`

### 6.2 iOS
- SF Symbols throughout
- `Color.accentColor` for primary actions
- Risk level colors: `Color(.systemRed)` for CRITICAL/HIGH, `Color(.systemOrange)` for MEDIUM, `Color(.systemGreen)` for LOW
- `Font.system(.body, design: .monospaced)` for flag names and report values
- Plain `List` and `Form` — no custom layouts
- Single `RiskLevelColor.swift` helper: `func color(for level: RiskLevel) -> Color`

No splash screen, no onboarding, no animations beyond platform defaults.

---

## 7. Out of Scope

- Unit tests for the sample app (it is itself a test/demo harness)
- Real camera preview or live video feed
- Network calls or backend integration
- Accessibility beyond what SwiftUI/Compose provides by default
- Localization
