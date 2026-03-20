# Sentinel API Reference

This document covers every public type in the Sentinel library. For flag definitions and score-to-level mapping details, see `docs/security-flags.md`. For integration walkthroughs, see `docs/integration-guide.md`.

---

## Table of Contents

1. [SecurityEvaluatorContract / SecurityEvaluating](#1-securityevaluatorcontract--securityevaluating)
2. [SecurityConfig](#2-securityconfig)
3. [SecurityPolicy](#3-securitypolicy)
4. [SecurityReport](#4-securityreport)
5. [RiskLevel](#5-risklevel)
6. [UISecurityHelper](#6-uisecurityhelper)
7. [NetworkSecurityHelper](#7-networksecurityhelper)
8. [Liveness Types](#8-liveness-types)

---

## 1. SecurityEvaluatorContract / SecurityEvaluating

The primary interface. Host code types against this contract/protocol — not the concrete class — enabling mock injection in tests.

- Android: `interface SecurityEvaluatorContract` in package `io.idnow.sentinel`
- iOS: `public protocol SecurityEvaluating`

---

### evaluate()

Run all enabled modules and return an aggregated `SecurityReport`.

```kotlin
// Android
suspend fun evaluate(): SecurityReport
```

```swift
// iOS
func evaluate() async -> SecurityReport
```

**Parameters:** None.

**Returns:** A `SecurityReport` containing the aggregated risk level, score, active flags, and optional attestation token.

**Notes:**
- Suspends the caller; safe to call from any dispatcher (Android) or any actor (iOS).
- Completes in < 300 ms at p95 for core checks. Attestation (`enableAttestation = true`) may add network latency on top of this budget.

---

### evaluateCamera()

Evaluate a specific camera device before opening a capture session. Call this before `AVCaptureSession.startRunning()` (iOS) or before `CameraDevice.createCaptureSession()` (Android) to detect virtual cameras, sensor anomalies, or external device flags before any frames are captured.

```kotlin
// Android
fun evaluateCamera(cameraId: String): Set<SecurityFlag>
```

```swift
// iOS
func evaluateCamera(_ device: AVCaptureDevice) -> Set<SecurityFlag>
```

**Parameters:**
- Android — `cameraId: String` — the camera ID string obtained from `CameraManager.getCameraIdList()`.
- iOS — `device: AVCaptureDevice` — the capture device instance obtained from `AVCaptureDevice.DiscoverySession` or `AVCaptureDevice.default(for:)`.

**Returns:** A set of `SecurityFlag` values raised by the camera checks. An empty set means no anomalies were detected.

**Notes:** This is a synchronous call. It does not start a capture session or consume camera resources.

---

### startCaptureWindow()

Signal the start of a face capture window for sensor-motion analysis.

```kotlin
// Android
fun startCaptureWindow()
```

```swift
// iOS
func startCaptureWindow()
```

**Parameters:** None.

**Returns:** Nothing.

**Notes:**
- Must be called from the same thread (Android) or actor (iOS) as `stopCaptureWindow()`.
- Calling this while a window is already open resets the sample buffer — previously submitted frames are discarded.
- Pair every call to `startCaptureWindow()` with a corresponding call to `stopCaptureWindow()`.

---

### stopCaptureWindow()

Signal the end of a capture window and retrieve sensor-derived flags.

```kotlin
// Android
fun stopCaptureWindow(): Set<SecurityFlag>
```

```swift
// iOS
func stopCaptureWindow() -> Set<SecurityFlag>
```

**Parameters:** None.

**Returns:** A set of `SecurityFlag` values derived from sensor motion data collected during the capture window.

**Notes:**
- Must be called from the same thread (Android) or actor (iOS) as `startCaptureWindow()`.
- **Android only:** throws `IllegalStateException` in debug builds if called without a prior `startCaptureWindow()`. In release builds the call is a no-op and returns an empty set.
- **iOS:** no exception is thrown; calling without a prior `startCaptureWindow()` returns an empty set on both debug and release builds.

---

### submitFrame()

Submit a camera frame for face motion analysis during an active capture window.

```kotlin
// Android
fun submitFrame(bitmap: android.graphics.Bitmap)
```

```swift
// iOS
func submitFrame(_ pixelBuffer: CVPixelBuffer)
```

**Parameters:**
- Android — `bitmap: android.graphics.Bitmap` — the camera frame. Should be the most recent frame from the capture session.
- iOS — `pixelBuffer: CVPixelBuffer` — the camera frame from `AVCaptureVideoDataOutputSampleBufferDelegate` or an equivalent source.

**Returns:** Nothing.

**Notes:**
- Must be called between `startCaptureWindow()` and `stopCaptureWindow()`. Frames submitted outside an active capture window are silently ignored.
- The frame is not retained after the call returns; the caller retains ownership.

---

### evaluateLiveness()

Evaluate passive liveness for a single frame. Crops the largest detected face, runs inference, and returns flags.

```kotlin
// Android
suspend fun evaluateLiveness(bitmap: android.graphics.Bitmap): Set<SecurityFlag>
```

```swift
// iOS
func evaluateLiveness(_ pixelBuffer: CVPixelBuffer) async -> Set<SecurityFlag>
```

**Parameters:**
- Android — `bitmap: android.graphics.Bitmap` — the frame to evaluate.
- iOS — `pixelBuffer: CVPixelBuffer` — the frame to evaluate.

**Returns:** A set of `SecurityFlag` values. Specifically:
- Returns `{SecurityFlag.LIVENESS_CHECK_FAILED}` if the liveness score is below 0.5 or no face is detected in the frame.
- Returns an empty set if `SecurityConfig.enableLiveness` is `false` or `SecurityConfig.livenessModelPath` is `null` / `nil`.
- Returns an empty set if liveness passes.

**Notes:**
- Suspends while the ML model runs inference; do not call on the main thread without a coroutine scope (Android) or outside an async context (iOS).
- Requires `enableLiveness = true` and a valid `livenessModelPath` in `SecurityConfig`; otherwise the call is a no-op that returns an empty set immediately.

---

### startLivenessChallenge()

Run an active liveness challenge. Requires `enableLiveness = true`.

```kotlin
// Android
suspend fun startLivenessChallenge(
    frameProvider: suspend () -> android.graphics.Bitmap?
): io.idnow.sentinel.liveness.ChallengeResult
```

```swift
// iOS
func startLivenessChallenge(frameStream: AsyncStream<CMSampleBuffer>) async -> ChallengeResult
```

**Parameters:**
- Android — `frameProvider: suspend () -> Bitmap?` — a suspend callback called repeatedly by the evaluator to obtain successive camera frames. Return `null` to signal end-of-stream.
- iOS — `frameStream: AsyncStream<CMSampleBuffer>` — an async stream of `CMSampleBuffer` frames. The evaluator consumes the stream until the challenge is resolved or times out.

**Returns:** A `ChallengeResult` indicating success, failure, or timeout. See [Section 8](#8-liveness-types) for the full type definition.

**Notes:**
- The frame delivery mechanism is fundamentally different between platforms. Android uses a pull-based suspend callback; iOS uses a push-based `AsyncStream`. Design your camera pipeline accordingly.
- iOS returns `.timeout` immediately if `enableLiveness` is `false`.
- Android: calling without `enableLiveness = true` in `SecurityConfig` results in a `ChallengeResult.Timeout`.
- The challenge type (blink, head turn, smile) is selected randomly by the evaluator on each call.

---

### release()

Release resources held by the evaluator.

```kotlin
// Android
fun release()
```

```swift
// iOS — Not available on iOS — ARC and deinit handle resource cleanup automatically.
```

**Parameters:** None.

**Returns:** Nothing.

**Notes:**
- **Android only.** Call this when the evaluator will no longer be used — typically in `Activity.onDestroy()` or `ViewModel.onCleared()`. Releases resources such as the MLKit face detector.
- **iOS:** there is no `release()` method. Swift ARC and `deinit` handle all cleanup; no explicit teardown is required.
- After calling `release()` on Android, calling any other method on the evaluator produces undefined behaviour.

---

## 2. SecurityConfig

Immutable configuration passed to the evaluator at construction. Both platforms provide `SecurityConfig` but with different property names where the underlying platform concept differs.

- Android: `data class SecurityConfig` — use named constructor arguments or copy-with-modification via `.copy()`.
- iOS: `public struct SecurityConfig` — use the memberwise initialiser with default argument overrides.

### Property Reference

| Concept | Android property | iOS property | Default | Notes |
|---|---|---|---|---|
| Root / jailbreak check | `enableRootCheck: Boolean` | `enableJailbreakCheck: Bool` | `true` | Android checks for root; iOS checks for jailbreak. |
| Emulator / simulator check | `enableEmulatorCheck: Boolean` | `enableSimulatorCheck: Bool` | `true` | Android detects emulators; iOS detects simulators. |
| Tamper check | `enableTamperCheck: Boolean` | `enableTamperCheck: Bool` | `true` | APK/IPA integrity and signature verification. |
| Camera check | `enableCameraCheck: Boolean` | `enableCameraCheck: Bool` | `true` | Virtual camera and sensor anomaly detection. |
| Network check | `enableNetworkCheck: Boolean` | `enableNetworkCheck: Bool` | `true` | VPN, proxy, and certificate anomaly checks. |
| Screen check | `enableScreenCheck: Boolean` | `enableScreenCheck: Bool` | `true` | Screen recording and mirroring detection. |
| Sensor check | `enableSensorCheck: Boolean` | `enableSensorCheck: Bool` | `true` | Motion sensor anomaly detection. |
| Attestation | `enableAttestation: Boolean` | `enableAttestation: Bool` | `false` | Opt-in. Requires Play Integrity (Android) or App Attest (iOS). |
| APK signature | `expectedSignatureSha256: String?` | — | `null` | Android only. SHA-256 hex of the expected signing certificate. |
| Pinned certificates | `pinnedCertificates: List<String>` | `pinnedCertificateSHA256: [String]` | `[]` / `[]` | Property names differ. Values are SHA-256 base64 public key hashes. See [Section 7](#7-networksecurityhelper). |
| Pinned hostname | `pinnedHostname: String` | — | `"*.idnow.io"` | Android only. Wildcard hostname applied to all pins. iOS pins are applied per-challenge at the `URLSession` delegate level. |
| Attestation nonce | `attestationNonce: String?` | `attestationNonce: Data?` | `null` / `nil` | Type differs: `String` on Android, `Data` on iOS. |
| Liveness | `enableLiveness: Boolean` | `enableLiveness: Bool` | `false` | Opt-in. Required for `evaluateLiveness()` and `startLivenessChallenge()`. |
| Liveness model path | `livenessModelPath: String?` | `livenessModelPath: String?` | `null` / `nil` | Path to the `.tflite` (Android) or `.mlmodel` (iOS) file. |

---

## 3. SecurityPolicy

Immutable runtime policy applied when interpreting the report. Pass to `isBlocked()` after evaluation.

- Android: `data class SecurityPolicy`
- iOS: `public struct SecurityPolicy`

### Properties

#### blockLevel

```kotlin
// Android
val blockLevel: RiskLevel = RiskLevel.HIGH
```

```swift
// iOS
let blockLevel: RiskLevel = .high
```

Reports at this level or above are considered blocked when passed to `isBlocked()`. Defaults to `HIGH`, meaning `HIGH` and `CRITICAL` reports block. Set to `CRITICAL` to only block on the most severe findings, or `MEDIUM` to be more conservative.

#### ignoredFlags

```kotlin
// Android
val ignoredFlags: Set<SecurityFlag> = emptySet()
```

```swift
// iOS
let ignoredFlags: Set<SecurityFlag> = []
```

Flags listed here are excluded from scoring before `isBlocked()` is evaluated. Use this for known-acceptable conditions in controlled environments (e.g. ignoring emulator flags in a CI environment). Has no effect on the `flags` set stored in `SecurityReport` — the report always contains the raw detected flags regardless of the policy.

#### customWeights

```kotlin
// Android
val customWeights: Map<SecurityFlag, Int> = emptyMap()
```

```swift
// iOS
let customWeights: [SecurityFlag: Int] = [:]
```

Per-flag weight overrides used by `ScoreEngine` when computing the risk score. Keys are `SecurityFlag` values; values are non-negative integers. Flags not listed here use their built-in default weights. An empty map (the default) means all default weights apply.

---

## 4. SecurityReport

Immutable result of one `evaluate()` call.

- Android: `data class SecurityReport`
- iOS: `public struct SecurityReport`

### Fields

#### level

```kotlin
// Android
val level: RiskLevel
```

```swift
// iOS
let level: RiskLevel
```

The aggregated risk level for this evaluation. Computed by `ScoreEngine` from the score, subject to override rules for certain critical flags. See `docs/security-flags.md` for override details.

#### score

```kotlin
// Android
val score: Int
```

```swift
// iOS
let score: Int
```

Numeric risk score in the range 0–100. Higher values indicate greater risk. See [Section 5](#5-risklevel) for the score-to-level mapping.

#### flags

```kotlin
// Android
val flags: Set<SecurityFlag>
```

```swift
// iOS
let flags: Set<SecurityFlag>
```

The complete set of `SecurityFlag` values raised during evaluation. This is the raw detection output before any policy filtering. Flags listed in `SecurityPolicy.ignoredFlags` are still present here; they are excluded only during scoring.

#### attestationToken

```kotlin
// Android
val attestationToken: String?    // null if attestation disabled or failed
```

```swift
// iOS
let attestationToken: Data?      // nil if attestation disabled or failed
```

The raw attestation payload returned by the platform attestation service.
- Android (Play Integrity): a JWT `String`.
- iOS (App Attest): raw assertion `Data`.
- `null` / `nil` when `enableAttestation` is `false` or when attestation fails.

#### timestamp / timestampMs

```kotlin
// Android
val timestampMs: Long            // Unix epoch milliseconds (System.currentTimeMillis())
```

```swift
// iOS
let timestamp: Date              // Date instance set at evaluation time
```

The time at which the evaluation was completed.
- Android: `Long` epoch milliseconds, compatible with `java.util.Date(timestampMs)`.
- iOS: a `Date` value.

### Methods

#### isBlocked()

Returns `true` if this report's risk level meets or exceeds `policy.blockLevel`.

```kotlin
// Android
fun isBlocked(policy: SecurityPolicy): Boolean
```

```swift
// iOS
func isBlocked(by policy: SecurityPolicy) -> Bool
```

**Parameters:**
- Android — `policy: SecurityPolicy` — the policy to evaluate against; passed as an unlabeled argument.
- iOS — `by policy: SecurityPolicy` — the policy to evaluate against; the `by` argument label is part of the public API and must be included at the call site: `report.isBlocked(by: policy)`.

**Returns:** `true` if `report.level >= policy.blockLevel`; `false` otherwise.

---

## 5. RiskLevel

Values in ascending severity order: `LOW`, `MEDIUM`, `HIGH`, `CRITICAL`.

```kotlin
// Android
enum class RiskLevel { LOW, MEDIUM, HIGH, CRITICAL }
```

```swift
// iOS
public enum RiskLevel: Int, Comparable {
    case low = 0
    case medium = 1
    case high = 2
    case critical = 3
}
```

### Ordinal Stability Contract

`LOW(0) < MEDIUM(1) < HIGH(2) < CRITICAL(3)`. The `>=` comparison in `isBlocked()` relies on this ordering. Reordering these values is a breaking change requiring a MAJOR version bump.

On iOS, `RiskLevel` conforms to `Comparable` via its `Int` raw value, making `>=` and `<` available directly. On Android, `Enum.ordinal` provides the same ordering guarantee; the `>=` operator on enum values delegates to ordinal comparison.

### Score Ranges

| Score | Level |
|---|---|
| 0 – 14 | `LOW` |
| 15 – 29 | `MEDIUM` |
| 30 – 54 | `HIGH` |
| 55 – 100 | `CRITICAL` |

Certain flags trigger a level override regardless of the numeric score — see `docs/security-flags.md` for the full override table.

---

## 6. UISecurityHelper

UI hardening utilities. Separated from the evaluator contract — UI hardening has no relation to evaluation logic.

The two platforms expose different APIs reflecting their different UI security models:
- **Android** (`object UISecurityHelper`): window-flag and touch-filtering helpers.
- **iOS** (`public final class UISecurityHelper`): screen-capture observation via `UIScreen.capturedDidChangeNotification`.

---

### Android

#### secureWindow()

Apply `FLAG_SECURE` to an Activity window, preventing screenshots and screen recording of the window's content.

```kotlin
// Android
fun secureWindow(activity: Activity)
```

**Parameters:**
- `activity: Activity` — the activity whose window should be secured.

**Returns:** Nothing.

**Notes:** Must be called **before** `Activity.setContentView()`. If called after content is set, the flag is still applied but some devices may not honour it retroactively for the current frame.

---

#### secureView()

Enable touch filtering on a security-sensitive view to prevent tapjacking.

```kotlin
// Android
fun secureView(view: View)
```

**Parameters:**
- `view: View` — the view to protect.

**Returns:** Nothing.

**Notes:** Sets `View.filterTouchesWhenObscured = true`. Touch events delivered to this view while it is obscured by another window (e.g. a system overlay) are discarded. Apply to any view that accepts sensitive input such as a PIN field or capture button.

---

### iOS

#### startCaptureObserver()

Observe `UIScreen` capture state changes. Called with `true` when screen capture starts, `false` when it ends.

```swift
// iOS
@MainActor
func startCaptureObserver(onChange: @escaping (Bool) -> Void)
```

**Parameters:**
- `onChange: (Bool) -> Void` — closure called on the main queue whenever capture state changes.

**Returns:** Nothing.

**Notes:** Must be called on the main actor. Use this to blur or hide sensitive UI when a screen recording starts.

---

#### stopCaptureObserver()

Stop observing screen capture state changes and remove the notification observer.

```swift
// iOS
@MainActor
func stopCaptureObserver()
```

**Parameters:** None.

**Returns:** Nothing.

**Notes:** Must be called on the main actor. Call this from `deinit` or when the observing object is torn down to avoid a notification leak.

---

## 7. NetworkSecurityHelper

Certificate pinning helper. Separated from the evaluator contract — HTTP client construction is infrastructure, not evaluation logic.

The two platforms use different HTTP stacks and therefore expose different APIs:
- **Android** (`class NetworkSecurityHelper`): wraps OkHttp 4.x `CertificatePinner`.
- **iOS** (`public final class NetworkSecurityHelper`): wraps `URLSession` with a custom `URLSessionDelegate` that performs SHA-256 public key pinning.

Both are constructed with a `SecurityConfig` instance.

---

### Android — createPinnedOkHttpClient()

```kotlin
// Android
fun createPinnedOkHttpClient(): OkHttpClient
```

**Returns:** An `OkHttpClient` configured with a `CertificatePinner` for `SecurityConfig.pinnedHostname`. Returns a plain `OkHttpClient()` (no pinning) if `SecurityConfig.pinnedCertificates` is empty.

**Notes:**
- Each entry in `pinnedCertificates` must be a SHA-256 base64 hash of the server's SubjectPublicKeyInfo (public key), **without** the `sha256/` prefix — the helper prepends it automatically before passing to `CertificatePinner`.
- Pins are applied to the `pinnedHostname` value (default `*.idnow.io`). The wildcard matches one subdomain level only, consistent with OkHttp wildcard semantics.
- Supply at least 2 pins (one leaf certificate, one backup) to allow certificate rotation without requiring an app update.

---

### iOS — createPinnedURLSession()

```swift
// iOS
func createPinnedURLSession() -> URLSession
```

**Returns:** A `URLSession` configured with a `PinningDelegate` that validates the server's public key hash against `SecurityConfig.pinnedCertificateSHA256`. Returns `URLSession(configuration: .default)` (no pinning) if `pinnedCertificateSHA256` is empty.

**Notes:**
- Each entry in `pinnedCertificateSHA256` must be the SHA-256 base64 hash of the **raw public key bytes** returned by `SecKeyCopyExternalRepresentation` — this is NOT the DER-encoded SubjectPublicKeyInfo. The delegate calls `SecCertificateCopyKey` then `SecKeyCopyExternalRepresentation` on the leaf certificate from the live `SecTrust`, hashes those raw bytes, and compares against the pinned set.
- iOS does not require a hostname parameter; the pinning delegate is invoked for any server trust challenge that the session receives.
- Supply at least 2 hashes (leaf + backup) to allow certificate rotation without an app update.

> **Warning:** Android (OkHttp SPKI) and iOS (raw key bytes) produce **different** pin hashes for the same certificate. Do not share pin values between platforms.

### Pin Extraction

The two platforms hash different byte sequences, so pin values must be extracted separately for each.

#### Android

OkHttp 4.x performs SPKI pinning. Use this command to extract the pin from a PEM certificate:

```bash
openssl x509 -in cert.pem -pubkey -noout | \
  openssl pkey -pubin -outform der | \
  openssl dgst -sha256 -binary | \
  base64
```

The output is the value to place in `pinnedCertificates`.

#### iOS

The iOS `NetworkSecurityHelper` hashes the raw public key bytes returned by `SecKeyCopyExternalRepresentation`, not the full SPKI structure. For EC P-256 keys (65-byte uncompressed point), you can approximate those bytes with:

```bash
# Extracts raw EC P-256 public key bytes (65-byte uncompressed format) and computes SHA-256.
# Matches what SecKeyCopyExternalRepresentation returns for EC P-256 keys.
openssl x509 -in cert.pem -noout -pubkey | \
  openssl ec -pubin -outform DER 2>/dev/null | tail -c 65 | \
  openssl dgst -sha256 -binary | \
  base64
```

The output is the value to place in `pinnedCertificateSHA256`.

> **Warning:** The command above works only for EC P-256 keys (65-byte uncompressed format). For RSA keys the byte layout returned by `SecKeyCopyExternalRepresentation` differs from what `tail -c` can reliably extract — use Apple's `CryptoKit` or `Security` framework directly to obtain the identical bytes.

> **Note:** Because Android pins SPKI bytes and iOS pins raw key bytes, the hash values will differ even for the same certificate. Always derive pin values independently for each platform.

---

## 8. Liveness Types

Both platforms share the same liveness result concepts. Android uses a sealed class in the `io.idnow.sentinel.liveness` subpackage; iOS uses top-level enums with no subpackage.

**Import note:**
- Android: `import io.idnow.sentinel.liveness.*` — liveness types live in a separate package from `io.idnow.sentinel.*` and require their own import.
- iOS: no subpackage; `ChallengeResult` and `ChallengeType` are top-level types available as soon as `import Sentinel` is present.

---

### ChallengeResult

Represents the outcome of a `startLivenessChallenge()` call.

```kotlin
// Android — io.idnow.sentinel.liveness
sealed class ChallengeResult {
    data class Success(val challengeType: ChallengeType) : ChallengeResult()
    data class Failure(val flag: SecurityFlag) : ChallengeResult()
    object Timeout : ChallengeResult()
}
```

```swift
// iOS
public enum ChallengeResult {
    case success(ChallengeType)
    case failure(SecurityFlag)
    case timeout
}
```

| Case | Android | iOS | Meaning |
|---|---|---|---|
| Success | `ChallengeResult.Success(challengeType)` | `.success(challengeType)` | Challenge completed; `challengeType` identifies which gesture was verified. |
| Failure | `ChallengeResult.Failure(flag)` | `.failure(flag)` | Challenge failed; `flag` identifies the specific liveness flag raised. |
| Timeout | `ChallengeResult.Timeout` | `.timeout` | Challenge did not complete within the time limit, or `enableLiveness` is `false`. |

---

### ChallengeType

Identifies the gesture required by a liveness challenge.

```kotlin
// Android
enum class ChallengeType { BLINK, TURN_LEFT, TURN_RIGHT, SMILE }
```

```swift
// iOS
public enum ChallengeType: CaseIterable {
    case blink, turnLeft, turnRight, smile
}
```

| Gesture | Android | iOS |
|---|---|---|
| Blink | `BLINK` | `.blink` |
| Turn left | `TURN_LEFT` | `.turnLeft` |
| Turn right | `TURN_RIGHT` | `.turnRight` |
| Smile | `SMILE` | `.smile` |

The iOS `ChallengeType` conforms to `CaseIterable`, allowing iteration over all challenge types (e.g. for UI labelling or random selection in tests). The Android enum provides the same capability via `ChallengeType.values()`.
