# Coder Tasks — Phase 4: Liveness & Deepfake Signals

**Stories**: S-040, S-041, S-042, S-043
**Architecture ref**: `docs/architecture/mobile-security-anti-fraud-architecture.md` §3, §6, §7, §11
**Prerequisites**: Phase 3 complete. Camera integrity infrastructure (S-016–S-019) and sensor motion capture (S-030) are implemented.

> **Phase gate**: Before starting Phase 4, confirm:
> 1. Legal review of liveness model redistribution is complete (PRD open question)
> 2. Trained `.tflite` (Android) and `.mlmodel` (iOS) are available from the model team
> 3. MLKit `face-detection` dependency is approved for inclusion

---

## S-040 — Frame Timestamp Anomaly Detection (Both Platforms)

**Story**: `docs/stories/S-040.md` | **Points**: 5 | **Priority**: Could

### Files to modify

```
android/security-lib/src/main/kotlin/com/security/lib/modules/CameraIntegrityModule.kt   [modify]
ios/SecurityLib/Sources/Swift/Modules/CameraIntegrityModule.swift                         [modify]
android/.../modules/CameraIntegrityModuleTest.kt                                          [modify]
ios/SecurityLibTests/Modules/CameraIntegrityModuleTests.swift                             [modify]
```

### Implementation steps

1. **Android**: extend `CameraIntegrityModule.analyseCaptureResults()` (introduced in S-019):
   - Extract `CaptureResult.SENSOR_TIMESTAMP` (nanoseconds since boot) from each result
   - Require ≥ 10 results; fewer → skip
   - Check monotonicity: any `timestamp[i] <= timestamp[i-1]` → `CAMERA_METADATA_SUSPICIOUS`
   - Check constant timestamps: all values identical → flag
   - Check zero inter-frame variance: compute inter-frame intervals; variance == 0 → flag (impossible for real hardware)

2. **iOS**: extend `CameraIntegrityModule` with `analyseSampleBuffers(_ buffers: [CMSampleBuffer])`:
   - Extract `CMSampleBufferGetPresentationTimeStamp(buffer).seconds` per buffer
   - Same three checks: non-monotonic, constant, zero inter-frame variance

3. **Tests**:
   - 10 identical timestamps → flag
   - Timestamps decreasing (non-monotonic) → flag
   - 10 timestamps with natural ~33 ms spacing and small variance → no flag
   - Fewer than 10 → no flag

---

## S-041 — Passive Liveness Model — Android (TFLite)

**Story**: `docs/stories/S-041.md` | **Points**: 13 | **Priority**: Could

> **13 points — split into 3 sub-tasks.** Implement as separate commits.

### Files to create / modify

```
android/security-lib/src/main/kotlin/com/security/lib/modules/LivenessModule.kt              [new]
android/security-lib/src/main/kotlin/com/security/lib/SecurityEvaluator.kt                   [modify — register module when enableLiveness = true]
android/security-lib/build.gradle.kts                                                         [modify — add TFLite compileOnly dep]
android/security-lib/src/main/kotlin/com/security/lib/liveness/FaceCropPreprocessor.kt       [new — sub-task B]
android/security-lib/src/main/kotlin/com/security/lib/liveness/LivenessInferenceEngine.kt    [new — sub-task A]
android/.../modules/LivenessModuleTest.kt                                                     [new]
android/.../liveness/FaceCropPreprocessorTest.kt                                              [new]
```

### Sub-task A — TFLite inference pipeline

1. **`LivenessInferenceEngine.kt`** (internal): wraps TFLite `Interpreter`
   - Takes a `Bitmap` (112×112 RGB) → runs inference → returns `Float` score [0.0–1.0]
   - Model loaded lazily from an `AssetManager`-provided path
   - If TFLite runtime is not available at runtime (not on classpath) → catch `ClassNotFoundException` / `NoClassDefFoundError` and return `0.5f` (neutral) with a debug log
   - Inference must complete in < 100 ms; add `withTimeout(150ms)` wrapper

2. Add `compileOnly("org.tensorflow:tensorflow-lite:2.x")` to `build.gradle.kts`

### Sub-task B — Face crop preprocessing

3. **`FaceCropPreprocessor.kt`** (internal):
   - Uses MLKit `FaceDetector` (compileOnly dep) to detect the largest face in a `Bitmap`
   - Crops the detected bounding box and scales to 112×112 RGB
   - If no face detected → return null
   - Add `compileOnly("com.google.mlkit:face-detection:16.x")` to `build.gradle.kts`

### Sub-task C — LivenessModule integration + threshold tuning

4. **`LivenessModule.kt`** (internal, implements `SecurityModule`):
   - `isEnabled = config.enableLiveness` (add `enableLiveness: Boolean = false` to `SecurityConfig`)
   - `check()` with a camera frame (injected via a `suspend fun provideFrame(): Bitmap?` lambda passed at construction): crop face → run inference → score < 0.5 → `SecurityFlag.LIVENESS_CHECK_FAILED`
   - Threshold 0.5 is the default; document it as tunable in a future config field

5. The model binary is delivered as a separate AAR asset — the core library does not bundle it. Document the integration contract: the host SDK must provide the model file path via a future `SecurityConfig.livenessModelPath: String?` field. Add this field as nullable/optional; if null → skip liveness check.

6. **Tests**:
   - Mock `LivenessInferenceEngine` returning 0.3 → `LIVENESS_CHECK_FAILED`
   - Mock returning 0.8 → no flag
   - `enableLiveness = false` → module not instantiated
   - TFLite not available → graceful skip, no crash

---

## S-042 — Passive Liveness Model — iOS (CoreML)

**Story**: `docs/stories/S-042.md` | **Points**: 13 | **Priority**: Could

> **13 points — split into 3 sub-tasks.** Mirror of S-041 for iOS.

### Files to create / modify

```
ios/SecurityLib/Sources/Swift/Modules/LivenessModule.swift                             [new]
ios/SecurityLib/Sources/Swift/Liveness/LivenessInferenceEngine.swift                  [new — sub-task A]
ios/SecurityLib/Sources/Swift/Liveness/FaceCropPreprocessor.swift                     [new — sub-task B]
ios/SecurityLib/Sources/Swift/SecurityEvaluator.swift                                 [modify]
ios/SecurityLibTests/Modules/LivenessModuleTests.swift                                [new]
```

### Sub-task A — CoreML inference pipeline

1. **`LivenessInferenceEngine.swift`** (internal):
   - Takes a `CVPixelBuffer` (112×112 RGB) → `VNCoreMLRequest` → returns `Double` score
   - Model loaded via `MLModel(contentsOf:)` from a path provided at init
   - Neural Engine acceleration: `MLModelConfiguration.computeUnits = .all`
   - Inference < 100 ms on iPhone 12+; add `withTimeout` via `Task`

### Sub-task B — Face crop preprocessing

2. **`FaceCropPreprocessor.swift`** (internal):
   - `VNDetectFaceRectanglesRequest` on the `CVPixelBuffer`
   - Crop and scale to 112×112 → return `CVPixelBuffer`
   - If no face detected → return nil

### Sub-task C — LivenessModule integration

3. **`LivenessModule.swift`** (internal, conforms to `SecurityModule`):
   - `isEnabled = config.enableLiveness`
   - `check()`: crop face → run inference → score < 0.5 → `SecurityFlag.livenessCheckFailed`
   - Model file path via `SecurityConfig.livenessModelPath: String?` (same as Android — add field to `SecurityConfig`)
   - Deliver as a separate Swift Package binary target (not embedded in core xcframework) per the architecture constraint

4. **Tests**: mock `LivenessInferenceEngine` protocol; score < 0.5 → flag; score ≥ 0.5 → no flag; `enableLiveness = false` → module not instantiated

---

## S-043 — Active Liveness Challenge — Blink / Head Turn (Both Platforms)

**Story**: `docs/stories/S-043.md` | **Points**: 8 | **Priority**: Could

> **Note**: S-043 depends on the camera session infrastructure from S-041/S-042. Implement after those are merged. The library provides detection logic only — the host SDK provides all UI (instruction text, countdown, visual prompts).

### Files to create

```
android/security-lib/src/main/kotlin/com/security/lib/liveness/LivenessChallenge.kt          [new]
android/security-lib/src/main/kotlin/com/security/lib/liveness/ChallengeResult.kt            [new — sealed class]
android/security-lib/src/main/kotlin/com/security/lib/SecurityEvaluator.kt                   [modify — add startLivenessChallenge()]
ios/SecurityLib/Sources/Swift/Liveness/LivenessChallenge.swift                               [new]
ios/SecurityLib/Sources/Swift/Liveness/ChallengeResult.swift                                 [new — enum]
ios/SecurityLib/Sources/Swift/SecurityEvaluating.swift                                        [modify — add startLivenessChallenge() to protocol]
ios/SecurityLib/Sources/Swift/SecurityEvaluator.swift                                         [modify]
android/.../liveness/LivenessChallengeTest.kt                                                 [new]
```

### Implementation steps

1. **`ChallengeResult`**:
   - Android: `sealed class ChallengeResult { data class Success(...); data class Failure(val flag: SecurityFlag); object Timeout }`
   - iOS: `enum ChallengeResult { case success; case failure(SecurityFlag); case timeout }`

2. **Challenge types**: define an enum `ChallengeType { BLINK, TURN_LEFT, TURN_RIGHT, SMILE }`. Randomise the sequence — pick 2 challenges per session using `SecureRandom` (Android) / `SystemRandomNumberGenerator` (iOS). Do NOT use `Math.random()`.

3. **Android implementation** (`LivenessChallenge`):
   - Takes a `coroutineScope` and a `suspend fun provideFrame(): Bitmap?` frame provider (injected by host SDK)
   - For each challenge: start a 5-second timeout; process incoming frames through MLKit `FaceDetector` with `PERFORMANCE_MODE_ACCURATE`
   - Blink: `face.leftEyeOpenProbability < 0.2 && face.rightEyeOpenProbability < 0.2` → success
   - Head turn left: `face.headEulerAngleY < -20f` → success; right: `> 20f`
   - Smile: `face.smilingProbability > 0.8` → success
   - Timeout or no face detected → `ChallengeResult.Timeout` → `LIVENESS_CHECK_FAILED`

4. **iOS implementation** (`LivenessChallenge.swift`):
   - Takes an `AsyncStream<CMSampleBuffer>` (frame stream from host SDK)
   - `VNDetectFaceLandmarksRequest` for blink (eye landmark positions); `VNFaceObservation.yaw` for head turn
   - Same 5-second timeout per challenge via `withTimeout`

5. **`SecurityEvaluatorContract` / `SecurityEvaluating` protocol update**: add `func startLivenessChallenge(frameProvider: ...) async -> ChallengeResult`. The API surface change must be additive — mark with `@available(*, introduced: 1.3)` or equivalent versioning comment since this is a Phase 4 addition.

6. **Tests**:
   - Inject frames with blink detected → challenge passes
   - Inject frames with no face → `Timeout` result → `LIVENESS_CHECK_FAILED`
   - Verify challenge type is randomised across multiple calls (run 100 iterations; check both challenge types appear)
   - Verify sequence is unpredictable (no two consecutive calls produce the same two-challenge sequence with probability 1)
