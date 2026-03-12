# Coder Tasks — Phase 0: Library Foundation & Public API

**Stories**: S-001, S-002, S-003, S-004, S-005
**Architecture ref**: `docs/architecture/mobile-security-anti-fraud-architecture.md` §3, §4, §6, §8.5, §9.1
**Prerequisite**: Architecture status is `approved`. No prior stories needed.

---

## S-001 — Android Library Module Setup

**Story**: `docs/stories/S-001.md` | **Points**: 3 | **Priority**: Must

### Files to create

```
android/security-lib/build.gradle.kts
android/security-lib/src/main/cpp/CMakeLists.txt
android/security-lib/src/main/cpp/native_checker.cpp          # stub — real logic in S-006+
android/security-lib/src/main/cpp/string_vault.h              # XOR macro — stub
android/security-lib/src/main/kotlin/com/security/lib/SecurityEvaluatorContract.kt
android/security-lib/src/main/kotlin/com/security/lib/SecurityEvaluator.kt
android/security-lib/src/main/kotlin/com/security/lib/UISecurityHelper.kt
android/security-lib/src/main/kotlin/com/security/lib/NetworkSecurityHelper.kt
android/security-lib/src/main/kotlin/com/security/lib/SecurityConfig.kt
android/security-lib/src/main/kotlin/com/security/lib/SecurityPolicy.kt
android/security-lib/src/main/kotlin/com/security/lib/SecurityReport.kt
android/security-lib/src/main/kotlin/com/security/lib/SecurityFlag.kt
android/security-lib/src/main/kotlin/com/security/lib/RiskLevel.kt
android/security-lib/consumer-rules.pro
android/security-lib/src/test/kotlin/com/security/lib/SecurityEvaluatorTest.kt
```

### Implementation steps

1. **Gradle module** (`build.gradle.kts`):
   - `com.android.library` plugin; `minSdk = 26`; `compileSdk = 35`
   - `externalNativeBuild { cmake { path("src/main/cpp/CMakeLists.txt") } }`
   - CMake arguments: `-DCMAKE_BUILD_TYPE=Release` for release; strip symbols
   - ABI filters: `arm64-v8a`, `armeabi-v7a`, `x86_64`
   - No transitive runtime dependencies — all android SDK dependencies are `compileOnly` or provided

2. **CMakeLists.txt**: declare `libsecurity_check` shared library from `native_checker.cpp`; set `CXX_VISIBILITY_PRESET hidden` so no symbols are exported by default

3. **Native stub** (`native_checker.cpp`): empty implementation returning 0 for all check functions — real checks implemented in S-006 onwards. Declare all JNI function signatures now so the Kotlin bridge can compile.

4. **Public API types** — implement in full per architecture §6.1:
   - `SecurityEvaluatorContract`: interface with `evaluate()`, `evaluateCamera()`, `startCaptureWindow()`, `stopCaptureWindow()`
   - `SecurityEvaluator`: implements `SecurityEvaluatorContract`; stores `context.applicationContext`; `evaluate()` returns an empty `SecurityReport` stub for now (modules added in later stories)
   - `UISecurityHelper`: object with `secureWindow(activity)` and `secureView(view)` (fully implementable now)
   - `NetworkSecurityHelper`: class taking `SecurityConfig`; `createPinnedOkHttpClient()` stub returning `OkHttpClient()` — real pinning in S-023
   - `SecurityConfig`, `SecurityPolicy`, `SecurityReport`: exact data classes from §6.1; all properties `val`; `timestampMs` is a required (non-defaulted) constructor param on `SecurityReport`
   - `RiskLevel`: ordinal order `LOW(0) < MEDIUM(1) < HIGH(2) < CRITICAL(3)`; add KDoc comment declaring ordinal order as a stability contract
   - `SecurityFlag`: all 25 enum values from §6.1

5. **`consumer-rules.pro`**: add keep rules for all 9 public types per architecture §8.5

6. **Test** (`SecurityEvaluatorTest.kt`): verify `SecurityEvaluator(context)` stores `applicationContext`; verify `SecurityReport` with a known `timestampMs` is deterministic; verify `RiskLevel` ordinal ordering

### Acceptance gate
`./gradlew :security-lib:assembleRelease` succeeds; AAR produced; `UnsatisfiedLinkError` does not occur at runtime; `.so` present for all 3 ABIs.

---

## S-002 — iOS xcframework Setup

**Story**: `docs/stories/S-002.md` | **Points**: 3 | **Priority**: Must

### Files to create

```
ios/SecurityLib/SecurityLib.xcodeproj/
ios/SecurityLib/Sources/Swift/SecurityEvaluating.swift
ios/SecurityLib/Sources/Swift/SecurityEvaluator.swift
ios/SecurityLib/Sources/Swift/UISecurityHelper.swift
ios/SecurityLib/Sources/Swift/NetworkSecurityHelper.swift
ios/SecurityLib/Sources/Swift/SecurityConfig.swift
ios/SecurityLib/Sources/Swift/SecurityPolicy.swift
ios/SecurityLib/Sources/Swift/SecurityReport.swift
ios/SecurityLib/Sources/Swift/SecurityFlag.swift
ios/SecurityLib/Sources/Swift/RiskLevel.swift
ios/SecurityLib/Sources/ObjC/SecurityBridge.h             # C bridging header — stub
ios/SecurityLib/Sources/ObjC/SecurityBridge.m             # stub
ios/Package.swift
ios/SecurityLibTests/SecurityEvaluatorTests.swift
```

### Implementation steps

1. **Xcode project**: deployment target iOS 14.0; framework target `SecurityLib`; enable Swift strict concurrency; disable Objective-C compatibility header for internal types

2. **Public API types** — implement in full per architecture §6.2:
   - `SecurityEvaluating`: protocol with `evaluate() async`, `evaluateCamera(_:)`, `startCaptureWindow()`, `stopCaptureWindow()`
   - `SecurityEvaluator`: `final class` conforming to `SecurityEvaluating`; `evaluate()` returns a stub `SecurityReport` for now
   - `UISecurityHelper`: `final class`; `startCaptureObserver(onChange:)` and `stopCaptureObserver()` annotated `@MainActor`
   - `NetworkSecurityHelper`: `final class`; `createPinnedURLSession()` stub — real pinning in S-023
   - `SecurityConfig`: all properties `let`; designated `init` with defaults; `SecurityConfig()` no-arg must work
   - `SecurityPolicy`: all properties `let`; designated `init` with defaults
   - `SecurityReport`: all `let`; `timestamp: Date` is a required parameter (not defaulted)
   - `RiskLevel`: `Int, Comparable`; raw values `0–3`; explicit `<` implementation
   - `SecurityFlag`: `String, CaseIterable, Hashable`; all 25 cases

3. **C bridging header** (`SecurityBridge.h`): forward-declare all C functions the Swift layer will call (e.g. `int sec_check_jailbreak(void)`); empty implementations in `.m` — real logic in S-007 onwards

4. **`Package.swift`**: `binaryTarget` pointing to the xcframework; minimum platform iOS 14.0

5. **Test** (`SecurityEvaluatorTests.swift`): verify protocol conformance `let e: SecurityEvaluating = SecurityEvaluator()`; verify `SecurityConfig()` compiles; verify all `SecurityFlag` cases exist

### Acceptance gate
`xcodebuild -scheme SecurityLib -configuration Release` succeeds; xcframework contains `arm64` (device) and `arm64`/`x86_64` (simulator) slices; `SecurityEvaluating` is accessible from a consumer Swift file.

---

## S-003 — Unified `evaluate()` API

**Story**: `docs/stories/S-003.md` | **Points**: 5 | **Priority**: Must

### Files to create / modify

```
android/security-lib/src/main/kotlin/com/security/lib/aggregation/SignalAggregator.kt   [new]
android/security-lib/src/main/kotlin/com/security/lib/aggregation/ScoreEngine.kt        [new]
android/security-lib/src/main/kotlin/com/security/lib/aggregation/PolicyEvaluator.kt    [new]
android/security-lib/src/main/kotlin/com/security/lib/modules/SecurityModule.kt         [new — interface]
android/security-lib/src/main/kotlin/com/security/lib/SecurityEvaluator.kt              [modify]
ios/SecurityLib/Sources/Swift/Aggregation/SignalAggregator.swift                        [new]
ios/SecurityLib/Sources/Swift/Aggregation/ScoreEngine.swift                             [new]
ios/SecurityLib/Sources/Swift/Aggregation/PolicyEvaluator.swift                         [new]
ios/SecurityLib/Sources/Swift/Modules/SecurityModule.swift                              [new — protocol]
ios/SecurityLib/Sources/Swift/SecurityEvaluator.swift                                   [modify]
android/.../aggregation/SignalAggregatorTest.kt                                         [new]
android/.../aggregation/ScoreEngineTest.kt                                              [new]
```

### Implementation steps

1. **`SecurityModule` interface/protocol** (per architecture §4):
   - Android: `internal interface SecurityModule { val moduleId: String; val isEnabled: Boolean; suspend fun check(): Set<SecurityFlag> }`
   - iOS: `internal protocol SecurityModule { var moduleId: String { get }; var isEnabled: Bool { get }; func check() async -> Set<SecurityFlag> }`

2. **`SignalAggregator`** (internal):
   - Takes a list of `SecurityModule`; modules are created fresh on each `evaluate()` call (stateless rule from §4)
   - Android: runs all modules in parallel via `coroutineScope { modules.map { async { runModule(it) } }.awaitAll() }`
   - iOS: uses `withTaskGroup` to run modules concurrently
   - `runModule()` wraps each module in `withTimeout(150ms)` + catch-all; returns `emptySet()` on timeout or exception (per §10.1 pattern)
   - Debug builds log failures with `Log.e` / `os_log`; release builds are silent

3. **`ScoreEngine`** (internal): takes `Set<SecurityFlag>` → computes `score = min(Σ weights, 100)` using the weight table from architecture §6.3; applies critical overrides (`APP_TAMPERED` → CRITICAL regardless of score); applies HIGH overrides (`FRIDA_DETECTED`, `VIRTUAL_CAMERA` + any other flag → at least HIGH). Weight table hardcoded as a `companion object` constant map / `static let` dictionary for now — will move to native layer in S-007/S-037.

4. **`PolicyEvaluator`** (internal): takes `Set<SecurityFlag>`, `SecurityPolicy` → removes `ignoredFlags` from the set → calls `ScoreEngine` → builds `SecurityReport` with `timestampMs = System.currentTimeMillis()` / `timestamp = Date()`

5. **`SecurityEvaluator.evaluate()`**: instantiate all modules (empty list at this stage — modules added story by story), delegate to `SignalAggregator` → `PolicyEvaluator`, return `SecurityReport`

6. **Tests**:
   - `SignalAggregatorTest`: mock module that throws → aggregator returns empty flags for that module; mock module that times out → same; two modules running in parallel both return flags → union of flags returned
   - `ScoreEngineTest`: verify score cap at 100; verify `APP_TAMPERED` → CRITICAL; verify level thresholds (0→LOW, 15→MEDIUM, 30→HIGH, 55→CRITICAL)

### Acceptance gate
`evaluate()` returns a `SecurityReport` with `level = LOW`, `score = 0`, `flags = emptySet()` on a clean device; call completes in < 300 ms.

---

## S-004 — SecurityConfig Check Toggles

**Story**: `docs/stories/S-004.md` | **Points**: 2 | **Priority**: Must

This story is largely satisfied by the types created in S-001/S-002. The work here is wiring the config flags into the module instantiation in `SecurityEvaluator`.

### Files to modify

```
android/security-lib/src/main/kotlin/com/security/lib/SecurityEvaluator.kt   [modify]
ios/SecurityLib/Sources/Swift/SecurityEvaluator.swift                         [modify]
android/.../SecurityConfigTest.kt                                             [new]
```

### Implementation steps

1. In `SecurityEvaluator`, the module list passed to `SignalAggregator` is filtered by the corresponding `SecurityConfig` flags. Each module checks `isEnabled` (which reads the config). Disabled modules are excluded from the list — they contribute zero flags and zero latency.

2. Verify that `SecurityConfig()` (all defaults) enables all core checks and disables attestation.

3. **Tests**: instantiate `SecurityEvaluator` with `enableRootCheck = false`; confirm `DeviceIntegrityModule` is not in the aggregated module list (inspect via a test double or by verifying no root flag appears on a rooted emulator test device).

---

## S-005 — Code Obfuscation Configuration

**Story**: `docs/stories/S-005.md` | **Points**: 3 | **Priority**: Must

### Files to create / modify

```
android/security-lib/proguard-rules.pro                          [new — library internal rules]
android/security-lib/consumer-rules.pro                          [modify — already created in S-001]
android/security-lib/build.gradle.kts                            [modify — enable R8 full mode]
android/security-lib/src/main/cpp/string_vault.h                 [modify — add XOR macro]
ios/SecurityLib/swiftshield-config.yml                           [new]
ios/SecurityLib/Sources/ObjC/string_vault.h                      [new — C XOR macro for iOS]
```

### Implementation steps

1. **Android R8**:
   - In `build.gradle.kts` release buildType: `isMinifyEnabled = true`; `proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")`
   - `proguard-rules.pro`: obfuscate everything; do NOT add keep rules here (keep rules belong in `consumer-rules.pro` for AAR consumers)
   - `consumer-rules.pro`: keep rules for the 9 public types (already defined in S-001); ensure `SecurityEvaluatorContract` interface is kept

2. **Native string obfuscation** (`string_vault.h`):
   - Define `OBFSTR(s)` macro that XOR-encodes a string literal at compile time using a fixed key, producing a `constexpr` char array
   - Provide a companion `DEOBFSTR(arr)` inline function that XORs back to a stack-local buffer
   - All sensitive string constants (su paths, jailbreak paths, Frida port, Magisk socket) must use `OBFSTR(...)` — never raw string literals. Apply this retroactively to any stubs added in S-001.

3. **iOS SwiftShield** (`swiftshield-config.yml`):
   - Point at the `SecurityLib` scheme
   - Exclusion list: `SecurityEvaluating`, `SecurityEvaluator`, `UISecurityHelper`, `NetworkSecurityHelper`, `SecurityConfig`, `SecurityPolicy`, `SecurityReport`, `SecurityFlag`, `RiskLevel` — all public API symbols must be excluded from renaming
   - Add SwiftShield as an Xcode build phase (run script, release only)

4. **iOS C string obfuscation** (`ios/SecurityLib/Sources/ObjC/string_vault.h`): same `OBFSTR` macro reused from the shared `string_vault.h` or duplicated for the iOS C layer

5. **Verification**: run `strings` on the release `.so`/`.dylib`; confirm that `/system/bin/su`, `/var/jb`, and `frida` are not present in plaintext

### Acceptance gate
Release AAR decompiled with jadx: no sensitive path strings visible in Kotlin bytecode; `nm` on release `.so`: no exported symbols; xcframework `strings` output: no jailbreak paths in plaintext.
