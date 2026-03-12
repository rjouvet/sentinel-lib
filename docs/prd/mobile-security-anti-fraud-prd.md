# PRD: Mobile Security Utility Library — Anti-Fraud & Media Injection Prevention

## Meta
- **Status**: draft
- **Brief**: docs/briefs/mobile-security-anti-fraud-spec.md
- **Author**: PM Agent
- **Date**: 2026-03-11
- **Version**: 1.0

---

## 1. Overview

This document defines the product requirements for a **native mobile security utility library** targeting Android and iOS. The library will be embedded inside an existing identity verification SDK to detect and report a wide range of fraud signals — including video injection, deepfake presentation attacks, device compromise (root/jailbreak), runtime tampering, and network interception — before sensitive operations such as face capture or document scanning begin.

The library exposes a unified, flag-based `SecurityReport` API that the host SDK consumes to make a pass/block/challenge decision. All core checks run **on-device** with no mandatory network dependency. Platform attestation (Play Integrity, App Attest) is available as an opt-in enhancement.

**Who benefits:**
- **B2B clients** integrating the identity verification SDK gain reduced fraud exposure without building their own security layer.
- **End users** completing identity checks are protected from UI manipulation and session hijacking.
- **Internal security/fraud teams** gain granular signal data for risk analysis.

---

## 2. Goals & Success Metrics

| Goal | Metric | Target |
|------|--------|--------|
| Detect compromised devices before capture | % of rooted/jailbroken devices flagged correctly | > 95% on standard devices |
| Detect virtual / injected camera feeds | % of virtual camera sessions flagged | > 90% |
| Minimize false positives on legitimate users | False positive rate on clean devices | < 2% |
| Maintain SDK performance budget | Time to complete `evaluate()` call | < 300 ms (p95) |
| Keep library footprint small | Binary size (excl. ML liveness model) | < 500 KB |
| Cover OWASP MASVS-RESILIENCE controls | MASVS controls covered | R-1 through R-8 |

---

## 3. User Personas

### Persona 1 — Mobile SDK Integrator (B2B client developer)
- **Role**: Android/iOS developer at a bank or fintech integrating the identity SDK
- **Goal**: Drop in security checks with minimal configuration; get a simple pass/block result
- **Pain Point**: Building and maintaining fraud detection in-house is expensive and requires specialist knowledge they don't have

### Persona 2 — Fraud & Risk Analyst (internal)
- **Role**: Member of the fraud operations team monitoring identity verification sessions
- **Goal**: Access granular device risk signals per session to investigate anomalies
- **Pain Point**: Current SDK only returns a binary pass/fail; no visibility into *why* a session was flagged

### Persona 3 — Mobile Security Engineer (internal)
- **Role**: Engineer responsible for SDK security hardening
- **Goal**: Implement detections that are hard to bypass, modular, and testable
- **Pain Point**: No unified library exists; checks are scattered across the codebase with no consistent scoring model

---

## 4. Epics & User Stories

---

### Epic 1: Library Foundation & Public API
**Priority**: Must Have

| Story ID | As a... | I want to... | So that... | Priority | Points |
|----------|---------|-------------|-----------|----------|--------|
| S-001 | SDK integrator | set up the Android library module (AAR + JNI scaffold) | I have a buildable artifact to integrate | Must | 3 |
| S-002 | SDK integrator | set up the iOS xcframework with Swift + ObjC bridge | I can import the library into any iOS project | Must | 3 |
| S-003 | SDK integrator | call a single `evaluate()` method and receive a `SecurityReport` | I don't need to know the internals of each check | Must | 5 |
| S-004 | security engineer | configure which checks are enabled via `SecurityConfig` | I can tune the library per deployment context | Must | 2 |
| S-005 | security engineer | enable code obfuscation (R8 / SwiftShield) on the library at build time | String constants and method names are not trivially readable from the binary | Must | 3 |

---

### Epic 2: Device Integrity Module
**Priority**: Must Have

| Story ID | As a... | I want to... | So that... | Priority | Points |
|----------|---------|-------------|-----------|----------|--------|
| S-006 | security engineer | detect root on Android via native JNI checks (su paths, Magisk socket) | Root-level camera injection and hooking are flagged | Must | 5 |
| S-007 | security engineer | detect jailbreak on iOS (file paths, fork, dyld images) | Substrate/libhooker-based attacks are flagged | Must | 5 |
| S-008 | security engineer | detect Android emulators via Build properties and native QEMU artifacts | Automated fraud bots running on emulators are caught | Must | 3 |
| S-009 | security engineer | detect the iOS Simulator at runtime via `sysctlbyname` | Test harness attacks are blocked in production | Must | 1 |
| S-010 | security engineer | detect Frida on both platforms (port 27042, /proc/maps, dyld) | Active instrumentation sessions are flagged | Must | 3 |
| S-011 | security engineer | detect Xposed/LSPosed on Android via classpath inspection | ART-level hooking is detected | Must | 2 |
| S-012 | security engineer | detect Substrate/libhooker/TweakInject on iOS via dyld image list | iOS tweak injection is detected | Must | 2 |
| S-013 | security engineer | detect a debugger attached via ptrace / TracerPid | Active debugging sessions are flagged during sensitive operations | Must | 3 |
| S-014 | security engineer | validate the APK signing certificate against a hardcoded SHA-256 | Repackaged or tampered APKs are rejected | Must | 3 |
| S-015 | security engineer | validate iOS code signature via `SecStaticCodeCheckValidity` | Re-signed modified IPAs on jailbroken devices are detected | Must | 3 |

---

### Epic 3: Camera Integrity Module
**Priority**: Must Have

| Story ID | As a... | I want to... | So that... | Priority | Points |
|----------|---------|-------------|-----------|----------|--------|
| S-016 | security engineer | detect cameras with `LENS_FACING_EXTERNAL` on Android | Virtual camera apps (DroidCam, EpocCam) are flagged before capture | Must | 2 |
| S-017 | security engineer | detect `.external` AVCaptureDevice type on iOS 17+ | Continuity Camera or external capture sources are flagged | Must | 2 |
| S-018 | security engineer | check camera sensor metadata (physical size, hardware level) for anomalies | Emulated camera characteristics are caught even without EXTERNAL facing flag | Should | 3 |
| S-019 | security engineer | validate frame-level sensor metadata (exposure time, sensitivity) for constant values | Camera HAL injection that spoofs metadata is detectable | Should | 5 |

---

### Epic 4: Network Integrity Module
**Priority**: Must Have

| Story ID | As a... | I want to... | So that... | Priority | Points |
|----------|---------|-------------|-----------|----------|--------|
| S-020 | security engineer | detect a system proxy configured on the device | MitM interception via Charles/Burp is flagged | Must | 2 |
| S-021 | security engineer | detect active VPN connections | Traffic routing anomalies are surfaced in the risk report | Should | 2 |
| S-022 | security engineer | detect user-installed root CA certificates in the trust store | SSL unpinning infrastructure is detected | Must | 3 |
| S-023 | SDK integrator | use a certificate pinning helper that stores pin hashes in native code | Pin hashes are not trivially patchable from Kotlin/Swift | Must | 5 |

---

### Epic 5: Screen & UI Integrity Module
**Priority**: Must Have

| Story ID | As a... | I want to... | So that... | Priority | Points |
|----------|---------|-------------|-----------|----------|--------|
| S-024 | security engineer | apply `FLAG_SECURE` to all sensitive activity windows on Android | Screenshots and screen recordings are prevented at the OS level | Must | 1 |
| S-025 | security engineer | monitor `UIScreen.isCaptured` on iOS and react to capture state changes | Screen recording and AirPlay mirroring are detected in real time | Must | 2 |
| S-026 | security engineer | detect overlaying accessibility services on Android | UI redressing / tapjacking via accessibility is surfaced | Should | 2 |
| S-027 | security engineer | enable `setFilterTouchesWhenObscured(true)` on sensitive views | Tapjacking via overlay windows is prevented | Must | 1 |

---

### Epic 6: Sensor Integrity Module
**Priority**: Must Have

| Story ID | As a... | I want to... | So that... | Priority | Points |
|----------|---------|-------------|-----------|----------|--------|
| S-028 | security engineer | check whether gyroscope and accelerometer hardware is present | Missing IMU sensors are flagged as an emulator signal | Must | 2 |
| S-029 | security engineer | collect a short sensor sample window and verify non-zero variance | Emulators returning constant sensor values are detected | Must | 3 |
| S-030 | security engineer | measure device motion variance during the face capture window | A device mounted on a tripod (deepfake setup) is flagged as suspicious | Should | 5 |
| S-031 | security engineer | correlate face motion in the camera feed with device sensor motion | Injected video showing a moving face on a stationary device is detected | Could | 8 |

---

### Epic 7: Developer Mode & Build Integrity
**Priority**: Should Have

| Story ID | As a... | I want to... | So that... | Priority | Points |
|----------|---------|-------------|-----------|----------|--------|
| S-032 | security engineer | detect USB debugging and wireless ADB enabled on Android | ADB-based Frida deployment without root is flagged | Should | 2 |
| S-033 | security engineer | detect `userdebug` / `eng` build type on Android | Non-retail ROM environments are surfaced in the report | Should | 1 |
| S-034 | security engineer | detect an unlocked bootloader via `ro.boot.verifiedbootstate` | Devices where verified boot is broken are flagged | Should | 2 |

---

### Epic 8: Platform Attestation Module
**Priority**: Should Have

| Story ID | As a... | I want to... | So that... | Priority | Points |
|----------|---------|-------------|-----------|----------|--------|
| S-035 | SDK integrator | opt in to Google Play Integrity API and receive the verdict token | Server-side verification of device integrity is possible without maintaining custom logic | Should | 5 |
| S-036 | SDK integrator | opt in to Apple App Attest and receive an attestation token | Hardware-backed device authenticity is verifiable server-side | Should | 5 |

---

### Epic 9: Risk Scoring Engine
**Priority**: Must Have

| Story ID | As a... | I want to... | So that... | Priority | Points |
|----------|---------|-------------|-----------|----------|--------|
| S-037 | SDK integrator | receive a `SecurityReport` with a `RiskLevel` enum (LOW/MEDIUM/HIGH/CRITICAL) and integer score | I can implement a simple threshold-based block decision | Must | 3 |
| S-038 | security engineer | configure per-flag weights and override rules (critical flags auto-elevate level) | Risk scoring is tunable without changing library code | Should | 5 |
| S-039 | SDK integrator | define a `SecurityPolicy` with a `blockLevel` and a set of ignored flags | The same library binary works for different product risk tolerances | Should | 3 |

---

### Epic 10: Liveness & Deepfake Signals
**Priority**: Could Have (Phase 4)

| Story ID | As a... | I want to... | So that... | Priority | Points |
|----------|---------|-------------|-----------|----------|--------|
| S-040 | security engineer | detect frame timestamp irregularities in the camera stream | Injected video with irregular frame pacing is flagged | Could | 5 |
| S-041 | security engineer | integrate a passive liveness TFLite model on Android | Printed photo and screen replay attacks are detected without user challenge | Could | 13 |
| S-042 | security engineer | integrate a passive liveness CoreML model on iOS | Same coverage as S-041 on iOS | Could | 13 |
| S-043 | security engineer | implement an active liveness challenge (blink / head-turn) using MLKit / Vision | Real-time deepfake attacks that cannot respond to randomised challenges are blocked | Could | 8 |

---

## 5. Acceptance Criteria (per story)

### S-001: Android Library Module Setup
**Given** a clean Android project importing the library as a Gradle dependency
**When** the project syncs and builds
**Then** the AAR compiles without errors and the JNI `.so` files are included for `arm64-v8a`, `armeabi-v7a`, and `x86_64`

- [ ] `SecurityEvaluator` class is importable from Kotlin
- [ ] JNI native methods resolve at runtime without `UnsatisfiedLinkError`

---

### S-002: iOS xcframework Setup
**Given** a Swift Package or CocoaPods reference to the xcframework
**When** the project builds for a real device and simulator target
**Then** the framework compiles cleanly with no missing symbol errors

- [ ] `SecurityEvaluator` is importable in Swift
- [ ] Simulator slice and device slice are both present in the xcframework

---

### S-003: Unified `evaluate()` API
**Given** a configured `SecurityEvaluator` instance
**When** `evaluate()` is called
**Then** a `SecurityReport` is returned containing `level`, `score` (0–100), and `flags`

- [ ] Call completes in < 300 ms on a mid-range device (p95)
- [ ] All enabled modules contribute their flags to the report
- [ ] Disabled modules contribute no flags and add no latency

---

### S-006: Root Detection (Android)
**Given** a rooted device with Magisk installed
**When** `evaluate()` is called
**Then** `SecurityFlag.DEVICE_ROOTED` is present in the report and `RiskLevel` is at minimum HIGH

- [ ] `su` binary detected in at least one standard path via native JNI check
- [ ] Magisk abstract socket detection fires when Magisk service is running
- [ ] Check survives basic Magisk Deny List (non-Zygisk) without bypass

---

### S-007: Jailbreak Detection (iOS)
**Given** a jailbroken device (Dopamine or palera1n)
**When** `evaluate()` is called
**Then** `SecurityFlag.DEVICE_JAILBROKEN` is present and `RiskLevel` is at minimum HIGH

- [ ] At least one jailbreak file path is detected
- [ ] `fork()` check returns true on semi-untethered jailbreak
- [ ] At least one Substrate/libhooker dyld image is detected when tweaks are loaded

---

### S-010: Frida Detection (both platforms)
**Given** a device with `frida-server` running
**When** `evaluate()` is called
**Then** `SecurityFlag.FRIDA_DETECTED` is present

- [ ] TCP port 27042 probe returns a positive result on Android
- [ ] `/proc/self/maps` scan finds `frida-agent` on Android
- [ ] `_dyld_image_count()` scan finds frida image on iOS

---

### S-016: Virtual Camera Detection (Android)
**Given** DroidCam or a virtual camera registered as a Camera2 device
**When** `evaluateCamera(cameraId)` is called
**Then** `SecurityFlag.VIRTUAL_CAMERA` is returned

- [ ] `LENS_FACING_EXTERNAL` check triggers for virtual camera
- [ ] Sensor physical size below 1.0mm threshold triggers flag
- [ ] Built-in front/rear cameras are NOT flagged

---

### S-028: Sensor Hardware Presence (both)
**Given** an Android emulator with no physical IMU
**When** `evaluate()` is called with `enableSensorCheck = true`
**Then** `SecurityFlag.SENSOR_HARDWARE_MISSING` is present

- [ ] `getDefaultSensor(TYPE_GYROSCOPE)` returns null → flag raised
- [ ] `CMMotionManager.isGyroAvailable` returns false → flag raised
- [ ] Real device with gyroscope does NOT raise this flag

---

### S-029: Sensor Static Value Detection (both)
**Given** an emulator that returns constant zero gyroscope values
**When** a 20-sample window is collected over ~1 second
**Then** `SecurityFlag.SENSOR_STATIC_VALUES` is present

- [ ] Variance < 1×10⁻⁹ rad²/s² triggers the flag
- [ ] Real device hand-held by a user does NOT trigger the flag
- [ ] Collection window completes within 2 seconds or times out gracefully

---

### S-037: SecurityReport Output
**Given** a device with multiple active flags (e.g., USB debugging + proxy)
**When** `evaluate()` completes
**Then** the `SecurityReport` contains the correct aggregated score and level

- [ ] Score equals sum of weights of all active flags, capped at 100
- [ ] `APP_TAMPERED` flag alone sets level to CRITICAL regardless of other flags
- [ ] `RiskLevel.LOW` returned for a clean device with no flags

---

## 6. Non-Functional Requirements

- **Performance**: `evaluate()` must complete in < 300 ms (p95) on a device equivalent to a 2022 mid-range phone (Snapdragon 778G / Apple A15). Sensor variance collection may run asynchronously and report independently.
- **Binary size**: Library binary (AAR / xcframework) must not exceed 500 KB excluding any optional ML liveness model. The liveness model is a separate opt-in dependency.
- **No mandatory network dependency**: All core checks must run fully on-device. Platform attestation (Play Integrity / App Attest) is opt-in and gracefully degraded when offline.
- **Thread safety**: `SecurityEvaluator` must be safe to instantiate and call from any thread.
- **Minimum platform**: Android API 26 (Android 8.0), iOS 14.0.
- **Obfuscation**: All security-relevant string constants (file paths, package names, socket names) must be obfuscated in the release binary. Native JNI symbols must be stripped.
- **No logging in release**: The library must not emit any `Log.d` / `print` output in release builds that could aid an attacker.
- **GDPR**: The library must not collect, store, or transmit any personally identifiable information. `SecurityReport` contains only flags and a score — no device identifiers.

---

## 7. Out of Scope

- Server-side fraud scoring or risk orchestration (the library provides signals; policy enforcement is the host SDK's responsibility)
- Passive liveness ML model training (model is consumed, not produced, by this library)
- UI components (the library has no UI layer)
- iOS Developer Mode detection at runtime (no public API available on non-jailbroken devices)
- Hardware security key / FIDO2 integration
- Behavioural biometrics (typing cadence, swipe patterns)
- Anti-cheat for gaming applications

---

## 8. Dependencies & Integrations

- **Google Play Integrity API** (`com.google.android.play:integrity:1.x`) — optional, Android only
- **Apple DeviceCheck / DCAppAttestService** — optional, iOS only, requires `com.apple.developer.devicecheck.appattest-environment` entitlement
- **MLKit FaceDetector** (`com.google.mlkit:face-detection`) — optional, required for active liveness (S-043)
- **Apple Vision framework** (`VNDetectFaceLandmarksRequest`) — optional, required for active liveness on iOS
- **TFLite runtime** — optional, required for passive liveness model on Android (S-041)
- **CoreML** — standard iOS framework, required for passive liveness on iOS (S-042)
- **Host identity verification SDK** — consumer of `SecurityReport`; integration contract defined by `SecurityConfig` / `SecurityPolicy`

---

## 9. Release Plan

| Phase | Epic(s) | Stories | Notes |
|-------|---------|---------|-------|
| **Phase 0 — Foundation** | Epic 1 | S-001–S-005 | Build system, API contracts, obfuscation config |
| **Phase 1 — MVP** | Epics 2, 9 | S-006–S-015, S-037 | Device integrity + scoring engine. Ship-ready for initial integration. |
| **Phase 2 — Camera & Network** | Epics 3, 4, 5 | S-016–S-027 | Camera checks, network checks, screen protection |
| **Phase 3 — Advanced** | Epics 6, 7, 8 | S-028–S-039 | Sensor checks, developer mode, attestation, policy config |
| **Phase 4 — Liveness** | Epic 10 | S-040–S-043 | ML-based liveness; requires separate model delivery pipeline |

---

## 10. Open Questions

- [ ] Should `DEVICE_STATIONARY_DURING_CAPTURE` (S-030) be a hard block or a soft flag? Depends on fraud team's false-positive tolerance for users with very steady hands.
- [ ] What is the agreed server-side nonce delivery mechanism for Play Integrity / App Attest? Requires coordination with backend team.
- [ ] Is the passive liveness ML model licensed for redistribution inside the SDK? Legal review needed before Epic 10 starts.
- [ ] Should the library expose raw sensor samples (for server-side analysis) or only the derived flag? Data minimisation vs. fraud team utility — needs product decision.
- [ ] Which OEM devices should be in the test matrix for the sensor variance thresholds (S-029)? Samsung, Xiaomi, and OnePlus all have different sensor noise profiles.
