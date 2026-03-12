# Coder Tasks — Phase 3: Sensor, Developer Mode, Attestation & Policy

**Stories**: S-028, S-029, S-030, S-031, S-032, S-033, S-034, S-035, S-036, S-038, S-039
**Architecture ref**: `docs/architecture/mobile-security-anti-fraud-architecture.md` §3, §6, §10.4
**Prerequisites**: Phase 2 complete. All core modules exist. Scoring engine, `SecurityReport`, `SecurityPolicy` are all implemented.

---

## S-028 — Sensor Hardware Presence Check (Both Platforms)

**Story**: `docs/stories/S-028.md` | **Points**: 2 | **Priority**: Must

### Files to create / modify

```
android/security-lib/src/main/kotlin/com/security/lib/modules/SensorIntegrityModule.kt   [new]
android/security-lib/src/main/kotlin/com/security/lib/SecurityEvaluator.kt               [modify — register module]
ios/SecurityLib/Sources/Swift/Modules/SensorIntegrityModule.swift                         [new]
ios/SecurityLib/Sources/Swift/SecurityEvaluator.swift                                     [modify — register module]
android/.../modules/SensorIntegrityModuleTest.kt                                          [new]
ios/SecurityLibTests/Modules/SensorIntegrityModuleTests.swift                             [new]
```

### Implementation steps

1. **Android `SensorIntegrityModule`** (internal):
   - `isEnabled = config.enableSensorCheck`
   - `check()`: `sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) == null` → `SecurityFlag.SENSOR_HARDWARE_MISSING`; same for `TYPE_ACCELEROMETER`

2. **iOS `SensorIntegrityModule.swift`** (internal):
   - `CMMotionManager.isGyroAvailable == false` OR `isAccelerometerAvailable == false` → `SecurityFlag.sensorHardwareMissing`
   - Store a single `CMMotionManager` instance as a property — shared with S-029 and S-030 to avoid creating multiple motion sessions

3. **Tests**: mock `getDefaultSensor` returning null → flag; returning non-null → no flag; mock `CMMotionManager` with `isGyroAvailable = false` → flag

---

## S-029 — Sensor Static Value Detection (Both Platforms)

**Story**: `docs/stories/S-029.md` | **Points**: 3 | **Priority**: Must

### Files to modify

```
android/security-lib/src/main/kotlin/com/security/lib/modules/SensorIntegrityModule.kt   [modify]
ios/SecurityLib/Sources/Swift/Modules/SensorIntegrityModule.swift                         [modify]
android/.../modules/SensorIntegrityModuleTest.kt                                          [modify]
ios/SecurityLibTests/Modules/SensorIntegrityModuleTests.swift                             [modify]
```

### Implementation steps

1. **Android**: inside `SensorIntegrityModule.check()` (only if gyroscope is present):
   - Register a `SensorEventListener` for `TYPE_GYROSCOPE` at `SENSOR_DELAY_FASTEST`
   - Collect up to 20 samples with a coroutine `withTimeout(2000ms)` — collect into a `List<Float>` (X axis only)
   - If < 20 samples collected at timeout: skip the check, return no flag for this signal
   - Compute variance: `mean((x - mean_x)^2)` over the X axis samples
   - Variance < `1e-9` → `SecurityFlag.SENSOR_STATIC_VALUES`
   - Unregister listener immediately after collection

2. **iOS**: using the shared `CMMotionManager`:
   - `startGyroUpdates(to: OperationQueue())` → collect 20 readings at 20 Hz (50 ms interval)
   - Same variance formula and threshold; `withTimeout` via `Task` cancellation after 2 seconds
   - `stopGyroUpdates()` after collection

3. **Tests**: inject 20 identical float values → flag; inject normally distributed values → no flag; inject 5 values only (timeout simulation) → no flag

---

## S-030 — Device Motion During Capture (Both Platforms)

**Story**: `docs/stories/S-030.md` | **Points**: 5 | **Priority**: Should

### Files to modify

```
android/security-lib/src/main/kotlin/com/security/lib/modules/SensorIntegrityModule.kt   [modify]
android/security-lib/src/main/kotlin/com/security/lib/SecurityEvaluator.kt               [modify — implement startCaptureWindow/stopCaptureWindow]
ios/SecurityLib/Sources/Swift/Modules/SensorIntegrityModule.swift                         [modify]
ios/SecurityLib/Sources/Swift/SecurityEvaluator.swift                                     [modify]
android/.../SecurityEvaluatorTest.kt                                                       [modify]
ios/SecurityLibTests/SecurityEvaluatorTests.swift                                          [modify]
```

### Implementation steps

1. **Capture window state machine** (in `SecurityEvaluator`, per architecture §10.4):
   - Enum/sealed class `CaptureWindowState { IDLE, CAPTURING }`
   - `startCaptureWindow()`: if CAPTURING → reset sample buffer and log warning; else → transition to CAPTURING, start sensor sampling
   - `stopCaptureWindow()`: if IDLE → `check(captureWindowActive) { "stopCaptureWindow called without startCaptureWindow" }` (debug assertion); return `emptySet()` in release; if CAPTURING → stop sampling, compute flags, transition to IDLE, return flags
   - Thread constraint: store the thread ID at `startCaptureWindow()` call; at `stopCaptureWindow()` assert same thread ID in debug builds

2. **30-second auto-stop** (per architecture §10.4): schedule a `Handler.postDelayed` (Android) / `Task.sleep` (iOS) job at `startCaptureWindow()` that calls `stopCaptureWindow()` if state is still CAPTURING after 30 seconds. Cancel the job on manual `stopCaptureWindow()`.

3. **Variance analysis** on the capture window buffer: same formula as S-029 but applied to the full capture window (minimum 30 samples required; < 30 → skip). Threshold: total 3-axis variance < `1e-8` → `SecurityFlag.DEVICE_STATIONARY_DURING_CAPTURE`.

4. **Tests**:
   - `startCaptureWindow()` → inject 30+ static samples → `stopCaptureWindow()` returns `DEVICE_STATIONARY_DURING_CAPTURE`
   - `startCaptureWindow()` → inject varying samples → `stopCaptureWindow()` returns empty set
   - `stopCaptureWindow()` without prior `start` → `IllegalStateException` in debug build
   - `startCaptureWindow()` twice → second call resets buffer; no exception
   - Auto-stop fires after 30 s → state returns to IDLE

---

## S-031 — Sensor-Camera Motion Correlation (Both Platforms)

**Story**: `docs/stories/S-031.md` | **Points**: 8 | **Priority**: Could

> **Note**: This story is 8 points and requires MLKit/Vision availability. Confirm with team that the ML framework dependency is acceptable before starting. The story itself suggests splitting into (a) face motion tracking and (b) correlation logic.

### Files to create / modify

```
android/security-lib/src/main/kotlin/com/security/lib/modules/SensorIntegrityModule.kt   [modify — add correlation logic]
ios/SecurityLib/Sources/Swift/Modules/SensorIntegrityModule.swift                         [modify]
```

### Sub-tasks

**Sub-task A — Face motion tracking**:
- Android: use `FaceDetector` (MLKit) on camera frames during the capture window; track bounding box centroid across frames; store centroid positions as `List<PointF>`
- iOS: use `VNDetectFaceRectanglesRequest` on `CMSampleBuffer` frames; store centroid positions

**Sub-task B — Correlation logic**:
- Compute face centroid displacement variance over the 3-second window
- Compute sensor angular velocity variance from the same window
- Condition: face centroid displacement variance > `threshold_face` AND sensor variance < `1e-8` → `SecurityFlag.VIDEO_INJECTION_SUSPECTED`
- Threshold calibration: use shared test vectors from `shared/test-vectors/` — add correlation test vectors file

### Tests
- Mock high face centroid variance + near-zero sensor variance → `videoInjectionSuspected`
- Mock high face centroid variance + high sensor variance → no flag (real moving user)
- Mock low face centroid variance + low sensor variance → no flag (device and face both still)

---

## S-032 — USB Debugging & Wireless ADB Detection (Android)

**Story**: `docs/stories/S-032.md` | **Points**: 2 | **Priority**: Should

### Files to modify

```
android/security-lib/src/main/kotlin/com/security/lib/modules/DeviceIntegrityModule.kt   [modify]
android/.../modules/DeviceIntegrityModuleTest.kt                                          [modify]
```

### Implementation steps

1. In `DeviceIntegrityModule.check()` (or a new dedicated `DeveloperModeModule` if preferred — same weight class):
   - `Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1` → `SecurityFlag.USB_DEBUGGING_ENABLED`
   - `Settings.Global.getInt(context.contentResolver, "adb_wifi_enabled", 0) == 1` → same flag (OR condition)

2. **Tests**: mock `Settings.Global` via `ContentResolver` shadow; ADB enabled → flag; disabled → no flag

---

## S-033 — Development Build Detection (Android)

**Story**: `docs/stories/S-033.md` | **Points**: 1 | **Priority**: Should

### Files to modify

```
android/security-lib/src/main/kotlin/com/security/lib/modules/DeviceIntegrityModule.kt   [modify]
```

### Implementation steps

1. `Build.TYPE` equals `"userdebug"` or `"eng"` → `SecurityFlag.DEVELOPMENT_BUILD`

2. This is a trivial single-line check inside `DeviceIntegrityModule.check()`. Wrap in a helper function for readability.

3. **Tests**: mock `Build.TYPE = "userdebug"` → flag; `"user"` → no flag

---

## S-034 — Bootloader Unlock Detection (Android)

**Story**: `docs/stories/S-034.md` | **Points**: 2 | **Priority**: Should

### Files to modify

```
android/security-lib/src/main/cpp/native_checker.cpp                                      [modify — implement checkBootloaderState()]
android/security-lib/src/main/kotlin/com/security/lib/bridge/AndroidBridge.kt             [modify — add JNI declaration]
android/security-lib/src/main/kotlin/com/security/lib/modules/DeviceIntegrityModule.kt    [modify]
```

### Implementation steps

1. **Native `checkBootloaderState()`**: `__system_property_get(DEOBFSTR(VERIFIED_BOOT_STATE), buf)` — add `"ro.boot.verifiedbootstate"` to `string_vault.h` via `OBFSTR`. Return 0 for `"green"`, 1 for `"orange"/"yellow"/"red"`.

2. Map non-zero → `SecurityFlag.BOOTLOADER_UNLOCKED`

3. **Tests**: mock JNI bridge returning 1 → flag; 0 → no flag

---

## S-035 — Google Play Integrity API Integration (Android)

**Story**: `docs/stories/S-035.md` | **Points**: 5 | **Priority**: Should

### Files to create / modify

```
android/security-lib/src/main/kotlin/com/security/lib/modules/PlatformAttestationModule.kt   [new]
android/security-lib/src/main/kotlin/com/security/lib/SecurityEvaluator.kt                    [modify — register attestation module]
android/security-lib/build.gradle.kts                                                          [modify — add Play Integrity compileOnly dep]
android/.../modules/PlatformAttestationModuleTest.kt                                           [new]
```

### Implementation steps

1. **`PlatformAttestationModule.kt`** (internal):
   - `isEnabled = config.enableAttestation`
   - `check()`:
     - Guard: `config.attestationNonce == null` → return empty set (log warning in debug)
     - `IntegrityManagerFactory.create(context)` → `requestIntegrityToken(IntegrityTokenRequest.newBuilder().setNonce(nonce).build())`
     - Wrap in `suspendCancellableCoroutine`; use `addOnSuccessListener` / `addOnFailureListener`
     - On success: extract token → store in a module-level `var` that `PolicyEvaluator` reads to set `SecurityReport.attestationToken`
     - On `MEETS_DEVICE_INTEGRITY == false` in the verdicts bitmap → `SecurityFlag.DEVICE_INTEGRITY_FAILED`
     - On any exception (no Play Services, network error, quota exceeded) → return `emptySet()`, log in debug

2. **Attestation token propagation**: `SecurityReport.attestationToken` is populated by `PolicyEvaluator`. Add an optional `attestationToken: String?` to the aggregation result that `PolicyEvaluator` includes when building `SecurityReport`.

3. **Dependency**: add `compileOnly("com.google.android.play:integrity:1.4.0")` in `build.gradle.kts`. It is `compileOnly` — the integrator provides the runtime dependency.

4. **Tests**: mock `IntegrityManager` returning a successful token → `attestationToken` set in report; mock returning `MEETS_DEVICE_INTEGRITY = false` → `DEVICE_INTEGRITY_FAILED` in flags; mock throwing `PlayIntegrityException` → graceful empty return

---

## S-036 — Apple App Attest Integration (iOS)

**Story**: `docs/stories/S-036.md` | **Points**: 5 | **Priority**: Should

### Files to create / modify

```
ios/SecurityLib/Sources/Swift/Modules/PlatformAttestationModule.swift   [new]
ios/SecurityLib/Sources/Swift/SecurityEvaluator.swift                   [modify — register attestation module]
ios/SecurityLibTests/Modules/PlatformAttestationModuleTests.swift       [new]
```

### Implementation steps

1. **`PlatformAttestationModule.swift`** (internal):
   - `isEnabled = config.enableAttestation`
   - `check()`:
     - `DCAppAttestService.shared.isSupported` → if false, return `emptySet()`
     - Key management: read stored key ID from Keychain (`kSecAttrAccount: "SecurityLibAttestKeyId"`); if absent, call `DCAppAttestService.shared.generateKey()` and store in Keychain
     - Hash the nonce: `SHA256(config.attestationNonce!)` → `clientDataHash: Data`
     - `DCAppAttestService.shared.attestKey(keyId, clientDataHash:)` → returns `Data` (attestation object)
     - Return the attestation object to `PolicyEvaluator` via the aggregation result; `PolicyEvaluator` sets `SecurityReport.attestationToken`
     - On any error (DCError, network, etc.) → return `emptySet()`, `attestationToken = nil`

2. **Keychain key storage helper**: extract Keychain read/write into a small private helper inside the module (not a public utility) — keep it minimal

3. **Tests**: mock `DCAppAttestService` via a protocol wrapper; mock `isSupported = false` → graceful empty return; mock `generateKey()` + `attestKey()` success → token set; mock `attestKey()` throwing → graceful empty return

---

## S-038 — Configurable Flag Weights & Override Rules

**Story**: `docs/stories/S-038.md` | **Points**: 5 | **Priority**: Should

### Files to modify

```
android/security-lib/src/main/kotlin/com/security/lib/aggregation/PolicyEvaluator.kt   [modify]
ios/SecurityLib/Sources/Swift/Aggregation/PolicyEvaluator.swift                         [modify]
android/.../aggregation/PolicyEvaluatorTest.kt                                          [new]
ios/SecurityLibTests/Aggregation/PolicyEvaluatorTests.swift                             [new]
```

### Implementation steps

Most of this story was already implemented in S-037. Verify and complete:

1. `PolicyEvaluator` applies `SecurityPolicy.customWeights`: for each flag in the active flags set, if `customWeights[flag]` exists, replace the native default weight with the custom weight when computing the score
2. `PolicyEvaluator` applies `SecurityPolicy.ignoredFlags`: remove from the active flag set before scoring AND before including in `SecurityReport.flags`
3. `SecurityReport.isBlocked(policy: SecurityPolicy)` is already implemented — verify it compares `level >= policy.blockLevel` using ordinal ordering

4. **Tests**:
   - `customWeights[VPN_ACTIVE] = 0` → VPN flag still in `report.flags`, but score is 0 lower
   - `ignoredFlags = setOf(ACCESSIBILITY_ACTIVE)` → flag absent from `report.flags` and not in score
   - `blockLevel = MEDIUM` + score resulting in MEDIUM → `isBlocked = true`
   - `customWeights[APP_TAMPERED] = 0` → score reduced but level still CRITICAL (critical override is non-suppressible)

---

## S-039 — SecurityPolicy — Block Level & Flag Overrides

**Story**: `docs/stories/S-039.md` | **Points**: 3 | **Priority**: Should

### Files to verify / modify

```
android/security-lib/src/main/kotlin/com/security/lib/SecurityPolicy.kt   [verify]
ios/SecurityLib/Sources/Swift/SecurityPolicy.swift                          [verify]
android/.../SecurityPolicyTest.kt                                           [new]
```

This story primarily validates that the already-implemented `SecurityPolicy` type is correct and the integration with `SecurityReport.isBlocked()` works end-to-end.

### Implementation steps

1. **Verify** `SecurityPolicy` on both platforms:
   - Android: all `val`; `data class`; `blockLevel`, `ignoredFlags`, `customWeights` with correct defaults
   - iOS: all `let`; `struct`; designated `init` with defaults; `SecurityPolicy()` no-arg compiles

2. **Verify** `SecurityReport.isBlocked(policy:)`: returns `level >= policy.blockLevel` (ordinal comparison)

3. **Document** in KDoc/DocC:
   - `ignoredFlags` removes a flag entirely from both the score and the `flags` set
   - `SecurityEvaluator` does NOT accept `SecurityPolicy` in its constructor — policy is applied by calling `report.isBlocked(policy)` after `evaluate()` returns. Update any existing KDoc that suggests otherwise.

4. **Tests**:
   - `SecurityPolicy(blockLevel: .critical)` + report at HIGH → `isBlocked = false`
   - `SecurityPolicy(blockLevel: .medium)` + report at HIGH → `isBlocked = true`
   - `SecurityPolicy()` default + report at HIGH → `isBlocked = true` (default blockLevel is HIGH)
   - Android: `SecurityPolicy` is a `data class` → verify `copy()` produces a distinct immutable instance
