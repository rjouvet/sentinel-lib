# Sentinel Technical Documentation — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Write the complete technical documentation set for the Sentinel security library covering SDK integrators and IDnow internal engineers.

**Architecture:** Six Markdown documents: an architecture overview for internal engineers, a flag reference table, a full API reference, a step-by-step integration guide, a README entry point, and a CHANGELOG. Documents are written in dependency order (flags → API reference → integration guide → README) so each document can cross-link to already-written material.

**Tech Stack:** Markdown, Mermaid diagrams, fenced Kotlin/Swift code blocks side-by-side.

**Spec:** `docs/superpowers/specs/2026-03-19-documentation-design.md`

---

## File Map

| File | Action | Purpose |
|------|--------|---------|
| `docs/architecture/overview.md` | Create | Internal engineer entry point; layer diagram, module map, aggregation pipeline, testing strategy, ADR index |
| `docs/security-flags.md` | Create | Master flag table (25 concepts), per-flag descriptions, score engine explanation, customisation guide |
| `docs/api-reference.md` | Create | Full public API: evaluator, config, policy, report, risk level, helpers, liveness types |
| `docs/integration-guide.md` | Create | Step-by-step SDK integration; install, configure, camera lifecycle, policy, UI hardening, network pinning, attestation, liveness, report handling |
| `README.md` | Create | Project entry point; one-liner, quickstart, module overview table, navigation links |
| `CHANGELOG.md` | Create | Keep a Changelog format; [Unreleased] listing all 43 stories by phase |

---

## Key Source Files to Reference

**Android:**
- `android/security-lib/src/main/kotlin/io/idnow/sentinel/SecurityEvaluatorContract.kt` — primary API contract
- `android/security-lib/src/main/kotlin/io/idnow/sentinel/SecurityConfig.kt` — 13 config properties
- `android/security-lib/src/main/kotlin/io/idnow/sentinel/SecurityFlag.kt` — 25 flags
- `android/security-lib/src/main/kotlin/io/idnow/sentinel/SecurityPolicy.kt`
- `android/security-lib/src/main/kotlin/io/idnow/sentinel/SecurityReport.kt`
- `android/security-lib/src/main/kotlin/io/idnow/sentinel/RiskLevel.kt`
- `android/security-lib/src/main/kotlin/io/idnow/sentinel/UISecurityHelper.kt`
- `android/security-lib/src/main/kotlin/io/idnow/sentinel/NetworkSecurityHelper.kt`
- `android/security-lib/src/main/kotlin/io/idnow/sentinel/aggregation/ScoreEngine.kt` — weights + thresholds
- `android/security-lib/src/main/kotlin/io/idnow/sentinel/liveness/ChallengeResult.kt`
- `android/security-lib/build.gradle.kts` — dependencies (OkHttp 4.12, TFLite 2.14, MLKit 16.1.7)

**iOS:**
- `ios/Sentinel/Sources/Swift/SecurityEvaluating.swift` — primary protocol
- `ios/Sentinel/Sources/Swift/SecurityConfig.swift` — 12 config properties (no pinnedHostname, no expectedSignatureSha256)
- `ios/Sentinel/Sources/Swift/SecurityFlag.swift` — 24 flags (no deviceRooted)
- `ios/Sentinel/Sources/Swift/SecurityPolicy.swift`
- `ios/Sentinel/Sources/Swift/SecurityReport.swift` — note: timestamp: Date, attestationToken: Data?, isBlocked(by:)
- `ios/Sentinel/Sources/Swift/RiskLevel.swift`
- `ios/Sentinel/Sources/Swift/UISecurityHelper.swift`
- `ios/Sentinel/Sources/Swift/NetworkSecurityHelper.swift`
- `ios/Sentinel/Sources/Swift/Liveness/ChallengeResult.swift`

**Architecture:**
- `docs/architecture/adrs/ADR-001-native-jni-layer.md` through `ADR-007-weight-table-native.md`
- `docs/architecture/mobile-security-anti-fraud-architecture.md`

---

## Task 1: Architecture Overview

**Files:**
- Create: `docs/architecture/overview.md`

### Steps

- [ ] **Step 1: Read source files for accuracy**

  Read `SignalAggregator.kt`, `ScoreEngine.kt`, `PolicyEvaluator.kt`, all 7 ADR files, and the existing architecture doc (`docs/architecture/mobile-security-anti-fraud-architecture.md` §1, §3, §4).

- [ ] **Step 2: Write `docs/architecture/overview.md`**

  Write the document with these sections:

  **Section 1 — Design Philosophy**

  Three non-negotiable constraints (verbatim from architecture doc §1):
  1. Adversarial runtime — every check assumes a potentially hostile process (hooks, patches, memory inspection expected)
  2. Performance budget — entire `evaluate()` call must complete in < 300 ms; any check risking longer must be async or time-bounded
  3. Zero PII — the library must be incapable of collecting, persisting, or transmitting personal data; `SecurityReport` contains only an integer score and an enum set

  **Section 2 — Layer Diagram**

  ```mermaid
  graph TD
    A[Native C++ Layer<br/>native_checker.cpp / string_vault.h<br/>JNI — root of trust] --> B[Kotlin / Swift Module Layer<br/>DeviceIntegrity · CameraIntegrity · NetworkIntegrity<br/>ScreenIntegrity · SensorIntegrity · PlatformAttestation · Liveness]
    B --> C[Aggregation Layer — internal<br/>SignalAggregator → ScoreEngine → PolicyEvaluator]
    C --> D[Public API<br/>SecurityEvaluatorContract / SecurityEvaluating]
  ```

  Note that `SignalAggregator`, `ScoreEngine`, and `PolicyEvaluator` are **internal** types — not part of the public API surface.

  **Section 3 — Module Map**

  Table with columns: Module, Platform, Flags Emitted, Key Notes

  | Module | Platform | Flags Emitted | Key Notes |
  |--------|----------|---------------|-----------|
  | DeviceIntegrityModule | Both | `DEVICE_ROOTED` [Android], `DEVICE_EMULATOR` [Android], `DEVICE_JAILBROKEN`, `deviceSimulator` [iOS], `APP_TAMPERED`, `FRIDA_DETECTED`, `XPOSED_DETECTED`, `SUBSTRATE_DETECTED`, `DEBUGGER_ATTACHED`, `BOOTLOADER_UNLOCKED` [Android], `USB_DEBUGGING_ENABLED` [Android], `DEVELOPMENT_BUILD` [Android], `DEVICE_INTEGRITY_FAILED` | JNI/native checks for root, Frida ports, process maps |
  | CameraIntegrityModule | Both | `VIRTUAL_CAMERA`, `CAMERA_METADATA_SUSPICIOUS`, `VIDEO_INJECTION_SUSPECTED` | Uses pure-value internal methods to bypass Camera2 API stubs in JVM unit tests |
  | NetworkIntegrityModule | Both | `PROXY_DETECTED`, `VPN_ACTIVE`, `USER_CA_INSTALLED` | |
  | ScreenIntegrityModule | Both | `SCREEN_CAPTURED`, `OVERLAY_DETECTED`, `ACCESSIBILITY_ACTIVE` | |
  | SensorIntegrityModule | Both | `SENSOR_HARDWARE_MISSING`, `SENSOR_STATIC_VALUES`, `DEVICE_STATIONARY_DURING_CAPTURE` | |
  | PlatformAttestationModule | Both | `DEVICE_INTEGRITY_FAILED` | Play Integrity [Android] / App Attest [iOS] — opt-in, requires nonce |
  | LivenessModule | Both | `LIVENESS_CHECK_FAILED` | Opt-in; model not yet delivered — wired and waiting |

  **Section 4 — Aggregation Pipeline**

  Prose description:
  1. `SignalAggregator` runs all enabled modules in parallel with per-module timeout (default 150 ms); failed modules return empty set, not crash
  2. `ScoreEngine` sums weighted flags (capped at 100); applies override rules (see `docs/security-flags.md` for weight table)
  3. `PolicyEvaluator` applies `SecurityPolicy` (ignoredFlags, customWeights, blockLevel) → produces `SecurityReport`

  **Section 5 — Native Layer**

  Why JNI/C++ is the root of trust: Java/Swift-layer hooks (Xposed, Substrate, Frida) cannot intercept native code without kernel access. All checks touching file system paths, socket connections, process maps, or system properties run in `native_checker.cpp`. String constants (paths to check, known injector names) are obfuscated in `string_vault.h`. Reference ADR-001.

  **Section 6 — Testing Strategy**

  - **JVM unit tests**: 152/152 pass (`./gradlew :security-lib:testDebugUnitTest`)
  - **Camera2 pure-value pattern**: Camera2 `Key<T>` static fields are null in Android stub JARs. `CameraIntegrityModule` exposes `internal fun evaluateCharacteristics(...)` and `internal fun analyseRawSensorValues(...)` that take primitives — tests call these directly, bypassing Camera2 entirely
  - **MockK constraints**: Cannot mock JNI `external fun` native methods — use interface injection via `NativeBridge` interface instead
  - **Requires physical device**: Camera2-dependent paths, JNI native checks, Play Integrity API, sensor variance thresholds (S-029). Test matrix should include Samsung/Xiaomi/OnePlus

  **Section 7 — ADR Index**

  | ADR | Title | Decision |
  |-----|-------|----------|
  | ADR-001 | Native JNI Layer | Root-of-trust checks run in C++/JNI, not Kotlin/Swift |
  | ADR-002 | Async evaluate() API | `evaluate()` is a suspend fun / async func — never blocks main thread |
  | ADR-003 | Module Architecture | Each detection concern is an independent `SecurityModule` with `check(): Set<SecurityFlag>` |
  | ADR-004 | Weighted Scoring Model | Flags have integer weights; score is a capped sum; `RiskLevel` derived from thresholds |
  | ADR-005 | Attestation Opt-In | Play Integrity / App Attest are disabled by default; nonce delivery is a host SDK responsibility |
  | ADR-006 | In-Process vs Out-of-Process | Library runs in-process with the host SDK (no IPC) |
  | ADR-007 | Weight Table Native | Weight table will move to the native layer in a future version |

- [ ] **Step 3: Verify links**

  Confirm all ADR file paths referenced in the index exist:
  ```
  ls docs/architecture/adrs/
  ```
  Expected: 7 files, ADR-001 through ADR-007.

- [ ] **Step 4: Commit**

  ```bash
  git add docs/architecture/overview.md
  git commit -m "docs: add architecture overview — layer diagram, module map, ADR index"
  ```

---

## Task 2: Security Flags Reference

**Files:**
- Create: `docs/security-flags.md`

**Source to read first:** `android/security-lib/src/main/kotlin/io/idnow/sentinel/aggregation/ScoreEngine.kt` (exact weights), `SecurityFlag.kt`, `SecurityFlag.swift`

### Steps

- [ ] **Step 1: Write `docs/security-flags.md`**

  **Section 1 — Flag Counts**

  Android has **25** flags; iOS has **24**. The only Android-only flag is `DEVICE_ROOTED` (no iOS equivalent — iOS separates root from jailbreak as a distinct concept that does not apply). Total unique concepts: 25.

  **Section 2 — Master Table**

  Use this exact data (weights from `ScoreEngine.defaultWeights`, verified against source):

  | Concept | Android enum | iOS case | Module | Default Weight | Platform | Severity |
  |---------|-------------|----------|--------|----------------|----------|----------|
  | Device rooted | `DEVICE_ROOTED` | — | DeviceIntegrity | 40 | Android only | CRITICAL override risk |
  | Device jailbroken | `DEVICE_JAILBROKEN` | `deviceJailbroken` | DeviceIntegrity | 40 | Both | CRITICAL override risk |
  | Emulator / simulator | `DEVICE_EMULATOR` | `deviceSimulator` | DeviceIntegrity | 25 | Both | HIGH |
  | App tampered | `APP_TAMPERED` | `appTampered` | DeviceIntegrity | 40 | Both | **Always CRITICAL** |
  | Frida detected | `FRIDA_DETECTED` | `fridaDetected` | DeviceIntegrity | 35 | Both | **Always ≥ HIGH** |
  | Xposed detected | `XPOSED_DETECTED` | `xposedDetected` | DeviceIntegrity | 30 | Both | HIGH |
  | Substrate detected | `SUBSTRATE_DETECTED` | `substrateDetected` | DeviceIntegrity | 30 | Both | HIGH |
  | Debugger attached | `DEBUGGER_ATTACHED` | `debuggerAttached` | DeviceIntegrity | 30 | Both | HIGH |
  | Device integrity failed | `DEVICE_INTEGRITY_FAILED` | `deviceIntegrityFailed` | PlatformAttestation | 40 | Both | **Always ≥ HIGH** |
  | Bootloader unlocked | `BOOTLOADER_UNLOCKED` | `bootloaderUnlocked` | DeviceIntegrity | 25 | Both | HIGH |
  | USB debugging | `USB_DEBUGGING_ENABLED` | `usbDebuggingEnabled` | DeviceIntegrity | 10 | Both | LOW |
  | Development build | `DEVELOPMENT_BUILD` | `developmentBuild` | DeviceIntegrity | 15 | Both | MEDIUM |
  | Virtual camera | `VIRTUAL_CAMERA` | `virtualCamera` | CameraIntegrity | 30 | Both | HIGH (≥ HIGH if combined) |
  | Camera metadata suspicious | `CAMERA_METADATA_SUSPICIOUS` | `cameraMetadataSuspicious` | CameraIntegrity | 20 | Both | MEDIUM |
  | Video injection suspected | `VIDEO_INJECTION_SUSPECTED` | `videoInjectionSuspected` | CameraIntegrity | 30 | Both | HIGH |
  | Liveness check failed | `LIVENESS_CHECK_FAILED` | `livenessCheckFailed` | Liveness | 35 | Both | HIGH |
  | Proxy detected | `PROXY_DETECTED` | `proxyDetected` | NetworkIntegrity | 15 | Both | LOW |
  | VPN active | `VPN_ACTIVE` | `vpnActive` | NetworkIntegrity | 10 | Both | LOW |
  | User CA installed | `USER_CA_INSTALLED` | `userCaInstalled` | NetworkIntegrity | 20 | Both | MEDIUM |
  | Screen captured | `SCREEN_CAPTURED` | `screenCaptured` | ScreenIntegrity | 20 | Both | MEDIUM |
  | Overlay detected | `OVERLAY_DETECTED` | `overlayDetected` | ScreenIntegrity | 15 | Both | LOW |
  | Accessibility active | `ACCESSIBILITY_ACTIVE` | `accessibilityActive` | ScreenIntegrity | 10 | Both | LOW |
  | Sensor hardware missing | `SENSOR_HARDWARE_MISSING` | `sensorHardwareMissing` | SensorIntegrity | 20 | Both | MEDIUM |
  | Sensor static values | `SENSOR_STATIC_VALUES` | `sensorStaticValues` | SensorIntegrity | 25 | Both | HIGH |
  | Device stationary during capture | `DEVICE_STATIONARY_DURING_CAPTURE` | `deviceStationaryDuringCapture` | SensorIntegrity | 15 | Both | LOW |

  **Section 3 — Flag Descriptions**

  Group by module. For each flag: what triggers it, false-positive risk, recommended response.

  *Device Integrity*
  - `DEVICE_ROOTED` [Android]: SuperSU/Magisk binaries detected, su binary in PATH, or `test-keys` in build fingerprint. False-positive risk: Low (custom ROM without root). Recommended: **Block**.
  - `DEVICE_JAILBROKEN` [Both]: Cydia/Sileo/unc0ver paths detected (iOS); root indicators on Android. False-positive risk: Low. Recommended: **Block**.
  - `DEVICE_EMULATOR` / `deviceSimulator`: Build props match known emulator values (Android); simulator environment variable set (iOS). False-positive risk: None in production. Recommended: **Block**.
  - `APP_TAMPERED`: APK signature SHA-256 does not match `expectedSignatureSha256` (Android); code signature invalid (iOS). False-positive risk: Low — only fires if misconfigured. Always forces `CRITICAL`. Recommended: **Block**.
  - `FRIDA_DETECTED`: Frida server port (27042) open or Frida agent in memory maps. Forces `RiskLevel.HIGH` or above regardless of score. Recommended: **Block**.
  - `XPOSED_DETECTED`: XposedBridge class or LSPosed in loaded modules. False-positive risk: Low. Recommended: **Block**.
  - `SUBSTRATE_DETECTED`: MobileSubstrate / libhooker dylibs present in process. iOS-only in practice. Recommended: **Block**.
  - `DEBUGGER_ATTACHED`: `ptrace` anti-debug check or `sysctl` PT_DENY_ATTACH. False-positive risk: Low in release builds. Recommended: **Block**.
  - `BOOTLOADER_UNLOCKED`: Android `ro.boot.verifiedbootstate != green`. iOS equivalent: not applicable. False-positive risk: Low. Recommended: **Warn** (may be legitimate developer device).
  - `USB_DEBUGGING_ENABLED`: Android ADB flag set in developer options. False-positive risk: Medium — developers commonly leave this on. Recommended: **Log only** or suppress for internal users.
  - `DEVELOPMENT_BUILD`: `BuildConfig.DEBUG == true` (Android) / debug entitlement present (iOS). Recommended: **Log only** (expected in dev/QA).
  - `DEVICE_INTEGRITY_FAILED`: Play Integrity verdict FAILS_BASIC_INTEGRITY (Android) / App Attest assertion fails (iOS). Only fires when `enableAttestation = true`. Forces `RiskLevel.HIGH`. Recommended: **Block**.

  *Camera Integrity*
  - `VIRTUAL_CAMERA`: `LENS_FACING_EXTERNAL` camera detected (Android) / `AVCaptureDevice.deviceType == .external` (iOS). False-positive risk: Very low. Forces `RiskLevel.HIGH` when combined with any other flag. Recommended: **Block**.
  - `CAMERA_METADATA_SUSPICIOUS`: Sensor physical dimensions, pixel array size, or hardware level inconsistent with real device profiles. False-positive risk: Low (unusual OEM cameras). Recommended: **Warn**.
  - `VIDEO_INJECTION_SUSPECTED`: Frame timestamps non-monotonic, identical frames detected, or inter-frame timing coefficient of variation < 1%. False-positive risk: Low. Recommended: **Block**.

  *Network Integrity*
  - `PROXY_DETECTED`: System HTTP proxy set. False-positive risk: **High** — corporate environments, privacy proxies, Charles/Proxyman during testing. Recommended: **Log only** or suppress for corporate users.
  - `VPN_ACTIVE`: VPN interface detected. False-positive risk: **Very high** — common for privacy-conscious users and corporate devices. Recommended: **Log only** or ignore via `SecurityPolicy.ignoredFlags`.
  - `USER_CA_INSTALLED`: User-trusted CA certificate detected in trust store. False-positive risk: Medium — some enterprise MDM deployments. Recommended: **Warn**.

  *Screen Integrity*
  - `SCREEN_CAPTURED`: `FLAG_SECURE` bypass detected or screen recording active. False-positive risk: Low. Recommended: **Warn**.
  - `OVERLAY_DETECTED`: Accessibility overlay or draw-over-other-apps permission active. False-positive risk: Medium — accessibility apps. Recommended: **Warn** or suppress if `ACCESSIBILITY_ACTIVE` is also ignored.
  - `ACCESSIBILITY_ACTIVE`: Accessibility service with elevated permissions detected. False-positive risk: **High** — screen readers, voice control. Recommended: **Log only** or ignore.

  *Sensor Integrity*
  - `SENSOR_HARDWARE_MISSING`: Accelerometer or gyroscope not present in sensor manager. False-positive risk: Very low on real phones. Recommended: **Block** (injection devices typically lack real sensors).
  - `SENSOR_STATIC_VALUES`: Sensor readings do not change over a sampling window — emulator or injected stream. False-positive risk: Low. Recommended: **Block**.
  - `DEVICE_STATIONARY_DURING_CAPTURE`: Accelerometer shows < threshold variance during capture window — physical device is not held naturally. False-positive risk: Medium — tripod use, desk placement. Recommended: **Warn** (product decision: hard block or soft flag).

  *Liveness*
  - `LIVENESS_CHECK_FAILED`: Passive liveness model score < 0.5, or no face detected in frame. Only fires when `enableLiveness = true` and model path provided. False-positive risk: Low with a well-trained model. Recommended: **Block** (allow retry).

  **Section 4 — Score Engine**

  How the score is computed:

  1. Each active flag contributes its weight to the score
  2. Score is capped at 100: `score = min(activeFlags.sumOf { weights[it] }, 100)`
  3. `customWeights` in `SecurityPolicy` override defaults per flag
  4. `ignoredFlags` in `SecurityPolicy` are excluded before scoring

  `RiskLevel` thresholds (from `ScoreEngine.kt`):
  - `LOW`: score 0–14
  - `MEDIUM`: score 15–29
  - `HIGH`: score 30–54
  - `CRITICAL`: score ≥ 55

  Override rules (applied after threshold mapping):
  - `APP_TAMPERED` present → always `CRITICAL`, regardless of score
  - `FRIDA_DETECTED` or `DEVICE_INTEGRITY_FAILED` present → at least `HIGH`
  - `VIRTUAL_CAMERA` present + any other flag present → at least `HIGH`

  **Section 5 — Customisation Guide**

  When to override weights or ignore flags:

  | Scenario | Recommended action |
  |----------|-------------------|
  | Corporate users behind VPN | `ignoredFlags = setOf(VPN_ACTIVE)` |
  | Accessibility-dependent app | `ignoredFlags = setOf(ACCESSIBILITY_ACTIVE)` |
  | Internal QA / development builds | `ignoredFlags = setOf(USB_DEBUGGING_ENABLED, DEVELOPMENT_BUILD)` |
  | High-value transaction — raise sensitivity | `customWeights = mapOf(PROXY_DETECTED to 30)` |
  | Soft-block on stationary device | `blockLevel = CRITICAL` + warn on `DEVICE_STATIONARY_DURING_CAPTURE` in your UI |

  Never use `ignoredFlags` to suppress `APP_TAMPERED`, `FRIDA_DETECTED`, `DEVICE_ROOTED`, or `DEVICE_JAILBROKEN` in production.

- [ ] **Step 2: Spot-check weights against source**

  Open `android/security-lib/src/main/kotlin/io/idnow/sentinel/aggregation/ScoreEngine.kt` and confirm three weight values match the table: `DEVICE_ROOTED to 40`, `PROXY_DETECTED to 15`, `VPN_ACTIVE to 10`. If any differ, correct the table.

- [ ] **Step 3: Commit**

  ```bash
  git add docs/security-flags.md
  git commit -m "docs: add security flags reference — 25 flags, weights, score engine, customisation"
  ```

---

## Task 3: API Reference

**Files:**
- Create: `docs/api-reference.md`

**Source to read first:** All files listed in the Key Source Files section above (both platforms).

### Steps

- [ ] **Step 1: Note critical cross-platform differences before writing**

  The following differences MUST be documented explicitly — they are not obvious from the type names alone:

  | Item | Android | iOS |
  |------|---------|-----|
  | `evaluateCamera` param | `cameraId: String` | `_ device: AVCaptureDevice` |
  | `submitFrame` param | `bitmap: android.graphics.Bitmap` | `_ pixelBuffer: CVPixelBuffer` |
  | `evaluateLiveness` param | `bitmap: android.graphics.Bitmap` | `_ pixelBuffer: CVPixelBuffer` |
  | `startLivenessChallenge` frame delivery | `frameProvider: suspend () -> Bitmap?` (callback) | `frameStream: AsyncStream<CMSampleBuffer>` (stream) |
  | `release()` | Exists — call in `onDestroy()` / `onCleared()` | **Not present** — iOS uses ARC/deinit |
  | `stopCaptureWindow()` error | Throws `IllegalStateException` in debug if no prior `start` | No throw |
  | `SecurityReport.attestationToken` | `String?` | `Data?` |
  | `SecurityReport.timestamp` | `timestampMs: Long` (epoch ms) | `timestamp: Date` |
  | `SecurityReport.isBlocked` | `fun isBlocked(policy: SecurityPolicy): Boolean` | `func isBlocked(by policy: SecurityPolicy) -> Bool` |
  | `ChallengeResult` type | `sealed class` in `io.idnow.sentinel.liveness` | `enum` (top-level) |
  | `SecurityConfig` pins property | `pinnedCertificates: List<String>` + `pinnedHostname: String` | `pinnedCertificateSHA256: [String]` (no hostname) |
  | `SecurityConfig` root/jailbreak | `enableRootCheck: Boolean` | `enableJailbreakCheck: Bool` |
  | `SecurityConfig` emulator/sim | `enableEmulatorCheck: Boolean` | `enableSimulatorCheck: Bool` |

- [ ] **Step 2: Write `docs/api-reference.md`**

  **Structure:**
  1. `SecurityEvaluatorContract` / `SecurityEvaluating` — table of all methods (see Task 3 Step 1 table above, expanded with full descriptions)
  2. `SecurityConfig` — property-by-property table (see spec §3.2 api-reference.md §2)
  3. `SecurityPolicy` — `blockLevel`, `ignoredFlags`, `customWeights`
  4. `SecurityReport` — all fields + `isBlocked` method, with explicit Android/iOS type differences
  5. `RiskLevel` — ordinal stability, score ranges, override rules (reference `docs/security-flags.md`)
  6. `UISecurityHelper` [Android only] — `secureWindow(activity)`, `secureView(view)`
  7. `NetworkSecurityHelper` [Android only] — `createPinnedOkHttpClient()`, pin format, rotation
  8. Liveness types — `ChallengeResult`, `ChallengeType` on both platforms; note Android subpackage

  For each method, use this format:

  ````markdown
  #### `evaluate()`

  Run all enabled modules and return an aggregated `SecurityReport`. Safe to call from any thread/actor. Completes in < 300 ms (p95) for core checks.

  ```kotlin
  // Android
  suspend fun evaluate(): SecurityReport
  ```

  ```swift
  // iOS
  func evaluate() async -> SecurityReport
  ```

  **Returns:** `SecurityReport` with aggregated flags, score, and risk level.
  ````

- [ ] **Step 3: Verify `NetworkSecurityHelper` pin format example**

  The SHA-256 pin format must be: each entry is a raw base64 hash (without the `sha256/` prefix — the helper adds that). Verify by reading `NetworkSecurityHelper.kt` lines 28-31.

- [ ] **Step 4: Commit**

  ```bash
  git add docs/api-reference.md
  git commit -m "docs: add API reference — all public types, methods, per-platform signatures"
  ```

---

## Task 4: Integration Guide

**Files:**
- Create: `docs/integration-guide.md`

### Steps

- [ ] **Step 1: Write `docs/integration-guide.md`**

  **Section 1 — Prerequisites**

  ```
  Android: minSdk 26, AGP 8.x, Kotlin 1.9+
  iOS: iOS 14+, Xcode 15+, Swift 5.9+
  ```

  Permissions required:
  - Android: No additional permissions needed for core checks. `CAMERA` permission required if using `evaluateCamera()`. `INTERNET` if using `enableAttestation = true`.
  - iOS: `NSCameraUsageDescription` in Info.plist if using `evaluateCamera()`.

  **Section 2 — Installation**

  ```kotlin
  // Android — build.gradle.kts
  dependencies {
      implementation("io.idnow:sentinel:<version>")
      // Required at runtime if using NetworkSecurityHelper:
      implementation("com.squareup.okhttp3:okhttp:4.12.0")
      // Required at runtime if using liveness:
      implementation("org.tensorflow:tensorflow-lite:2.14.0")
      implementation("com.google.mlkit:face-detection:16.1.7")
  }
  ```

  ```swift
  // iOS — Package.swift
  .package(url: "<sentinel-spm-url>", from: "<version>")
  // Add "Sentinel" to your target's dependencies
  ```

  **Section 3 — Basic Setup**

  Show constructing `SecurityConfig` with defaults, calling `evaluate()`, and reading the report:

  ```kotlin
  // Android
  val config = SecurityConfig(
      expectedSignatureSha256 = "YOUR_APK_SIGNING_CERT_SHA256"
  )
  val evaluator: SecurityEvaluatorContract = SecurityEvaluator(context, config)

  // In a coroutine:
  val report = evaluator.evaluate()
  if (report.isBlocked(policy)) {
      // Abort the session
  }
  ```

  ```swift
  // iOS
  let config = SecurityConfig(
      enableJailbreakCheck: true
  )
  let evaluator: SecurityEvaluating = SecurityEvaluator(config: config)

  // In an async context:
  let report = await evaluator.evaluate()
  if report.isBlocked(by: policy) {
      // Abort the session
  }
  ```

  **Section 4 — Camera Integration**

  Pre-capture check and frame submission. Include a Mermaid sequence diagram:

  ```mermaid
  sequenceDiagram
      participant App
      participant Sentinel
      App->>Sentinel: evaluateCamera(cameraId / AVCaptureDevice)
      Sentinel-->>App: Set<SecurityFlag>
      Note over App: Abort if VIRTUAL_CAMERA in flags
      App->>Sentinel: startCaptureWindow()
      loop Each frame
          App->>Sentinel: submitFrame(bitmap / pixelBuffer)
      end
      App->>Sentinel: stopCaptureWindow()
      Sentinel-->>App: Set<SecurityFlag>
      Note over App: Check for VIDEO_INJECTION_SUSPECTED
  ```

  Note platform differences:
  - Android `evaluateCamera(cameraId: String)` — pass `cameraCharacteristics` camera ID string from Camera2
  - iOS `evaluateCamera(_ device: AVCaptureDevice)` — pass the `AVCaptureDevice` instance directly
  - Android `submitFrame(bitmap: Bitmap)` — pass `Bitmap` from `ImageReader`
  - iOS `submitFrame(_ pixelBuffer: CVPixelBuffer)` — pass `CVPixelBuffer` from `AVCaptureVideoDataOutput`
  - Android `stopCaptureWindow()` throws `IllegalStateException` in debug builds if called without a prior `startCaptureWindow()`; iOS does not throw

  **Section 5 — Policy Configuration**

  ```kotlin
  // Android
  val policy = SecurityPolicy(
      blockLevel = RiskLevel.HIGH,
      ignoredFlags = setOf(SecurityFlag.VPN_ACTIVE),
      customWeights = mapOf(SecurityFlag.PROXY_DETECTED to 30)
  )
  val isBlocked = report.isBlocked(policy)
  ```

  ```swift
  // iOS
  let policy = SecurityPolicy(
      blockLevel: .high,
      ignoredFlags: [.vpnActive],
      customWeights: [.proxyDetected: 30]
  )
  let isBlocked = report.isBlocked(by: policy)
  ```

  **Section 6 — UI Hardening [Android only]**

  ```kotlin
  // In Activity.onCreate(), BEFORE setContentView()
  UISecurityHelper.secureWindow(this)

  // On a sensitive view (e.g. PIN entry)
  UISecurityHelper.secureView(pinEntryView)
  ```

  **Section 7 — Network Pinning [Android only]**

  ```kotlin
  val config = SecurityConfig(
      pinnedCertificates = listOf(
          "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=", // leaf cert SHA-256 base64
          "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB="  // backup cert SHA-256 base64
      ),
      pinnedHostname = "api.example.com"
  )
  val httpClient = NetworkSecurityHelper(config).createPinnedOkHttpClient()
  ```

  How to obtain the SHA-256 pin:
  ```bash
  openssl x509 -in cert.pem -pubkey -noout | \
    openssl pkey -pubin -outform der | \
    openssl dgst -sha256 -binary | \
    base64
  ```

  Always supply at least 2 pins (leaf + backup) to allow certificate rotation without an app update.

  **Section 8 — Attestation (opt-in)**

  ```kotlin
  // Android — Play Integrity
  val config = SecurityConfig(
      enableAttestation = true,
      attestationNonce = backendNonce // String from your server
  )
  ```

  ```swift
  // iOS — App Attest
  let config = SecurityConfig(
      enableAttestation: true,
      attestationNonce: backendNonce // Data from your server
  )
  ```

  Important: the nonce must be generated server-side and delivered over a secure channel before calling `evaluate()`. See ADR-005 for the pending nonce delivery design.

  **Section 9 — Liveness (opt-in)**

  > Note: Liveness requires a trained model file (`.tflite` for Android, `.mlmodel` for iOS). Contact the model team for delivery. The `LivenessInferenceEngine` is wired and waiting.

  ```kotlin
  // Android
  val config = SecurityConfig(
      enableLiveness = true,
      livenessModelPath = "models/liveness.tflite" // path in assets
  )

  // Passive: single frame check
  val flags = evaluator.evaluateLiveness(bitmap)

  // Active: challenge (blink, head turn, smile)
  val result = evaluator.startLivenessChallenge { captureNextFrame() }
  when (result) {
      is ChallengeResult.Success -> { /* result.challengeType */ }
      is ChallengeResult.Failure -> { /* result.flag */ }
      ChallengeResult.Timeout -> { /* retry */ }
  }
  ```

  ```swift
  // iOS
  let config = SecurityConfig(
      enableLiveness: true,
      livenessModelPath: "liveness" // CoreML model name without extension
  )

  // Passive: single frame check
  let flags = await evaluator.evaluateLiveness(pixelBuffer)

  // Active: challenge via AsyncStream
  let result = await evaluator.startLivenessChallenge(frameStream: stream)
  switch result {
  case .success(let type): break
  case .failure(let flag): break
  case .timeout: break
  }
  ```

  Note: Android `ChallengeResult` is in `io.idnow.sentinel.liveness` — import `io.idnow.sentinel.liveness.*`.

  **Section 10 — Resource Lifecycle**

  ```kotlin
  // Android — release in ViewModel.onCleared() or Activity.onDestroy()
  override fun onCleared() {
      super.onCleared()
      evaluator.release()
  }
  ```

  iOS: no `release()` method — `SecurityEvaluator` uses ARC. It is deallocated automatically when the last reference drops.

  **Section 11 — Handling the Report**

  - Forward `report.flags`, `report.score`, and `report.level` to your backend for session analytics
  - Do NOT log flag names alongside user identifiers — this would constitute PII correlation
  - iOS `report.timestampMs` → Android uses `timestampMs: Long` (epoch milliseconds); iOS uses `timestamp: Date`
  - iOS `report.attestationToken` is `Data?`; Android is `String?` (base64-encoded token)

- [ ] **Step 2: Commit**

  ```bash
  git add docs/integration-guide.md
  git commit -m "docs: add integration guide — install, camera lifecycle, policy, liveness, pinning"
  ```

---

## Task 5: README

**Files:**
- Create: `README.md`

### Steps

- [ ] **Step 1: Write `README.md`**

  **Header:**

  ```markdown
  # Sentinel — Mobile Security Library

  On-device fraud signal detection and risk scoring for Android and iOS.
  Zero-UI · Zero-network · Zero-PII · Embeds into your identity verification SDK.

  ![Android](https://img.shields.io/badge/Android-API_26%2B-green)
  ![iOS](https://img.shields.io/badge/iOS-14%2B-blue)
  ![Tests](https://img.shields.io/badge/Android_tests-152%2F152-brightgreen)
  ```

  **What it does (3-sentence summary):**

  > Sentinel is a dual-platform security utility library that detects fraud signals on Android and iOS devices. It runs a set of detection modules — device integrity, camera integrity, network integrity, screen integrity, sensor integrity, platform attestation, and liveness — and aggregates the results into a `SecurityReport` with a 0–100 risk score. It contains no UI, makes no network calls of its own, and collects no personal data.

  **Quickstart — side by side Kotlin + Swift:**

  Minimal integration: construct config, call `evaluate()`, check `isBlocked()`. Reference Section 3 of `integration-guide.md` for the code snippets.

  **Module overview table:**

  | Module | Detects | Platform |
  |--------|---------|----------|
  | Device Integrity | Root, jailbreak, emulator, tampering, debugger, Frida/Xposed/Substrate, bootloader | Both |
  | Camera Integrity | Virtual cameras, sensor metadata anomalies, frame timestamp anomalies / video injection | Both |
  | Network Integrity | Proxies, VPN, user-installed CA certificates | Both |
  | Screen Integrity | Screen recording, overlays, accessibility services | Both |
  | Sensor Integrity | Missing sensors, static sensor values, device stationary during capture | Both |
  | Platform Attestation | Play Integrity (Android) / App Attest (iOS) — opt-in | Both |
  | Liveness | Passive liveness (TFLite/CoreML), active challenge — opt-in | Both |

  **Documentation links:**

  - [Integration Guide](docs/integration-guide.md) — step-by-step setup for SDK integrators
  - [API Reference](docs/api-reference.md) — all public types and methods
  - [Security Flags](docs/security-flags.md) — all 25 flags, weights, score engine, customisation
  - [Architecture Overview](docs/architecture/overview.md) — layer diagram, module map, ADR index
  - [Changelog](CHANGELOG.md)

- [ ] **Step 2: Commit**

  ```bash
  git add README.md
  git commit -m "docs: add README — quickstart, module overview, navigation links"
  ```

---

## Task 6: Changelog

**Files:**
- Create: `CHANGELOG.md`

**Source to read first:** `docs/tasks/README.md` (story list and phase map)

### Steps

- [ ] **Step 1: Write `CHANGELOG.md`**

  Use [Keep a Changelog](https://keepachangelog.com/) format:

  ```markdown
  # Changelog

  All notable changes to Sentinel are documented here.
  Format: [Keep a Changelog](https://keepachangelog.com/en/1.0.0/).

  ## [Unreleased]

  ### Added

  #### Phase 0 — Foundation
  - Android library module setup (S-001)
  - iOS Swift Package setup (S-002)
  - Unified `evaluate()` async API (S-003)
  - `SecurityConfig` check toggles (S-004)
  - Code obfuscation configuration / ProGuard / R8 (S-005)

  #### Phase 1 — MVP
  - Risk scoring engine and `SecurityReport` (S-037)
  - Root detection (Android) (S-006)
  - Jailbreak detection (iOS) (S-007)
  - Emulator detection (Android) (S-008)
  - Simulator detection (iOS) (S-009)
  - Frida detection — both platforms (S-010)
  - Xposed/LSPosed detection (Android) (S-011)
  - Substrate/libhooker detection (iOS) (S-012)
  - Anti-debug detection — both platforms (S-013)
  - APK signature / repackaging detection (Android) (S-014)
  - iOS code signature validation (S-015)

  #### Phase 2 — Camera & Network
  - Virtual camera detection (Android) (S-016)
  - External camera detection (iOS) (S-017)
  - Camera sensor metadata anomaly detection (Android) (S-018)
  - Frame-level sensor metadata validation (Android) (S-019)
  - Proxy detection — both platforms (S-020)
  - VPN detection — both platforms (S-021)
  - User-installed CA detection (Android) (S-022)
  - Certificate pinning helper — both platforms (S-023)
  - FLAG_SECURE and screen prevention (Android) (S-024)
  - Screen capture detection (iOS) (S-025)
  - Accessibility service detection (Android) (S-026)
  - Touch filtering / tapjacking prevention (Android) (S-027)

  #### Phase 3 — Advanced
  - Sensor hardware presence check — both platforms (S-028)
  - Sensor static value detection — both platforms (S-029)
  - Device motion during capture — both platforms (S-030)
  - Sensor-camera motion correlation — both platforms (S-031)
  - USB debugging / wireless ADB detection (Android) (S-032)
  - Development build detection (Android) (S-033)
  - Bootloader unlock detection (Android) (S-034)
  - Play Integrity API integration (Android) (S-035)
  - App Attest integration (iOS) (S-036)
  - Configurable flag weights and overrides (S-038)
  - `SecurityPolicy` block level and overrides (S-039)

  #### Phase 4 — Liveness
  - Frame timestamp anomaly detection — both platforms (S-040)
  - Passive liveness inference engine — Android TFLite (S-041) ⚠️ _pending model delivery_
  - Passive liveness inference engine — iOS CoreML (S-042) ⚠️ _pending model delivery_
  - Active liveness challenge (blink / head turn / smile) — both platforms (S-043) ⚠️ _pending model delivery_
  ```

- [ ] **Step 2: Commit**

  ```bash
  git add CHANGELOG.md
  git commit -m "docs: add CHANGELOG listing all 43 stories (S-001–S-043) by phase"
  ```

---

## Completion Checklist

- [ ] `docs/architecture/overview.md` — layer diagram, module map, aggregation pipeline, testing strategy, ADR index
- [ ] `docs/security-flags.md` — 25-flag master table, descriptions, score engine, customisation
- [ ] `docs/api-reference.md` — all public types, per-platform signatures, all API differences noted
- [ ] `docs/integration-guide.md` — install through liveness, all platform differences annotated
- [ ] `README.md` — entry point with quickstart and module overview
- [ ] `CHANGELOG.md` — all 43 stories listed
- [ ] All internal cross-links verified (relative paths)
- [ ] Score thresholds, weights, and override rules match `ScoreEngine.kt`
