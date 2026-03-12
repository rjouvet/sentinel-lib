# Coder Tasks — Phase 1: Device Integrity & Scoring Engine

**Stories**: S-006, S-007, S-008, S-009, S-010, S-011, S-012, S-013, S-014, S-015, S-037
**Architecture ref**: `docs/architecture/mobile-security-anti-fraud-architecture.md` §3, §4, §6, §8.3
**Prerequisites**: Phase 0 complete (S-001–S-005). `SecurityModule` interface, `SignalAggregator`, `ScoreEngine`, `PolicyEvaluator` all exist.

> **Recommended order**: S-037 first (scoring engine finalised with weight table), then S-006–S-015 in parallel pairs by platform similarity.

---

## S-037 — Risk Scoring Engine & SecurityReport Model

**Story**: `docs/stories/S-037.md` | **Points**: 3 | **Priority**: Must

### Files to modify

```
android/security-lib/src/main/kotlin/com/security/lib/aggregation/ScoreEngine.kt    [modify]
android/security-lib/src/main/kotlin/com/security/lib/aggregation/PolicyEvaluator.kt [modify]
android/.../aggregation/ScoreEngineTest.kt                                            [modify]
ios/SecurityLib/Sources/Swift/Aggregation/ScoreEngine.swift                           [modify]
ios/SecurityLib/Sources/Swift/Aggregation/PolicyEvaluator.swift                       [modify]
```

### Implementation steps

1. **Weight table** — embed the full table from architecture §6.3 as a `companion object` / `static let` constant in `ScoreEngine`. This is a temporary location; weight table moves to the native layer as part of S-006/S-007 (score computation in native per ADR-007). The Kotlin/Swift table is used by `PolicyEvaluator` for the `customWeights` override layer only after the native score is computed.

2. **Score formula**: `score = min(activeFlags.sumOf { weights[it] ?: 0 }, 100)`. No negative scores.

3. **Level thresholds**: 0–14 → LOW | 15–29 → MEDIUM | 30–54 → HIGH | 55–100 → CRITICAL

4. **Critical override**: `APP_TAMPERED` in active flags → level = CRITICAL regardless of score. This override is enforced here AND in the native layer (defence in depth). `customWeights` cannot change the level for critical-override flags.

5. **HIGH override**: `FRIDA_DETECTED` alone → level ≥ HIGH; `VIRTUAL_CAMERA` combined with any other flag → level ≥ HIGH.

6. **`PolicyEvaluator`**: apply `ignoredFlags` (remove from set before scoring); apply `customWeights` (replace default weight for specified flags); inject `timestampMs = System.currentTimeMillis()` / `timestamp = Date()` when constructing `SecurityReport`.

7. **Tests** (expand existing `ScoreEngineTest`):
   - Score cap: 10 flags each with weight 15 → score = 100
   - `APP_TAMPERED` alone (weight 40) → score = 40 but level = CRITICAL
   - `USB_DEBUGGING_ENABLED` (10) + `VPN_ACTIVE` (10) → score = 20, level = MEDIUM
   - `ignoredFlags = setOf(VPN_ACTIVE)` → VPN not in score, not in flags set
   - `customWeights[VPN_ACTIVE] = 0` → VPN still in flags set but contributes 0 to score
   - `customWeights[APP_TAMPERED] = 0` → score decreases but level still = CRITICAL (override cannot be suppressed)

---

## S-006 — Root Detection (Android)

**Story**: `docs/stories/S-006.md` | **Points**: 5 | **Priority**: Must

### Files to create / modify

```
android/security-lib/src/main/cpp/native_checker.cpp                                         [modify]
android/security-lib/src/main/cpp/string_vault.h                                             [modify — add su paths]
android/security-lib/src/main/kotlin/com/security/lib/bridge/AndroidBridge.kt                [new]
android/security-lib/src/main/kotlin/com/security/lib/modules/DeviceIntegrityModule.kt       [new]
android/security-lib/src/main/kotlin/com/security/lib/SecurityEvaluator.kt                   [modify — register module]
android/.../modules/DeviceIntegrityModuleTest.kt                                              [new]
```

### Implementation steps

1. **`AndroidBridge.kt`** (internal): declares the JNI external functions that the native layer exposes:
   ```kotlin
   internal object AndroidBridge {
       external fun checkRoot(): Int          // bitmask of root signals found
       external fun checkFrida(): Int
       external fun checkDebugger(): Int
       external fun checkBootloaderState(): String
       // ... one function per native check category
       init { System.loadLibrary("security_check") }
   }
   ```

2. **`native_checker.cpp`** — implement root checks (all in C, using `OBFSTR` for all path strings):
   - `checkRoot()`: `access(DEOBFSTR(SU_PATH_1), F_OK)` for each of the 5 su paths; `connect()` to the Magisk abstract socket `@magisk_service`; `__system_property_get("ro.debuggable", buf)` check; `access("/system", W_OK)`. Return a bitmask where each bit represents one positive signal.

3. **`DeviceIntegrityModule.kt`** (internal, implements `SecurityModule`):
   - `moduleId = "device_integrity"`
   - `isEnabled = config.enableRootCheck || config.enableEmulatorCheck || config.enableTamperCheck`
   - `check()`: calls `AndroidBridge.checkRoot()` and maps results to `SecurityFlag.DEVICE_ROOTED`; weight is handled by `ScoreEngine`

4. **Register module** in `SecurityEvaluator`: add `DeviceIntegrityModule` to the module list if any relevant config flag is enabled.

5. **Tests** (unit — mock `AndroidBridge`):
   - Mock returns root bitmask with su bit set → `DEVICE_ROOTED` in result
   - Mock returns 0 → no root flag
   - Module disabled via config → not instantiated

### Acceptance gate
On a rooted device with Magisk: `DEVICE_ROOTED` present, `RiskLevel` ≥ HIGH. On clean device: `DEVICE_ROOTED` absent.

---

## S-007 — Jailbreak Detection (iOS)

**Story**: `docs/stories/S-007.md` | **Points**: 5 | **Priority**: Must

### Files to create / modify

```
ios/SecurityLib/Sources/ObjC/iOSBridge.h                                           [new]
ios/SecurityLib/Sources/ObjC/iOSBridge.m                                           [new — C implementations]
ios/SecurityLib/Sources/Swift/Modules/DeviceIntegrityModule.swift                  [new]
ios/SecurityLib/Sources/Swift/SecurityEvaluator.swift                              [modify — register module]
ios/SecurityLibTests/Modules/DeviceIntegrityModuleTests.swift                      [new]
```

### Implementation steps

1. **`iOSBridge.h/.m`** (internal ObjC/C): expose C functions called by Swift:
   - `int sec_check_jailbreak(void)`: file path checks (all paths via `OBFSTR` macro); sandbox escape attempt; `fork()` result check; dyld image scan for Substrate/libhooker
   - `int sec_check_frida(void)`: dyld image scan + `/tmp/frida-<pid>` check
   - `int sec_check_debugger(void)`: `sysctl` P_TRACED check; `ptrace(PT_DENY_ATTACH)` called once at init
   - All string constants use `OBFSTR()` from `string_vault.h`

2. **`DeviceIntegrityModule.swift`** (internal, conforms to `SecurityModule`):
   - Calls `sec_check_jailbreak()`, maps non-zero result to `SecurityFlag.deviceJailbroken`
   - Calls `sec_check_frida()`, maps to `SecurityFlag.fridaDetected`
   - Calls `sec_check_debugger()`, maps to `SecurityFlag.debuggerAttached`

3. **Register module** in `SecurityEvaluator`

4. **Tests**: inject a mock C bridge via protocol; verify flag mapping for each non-zero return value; verify clean device returns no flags

### Acceptance gate
On Dopamine-jailbroken device: `deviceJailbroken` present, `RiskLevel` ≥ HIGH. On stock device: absent.

---

## S-008 — Emulator Detection (Android)

**Story**: `docs/stories/S-008.md` | **Points**: 3 | **Priority**: Must

### Files to modify

```
android/security-lib/src/main/cpp/native_checker.cpp                                    [modify — add QEMU file checks]
android/security-lib/src/main/kotlin/com/security/lib/modules/DeviceIntegrityModule.kt  [modify — add emulator check]
android/.../modules/DeviceIntegrityModuleTest.kt                                         [modify]
```

### Implementation steps

1. **Kotlin `Build` property checks** (inside `DeviceIntegrityModule.check()`): check `Build.FINGERPRINT`, `Build.MODEL`, `Build.HARDWARE`, `Build.MANUFACTURER`, `Build.PRODUCT` against the known emulator string patterns from the story technical notes. These are Kotlin-layer checks (Build properties have no meaningful hook surface).

2. **Native QEMU artifact checks** (`native_checker.cpp` → new `checkEmulator()` JNI function): `access()` for each QEMU device file using `OBFSTR`-encoded paths.

3. Map any positive signal → `SecurityFlag.DEVICE_EMULATOR`

4. **Tests**: mock `Build` properties via a wrapper interface to simulate AVD/Genymotion/BlueStacks fingerprints; verify flag set/not set.

---

## S-009 — Simulator Detection (iOS)

**Story**: `docs/stories/S-009.md` | **Points**: 1 | **Priority**: Must

### Files to modify

```
ios/SecurityLib/Sources/ObjC/iOSBridge.m                                             [modify — add simulator check]
ios/SecurityLib/Sources/Swift/Modules/DeviceIntegrityModule.swift                    [modify]
```

### Implementation steps

1. In `iOSBridge.m`, add `int sec_check_simulator(void)`:
   - `#if TARGET_OS_SIMULATOR` compile-time guard: return 1 if simulator
   - Runtime fallback: `sysctlbyname("hw.machine", ...)` + `ProcessInfo.processInfo.environment["SIMULATOR_DEVICE_NAME"]` check

2. In `DeviceIntegrityModule.swift`: call `sec_check_simulator()`, map to `SecurityFlag.deviceSimulator`

3. **Tests**: compile-time guard naturally makes this true in unit tests running in simulator — verify flag is set in test target.

---

## S-010 — Frida Detection (Both Platforms)

**Story**: `docs/stories/S-010.md` | **Points**: 3 | **Priority**: Must

### Files to modify

```
android/security-lib/src/main/cpp/native_checker.cpp                                    [modify — implement checkFrida()]
android/security-lib/src/main/kotlin/com/security/lib/modules/DeviceIntegrityModule.kt  [modify]
ios/SecurityLib/Sources/ObjC/iOSBridge.m                                                [modify — implement sec_check_frida()]
ios/SecurityLib/Sources/Swift/Modules/DeviceIntegrityModule.swift                       [modify]
```

### Implementation steps

1. **Android native `checkFrida()`**:
   - TCP port probe: `socket()` + `connect()` to `127.0.0.1:27042` with timeout ~100 ms; close immediately
   - `/proc/self/maps` scan: `fopen("/proc/self/maps", "r")`, scan lines for `OBFSTR("frida")`, `OBFSTR("gum-js-loop")`, `OBFSTR("gmain")`
   - Named pipe: `access(OBFSTR("/tmp/frida-<pid>"), F_OK)` — format the path with `getpid()`
   - Return bitmask

2. **iOS native `sec_check_frida()`**:
   - dyld image scan: `_dyld_image_count()` loop looking for `OBFSTR("frida")`, `OBFSTR("cynject")` in image names
   - `/tmp/frida-<pid>` file existence check

3. Map any positive signal → `SecurityFlag.FRIDA_DETECTED` / `fridaDetected`; `ScoreEngine` applies HIGH override for this flag

4. **Tests**: mock the native bridge returning positive Frida result; verify `FRIDA_DETECTED` present and level ≥ HIGH.

---

## S-011 — Xposed / LSPosed Detection (Android)

**Story**: `docs/stories/S-011.md` | **Points**: 2 | **Priority**: Must

### Files to modify

```
android/security-lib/src/main/cpp/native_checker.cpp                                    [modify — add /proc/maps scan for Xposed]
android/security-lib/src/main/kotlin/com/security/lib/modules/DeviceIntegrityModule.kt  [modify]
```

### Implementation steps

1. **Kotlin-layer check** (in `DeviceIntegrityModule.check()`): wrap in `try/catch`:
   - `Class.forName("de.robv.android.xposed.XposedBridge")` — presence → flag
   - `System.getProperty("java.class.path")?.contains("XposedBridge")` → flag

2. **Native `/proc/maps` scan**: add `OBFSTR("XposedBridge")` and `OBFSTR("LSPosed")` to the maps scan in `checkFrida()` or a separate `checkHooking()` function

3. Map → `SecurityFlag.XPOSED_DETECTED`

4. **Tests**: mock `Class.forName` via a wrapper; verify flag set when class found.

---

## S-012 — Substrate / libhooker / TweakInject Detection (iOS)

**Story**: `docs/stories/S-012.md` | **Points**: 2 | **Priority**: Must

### Files to modify

```
ios/SecurityLib/Sources/ObjC/iOSBridge.m                                             [modify — extend dyld scan]
ios/SecurityLib/Sources/Swift/Modules/DeviceIntegrityModule.swift                    [modify]
```

### Implementation steps

1. Extend the dyld scan in `sec_check_jailbreak()` (or factor into a shared `sec_scan_dyld_images()` helper): add `OBFSTR("MobileSubstrate")`, `OBFSTR("SubstrateLoader")`, `OBFSTR("TweakInject")`, `OBFSTR("libhooker")`, `OBFSTR("Orion")` to the search strings

2. Return a separate signal bit for Substrate (distinct from jailbreak bit) so `DeviceIntegrityModule` can map it to `SecurityFlag.substrateDetected` independently

3. **Tests**: mock dyld image list injection; verify `substrateDetected` set.

---

## S-013 — Anti-Debug Detection (Both Platforms)

**Story**: `docs/stories/S-013.md` | **Points**: 3 | **Priority**: Must

### Files to modify

```
android/security-lib/src/main/cpp/native_checker.cpp                                    [modify — implement checkDebugger()]
ios/SecurityLib/Sources/ObjC/iOSBridge.m                                                [modify — implement sec_check_debugger()]
android/security-lib/src/main/kotlin/com/security/lib/modules/DeviceIntegrityModule.kt  [modify]
ios/SecurityLib/Sources/Swift/Modules/DeviceIntegrityModule.swift                       [modify]
```

### Implementation steps

1. **Android `checkDebugger()`** (native):
   - Parse `TracerPid:` from `/proc/self/status`; non-zero → debugger attached
   - `ptrace(PTRACE_TRACEME, 0, 0, 0)` — returns -1 with `errno = EPERM` if already being traced

2. **iOS `sec_check_debugger()`**:
   - `sysctl` with `CTL_KERN / KERN_PROC / KERN_PROC_PID getpid()` → check `kp_proc.p_flag & P_TRACED`
   - `ptrace(PT_DENY_ATTACH, 0, 0, 0)` — call once at library init (not in `check()`); this is a preventive measure, not detection

3. Map → `SecurityFlag.DEBUGGER_ATTACHED` / `debuggerAttached`

4. Note: `PT_DENY_ATTACH` call placement — add it to `SecurityEvaluator.init` on iOS, called once at instantiation, before any checks run.

---

## S-014 — APK Signature / Repackaging Detection (Android)

**Story**: `docs/stories/S-014.md` | **Points**: 3 | **Priority**: Must

### Files to modify

```
android/security-lib/src/main/kotlin/com/security/lib/modules/DeviceIntegrityModule.kt  [modify]
android/security-lib/src/main/cpp/string_vault.h                                         [modify — store expected SHA-256]
android/.../modules/DeviceIntegrityModuleTest.kt                                          [modify]
```

### Implementation steps

1. If `SecurityConfig.expectedSignatureSha256 == null` → skip check

2. **Signature retrieval**: use `PackageManager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)` (API 28+); fallback to `GET_SIGNATURES` for API 26–27. Hash each `Signature.toByteArray()` with `MessageDigest.getInstance("SHA-256")`, encode to Base64 (NO_WRAP).

3. **Comparison**: compare against `config.expectedSignatureSha256`. Mismatch → `SecurityFlag.APP_TAMPERED`.

4. The expected SHA-256 is provided by the integrator via `SecurityConfig`, but the architecture doc states it should also be embedded in the native layer for defence in depth. For now: Kotlin comparison against `config.expectedSignatureSha256`; the native-layer embed is a hardening step outside the story scope.

5. `ScoreEngine` critical override: `APP_TAMPERED` → CRITICAL (already implemented in S-037).

6. **Tests**: mock `PackageManager` signature; test matching cert → no flag; mismatching cert → `APP_TAMPERED`; null `expectedSignatureSha256` → check skipped.

---

## S-015 — iOS Code Signature Validation

**Story**: `docs/stories/S-015.md` | **Points**: 3 | **Priority**: Must

### Files to modify

```
ios/SecurityLib/Sources/Swift/Modules/DeviceIntegrityModule.swift   [modify]
ios/SecurityLibTests/Modules/DeviceIntegrityModuleTests.swift        [modify]
```

### Implementation steps

1. In `DeviceIntegrityModule.check()`: call `SecStaticCodeCreateWithPath(Bundle.main.bundleURL as CFURL, [], &staticCode)`; build requirement: `"anchor apple generic and identifier \"\(Bundle.main.bundleIdentifier ?? "")\""` via `SecRequirementCreateWithString`; call `SecStaticCodeCheckValidity(staticCode, [], requirement)`.

2. Non-zero return (`errSecCSSignatureFailed`, etc.) → `SecurityFlag.appTampered`

3. Note: on a non-jailbroken device this check always passes (OS enforces signing). Most useful combined with S-007. Do not add artificial failures in tests — mock the `SecStaticCode*` functions via a thin wrapper protocol.

4. **Tests**: mock wrapper returning `errSecSuccess` → no flag; mock returning `errSecCSSignatureFailed` → `appTampered` raised.
