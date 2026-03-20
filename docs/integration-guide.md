# Sentinel — Integration Guide

Step-by-step guide for SDK integrators embedding Sentinel into an Android or iOS application.

---

## Table of Contents

1. [Prerequisites](#1-prerequisites)
2. [Installation](#2-installation)
3. [Basic Setup](#3-basic-setup)
4. [Camera Integration](#4-camera-integration)
5. [Policy Configuration](#5-policy-configuration)
6. [UI Hardening](#6-ui-hardening)
7. [Network Pinning](#7-network-pinning)
8. [Attestation (opt-in)](#8-attestation-opt-in)
9. [Liveness (opt-in)](#9-liveness-opt-in)
10. [Resource Lifecycle](#10-resource-lifecycle)
11. [Handling the Report](#11-handling-the-report)

---

## 1. Prerequisites

### Platform requirements

| Platform | Minimum |
|----------|---------|
| Android | minSdk 26, AGP 8.x, Kotlin 1.9+ |
| iOS | iOS 14+, Xcode 15+, Swift 5.9+ |

### Permissions

**Android:** No extra permissions are required for core security checks.

- `CAMERA` — required if calling `evaluateCamera()` or using frame submission.
- `INTERNET` — required if `enableAttestation = true` (Play Integrity makes a network call).

**iOS:** No extra entitlements are required for core security checks.

- `NSCameraUsageDescription` must be present in `Info.plist` if calling `evaluateCamera()`.

---

## 2. Installation

**Android — `build.gradle.kts`**

```kotlin
dependencies {
    implementation("io.idnow:sentinel:<version>")
    // Required at runtime if using NetworkSecurityHelper:
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // Required at runtime if using liveness:
    implementation("org.tensorflow:tensorflow-lite:2.14.0")
    implementation("com.google.mlkit:face-detection:16.1.7")
}
```

**iOS — `Package.swift`**

```swift
.package(url: "<sentinel-spm-url>", from: "<version>")
// Add "Sentinel" to your target's dependencies
```

---

## 3. Basic Setup

**Android (Kotlin)**

```kotlin
val config = SecurityConfig(
    enableRootCheck = true,
    expectedSignatureSha256 = "YOUR_APK_SIGNING_CERT_SHA256"
)
val evaluator: SecurityEvaluatorContract = SecurityEvaluator(context, config)

val policy = SecurityPolicy(blockLevel = RiskLevel.HIGH)

// In a coroutine:
val report = evaluator.evaluate()
if (report.isBlocked(policy)) {
    // Abort the session
}
```

**iOS (Swift)**

```swift
let config = SecurityConfig(
    enableJailbreakCheck: true
)
let evaluator: SecurityEvaluating = SecurityEvaluator(config: config)

let policy = SecurityPolicy(blockLevel: .high)

// In an async context:
let report = await evaluator.evaluate()
if report.isBlocked(by: policy) {
    // Abort the session
}
```

---

## 4. Camera Integration

The camera evaluation flow has two phases: a pre-session device check and an in-session frame analysis window.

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

### Platform differences

- **[Android]** `evaluateCamera(cameraId: String)` — pass the Camera2 camera ID string obtained from `CameraManager.getCameraIdList()`.
- **[iOS]** `evaluateCamera(_ device: AVCaptureDevice)` — pass the `AVCaptureDevice` instance directly.
- **[Android]** `submitFrame(bitmap: Bitmap)` — pass a `Bitmap` decoded from an `ImageReader` surface.
- **[iOS]** `submitFrame(_ pixelBuffer: CVPixelBuffer)` — pass the `CVPixelBuffer` delivered by `AVCaptureVideoDataOutputSampleBufferDelegate`.
- **[Android]** `stopCaptureWindow()` throws `IllegalStateException` in debug builds if called without a prior `startCaptureWindow()`. iOS does not throw in this case.

---

## 5. Policy Configuration

**Android (Kotlin)**

```kotlin
val policy = SecurityPolicy(
    blockLevel = RiskLevel.HIGH,
    ignoredFlags = setOf(SecurityFlag.VPN_ACTIVE),
    customWeights = mapOf(SecurityFlag.PROXY_DETECTED to 30)
)
val isBlocked = report.isBlocked(policy)
```

**iOS (Swift)**

```swift
let policy = SecurityPolicy(
    blockLevel: .high,
    ignoredFlags: [.vpnActive],
    customWeights: [.proxyDetected: 30]
)
let isBlocked = report.isBlocked(by: policy)
```

See [Security Flags](security-flags.md) for the full list of flags, default weights, and customisation guidance.

---

## 6. UI Hardening

Both platforms provide `UISecurityHelper`, but with different APIs reflecting each platform's security model.

**Android (Kotlin)**

```kotlin
// Apply FLAG_SECURE before setContentView() to prevent screenshots and screen recording
UISecurityHelper.secureWindow(this)

// Enable touch filtering on a sensitive view to block tapjacking
UISecurityHelper.secureView(pinEntryView)
```

**iOS (Swift)**

```swift
// Observe screen capture events and blur sensitive content when captured
UISecurityHelper.startCaptureObserver { isCaptured in
    if isCaptured { /* blur sensitive content */ }
}

// Stop observing when done (e.g. in deinit or viewDidDisappear)
UISecurityHelper.stopCaptureObserver()
```

---

## 7. Network Pinning

Both platforms provide `NetworkSecurityHelper`, backed by platform-native HTTP clients.

**Android (Kotlin) — OkHttp certificate pinning**

```kotlin
val config = SecurityConfig(
    pinnedCertificates = listOf(
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=", // leaf cert
        "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB="  // backup
    ),
    pinnedHostname = "api.example.com"
)
val httpClient = NetworkSecurityHelper(config).createPinnedOkHttpClient()
```

**iOS (Swift) — URLSession certificate pinning**

```swift
let config = SecurityConfig(
    pinnedCertificateSHA256: [
        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=", // leaf cert
        "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB="  // backup
    ]
)
let session = NetworkSecurityHelper(config: config).createPinnedURLSession()
```

> Note: Android and iOS compute pin hashes differently. See [API Reference — NetworkSecurityHelper](api-reference.md#7-networksecurityhelper-android--ios) for correct pin extraction commands per platform.

Supply at least 2 pins (leaf + backup) to allow certificate rotation without requiring an app update.

---

## 8. Attestation (opt-in)

Attestation is disabled by default. Enable it when your backend requires cryptographic proof of device integrity.

**[Android] — Play Integrity**

```kotlin
val config = SecurityConfig(
    enableAttestation = true,
    attestationNonce = backendNonce // String from your server
)
```

**[iOS] — App Attest**

```swift
let config = SecurityConfig(
    enableAttestation: true,
    attestationNonce: backendNonce // Data from your server
)
```

The nonce must be generated server-side and delivered over a secure channel before calling `evaluate()`. See ADR-005 for the pending nonce delivery design.

---

## 9. Liveness (opt-in)

> Note: Liveness requires a trained model file. Contact the model team for delivery. The inference engine is wired and ready; `enableLiveness` will have no effect until the model file is present.

**Android (Kotlin)**

```kotlin
val config = SecurityConfig(
    enableLiveness = true,
    livenessModelPath = "models/liveness.tflite"
)

// Passive: evaluate a single frame
val flags = evaluator.evaluateLiveness(bitmap)

// Active: run a guided challenge (blink, head turn, smile)
val result = evaluator.startLivenessChallenge { captureNextFrame() }
when (result) {
    is ChallengeResult.Success -> { /* result.challengeType: BLINK, TURN_LEFT, etc. */ }
    is ChallengeResult.Failure -> { /* result.flag */ }
    ChallengeResult.Timeout   -> { /* retry */ }
}
// Import: io.idnow.sentinel.liveness.*
```

> **Android import note:** `ChallengeResult` and `ChallengeType` are in the `io.idnow.sentinel.liveness` subpackage. You must import `io.idnow.sentinel.liveness.*` in addition to `io.idnow.sentinel.*`.

**iOS (Swift)**

```swift
let config = SecurityConfig(
    enableLiveness: true,
    livenessModelPath: "liveness"
)

// Passive: evaluate a single frame
let flags = await evaluator.evaluateLiveness(pixelBuffer)

// Active: run a guided challenge against an AsyncStream of CMSampleBuffers
let result = await evaluator.startLivenessChallenge(frameStream: stream)
switch result {
case .success(let type): break  // type: .blink, .turnLeft, etc.
case .failure(let flag): break
case .timeout: break
}
```

---

## 10. Resource Lifecycle

**Android (Kotlin)**

Release the evaluator when it is no longer needed to free the MLKit face detector and any open camera handles.

```kotlin
// Release in ViewModel.onCleared() or Activity.onDestroy()
override fun onCleared() {
    super.onCleared()
    evaluator.release()
}
```

**iOS (Swift)**

iOS: no `release()` method. `SecurityEvaluator` uses ARC and is deallocated automatically when the last strong reference drops. Ensure you do not hold a retain cycle through a closure capturing the evaluator.

---

## 11. Handling the Report

### Forwarding to your backend

Forward `report.flags`, `report.score`, and `report.level` to your backend for session analytics and risk decisions. The report is serialisable — all fields are primitives, enums, or standard types.

### PII guidance

Do NOT log flag names alongside user identifiers. Correlating a flag such as `ROOT_DETECTED` or `LIVENESS_CHECK_FAILED` with a named user constitutes PII processing under GDPR. Store flags against opaque session IDs only.

### Platform-specific field types

| Field | [Android] | [iOS] |
|-------|-----------|-------|
| `timestampMs` / `timestamp` | `Long` — Unix epoch milliseconds | `Date` — Foundation `Date` |
| `attestationToken` | `String?` — base64-encoded token | `Data?` — raw token bytes |

### Example — minimal backend payload

**Android (Kotlin)**

```kotlin
val payload = mapOf(
    "sessionId"        to sessionId,
    "score"            to report.score,
    "level"            to report.level.name,
    "flags"            to report.flags.map { it.name },
    "timestampMs"      to report.timestampMs,
    "attestationToken" to report.attestationToken
)
```

**iOS (Swift)**

```swift
let payload: [String: Any] = [
    "sessionId":        sessionId,
    "score":            report.score,
    "level":            "\(report.level)",
    "flags":            report.flags.map { "\($0)" },
    "timestamp":        report.timestamp.timeIntervalSince1970,
    "attestationToken": report.attestationToken?.base64EncodedString() as Any
]
```
