# Sentinel Security Flags Reference

## 1. Overview

Sentinel emits **security flags** — discrete threat signals produced by each module during an
evaluation. Flags are aggregated by `ScoreEngine` into an integer score (0–100) and a
`RiskLevel` (`LOW` / `MEDIUM` / `HIGH` / `CRITICAL`).

| Platform | Flag count |
|----------|-----------|
| Android  | 25        |
| iOS      | 24        |

The only Android-only flag is `DEVICE_ROOTED`. iOS has no equivalent concept — jailbreak
detection covers the analogous threat on that platform. All other 24 flag concepts exist on
both platforms, though some enum names differ between Kotlin and Swift (see master table below).

---

## 2. Master Flag Table

| Concept | Android enum | iOS case | Module | Default Weight | Platform | Notes |
|---|---|---|---|---|---|---|
| Device rooted | `DEVICE_ROOTED` | — | DeviceIntegrity | 40 | Android only | |
| Device jailbroken | `DEVICE_JAILBROKEN` | `deviceJailbroken` | DeviceIntegrity | 40 | Both | |
| Emulator / simulator | `DEVICE_EMULATOR` | `deviceSimulator` | DeviceIntegrity | 25 | Both | Different names per platform |
| App tampered | `APP_TAMPERED` | `appTampered` | DeviceIntegrity | 40 | Both | Always forces CRITICAL |
| Frida detected | `FRIDA_DETECTED` | `fridaDetected` | DeviceIntegrity | 35 | Both | Always forces >= HIGH |
| Xposed detected | `XPOSED_DETECTED` | `xposedDetected` | DeviceIntegrity | 30 | Android | iOS enum exists; only emitted on Android |
| Substrate detected | `SUBSTRATE_DETECTED` | `substrateDetected` | DeviceIntegrity | 30 | iOS | Android enum exists; only emitted on iOS |
| Debugger attached | `DEBUGGER_ATTACHED` | `debuggerAttached` | DeviceIntegrity | 30 | Both | |
| Device integrity failed | `DEVICE_INTEGRITY_FAILED` | `deviceIntegrityFailed` | PlatformAttestation | 40 | Both | Always forces >= HIGH; only fires when `enableAttestation = true` |
| Bootloader unlocked | `BOOTLOADER_UNLOCKED` | `bootloaderUnlocked` | DeviceIntegrity | 25 | Both | |
| USB debugging enabled | `USB_DEBUGGING_ENABLED` | `usbDebuggingEnabled` | DeviceIntegrity | 10 | Both | |
| Development build | `DEVELOPMENT_BUILD` | `developmentBuild` | DeviceIntegrity | 15 | Both | |
| Virtual camera | `VIRTUAL_CAMERA` | `virtualCamera` | CameraIntegrity | 30 | Both | Forces >= HIGH when combined with any other flag |
| Camera metadata suspicious | `CAMERA_METADATA_SUSPICIOUS` | `cameraMetadataSuspicious` | CameraIntegrity | 20 | Both | |
| Video injection suspected | `VIDEO_INJECTION_SUSPECTED` | `videoInjectionSuspected` | CameraIntegrity | 30 | Both | |
| Liveness check failed | `LIVENESS_CHECK_FAILED` | `livenessCheckFailed` | Liveness | 35 | Both | Only fires when `enableLiveness = true` |
| Proxy detected | `PROXY_DETECTED` | `proxyDetected` | NetworkIntegrity | 15 | Both | High false-positive risk |
| VPN active | `VPN_ACTIVE` | `vpnActive` | NetworkIntegrity | 10 | Both | Very high false-positive risk |
| User CA installed | `USER_CA_INSTALLED` | `userCaInstalled` | NetworkIntegrity | 20 | Both | |
| Screen captured | `SCREEN_CAPTURED` | `screenCaptured` | ScreenIntegrity | 20 | Both | |
| Overlay detected | `OVERLAY_DETECTED` | `overlayDetected` | ScreenIntegrity | 15 | Both | |
| Accessibility active | `ACCESSIBILITY_ACTIVE` | `accessibilityActive` | ScreenIntegrity | 10 | Both | High false-positive risk |
| Sensor hardware missing | `SENSOR_HARDWARE_MISSING` | `sensorHardwareMissing` | SensorIntegrity | 20 | Both | |
| Sensor static values | `SENSOR_STATIC_VALUES` | `sensorStaticValues` | SensorIntegrity | 25 | Both | |
| Device stationary during capture | `DEVICE_STATIONARY_DURING_CAPTURE` | `deviceStationaryDuringCapture` | SensorIntegrity | 15 | Both | |

---

## 3. Flag Descriptions

### Device Integrity

**`DEVICE_ROOTED`** [Android only]
SuperSU/Magisk binaries detected, `su` binary in PATH, or `test-keys` in build fingerprint.
False-positive risk: Low (custom ROM without root).
Recommended response: **Block**.

---

**`DEVICE_JAILBROKEN` / `deviceJailbroken`** [Both]
Cydia/Sileo/unc0ver paths detected (iOS); root indicators on Android.
False-positive risk: Low.
Recommended response: **Block**.

---

**`DEVICE_EMULATOR` / `deviceSimulator`** [Both]
Build props match known emulator values (Android); simulator environment variable set (iOS).
False-positive risk: None in production.
Recommended response: **Block**.

---

**`APP_TAMPERED` / `appTampered`** [Both]
APK signature SHA-256 does not match `expectedSignatureSha256` (Android); code signature
invalid (iOS). Only fires if `expectedSignatureSha256` is configured. Always forces `CRITICAL`.
False-positive risk: Low (only fires if misconfigured).
Recommended response: **Block**.

---

**`FRIDA_DETECTED` / `fridaDetected`** [Both]
Frida server port (27042) open or Frida agent found in memory maps. Always forces
`RiskLevel.HIGH` or above.
False-positive risk: Very low.
Recommended response: **Block**.

---

**`XPOSED_DETECTED` / `xposedDetected`** [Android]
XposedBridge class or LSPosed found in loaded modules. iOS enum exists but is not emitted
by the current iOS module.
False-positive risk: Low.
Recommended response: **Block**.

---

**`SUBSTRATE_DETECTED` / `substrateDetected`** [iOS]
MobileSubstrate / libhooker dylibs present in process. Emitted only on iOS; Android enum
exists but is not emitted by the current Android module.
False-positive risk: Low.
Recommended response: **Block**.

---

**`DEBUGGER_ATTACHED` / `debuggerAttached`** [Both]
`ptrace` anti-debug check or `sysctl PT_DENY_ATTACH` triggered.
False-positive risk: Low in release builds.
Recommended response: **Block**.

---

**`BOOTLOADER_UNLOCKED` / `bootloaderUnlocked`** [Both]
Android `ro.boot.verifiedbootstate != green`.
False-positive risk: Low.
Recommended response: **Warn** (may be a legitimate developer device).

---

**`USB_DEBUGGING_ENABLED` / `usbDebuggingEnabled`** [Both]
ADB flag set in developer options.
False-positive risk: Medium — developers commonly leave this on.
Recommended response: **Log only** or suppress for internal users.

---

**`DEVELOPMENT_BUILD` / `developmentBuild`** [Both]
`BuildConfig.DEBUG == true` (Android) / debug entitlement present (iOS).
False-positive risk: Expected in dev/QA builds.
Recommended response: **Log only**.

---

**`DEVICE_INTEGRITY_FAILED` / `deviceIntegrityFailed`** [Both]
Play Integrity verdict is `FAILS_BASIC_INTEGRITY` (Android) / App Attest assertion fails
(iOS). Only fires when `enableAttestation = true`. Always forces `RiskLevel.HIGH`.
Recommended response: **Block**.

---

### Camera Integrity

**`VIRTUAL_CAMERA` / `virtualCamera`** [Both]
`LENS_FACING_EXTERNAL` camera detected (Android) / `AVCaptureDevice.deviceType == .external`
(iOS). Forces `RiskLevel.HIGH` when combined with any other flag.
False-positive risk: Very low.
Recommended response: **Block**.

---

**`CAMERA_METADATA_SUSPICIOUS` / `cameraMetadataSuspicious`** [Both]
Sensor physical dimensions, pixel array size, or hardware level inconsistent with real device
profiles.
False-positive risk: Low (unusual OEM cameras).
Recommended response: **Warn**.

---

**`VIDEO_INJECTION_SUSPECTED` / `videoInjectionSuspected`** [Both]
Frame timestamps non-monotonic, identical frames detected, or inter-frame timing coefficient
of variation < 1%.
False-positive risk: Low.
Recommended response: **Block**.

---

### Network Integrity

**`PROXY_DETECTED` / `proxyDetected`** [Both]
System HTTP proxy set.
False-positive risk: **High** — corporate environments, privacy proxies, Charles/Proxyman
during development.
Recommended response: **Log only** or suppress for corporate users.

---

**`VPN_ACTIVE` / `vpnActive`** [Both]
VPN network interface detected.
False-positive risk: **Very high** — common for privacy-conscious users and corporate devices.
Recommended response: **Log only** or add to `SecurityPolicy.ignoredFlags`.

---

**`USER_CA_INSTALLED` / `userCaInstalled`** [Both]
User-trusted CA certificate found in the trust store.
False-positive risk: Medium — enterprise MDM deployments.
Recommended response: **Warn**.

---

### Screen Integrity

**`SCREEN_CAPTURED` / `screenCaptured`** [Both]
`FLAG_SECURE` bypass detected or screen recording active.
False-positive risk: Low.
Recommended response: **Warn**.

---

**`OVERLAY_DETECTED` / `overlayDetected`** [Both]
Accessibility overlay or draw-over-other-apps permission active.
False-positive risk: Medium — legitimate accessibility apps.
Recommended response: **Warn** or suppress if `ACCESSIBILITY_ACTIVE` is also suppressed.

---

**`ACCESSIBILITY_ACTIVE` / `accessibilityActive`** [Both]
Accessibility service with elevated permissions detected.
False-positive risk: **High** — screen readers, voice control users.
Recommended response: **Log only** or add to `SecurityPolicy.ignoredFlags`.

---

### Sensor Integrity

**`SENSOR_HARDWARE_MISSING` / `sensorHardwareMissing`** [Both]
Accelerometer or gyroscope absent from the sensor manager.
False-positive risk: Very low on real phones.
Recommended response: **Block** (injection devices typically lack real sensors).

---

**`SENSOR_STATIC_VALUES` / `sensorStaticValues`** [Both]
Sensor readings do not change over a sampling window — characteristic of an emulator or
injected stream.
False-positive risk: Low.
Recommended response: **Block**.

---

**`DEVICE_STATIONARY_DURING_CAPTURE` / `deviceStationaryDuringCapture`** [Both]
Accelerometer variance below threshold during the capture window — device is not held
naturally.
False-positive risk: Medium — tripod use, desk placement.
Recommended response: **Warn** (product decision: hard block or soft flag).

---

### Liveness

**`LIVENESS_CHECK_FAILED` / `livenessCheckFailed`** [Both]
Passive liveness model score < 0.5, or no face detected in frame. Only fires when
`enableLiveness = true` and a model path is configured.
False-positive risk: Low with a trained model.
Recommended response: **Block** (allow retry).

---

## 4. Score Engine

### How the score is computed

1. Each active flag contributes its default weight to the score (see master table above).
2. `SecurityPolicy.ignoredFlags` are excluded before scoring.
3. `SecurityPolicy.customWeights` overrides per-flag weights where specified.
4. Score is capped at 100: `score = min(activeFlags.sumOf { weights[it] }, 100)`.

### RiskLevel thresholds

Source: `ScoreEngine.kt` `levelFromScore`.

| Score range | RiskLevel  |
|-------------|------------|
| 0 – 14      | `LOW`      |
| 15 – 29     | `MEDIUM`   |
| 30 – 54     | `HIGH`     |
| >= 55       | `CRITICAL` |

### Override rules

These rules elevate `RiskLevel` above what the score alone would produce. The integer score
is not modified.

| Condition | Resulting RiskLevel |
|-----------|---------------------|
| `APP_TAMPERED` present | Always `CRITICAL` |
| `FRIDA_DETECTED` present | At least `HIGH` |
| `DEVICE_INTEGRITY_FAILED` present | At least `HIGH` |
| `VIRTUAL_CAMERA` + any other flag present | At least `HIGH` |

---

## 5. Customisation Guide

Use `SecurityPolicy` to adapt Sentinel's behaviour to your user population without weakening
security for genuine threats.

### Common scenarios

| Scenario | Recommended action |
|---|---|
| Corporate users behind VPN | `ignoredFlags = setOf(SecurityFlag.VPN_ACTIVE)` / `[.vpnActive]` |
| Accessibility-dependent app | `ignoredFlags = setOf(SecurityFlag.ACCESSIBILITY_ACTIVE)` / `[.accessibilityActive]` |
| Internal QA / development builds | `ignoredFlags = setOf(USB_DEBUGGING_ENABLED, DEVELOPMENT_BUILD)` |
| High-value transaction — raise sensitivity | `customWeights = mapOf(PROXY_DETECTED to 30)` |
| Soft-block on stationary device | Set `blockLevel = CRITICAL` and warn on `DEVICE_STATIONARY_DURING_CAPTURE` in your UI |

> **Important:** Never suppress `APP_TAMPERED`, `FRIDA_DETECTED`, `DEVICE_ROOTED`, or
> `DEVICE_JAILBROKEN` via `ignoredFlags` in a production environment.

### Android example

```kotlin
val policy = SecurityPolicy(
    ignoredFlags = setOf(SecurityFlag.VPN_ACTIVE, SecurityFlag.ACCESSIBILITY_ACTIVE),
    customWeights = mapOf(SecurityFlag.PROXY_DETECTED to 30),
    blockLevel = RiskLevel.HIGH
)
val config = SecurityConfig()
val evaluator: SecurityEvaluatorContract = SecurityEvaluator(context, config)
val report = evaluator.evaluate()
if (report.isBlocked(policy)) { /* abort */ }
```

### iOS example

```swift
let policy = SecurityPolicy(
    ignoredFlags: [.vpnActive, .accessibilityActive],
    customWeights: [.proxyDetected: 30],
    blockLevel: .high
)
let config = SecurityConfig()
let evaluator: SecurityEvaluating = SecurityEvaluator(config: config)
let report = await evaluator.evaluate()
if report.isBlocked(by: policy) { /* abort */ }
```
