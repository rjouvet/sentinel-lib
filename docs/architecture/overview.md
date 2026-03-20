# Sentinel Architecture Overview

Entry point for IDnow internal engineers. This document describes the high-level structure of the Sentinel security library. For the full specification, see [mobile-security-anti-fraud-architecture.md](mobile-security-anti-fraud-architecture.md).

---

## 1. Design Philosophy

Three non-negotiable constraints shape every decision in this library:

1. **Adversarial runtime** — every check assumes a potentially hostile process. Hooks, patches, and memory inspection are expected. Detection logic must remain meaningful even when parts of the runtime are compromised.

2. **Performance budget** — the entire `evaluate()` call must complete in under 300 ms. Any check that risks exceeding this budget must either be made async or be time-bounded at the module level.

3. **Zero PII** — the library must be incapable of collecting, persisting, or transmitting personal data. `SecurityReport` contains only an integer score and an enum set of flags. No identifiers, no biometric data, no device IDs leave the evaluation pipeline.

---

## 2. Layer Diagram

```mermaid
graph TD
  A["Native C++ Layer<br/>native_checker.cpp / string_vault.h<br/>JNI — root of trust"] --> B["Kotlin / Swift Module Layer<br/>DeviceIntegrity · CameraIntegrity · NetworkIntegrity<br/>ScreenIntegrity · SensorIntegrity · PlatformAttestation · Liveness"]
  B --> C["Aggregation Layer — internal<br/>SignalAggregator → ScoreEngine → PolicyEvaluator"]
  C --> D["Public API<br/>SecurityEvaluatorContract / SecurityEvaluating"]
```

`SignalAggregator`, `ScoreEngine`, and `PolicyEvaluator` are **internal** types and are not part of the public API surface. Host SDK integrators interact only with `SecurityEvaluatorContract` (Android) and `SecurityEvaluating` (iOS).

---

## 3. Module Map

| Module | Platform | Flags Emitted | Key Notes |
|--------|----------|---------------|-----------|
| DeviceIntegrityModule | Both | `DEVICE_ROOTED` [Android only], `DEVICE_EMULATOR` [Android] / `deviceSimulator` [iOS], `DEVICE_JAILBROKEN` / `deviceJailbroken`, `APP_TAMPERED`, `FRIDA_DETECTED`, `XPOSED_DETECTED`, `SUBSTRATE_DETECTED` [iOS only], `DEBUGGER_ATTACHED`, `BOOTLOADER_UNLOCKED`, `USB_DEBUGGING_ENABLED`, `DEVELOPMENT_BUILD` | JNI/native checks for root, Frida ports, process maps |
| CameraIntegrityModule | Both | `VIRTUAL_CAMERA`, `CAMERA_METADATA_SUSPICIOUS`, `VIDEO_INJECTION_SUSPECTED` | Uses pure-value internal methods to bypass Camera2 API stubs in JVM unit tests |
| NetworkIntegrityModule | Both | `PROXY_DETECTED`, `VPN_ACTIVE`, `USER_CA_INSTALLED` | |
| ScreenIntegrityModule | Both | `SCREEN_CAPTURED`, `OVERLAY_DETECTED`, `ACCESSIBILITY_ACTIVE` | |
| SensorIntegrityModule | Both | `SENSOR_HARDWARE_MISSING`, `SENSOR_STATIC_VALUES`, `DEVICE_STATIONARY_DURING_CAPTURE` | |
| PlatformAttestationModule | Both | `DEVICE_INTEGRITY_FAILED` | Play Integrity [Android] / App Attest [iOS] — opt-in, requires nonce |
| LivenessModule | Both | `LIVENESS_CHECK_FAILED` | Opt-in; model not yet delivered — wired and waiting |

---

## 4. Aggregation Pipeline

The aggregation pipeline has three internal steps:

1. **`SignalAggregator`** — runs all enabled modules in parallel using Kotlin coroutines (`async`/`coroutineScope` on Android, async tasks on iOS). Each enabled module runs in parallel. Android: each module has a `timeoutMs` property (default 150 ms). iOS: a fixed 150 ms timeout is applied per module by `SignalAggregator`. Failed modules return an empty set silently — they do not crash the evaluation. See `SignalAggregator.kt` / `SignalAggregator.swift` for the implementation.

2. **`ScoreEngine`** — receives the merged flag set and computes a risk score (0–100) by summing weighted flag values, capped at 100. Override rules may force `RiskLevel` higher than the score alone would produce: `APP_TAMPERED` always produces `CRITICAL`; `FRIDA_DETECTED` or `DEVICE_INTEGRITY_FAILED` produce at least `HIGH`; `VIRTUAL_CAMERA` combined with any other flag produces at least `HIGH`. The integer score value is not modified by these overrides. See docs/security-flags.md (created separately) for the full weight table.

3. **`PolicyEvaluator`** — applies the caller-supplied `SecurityPolicy` (`ignoredFlags`, `customWeights`, `blockLevel`) to the raw score and flag set, producing the final `SecurityReport` that is returned to the host SDK.

---

## 5. Native Layer

The C++ layer (`native_checker.cpp`) is the root of trust for the most sensitive checks.

Java/Swift-layer hooking frameworks (Xposed, Substrate, Frida) operate by intercepting the managed runtime. They cannot intercept native C code without kernel-level access. All checks that touch file system paths, open socket connections, inspect `/proc` process maps, or read low-level system properties are therefore implemented in `native_checker.cpp` rather than in Kotlin or Swift.

String constants used in native checks — file paths to probe, known injector library names, Frida port ranges — are obfuscated in `string_vault.h` so they do not appear in plaintext in the compiled binary.

Cross-reference: [ADR-001](adrs/ADR-001-native-jni-layer.md)

---

## 6. Testing Strategy

- **JVM unit tests**: 152/152 pass. Run with:
  ```
  ./gradlew :security-lib:testDebugUnitTest
  ```

- **Camera2 pure-value pattern**: Camera2 `Key<T>` static fields (e.g. `CameraCharacteristics.LENS_FACING`) are `null` in Android stub JARs used by JVM unit tests. `CameraIntegrityModule` exposes `internal fun evaluateCharacteristics(facing: Int?, ...)` and `internal fun analyseRawSensorValues(exposures: List<Long>, sensitivities: List<Int>)` that accept primitives. Tests call these internal methods directly, bypassing Camera2 entirely.

- **MockK constraints**: MockK cannot mock JNI `external fun` native methods. Native dependencies are injected via the `NativeBridge` interface (`AndroidBridge` is the production implementation), which MockK can mock normally.

- **Requires physical device**: The following cannot be validated with JVM unit tests and require real hardware — Camera2-dependent paths, JNI native checks, Play Integrity API responses, and sensor variance thresholds (S-029). The test matrix should include Samsung, Xiaomi, and OnePlus devices.

---

## 7. ADR Index

| ADR | Title | Decision |
|-----|-------|----------|
| [ADR-001](adrs/ADR-001-native-jni-layer.md) | Native JNI Layer | Root-of-trust checks run in C++/JNI, not Kotlin/Swift |
| [ADR-002](adrs/ADR-002-async-evaluate-api.md) | Async evaluate() API | `evaluate()` is a suspend fun / async func — never blocks main thread |
| [ADR-003](adrs/ADR-003-module-architecture.md) | Module Architecture | Each detection concern is an independent `SecurityModule` with `check(): Set<SecurityFlag>` |
| [ADR-004](adrs/ADR-004-weighted-scoring-model.md) | Weighted Scoring Model | Flags have integer weights; score is a capped sum; `RiskLevel` derived from thresholds |
| [ADR-005](adrs/ADR-005-attestation-opt-in.md) | Attestation Opt-In | Play Integrity / App Attest are disabled by default; nonce delivery is a host SDK responsibility |
| [ADR-006](adrs/ADR-006-in-process-vs-out-of-process.md) | In-Process vs Out-of-Process | Library runs in-process with the host SDK (no IPC) |
| [ADR-007](adrs/ADR-007-weight-table-native.md) | Weight Table Native | Weight table will move to the native layer in a future version |

---

For the full architecture specification, see [mobile-security-anti-fraud-architecture.md](mobile-security-anti-fraud-architecture.md).
