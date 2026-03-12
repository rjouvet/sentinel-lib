# Coder Tasks — Phase 2: Camera, Network & Screen Integrity

**Stories**: S-016, S-017, S-018, S-019, S-020, S-021, S-022, S-023, S-024, S-025, S-026, S-027
**Architecture ref**: `docs/architecture/mobile-security-anti-fraud-architecture.md` §3, §6, §8
**Prerequisites**: Phase 1 complete. `SecurityModule` infrastructure, `SignalAggregator`, and `DeviceIntegrityModule` all exist.

---

## S-016 — Virtual Camera Detection (Android)

**Story**: `docs/stories/S-016.md` | **Points**: 2 | **Priority**: Must

### Files to create / modify

```
android/security-lib/src/main/kotlin/com/security/lib/modules/CameraIntegrityModule.kt   [new]
android/security-lib/src/main/kotlin/com/security/lib/SecurityEvaluator.kt               [modify — register module + expose evaluateCamera()]
android/.../modules/CameraIntegrityModuleTest.kt                                          [new]
```

### Implementation steps

1. **`CameraIntegrityModule`** (internal, implements `SecurityModule`):
   - `moduleId = "camera_integrity"`; `isEnabled = config.enableCameraCheck`
   - `check()`: enumerate `CameraManager.getCameraIdList()`; for each ID call `getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING)`; `LENS_FACING_EXTERNAL` (value 2) → add `SecurityFlag.VIRTUAL_CAMERA` to result set

2. **`SecurityEvaluator.evaluateCamera(cameraId: String): Set<SecurityFlag>`**: instantiate `CameraIntegrityModule` and call camera-specific checks for the provided `cameraId` only (not a full `evaluate()` — synchronous, no timeout wrapping needed)

3. **Tests**: mock `CameraManager` returning a camera with `LENS_FACING_EXTERNAL` → `VIRTUAL_CAMERA` returned; mock front/rear cameras only → no flag

---

## S-017 — External Camera Detection (iOS)

**Story**: `docs/stories/S-017.md` | **Points**: 2 | **Priority**: Must

### Files to create / modify

```
ios/SecurityLib/Sources/Swift/Modules/CameraIntegrityModule.swift      [new]
ios/SecurityLib/Sources/Swift/SecurityEvaluator.swift                  [modify — register module + expose evaluateCamera(_:)]
ios/SecurityLibTests/Modules/CameraIntegrityModuleTests.swift          [new]
```

### Implementation steps

1. **`CameraIntegrityModule.swift`** (internal):
   - `check()`: guard `#available(iOS 17, *)` — use `AVCaptureDevice.DiscoverySession(deviceTypes: [.external], ...)` to detect external cameras → `SecurityFlag.virtualCamera`
   - Fallback for iOS 14–16: no flag from this check; S-018 metadata checks provide coverage

2. **`SecurityEvaluator.evaluateCamera(_ device: AVCaptureDevice)`**: synchronous; call `CameraIntegrityModule` camera-specific checks for the provided device

3. **Tests**: mock `AVCaptureDevice` with `.external` type on iOS 17+ → `virtualCamera` returned; built-in device → no flag; verify no crash on iOS 14–16 (test using availability guard)

---

## S-018 — Camera Sensor Metadata Anomaly Detection (Android)

**Story**: `docs/stories/S-018.md` | **Points**: 3 | **Priority**: Should

### Files to modify

```
android/security-lib/src/main/kotlin/com/security/lib/modules/CameraIntegrityModule.kt   [modify]
android/.../modules/CameraIntegrityModuleTest.kt                                          [modify]
```

### Implementation steps

1. In `CameraIntegrityModule`, for each camera characteristic set:
   - `SENSOR_INFO_PHYSICAL_SIZE`: flag if width < 1.0f mm OR height < 1.0f mm → `SecurityFlag.CAMERA_METADATA_SUSPICIOUS`
   - `INFO_SUPPORTED_HARDWARE_LEVEL`: `HARDWARE_LEVEL_LEGACY` (0) combined with a small sensor size → flag
   - `SENSOR_INFO_PIXEL_ARRAY_SIZE`: width < 640 OR height < 480 → flag

2. These checks run inside both `check()` (general evaluation) and `evaluateCamera(cameraId)` (targeted pre-session check)

3. **Tests**: mock characteristics with physical size 0.5f × 0.5f → flag raised; mock real phone sensor (e.g. 5.6mm × 4.2mm) → no flag

---

## S-019 — Frame-Level Sensor Metadata Validation (Android)

**Story**: `docs/stories/S-019.md` | **Points**: 5 | **Priority**: Should

### Files to create / modify

```
android/security-lib/src/main/kotlin/com/security/lib/modules/CameraIntegrityModule.kt   [modify — add CaptureResult analysis]
android/.../modules/CameraIntegrityModuleTest.kt                                          [modify]
```

### Implementation steps

1. Add `fun analyseCaptureResults(results: List<CaptureResult>): Set<SecurityFlag>` to `CameraIntegrityModule` (public within module for host SDK integration):
   - Collect `SENSOR_EXPOSURE_TIME` and `SENSOR_SENSITIVITY` from each `CaptureResult`
   - Compute variance of `SENSOR_EXPOSURE_TIME` values: if variance == 0 across all frames → `CAMERA_METADATA_SUSPICIOUS`
   - Compute variance of `SENSOR_SENSITIVITY` values: if all identical → flag
   - Require minimum 10 frames; fewer → skip

2. The host SDK calls this method during the preview warm-up phase, passing `CaptureResult` objects from the Camera2 `CameraCaptureSession.CaptureCallback`. Document this integration point in KDoc.

3. **Tests**: list of 10 identical exposure times → flag; list with natural variance → no flag; fewer than 10 results → no flag

---

## S-020 — Proxy Detection (Both Platforms)

**Story**: `docs/stories/S-020.md` | **Points**: 2 | **Priority**: Must

### Files to create / modify

```
android/security-lib/src/main/kotlin/com/security/lib/modules/NetworkIntegrityModule.kt   [new]
android/security-lib/src/main/kotlin/com/security/lib/SecurityEvaluator.kt                [modify — register module]
ios/SecurityLib/Sources/Swift/Modules/NetworkIntegrityModule.swift                         [new]
ios/SecurityLib/Sources/Swift/SecurityEvaluator.swift                                      [modify — register module]
android/.../modules/NetworkIntegrityModuleTest.kt                                          [new]
ios/SecurityLibTests/Modules/NetworkIntegrityModuleTests.swift                             [new]
```

### Implementation steps

1. **Android `NetworkIntegrityModule`** (internal):
   - `isEnabled = config.enableNetworkCheck`
   - Proxy check: `System.getProperty("http.proxyHost")?.isNotBlank() == true` → `SecurityFlag.PROXY_DETECTED`
   - Also query `ConnectivityManager` for `ProxyInfo` on the active network

2. **iOS `NetworkIntegrityModule.swift`** (internal):
   - `CFNetworkCopySystemProxySettings()` → check for `kCFNetworkProxiesHTTPEnable == 1` or `kCFNetworkProxiesHTTPSEnable == 1` → `SecurityFlag.proxyDetected`

3. **Tests**: mock proxy system property set → flag; mock empty → no flag (Android); mock CFNetwork proxy dict → flag/no flag (iOS)

---

## S-021 — VPN Detection (Both Platforms)

**Story**: `docs/stories/S-021.md` | **Points**: 2 | **Priority**: Should

### Files to modify

```
android/security-lib/src/main/kotlin/com/security/lib/modules/NetworkIntegrityModule.kt   [modify]
ios/SecurityLib/Sources/Swift/Modules/NetworkIntegrityModule.swift                         [modify]
```

### Implementation steps

1. **Android**: `ConnectivityManager.allNetworks` → `getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN)` → `SecurityFlag.VPN_ACTIVE`

2. **iOS**: use `getifaddrs()` — iterate interfaces looking for `utun*`; presence → `SecurityFlag.vpnActive`. Alternatively check `NWPathMonitor` path for `.other` interface type with a "utun" name pattern.

3. Weight is intentionally low (10 pts) — do not change.

---

## S-022 — User-Installed CA Detection (Android)

**Story**: `docs/stories/S-022.md` | **Points**: 3 | **Priority**: Must

### Files to modify

```
android/security-lib/src/main/kotlin/com/security/lib/modules/NetworkIntegrityModule.kt   [modify]
android/.../modules/NetworkIntegrityModuleTest.kt                                          [modify]
```

### Implementation steps

1. Instantiate `TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())`; init with `null` KeyStore; get `X509TrustManager`

2. Iterate `acceptedIssuers` list; check CN of each for known proxy tool patterns: `mitmproxy`, `Burp Suite`, `Charles Proxy`, `ZAP`, `OWASP` (case-insensitive) → `SecurityFlag.USER_CA_INSTALLED`

3. **Tests**: mock `TrustManager` with a fake issuer CN containing "mitmproxy" → flag; mock with only system issuers → no flag

---

## S-023 — Certificate Pinning Helper (Both Platforms)

**Story**: `docs/stories/S-023.md` | **Points**: 5 | **Priority**: Must

### Files to modify

```
android/security-lib/src/main/kotlin/com/security/lib/NetworkSecurityHelper.kt   [modify — implement createPinnedOkHttpClient()]
android/security-lib/src/main/cpp/native_checker.cpp                              [modify — store pin hashes as byte arrays]
ios/SecurityLib/Sources/Swift/NetworkSecurityHelper.swift                          [modify — implement createPinnedURLSession()]
ios/SecurityLib/Sources/ObjC/iOSBridge.m                                          [modify — expose pin hash retrieval C function]
android/.../NetworkSecurityHelperTest.kt                                           [new]
```

### Implementation steps

1. **Native pin storage**: in `native_checker.cpp`, store `SecurityConfig.pinnedCertificates` values as byte arrays (not char*) in a static array. Expose via JNI `getPinnedHashes()` returning a `jobjectArray`. On iOS, expose via `sec_get_pinned_hashes()` C function.

2. **Android `NetworkSecurityHelper.createPinnedOkHttpClient()`**:
   - Retrieve hashes from native via `AndroidBridge.getPinnedHashes()`
   - Build `OkHttpClient.Builder().certificatePinner(CertificatePinner.Builder().add(hostname, *hashes).build()).build()`
   - If `config.pinnedCertificates` is empty → return an unpinned `OkHttpClient` with a log warning in debug

3. **iOS `NetworkSecurityHelper.createPinnedURLSession()`**:
   - Retrieve hashes from C bridge
   - Implement a `URLSessionDelegate` that overrides `urlSession(_:didReceive:completionHandler:)` → `SecTrust` validation against pinned hashes
   - Return a `URLSession(configuration: .default, delegate: pinnedDelegate, delegateQueue: nil)`

4. **Backup pin requirement**: if only one hash is provided, log a warning in debug builds — at least 2 pins are required for rotation safety (do not enforce as hard error)

5. **Tests**: mock a server certificate and verify pinning acceptance/rejection (use a self-signed cert in test fixtures)

---

## S-024 — FLAG_SECURE & Screen Capture Prevention (Android)

**Story**: `docs/stories/S-024.md` | **Points**: 1 | **Priority**: Must

### Files to modify

```
android/security-lib/src/main/kotlin/com/security/lib/UISecurityHelper.kt   [modify — implement secureWindow()]
android/.../UISecurityHelperTest.kt                                           [new]
```

### Implementation steps

1. **`UISecurityHelper.secureWindow(activity: Activity)`**: `activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)`. Document in KDoc: must be called before `setContentView()`.

2. No flag is raised by this method — it is a preventive control. It does not interact with `SecurityEvaluator`.

3. **Tests**: verify `FLAG_SECURE` is set on the window after calling `secureWindow()` (use `Robolectric` or shadow Activity).

---

## S-025 — Screen Capture Detection (iOS)

**Story**: `docs/stories/S-025.md` | **Points**: 2 | **Priority**: Must

### Files to create / modify

```
ios/SecurityLib/Sources/Swift/Modules/ScreenIntegrityModule.swift          [new]
ios/SecurityLib/Sources/Swift/UISecurityHelper.swift                        [modify — implement startCaptureObserver()]
ios/SecurityLib/Sources/Swift/SecurityEvaluator.swift                       [modify — register module]
ios/SecurityLibTests/Modules/ScreenIntegrityModuleTests.swift               [new]
ios/SecurityLibTests/UISecurityHelperTests.swift                             [new]
```

### Implementation steps

1. **`ScreenIntegrityModule.swift`** (internal):
   - `isEnabled = config.enableScreenCheck`
   - `check()`: `UIScreen.main.isCaptured` → `SecurityFlag.screenCaptured`. This call must happen on the main actor; dispatch via `await MainActor.run { UIScreen.main.isCaptured }`.

2. **`UISecurityHelper.startCaptureObserver(onChange:)`** (public, `@MainActor`):
   - Register for `UIScreen.capturedDidChangeNotification` on `NotificationCenter.default`
   - On notification: invoke `onChange(UIScreen.main.isCaptured)`
   - `stopCaptureObserver()`: remove observer

3. **Tests**: mock `UIScreen.isCaptured = true` → `screenCaptured` in module result; verify observer fires with correct `Bool` value; verify `@MainActor` constraint (test on MainActor)

---

## S-026 — Accessibility Service Detection (Android)

**Story**: `docs/stories/S-026.md` | **Points**: 2 | **Priority**: Should

### Files to create / modify

```
android/security-lib/src/main/kotlin/com/security/lib/modules/ScreenIntegrityModule.kt   [new]
android/security-lib/src/main/kotlin/com/security/lib/SecurityEvaluator.kt               [modify — register module]
android/.../modules/ScreenIntegrityModuleTest.kt                                          [new]
```

### Implementation steps

1. **`ScreenIntegrityModule.kt`** (internal, implements `SecurityModule`):
   - `isEnabled = config.enableScreenCheck`
   - Accessibility check: `(getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager).isEnabled` → `SecurityFlag.ACCESSIBILITY_ACTIVE`
   - Screen capture detection (Android): `MediaProjectionManager` active session detection if available; otherwise rely on `FLAG_SECURE` (preventive, no flag)

2. **Tests**: mock `AccessibilityManager.isEnabled = true` → flag; false → no flag

---

## S-027 — Touch Filtering Against Overlay Tapjacking (Android)

**Story**: `docs/stories/S-027.md` | **Points**: 1 | **Priority**: Must

### Files to modify

```
android/security-lib/src/main/kotlin/com/security/lib/UISecurityHelper.kt   [modify — implement secureView()]
android/.../UISecurityHelperTest.kt                                           [modify]
```

### Implementation steps

1. **`UISecurityHelper.secureView(view: View)`**: `view.filterTouchesWhenObscured = true`. This is the entire implementation — the Android framework handles the rest.

2. Does not raise any security flag — preventive control only.

3. **Tests**: verify `filterTouchesWhenObscured` is `true` after calling `secureView(view)`.
