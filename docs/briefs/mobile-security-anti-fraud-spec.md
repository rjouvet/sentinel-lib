# Security Specification & Feasibility Study
# Anti-Fraud & Media Injection Prevention for Native Mobile SDK (Android & iOS)

## Meta
- **Status**: draft
- **Author**: Analyst Agent
- **Date**: 2026-03-09
- **Version**: 1.0

---

## Table of Contents

1. [Threat Landscape Overview](#1-threat-landscape-overview)
2. [Detection & Mitigation Techniques](#2-detection--mitigation-techniques)
3. [Utility Library Design Proposal](#3-utility-library-design-proposal)
4. [State of the Art & Existing Solutions](#4-state-of-the-art--existing-solutions)
5. [Platform-Specific Considerations](#5-platform-specific-considerations)
6. [Risk Scoring Model Recommendation](#6-risk-scoring-model-recommendation)
7. [Implementation Roadmap](#7-implementation-roadmap)
8. [References & Sources](#8-references--sources)

---

## 1. Threat Landscape Overview

### 1.1 Video Injection Attacks

**How it works (Android):**
An attacker replaces the real camera feed at the OS or framework level. On Android, this is possible through several mechanisms:
- **Virtual camera apps** (e.g., DroidCam, EpocCam) register as a camera device via the `Camera2` API or via `CameraX`. When the SDK calls `CameraManager.openCamera()`, the OS returns the virtual camera as a valid `CameraDevice`.
- **Root-level injection**: On rooted devices, a modified `libcamera2ndk.so` or a Magisk module can intercept camera HAL (Hardware Abstraction Layer) calls and substitute frames before they reach the application.
- **Accessibility/Overlay injection**: The attacker renders a synthetic video stream over the camera preview but does not actually inject into the camera pipeline — the SDK still reads real frames, but the user *sees* a replaced preview. This is a UI deception attack rather than a pipeline attack.

**How it works (iOS):**
iOS is significantly more restrictive:
- Virtual cameras are possible via **ReplayKit** broadcast extensions or **third-party camera apps** that use `RPSystemBroadcastPickerView`. However, since iOS 16, apps cannot inject into another app's camera stream without explicit user action.
- On **jailbroken devices**, tweak injections (Substrate/Orion) can hook into `AVCaptureSession` delegates and swap `CMSampleBuffer` objects before they are delivered to the SDK's `captureOutput(_:didOutput:from:)` delegate.
- **Screen mirroring** via AirPlay or USB (QuickTime) does not inject into the capture pipeline but enables real-time preview exfiltration.

---

### 1.2 Deepfake / Synthetic Media

**How it works:**
The attacker presents a synthetic face (generated via GAN/diffusion model) to the physical camera of the device. This is distinct from video injection — the camera is genuine, but the subject is not. Attack surfaces:
- **Printed photo / screen replay**: Static or video displayed on a second screen or printed. The oldest and simplest attack.
- **3D mask attacks**: Physical silicone or paper masks.
- **Digital deepfake on a second device**: A looped deepfake video played on a phone/tablet held up to the SDK device's camera.
- **Real-time deepfake**: Tools like DeepFaceLive enable real-time face-swapping running locally on a GPU. When combined with a virtual camera (see 1.1), this becomes a fully digital attack chain.

Both Android and iOS are equally vulnerable at the optical layer — the sensor captures whatever is in front of it.

---

### 1.3 Emulator / Simulator Detection

**How it works (Android):**
Android emulators (AVD, Genymotion, BlueStacks, LDPlayer, MuMu) present themselves as real devices but leave detectable artifacts:
- Characteristic `Build` properties (`android.os.Build.PRODUCT`, `FINGERPRINT`, `MODEL`, `HARDWARE`, `BOARD`)
- Missing or emulated sensor data (accelerometer reports constant values)
- Specific CPU ABIs (`x86` / `x86_64` instead of `arm64-v8a`)
- Absence of telephony features (`TelephonyManager.getPhoneType()` returns `PHONE_TYPE_NONE`)
- `/dev/goldfish_pipe`, `/dev/qemu_pipe` presence (QEMU artifacts)
- `ro.kernel.qemu` system property set to `1`

**How it works (iOS):**
The iOS Simulator runs on macOS, not on real hardware:
- `TARGET_OS_SIMULATOR` preprocessor flag is set at compile time (not useful at runtime for SDK code)
- At runtime: `sysctlbyname("hw.machine")` returns `x86_64` or `arm64` (Mac architecture) instead of an iPhone model identifier like `iPhone14,3`
- `ProcessInfo.processInfo.environment["SIMULATOR_DEVICE_NAME"]` is set
- Specific device capabilities are absent (NFC, Touch ID hardware, etc.)

---

### 1.4 Virtual Camera Detection

**How it works (Android):**
Virtual cameras on Android:
- Register via the **Camera2 Virtual Camera** API introduced in Android 13 (API 33) for testing — `CameraInjectionSession`. Before API 33, virtual cameras required root or specific manufacturer APIs.
- Third-party apps like DroidCam create a V4L2 (Video4Linux2) loopback device via a PC companion app connected over USB/WiFi.
- Detecting them: Android's `CameraCharacteristics` contains metadata like `LENS_FACING`, `INFO_SUPPORTED_HARDWARE_LEVEL`, and `SENSOR_INFO_PHYSICAL_SIZE`. Virtual cameras typically report implausible sensor sizes or missing optical characteristics.

**How it works (iOS):**
- Until iOS 17, only certified external cameras (Lightning/USB-C, MFi accessories) could appear as capture devices.
- iOS 17 introduced **External Camera** support (Continuity Camera from macOS). A Mac can act as a camera for an iPhone.
- Detecting virtual cameras: check `AVCaptureDevice.deviceType` — only `.builtInWideAngleCamera`, `.builtInTelephotoCamera`, `.builtInUltraWideCamera`, and `.builtInDualCamera` types represent genuine hardware. `.external` type indicates a non-built-in source.

---

### 1.5 Root Detection (Android) / Jailbreak Detection (iOS)

**Root (Android):**
Root grants the `uid=0` (superuser) privilege. Attack surface: bypasses SELinux, allows system partition writes, enables Magisk/SuperSU hook frameworks. Detection signals:
- Presence of `su` binary in common paths (`/system/bin/su`, `/sbin/su`, `/system/xbin/su`)
- Presence of Magisk manager APK (`com.topjohnwu.magisk`) or Magisk socket (`@magisk_service`)
- Ability to write to `/system` partition
- `RootBeer`-style checks: dangerous properties (`ro.debuggable=1`), test-keys signature on ROM
- Native check: attempt `open("/proc/1/maps", O_RDONLY)` — on rooted devices, init maps may be readable

**Jailbreak (iOS):**
Jailbreaks (Unc0ver, Palera1n, Dopamine for iOS 16+) break the iOS security model by patching the kernel or exploiting PAC/PPL bypasses. Detection signals:
- Presence of Cydia/Sileo/Zebra at known paths (`/Applications/Cydia.app`)
- Presence of substrate/tweak directories (`/Library/MobileSubstrate/`, `/usr/lib/TweakInject/`)
- `fork()` succeeds (sandboxed apps cannot fork on non-jailbroken iOS)
- `stat()` on jailbreak paths returns 0 (file exists)
- Dyld image list contains unexpected frameworks (Substrate, libhooker)
- Writing to paths outside the sandbox succeeds

---

### 1.6 Runtime Tampering (Frida, Xposed, Substrate)

**How it works:**
These frameworks allow runtime modification of application logic:
- **Frida**: Injects a `frida-agent` into the process via `ptrace` (Android) or task_for_pid (iOS jailbreak). Exposes a JavaScript API to hook any function. Detection signals: `frida-server` listening on TCP 27042, presence of `frida-agent` in `/proc/self/maps`, named pipes like `frida-pipe-*`.
- **Xposed/LSPosed (Android)**: Hooks at the ART (Android Runtime) level by replacing method entry points. Detection: presence of `XposedBridge.jar` in classpath, `de.robv.android.xposed` in loaded modules.
- **Substrate/Orion/libhooker (iOS)**: Patches Objective-C method tables or Swift vtables at load time. Detection: presence of `libsubstrate.dylib`, `SubstrateLoader.dylib` in loaded dyld images.

**ptrace anti-debug technique (both platforms):**
An attacker attaches a debugger to prevent the app from attaching its own ptrace self-check, or uses `PTRACE_TRACEME` to block other debuggers.

---

### 1.7 Repackaging / APK & IPA Tampering

**How it works:**
The attacker decompiles the app (APKTool, jadx for Android; Hopper, Ghidra for iOS), modifies code (removes security checks, injects malicious logic), and republishes. Detection:
- **Android**: Verify the APK signing certificate hash against a hardcoded expected value at runtime. Check `PackageManager.getPackageInfo()` with `GET_SIGNATURES` flag. Also verify `versionCode`, `packageName`.
- **iOS**: The IPA signature is enforced by the OS (mandatory code signing). However, on jailbroken devices, `ldid` can re-sign modified binaries. Check `SecStaticCodeCreateWithPath` + `SecCodeCheckValidity`. Also validate the embedded `embedded.mobileprovision`.
- **Both**: Compute a hash of critical `.so`/`.dylib` files or DEX bytecode at startup and compare with a compile-time constant.

---

### 1.8 Overlay / Screen Capture / Mirroring Attacks

**How it works (Android):**
- **Overlay attacks**: A malicious app draws a `TYPE_APPLICATION_OVERLAY` (formerly `TYPE_SYSTEM_OVERLAY`) window over the SDK's UI. Used for UI redressing (displaying fake consent screens). Also used to capture touches.
- **Screen capture**: `MediaProjection` API allows apps with user permission to capture the screen. A background attacker app silently records the identity verification session.
- **Accessibility services**: Can read UI content and simulate taps, effectively cloning the interaction.

**How it works (iOS):**
- iOS prevents apps from drawing over other apps (no overlay permission model).
- **Screen recording**: iOS notifies apps via `UIScreen.isCaptured` (iOS 11+) — both AirPlay mirroring and screen recording set this flag.
- **ReplayKit**: Users can share their screen; `RPScreenRecorder.shared().isRecording` reflects this.

---

### 1.9 Proxy / SSL Unpinning / MitM Detection

**How it works:**
Attackers intercept HTTPS traffic using tools like Charles Proxy, mitmproxy, or Burp Suite to analyze and manipulate SDK API calls. Methods:
- Install a custom root CA certificate on the device (Android: user-installed cert; iOS: Profile with CA cert)
- Bypass SSL pinning using Frida scripts (`ssl_kill_switch2`, `apk-mitm`), or by patching the binary to skip certificate validation

**Detection signals:**
- Presence of non-system root CAs in the trust store (`X509TrustManager`)
- Proxy settings configured in device network: `NetworkInfo`, `ProxyInfo`, or `System.getProperty("http.proxyHost")`
- HTTP_PROXY / HTTPS_PROXY environment variables set
- VPN interfaces present (`NetworkCapabilities.TRANSPORT_VPN`)
- On iOS: `CFNetworkCopySystemProxySettings()` returns non-empty proxy configuration

---

### 1.10 Additional Threat Vectors

**Tapjacking (Android):** Malicious overlay captures taps meant for the SDK. Mitigated with `setFilterTouchesWhenObscured(true)` and `FLAG_SECURE`.

**Screenshot/Recording Prevention:** The window flag `FLAG_SECURE` (Android) and iOS 17+ `UIScreen.captureProtectionEnabled` prevent screenshots but not all recording vectors.

**Cloning / Parallel Space (Android):** Apps like Parallel Space run applications in a virtual environment, breaking assumptions about device uniqueness. Detectable via `/proc/self/cmdline` anomalies or detecting the clone host package.

**USB Debugging / ADB (Android):** `android.os.Build.TYPE` equals `userdebug` or `eng`; `Settings.Global.ADB_ENABLED` is 1. Active ADB connections indicate a likely development/research environment.

**Developer Mode (iOS 16+):** Enables on-device debugging without a Mac. Check via `DevicePolicyManager`-equivalent; harder on iOS — no public API. Presence of developer disk images is a signal.

---

## 2. Detection & Mitigation Techniques

### 2.1 Video Injection

| Platform | Detection Method | API / Signal | Reliability | Bypass Risk |
|----------|-----------------|--------------|-------------|-------------|
| Android | Check `CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE` for plausible values (real sensors: 1/3" to 1" range) | `CameraManager.getCameraCharacteristics()` | Medium | Attacker can spoof characteristics on rooted device |
| Android | Check `LENS_FACING` — virtual cameras may report `LENS_FACING_EXTERNAL` | `CameraCharacteristics.LENS_FACING` | High | Low — requires deep hook |
| Android | Check camera hardware level: virtual cameras often report `LIMITED` or `LEGACY` | `CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL` | Medium | Medium |
| Android | Enumerate all cameras; flag if count exceeds expected for device model | `CameraManager.getCameraIdList()` | Medium | Can enumerate selectively |
| Android | Check for DroidCam/EpocCam packages installed | `PackageManager.getInstalledPackages()` | Low | Attacker renames package |
| iOS | Verify `AVCaptureDevice.deviceType` is a built-in type | `AVCaptureDevice.deviceType` | High | Requires jailbreak to bypass |
| iOS | Check `AVCaptureDevice.position` is `.front` or `.back` (not `.unspecified`) | `AVCaptureDevice.position` | High | Requires jailbreak |
| Both | Liveness detection (passive/active): challenge the user with head movements, blink detection | Computer vision (MLKit FaceDetector, Vision framework) | High for passive deepfakes | Real-time deepfake can adapt |

**Frame-level authenticity (both platforms):**
Analyze `CMSampleBuffer` (iOS) / `Image` (Android Camera2) metadata for inconsistencies:
- Timestamp monotonicity: injected frames may have irregular `kCMSampleBufferAttachmentKey_DisplayImmediately` timestamps
- Sensor metadata in `CameraMetadata` (Android): `SENSOR_EXPOSURE_TIME`, `SENSOR_SENSITIVITY` — virtual cameras return constant or zero values

---

### 2.2 Deepfake / Liveness Detection

This is primarily a **computer vision problem**, not a device security problem. Key signals:

| Signal | Implementation | Notes |
|--------|---------------|-------|
| Passive liveness (texture analysis) | On-device ML model (TFLite / CoreML) analyzing skin texture, moiré patterns, specular reflections | Requires trained model; not covered by standard OS APIs |
| Active liveness (challenge-response) | Ask user to smile, blink, turn head; verify with face landmark detection | MLKit `FaceDetector` (Android), Vision `VNDetectFaceLandmarksRequest` (iOS) |
| Depth sensing | TrueDepth camera (Face ID iPhones), structured light sensors | `AVCaptureDeviceType.builtInTrueDepthCamera`; not available on all devices |
| Blink detection | `FaceDetector.leftEyeOpenProbability / rightEyeOpenProbability` (MLKit) | Screen replay attacks may not blink naturally |
| Reflection analysis | Detect specular highlights on glossy screens presenting deepfake | Heuristic; low reliability alone |

> **Note:** On-device deepfake detection at acceptable accuracy requires an ML model (~2–10 MB). This is best treated as a separate module or delegated to a server-side verification step.

---

### 2.3 Emulator Detection

**Android — Code Example (Kotlin):**
```kotlin
object EmulatorDetector {
    fun isEmulator(): Boolean {
        val buildSignals = listOf(
            Build.FINGERPRINT.startsWith("generic"),
            Build.FINGERPRINT.startsWith("unknown"),
            Build.MODEL.contains("google_sdk"),
            Build.MODEL.contains("Emulator"),
            Build.MODEL.contains("Android SDK built for x86"),
            Build.MANUFACTURER.contains("Genymotion"),
            Build.BRAND.startsWith("generic") && Build.DEVICE.startsWith("generic"),
            Build.PRODUCT == "google_sdk",
            Build.PRODUCT.contains("vbox86p"),    // VirtualBox
            Build.PRODUCT.contains("emulator"),
            Build.PRODUCT.contains("simulator"),
            Build.HARDWARE.contains("goldfish"),
            Build.HARDWARE.contains("ranchu"),     // QEMU ranchu
        )
        val nativeSignals = checkNativeEmulatorFiles()
        val telephonySignal = checkTelephony()
        return buildSignals.any { it } || nativeSignals || telephonySignal
    }

    private fun checkNativeEmulatorFiles(): Boolean {
        val paths = arrayOf(
            "/dev/socket/qemud",
            "/dev/qemu_pipe",
            "/system/lib/libc_malloc_debug_qemu.so",
            "/sys/qemu_trace",
            "/system/bin/qemu-props"
        )
        return paths.any { File(it).exists() }
    }

    private fun checkTelephony(): Boolean {
        // TelephonyManager.PHONE_TYPE_NONE on emulators without modem
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        return tm.phoneType == TelephonyManager.PHONE_TYPE_NONE &&
               tm.networkOperatorName.isEmpty()
    }
}
```

**iOS — Code Example (Swift):**
```swift
func isSimulator() -> Bool {
    #if targetEnvironment(simulator)
    return true
    #else
    // Runtime check for edge cases
    var size: size_t = 0
    sysctlbyname("hw.machine", nil, &size, nil, 0)
    var machine = [CChar](repeating: 0, count: Int(size))
    sysctlbyname("hw.machine", &machine, &size, nil, 0)
    let model = String(cString: machine)
    // Real devices return identifiers like "iPhone14,3"
    return model == "x86_64" || model == "arm64" && ProcessInfo.processInfo.environment["SIMULATOR_DEVICE_NAME"] != nil
    #endif
}
```

**Bypass risk:** Emulator detection via `Build` properties is easily bypassed with Magisk modules that spoof these values. **Rely on multiple signals, not a single check.**

---

### 2.4 Virtual Camera Detection

**Android:**
```kotlin
fun hasVirtualCamera(context: Context): Boolean {
    val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    for (cameraId in manager.cameraIdList) {
        val chars = manager.getCameraCharacteristics(cameraId)
        val facing = chars.get(CameraCharacteristics.LENS_FACING)
        // LENS_FACING_EXTERNAL = 2 indicates non-built-in camera
        if (facing == CameraCharacteristics.LENS_FACING_EXTERNAL) return true

        // Check for implausible sensor size (virtual cameras often report 0 or tiny values)
        val sensorSize = chars.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
        if (sensorSize != null && (sensorSize.width < 1.0f || sensorSize.height < 1.0f)) return true
    }
    return false
}
```

**iOS:**
```swift
func hasExternalCamera() -> Bool {
    let discoverySession = AVCaptureDevice.DiscoverySession(
        deviceTypes: [.external],  // iOS 17+
        mediaType: .video,
        position: .unspecified
    )
    return !discoverySession.devices.isEmpty
}
```

---

### 2.5 Root / Jailbreak Detection

**Android — Native Layer (preferred, harder to bypass):**
```c
// In JNI / native library
bool isRooted() {
    // Check su binary
    const char* su_paths[] = {
        "/system/bin/su", "/system/xbin/su", "/sbin/su",
        "/su/bin/su", "/magisk/.core/bin/su"
    };
    for (const char* path : su_paths) {
        if (access(path, F_OK) == 0) return true;
    }

    // Check Magisk socket
    struct sockaddr_un addr;
    int sock = socket(AF_UNIX, SOCK_STREAM, 0);
    memset(&addr, 0, sizeof(addr));
    addr.sun_family = AF_UNIX;
    strncpy(addr.sun_path + 1, "magisk_service", sizeof(addr.sun_path) - 2);
    addr.sun_path[0] = '\0'; // abstract namespace
    bool magisk = (connect(sock, (struct sockaddr*)&addr, sizeof(addr)) == 0);
    close(sock);
    return magisk;
}
```

**iOS — Swift:**
```swift
func isJailbroken() -> Bool {
    #if targetEnvironment(simulator)
    return false
    #else
    // File system checks
    let jailbreakPaths = [
        "/Applications/Cydia.app",
        "/Library/MobileSubstrate/MobileSubstrate.dylib",
        "/bin/bash", "/usr/sbin/sshd", "/etc/apt",
        "/private/var/lib/apt/",
        "/usr/bin/ssh",
        "/var/jb"  // Dopamine / palera1n rootless
    ]
    if jailbreakPaths.contains(where: { FileManager.default.fileExists(atPath: $0) }) {
        return true
    }

    // Write outside sandbox
    let testPath = "/private/jailbreak_test_\(UUID().uuidString)"
    do {
        try "test".write(toFile: testPath, atomically: true, encoding: .utf8)
        try FileManager.default.removeItem(atPath: testPath)
        return true  // write succeeded — jailbroken
    } catch {}

    // fork() check
    let pid = fork()
    if pid >= 0 {
        if pid > 0 { waitpid(pid, nil, 0) }
        return true  // fork succeeded — jailbroken
    }

    // Dyld image check
    let imageCount = _dyld_image_count()
    for i in 0..<imageCount {
        if let name = _dyld_get_image_name(i) {
            let imageName = String(cString: name)
            if imageName.contains("MobileSubstrate") ||
               imageName.contains("TweakInject") ||
               imageName.contains("libhooker") ||
               imageName.contains("substrate") {
                return true
            }
        }
    }
    return false
    #endif
}
```

**Bypass risk:** Both root/jailbreak detection and bypass are an arms race. Magisk's `--hide` feature and `Zygisk` module can spoof most file-based checks. The most resilient approach combines:
1. Native (JNI) checks compiled with obfuscation
2. Kernel-level integrity via **Play Integrity API** (Android) or **App Attest** (iOS)
3. Multiple independent signal sources

---

### 2.6 Runtime Tampering Detection

**Frida Detection (both platforms):**
```kotlin
// Android — check for frida-server port
fun isFridaRunning(): Boolean {
    return try {
        Socket("127.0.0.1", 27042).use { true }
    } catch (e: Exception) {
        false
    }
}

// Android — check /proc/self/maps for frida agent
fun hasFridaInMaps(): Boolean {
    File("/proc/self/maps").forEachLine { line ->
        if (line.contains("frida") || line.contains("gum-js-loop") ||
            line.contains("gmain")) return true
    }
    return false
}
```

```swift
// iOS — check dyld images for Frida
func hasFridaAgent() -> Bool {
    for i in 0..<_dyld_image_count() {
        if let name = _dyld_get_image_name(i) {
            let s = String(cString: name).lowercased()
            if s.contains("frida") || s.contains("cynject") {
                return true
            }
        }
    }
    // Check for frida pipe in /tmp
    return FileManager.default.fileExists(atPath: "/tmp/frida-\(getpid())")
}
```

**Xposed/LSPosed Detection (Android):**
```kotlin
fun isXposedInstalled(): Boolean {
    return try {
        // XposedBridge throws an exception when called from non-Xposed context
        val xposedClass = Class.forName("de.robv.android.xposed.XposedBridge")
        val field = xposedClass.getDeclaredField("disableHooks")
        field.isAccessible = true
        true
    } catch (e: ClassNotFoundException) {
        false
    } catch (e: Exception) {
        true // class found but access failed — still suspicious
    }
}
```

**Anti-debugging (Android native):**
```c
// Detect if a debugger is attached via ptrace self-check
bool isBeingDebugged() {
    // Method 1: TracerPid in /proc/self/status
    FILE* f = fopen("/proc/self/status", "r");
    char line[256];
    while (fgets(line, sizeof(line), f)) {
        if (strncmp(line, "TracerPid:", 10) == 0) {
            int tracerPid = atoi(line + 10);
            fclose(f);
            return tracerPid != 0;
        }
    }
    fclose(f);

    // Method 2: ptrace TRACEME (will fail if already being traced)
    return ptrace(PTRACE_TRACEME, 0, 0, 0) == -1;
}
```

---

### 2.7 Repackaging Detection

**Android:**
```kotlin
fun isSignatureValid(context: Context, expectedSha256: String): Boolean {
    val info = context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.GET_SIGNING_CERTIFICATES  // API 28+
    )
    val signingInfo = info.signingInfo
    val signatures = if (signingInfo.hasMultipleSigners())
        signingInfo.apkContentsSigners
    else
        signingInfo.signingCertificateHistory

    return signatures.any { signature ->
        val digest = MessageDigest.getInstance("SHA-256")
        val hash = digest.digest(signature.toByteArray())
        Base64.encodeToString(hash, Base64.NO_WRAP) == expectedSha256
    }
}
```

**iOS:**
Certificate validation is enforced by the OS. For runtime check:
```swift
func isCodeSignatureValid() -> Bool {
    var code: SecStaticCode?
    let selfPath = Bundle.main.bundleURL as CFURL
    guard SecStaticCodeCreateWithPath(selfPath, [], &code) == errSecSuccess,
          let staticCode = code else { return false }

    let policy = SecPolicyCreateBasicX509()
    var requirement: SecRequirement?
    // Verify against embedded requirement string
    let reqString = "anchor apple generic and identifier \"\(Bundle.main.bundleIdentifier ?? "")\"" as CFString
    SecRequirementCreateWithString(reqString, [], &requirement)

    return SecStaticCodeCheckValidity(staticCode, [], requirement) == errSecSuccess
}
```

---

### 2.8 Overlay / Screen Capture Detection

**Android:**
```kotlin
// Detect if FLAG_SECURE is bypassed or overlays are present
fun isObscured(view: View): Boolean {
    // Enable touch filtering for security-sensitive views
    view.filterTouchesWhenObscured = true
    // Detect overlay via MotionEvent.FLAG_WINDOW_IS_OBSCURED
    // (set this listener on the view)
    return false // actual detection is event-driven
}

// Detect screen recording via MediaProjection
// No direct detection API; use FLAG_SECURE to prevent
fun secureWindow(activity: Activity) {
    activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
}

// Check for active accessibility services that could do screen reading
fun hasAccessibilityServiceEnabled(context: Context): Boolean {
    val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    val enabledServices = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    )
    return am.isEnabled && !enabledServices.isNullOrEmpty()
}
```

**iOS:**
```swift
func isScreenBeingCaptured() -> Bool {
    return UIScreen.main.isCaptured  // iOS 11+ — true for AirPlay, screen recording
}

func setupCaptureObserver() {
    NotificationCenter.default.addObserver(
        forName: UIScreen.capturedDidChangeNotification,
        object: nil,
        queue: .main
    ) { _ in
        if UIScreen.main.isCaptured {
            // Blur or hide sensitive content
        }
    }
}
```

---

### 2.9 Proxy / SSL Unpinning / MitM Detection

**Android:**
```kotlin
fun isProxySet(): Boolean {
    val host = System.getProperty("http.proxyHost")
    val port = System.getProperty("http.proxyPort")
    return !host.isNullOrEmpty() && !port.isNullOrEmpty()
}

fun hasUserInstalledCA(context: Context): Boolean {
    val trustManager = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
    trustManager.init(null as KeyStore?)
    val x509TrustManager = trustManager.trustManagers
        .filterIsInstance<X509TrustManager>().firstOrNull() ?: return false

    // Compare accepted issuers count against system baseline
    // Elevated count suggests user-installed CAs
    return x509TrustManager.acceptedIssuers.any { cert ->
        // Check for common proxy tool CAs
        cert.subjectDN.name.contains("mitmproxy") ||
        cert.subjectDN.name.contains("Burp Suite") ||
        cert.subjectDN.name.contains("Charles Proxy")
    }
}

fun hasVpnActive(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val networks = cm.allNetworks
    return networks.any { network ->
        cm.getNetworkCapabilities(network)
            ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
    }
}
```

**Certificate Pinning (both platforms):**
Implement pinning via `OkHttp CertificatePinner` (Android) or `URLSession` with `URLSessionDelegate.urlSession(_:didReceive:completionHandler:)` (iOS). Store pin hashes as constants in native code (not in easily-patchable Kotlin/Swift).

---

### 2.10 Developer Mode & USB Debugging (Android)

**Why it matters:**
Enabling Developer Options on Android unlocks capabilities that significantly lower the bar for attacks — even without root:

| Developer Setting | Attack Surface |
|-------------------|---------------|
| **USB Debugging (ADB)** | Deploy `frida-server` over ADB without root; extract logs; sideload patched APKs |
| **Wait for debugger** | Forces the app to pause at launch until a debugger attaches — bypasses timing-based anti-debug |
| **Select debug app** | Targets a specific app for JDWP debugging |
| **Allow mock locations** | GPS spoofing for location-gated features |
| **OEM unlocking** | Prerequisite for bootloader unlock, which enables custom recovery and root |
| **Disable permission monitoring** | Some OEM builds reduce runtime permission enforcement |

iOS equivalent: **Developer Mode** (introduced in iOS 16) must be manually enabled in Settings > Privacy & Security. It allows on-device debugging via Xcode without a Mac. There is no public API to detect it at runtime on non-jailbroken iOS.

**Detection (Android):**
```kotlin
object DeveloperModeDetector {

    // USB debugging enabled via ADB
    fun isUsbDebuggingEnabled(context: Context): Boolean {
        return Settings.Global.getInt(
            context.contentResolver,
            Settings.Global.ADB_ENABLED,
            0
        ) == 1
    }

    // Device is a development/engineering build (not a retail ROM)
    fun isDevelopmentBuild(): Boolean {
        return Build.TYPE == "userdebug" || Build.TYPE == "eng"
    }

    // Bootloader is unlocked — device integrity is no longer guaranteed
    fun isBootloaderUnlocked(): Boolean {
        // ro.boot.verifiedbootstate: "green" = locked/verified, "orange" = unlocked, "red" = failed
        val verifiedBootState = SystemProperties.get("ro.boot.verifiedbootstate", "green")
        return verifiedBootState == "orange" || verifiedBootState == "red"
    }

    // OEM unlocking toggle is enabled in developer options
    fun isOemUnlockingEnabled(context: Context): Boolean {
        return Settings.Global.getInt(
            context.contentResolver,
            "oem_unlock_enabled",
            0
        ) == 1
    }

    // Wireless ADB (Android 11+) — ADB over Wi-Fi, no USB required
    fun isWirelessAdbEnabled(context: Context): Boolean {
        return Settings.Global.getInt(
            context.contentResolver,
            "adb_wifi_enabled",
            0
        ) == 1
    }
}
```

> **Note:** `SystemProperties.get()` is an internal Android API (`android.os.SystemProperties`). Access it via reflection or from a native JNI call to `__system_property_get()` to avoid lint warnings.

**Reliability & Bypass risk:**
- These are `Settings.Global` reads — accessible without special permissions, reliable on stock ROMs.
- On rooted devices, Magisk can spoof `Settings.Global` values. For `ro.boot.verifiedbootstate`, the value is set at boot by the bootloader and is harder to spoof without a custom kernel, but not impossible.
- **Play Integrity API** is the most reliable signal for bootloader unlock state — it is reflected in the `MEETS_DEVICE_INTEGRITY` verdict.

**Scoring recommendation:**
These signals carry **low individual weight** (USB debugging alone is common among developers), but contribute meaningfully in combination:

| Flag | Suggested Weight |
|------|-----------------|
| `USB_DEBUGGING_ENABLED` | 10 |
| `DEVELOPMENT_BUILD` | 15 |
| `BOOTLOADER_UNLOCKED` | 25 |
| `OEM_UNLOCKING_ENABLED` | 10 |

Add `DEVELOPMENT_BUILD` and `BOOTLOADER_UNLOCKED` to the `SecurityFlag` enum alongside the existing `USB_DEBUGGING_ENABLED`.

---

### 2.11 Sensor Integrity — Gyroscope & Accelerometer

**What these sensors measure:**

| Sensor | Measures | Android API | iOS API |
|--------|----------|-------------|---------|
| **Gyroscope** | Angular velocity (rotation rate) around X/Y/Z axes in rad/s | `Sensor.TYPE_GYROSCOPE` | `CMGyroData` via `CMMotionManager` |
| **Accelerometer** | Linear acceleration (including gravity) along X/Y/Z axes in m/s² | `Sensor.TYPE_ACCELEROMETER` | `CMAccelerometerData` via `CMMotionManager` |

No special permissions are required to read these sensors on either platform.

---

#### Use Case 1 — Emulator Detection

Emulators have no physical IMU hardware. They either:
- Return `null` when queried for the sensor (`getDefaultSensor()` returns `null`)
- Return perfectly constant values (e.g., always `0.0, 0.0, 9.8` for the accelerometer) with zero variance

Real hardware always has **sensor noise** — tiny random fluctuations even when the device is completely still. This is a physical property of MEMS sensors and cannot be realistically simulated.

**Android:**
```kotlin
class SensorIntegrityChecker(private val context: Context) {

    // Check 1: sensor hardware presence
    fun hasSensorHardware(): Boolean {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        val accel = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        return gyro != null && accel != null
    }

    // Check 2: collect samples and verify non-zero variance (noise)
    // Call this during SDK initialisation over ~1 second window
    suspend fun hasRealSensorNoise(): Boolean {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val samples = mutableListOf<Triple<Float, Float, Float>>()

        val latch = kotlinx.coroutines.CompletableDeferred<Unit>()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
                    samples.add(Triple(event.values[0], event.values[1], event.values[2]))
                    if (samples.size >= 20) latch.complete(Unit)
                }
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }

        val gyro = sm.getDefaultSensor(Sensor.TYPE_GYROSCOPE) ?: return false
        sm.registerListener(listener, gyro, SensorManager.SENSOR_DELAY_FASTEST)
        withTimeoutOrNull(2000) { latch.await() }
        sm.unregisterListener(listener)

        if (samples.size < 10) return false  // not enough data

        // Compute variance across X axis — real sensors always have noise > epsilon
        val meanX = samples.map { it.first }.average()
        val varianceX = samples.map { (it.first - meanX).pow(2) }.average()
        return varianceX > 1e-9  // emulators return exactly 0.0 variance
    }
}
```

**iOS:**
```swift
import CoreMotion

class SensorIntegrityChecker {
    private let motionManager = CMMotionManager()

    // Check 1: hardware availability
    var hasSensorHardware: Bool {
        return motionManager.isGyroAvailable && motionManager.isAccelerometerAvailable
    }

    // Check 2: variance check over sample window
    func hasRealSensorNoise(completion: @escaping (Bool) -> Void) {
        guard motionManager.isGyroAvailable else {
            completion(false)
            return
        }

        var samples: [Double] = []
        motionManager.gyroUpdateInterval = 0.05  // 20 Hz
        motionManager.startGyroUpdates(to: .main) { [weak self] data, _ in
            guard let data = data else { return }
            samples.append(data.rotationRate.x)

            if samples.count >= 20 {
                self?.motionManager.stopGyroUpdates()
                let mean = samples.reduce(0, +) / Double(samples.count)
                let variance = samples.map { pow($0 - mean, 2) }.reduce(0, +) / Double(samples.count)
                completion(variance > 1e-9)
            }
        }

        // Timeout fallback
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.0) { [weak self] in
            self?.motionManager.stopGyroUpdates()
            if samples.count < 10 { completion(false) }
        }
    }
}
```

---

#### Use Case 2 — Passive Liveness (Device Motion During Capture)

A real user holding a phone **always introduces micro-motion** — hand tremor, breathing, small postural shifts. The gyroscope and accelerometer will show non-zero variance throughout a face capture session.

An attacker who mounts the device on a **tripod or stand** to present a deepfake, a printed photo, or a screen replay will produce near-zero variance on both sensors during the capture.

**Correlation signal:**

```
Camera: face detected and moving  +  Sensors: device motion variance ≈ 0
→ Suspicious: video may be pre-recorded or injected
```

**Implementation approach:**
- Start collecting gyroscope + accelerometer samples when the camera session begins
- Compute rolling variance over the capture window (e.g., 3–5 seconds)
- If variance across all axes falls below a threshold → raise `DEVICE_STATIONARY_DURING_CAPTURE` flag
- Combine with face motion analysis: if the face moves but the device does not → strong injection signal

**Threshold guidance (empirical):**

| Scenario | Gyroscope variance (rad²/s²) |
|----------|------------------------------|
| Device on tripod | < 1×10⁻⁸ |
| Device held loosely by user | > 1×10⁻⁵ |
| Device in pocket (not in use) | 1×10⁻⁷ – 1×10⁻⁵ |

> These thresholds should be calibrated empirically across device models. Use a conservative threshold to avoid false positives on users with very steady hands.

---

#### Use Case 3 — Video Injection Correlation

Combine camera frame analysis with sensor data:

| Camera signal | Sensor signal | Interpretation |
|--------------|---------------|----------------|
| Face moving | Device moving | Normal — real user |
| Face moving | Device still | Suspicious — injected or pre-recorded video |
| Face still | Device moving | Acceptable — user paused briefly |
| Face still | Device still | Acceptable — deliberate stillness |

---

#### Limitations & Bypass Risk

| Bypass | Difficulty |
|--------|-----------|
| Attacker manually shakes the device while holding a printed photo | Low effort — easy to simulate motion artificially |
| Emulator spoofing sensor values via Magisk/Xposed hook | Medium — requires specific sensor spoofing module |
| Motorised rig that moves the device while presenting deepfake | High effort — unlikely in real-world fraud |

Sensor checks are **supporting signals**, not standalone blockers. Their value is highest when combined with camera metadata anomalies and liveness checks.

---

#### New Flags

Add to `SecurityFlag` enum:

| Flag | Trigger |
|------|---------|
| `SENSOR_HARDWARE_MISSING` | Gyroscope or accelerometer not present (strong emulator signal) |
| `SENSOR_STATIC_VALUES` | Sensor present but returns constant values with zero variance (emulator spoofing) |
| `DEVICE_STATIONARY_DURING_CAPTURE` | Near-zero motion variance throughout the face capture window |

**Suggested weights:**

| Flag | Weight |
|------|--------|
| `SENSOR_HARDWARE_MISSING` | 20 |
| `SENSOR_STATIC_VALUES` | 25 |
| `DEVICE_STATIONARY_DURING_CAPTURE` | 15 |

---

## 3. Utility Library Design Proposal

### 3.1 Architecture Overview

```
┌─────────────────────────────────────────────────────────┐
│                   SecuritySDK Public API                │
│   evaluate() → SecurityReport { score, flags, level }  │
└────────────────────────┬────────────────────────────────┘
                         │
         ┌───────────────┼───────────────┐
         ▼               ▼               ▼
  ┌─────────────┐ ┌─────────────┐ ┌─────────────┐
  │  DeviceCheck│ │  MediaCheck │ │ NetworkCheck│
  │  Module     │ │  Module     │ │  Module     │
  └──────┬──────┘ └──────┬──────┘ └──────┬──────┘
         │               │               │
  ┌──────▼──────┐ ┌──────▼──────┐ ┌──────▼──────┐
  │ Native Layer│ │ CV / Liveness│ │ TLS / Proxy │
  │ (JNI / C++) │ │ (MLKit/Vision│ │  Pinning    │
  └─────────────┘ └─────────────┘ └─────────────┘
```

### 3.2 Module Breakdown

| Module | Checks Covered | Native Required | Platform |
|--------|---------------|-----------------|----------|
| `DeviceIntegrityModule` | Root/jailbreak, emulator, repackaging, Frida/Xposed, debugger | Yes | Both |
| `CameraIntegrityModule` | Virtual camera, camera metadata validation | No | Both |
| `NetworkIntegrityModule` | Proxy, VPN, user CA, MitM | No | Both |
| `ScreenIntegrityModule` | Overlay, screen capture, FLAG_SECURE | No | Both |
| `SensorIntegrityModule` | Gyroscope/accelerometer presence, static value detection, device motion during capture | No | Both |
| `LivenessModule` | Deepfake signals, frame metadata anomalies, sensor-camera correlation | Optional (ML model) | Both |
| `PlatformAttestationModule` | Play Integrity / App Attest integration | No | Both |

### 3.3 Public API Design

**Android (Kotlin):**
```kotlin
// Configuration
data class SecurityConfig(
    val enableRootCheck: Boolean = true,
    val enableEmulatorCheck: Boolean = true,
    val enableTamperCheck: Boolean = true,
    val enableCameraCheck: Boolean = true,
    val enableNetworkCheck: Boolean = true,
    val enableScreenCheck: Boolean = true,
    val enableSensorCheck: Boolean = true,
    val enableAttestation: Boolean = false,  // requires server nonce
    val expectedSignatureSha256: String? = null,
    val pinnedCertificates: List<String> = emptyList()
)

// Result model
data class SecurityReport(
    val level: RiskLevel,              // LOW, MEDIUM, HIGH, CRITICAL
    val score: Int,                    // 0–100 (0 = clean, 100 = critical)
    val flags: Set<SecurityFlag>,      // granular signals
    val attestationToken: String?      // Play Integrity token if requested
)

enum class RiskLevel { LOW, MEDIUM, HIGH, CRITICAL }

enum class SecurityFlag {
    DEVICE_ROOTED,
    DEVICE_EMULATOR,
    DEVICE_JAILBROKEN,
    APP_TAMPERED,
    FRIDA_DETECTED,
    XPOSED_DETECTED,
    DEBUGGER_ATTACHED,
    VIRTUAL_CAMERA,
    CAMERA_METADATA_SUSPICIOUS,
    PROXY_DETECTED,
    VPN_ACTIVE,
    USER_CA_INSTALLED,
    SCREEN_CAPTURED,
    OVERLAY_DETECTED,
    ACCESSIBILITY_ACTIVE,
    USB_DEBUGGING_ENABLED,
    DEVELOPMENT_BUILD,
    BOOTLOADER_UNLOCKED,
    SENSOR_HARDWARE_MISSING,
    SENSOR_STATIC_VALUES,
    DEVICE_STATIONARY_DURING_CAPTURE
}

// Main entry point
class SecurityEvaluator(private val context: Context, private val config: SecurityConfig) {
    suspend fun evaluate(): SecurityReport
    fun evaluateCamera(cameraId: String): Set<SecurityFlag>
}
```

**iOS (Swift):**
```swift
public struct SecurityConfig {
    public var enableJailbreakCheck: Bool = true
    public var enableSimulatorCheck: Bool = true
    public var enableTamperCheck: Bool = true
    public var enableCameraCheck: Bool = true
    public var enableNetworkCheck: Bool = true
    public var enableScreenCheck: Bool = true
    public var enableSensorCheck: Bool = true
    public var enableAttestation: Bool = false
    public var pinnedCertificateSHA256: [String] = []
}

public struct SecurityReport {
    public let level: RiskLevel
    public let score: Int
    public let flags: Set<SecurityFlag>
    public let attestationToken: Data?
}

public enum RiskLevel { case low, medium, high, critical }

public enum SecurityFlag: String, CaseIterable {
    case deviceJailbroken
    case deviceSimulator
    case appTampered
    case fridaDetected
    case substrateDetected
    case debuggerAttached
    case externalCamera
    case cameraMetadataSuspicious
    case proxyDetected
    case vpnActive
    case screenCaptured
    case sensorHardwareMissing
    case sensorStaticValues
    case deviceStationaryDuringCapture
}

public final class SecurityEvaluator {
    public init(config: SecurityConfig = .init()) {}
    public func evaluate() async -> SecurityReport
    public func evaluateCamera(_ device: AVCaptureDevice) -> Set<SecurityFlag>
}
```

### 3.4 Library Constraints

- **Size target**: < 500 KB binary footprint (excluding ML model for liveness)
- **No third-party runtime dependencies** (no OkHttp, no Firebase)
- **Thread-safe**: All checks are synchronous or `async`; no shared mutable state
- **Obfuscation**: Native (C/C++) checks compiled with symbol stripping; Kotlin/Swift strings obfuscated at build time (R8/SwiftShield)
- **Minimum SDK**: Android API 26+ (Android 8.0), iOS 14+
- **Distribution**: `.aar` (Android), `.xcframework` (iOS), optionally as a Swift Package / Maven artifact

---

## 4. State of the Art & Existing Solutions

### 4.1 Comparison Table

| Solution | Type | Root/JB | Emulator | Hooking | Repack | Camera | Attestation | Liveness | License |
|----------|------|---------|----------|---------|--------|--------|-------------|----------|---------|
| **Google Play Integrity API** | Commercial (free) | Partial | Yes | Partial | Yes | No | Yes (server) | No | Free, Google ToS |
| **Apple DeviceCheck** | Commercial (free) | No | No | No | No | No | Partial | No | Free, Apple ToS |
| **Apple App Attest** | Commercial (free) | Yes | Yes | Yes | Yes | No | Yes (server) | No | Free, Apple ToS |
| **FreeRASP** (talsec) | OSS | Yes | Yes | Yes | Yes | No | No | No | Apache 2.0 |
| **Appdome** | Commercial | Yes | Yes | Yes | Yes | No | Yes | No | Commercial |
| **Guardsquare DexGuard/iXGuard** | Commercial | Yes | Yes | Yes | Yes | No | No | No | Commercial |
| **Promon SHIELD** | Commercial | Yes | Yes | Yes | Yes | No | No | No | Commercial |
| **RootBeer (Android)** | OSS | Yes | No | No | No | No | No | No | Apache 2.0 |
| **IOSSecuritySuite** | OSS | No | Yes | Yes | No | No | No | No | MIT |
| **Custom (this proposal)** | Internal | Yes | Yes | Yes | Yes | Yes | Yes | Partial | Internal |

### 4.2 Detailed Analysis

**Google Play Integrity API**
- Covers: device integrity verdict (`MEETS_DEVICE_INTEGRITY`, `MEETS_BASIC_INTEGRITY`), app integrity (cert match), account activity signals
- Misses: camera integrity, network proxy detection, real-time hooking detection (server-side check only)
- Requires: internet connectivity + Google Play Services; not available on Huawei/AOSP devices
- Latency: 100–500ms (server roundtrip)
- **Recommendation**: Use as a complement, not sole defense

**Apple App Attest (iOS 14+)**
- Covers: device attestation (hardware-backed), app signature verification
- Misses: jailbreak detection is inferred (jailbroken devices cannot pass attest), camera checks, network checks
- Requires: server-side challenge/response; internet connectivity
- **Recommendation**: Essential for iOS; combine with on-device checks

**FreeRASP**
- Covers most static device checks (root, emulator, Frida, tampering, debugger)
- Misses: camera checks, network checks, liveness
- OSS with a subscription for production use (the "free" tier has rate limits / requires registration)
- **Recommendation**: Good baseline for root/jailbreak/hooking; integrate and extend

**Guardsquare / Appdome / Promon**
- Enterprise solutions with RASP (Runtime Application Self-Protection)
- Inject protection at the bytecode/IR level (not just SDK integration)
- Very high bypass resistance for static analysis
- Expensive (~$50K–$200K/yr); not suitable for open SDK distribution
- **Recommendation**: Consider for the host app wrapping the SDK, not for SDK itself

**IOSSecuritySuite**
- MIT licensed, covers: jailbreak, debugger, Frida, emulator, reverse engineering on iOS
- Well-maintained (last update 2024)
- **Recommendation**: Directly usable; wrap with this proposal's API for consistency

---

## 5. Platform-Specific Considerations

### 5.1 Android

| Aspect | Detail |
|--------|--------|
| **Security model** | Linux DAC + SELinux MAC. Root bypasses SELinux via `setenforce 0` or custom policy. Verified Boot (dm-verity) protects system partition at boot but is bypassable with unlocked bootloader. |
| **Key APIs** | `CameraManager`, `Camera2`, `TelephonyManager`, `PackageManager.GET_SIGNING_CERTIFICATES`, `MediaProjection`, `NetworkCapabilities` |
| **Play Integrity** | Available on devices with Google Play Services (>95% of non-China market). Requires `com.google.android.play:integrity` SDK. |
| **Restrictions** | `READ_PRIVILEGED_PHONE_STATE` not available to third-party apps (IMEI not accessible since API 29). `/proc/self/maps` readable but may be filtered on some OEM builds. |
| **Obfuscation tools** | R8 (built into AGP), ProGuard, DexGuard (commercial) |
| **Fragmentation** | Massive OEM variation (Samsung Knox modifies security model; Huawei has no GMS). Build properties are less reliable on heavily customized ROMs. |
| **Rooting landscape (2025)** | Magisk + Zygisk dominates. Zygisk can hide from `/proc/self/maps` and deny root to specific apps (`MagiskHide` successor). Play Integrity is the most reliable counter. |

### 5.2 iOS

| Aspect | Detail |
|--------|--------|
| **Security model** | Mandatory sandboxing, mandatory code signing, PAC (Pointer Authentication Codes) on A12+, PPL (Page Protection Layer). Jailbreaks require kernel exploits (CVEs). |
| **Key APIs** | `AVFoundation`, `Vision`, `CoreML`, `DeviceCheck`, `DCAppAttestService`, `UIScreen.isCaptured`, `SecStaticCodeCheckValidity` |
| **App Attest** | Available iOS 14+; requires entitlement `com.apple.developer.devicecheck.appattest-environment`. Passes `DCAppAttestService.attestKey()`. |
| **Restrictions** | No access to IMEI, UDID, MAC address (privacy restrictions since iOS 7/10). No `/proc` filesystem. Limited ability to enumerate processes. `fork()` only allowed for sandboxed extensions under specific entitlements. |
| **Obfuscation tools** | SwiftShield (OSS), Obfuscator-LLVM, iXGuard (commercial) |
| **Jailbreak landscape (2025)** | Palera1n (checkm8, hardware-based, A8–A11 only), Dopamine (iOS 15–16 semi-untethered), MDC (MacDirtyCow, iOS 15.x, patched). Modern iPhones (A12+) are harder to jailbreak. |
| **Camera access** | Strict permission model. `AVCaptureDevice` enumeration is straightforward. Third-party camera injection impossible without jailbreak or explicit user action (iOS 17 external camera). |
| **TrustZone / Secure Enclave** | Touch ID / Face ID templates never leave the Secure Enclave. SDK cannot access biometric data directly — only pass/fail via `LAContext`. |

### 5.3 Cross-Platform Gaps

| Feature | Android | iOS |
|---------|---------|-----|
| Detect active debugger | `/proc/self/status` TracerPid | `sysctl PT_DENY_ATTACH` |
| Detect hooking framework | `/proc/self/maps`, class inspection | `_dyld_image_count()` |
| Attestation | Play Integrity (cloud) | App Attest (cloud) |
| Virtual camera detection | `CameraCharacteristics.LENS_FACING` | `AVCaptureDevice.deviceType == .external` |
| Screen capture detection | `FLAG_SECURE` (prevention); no detection API | `UIScreen.isCaptured` |
| Root/JB detection | File system + native checks | File system + `fork()` + dyld |
| Certificate transparency | Yes (`NetworkSecurityConfig`) | Yes (`NSRequiresCertificateTransparency`) |

---

## 6. Risk Scoring Model Recommendation

### 6.1 Signal Weight Table

| Signal | Weight | Rationale |
|--------|--------|-----------|
| `DEVICE_ROOTED` | 40 | High impact — entire security model compromised |
| `DEVICE_JAILBROKEN` | 40 | Same as root |
| `APP_TAMPERED` | 40 | Direct evidence of malicious modification |
| `FRIDA_DETECTED` | 35 | Active attack tooling present |
| `XPOSED_DETECTED` | 30 | Hooking framework installed |
| `DEBUGGER_ATTACHED` | 30 | Active analysis session |
| `DEVICE_EMULATOR` | 25 | Automation / testing environment |
| `VIRTUAL_CAMERA` | 30 | Direct video injection risk |
| `CAMERA_METADATA_SUSPICIOUS` | 20 | Potential injection with spoofed metadata |
| `USER_CA_INSTALLED` | 20 | MitM infrastructure in place |
| `PROXY_DETECTED` | 15 | Possible traffic interception |
| `VPN_ACTIVE` | 10 | May be legitimate; lower weight |
| `SCREEN_CAPTURED` | 20 | Session exfiltration risk |
| `OVERLAY_DETECTED` | 15 | UI deception possible |
| `ACCESSIBILITY_ACTIVE` | 10 | Could be legitimate assistive tech |
| `USB_DEBUGGING_ENABLED` | 10 | Development flag; elevated risk |
| `SENSOR_HARDWARE_MISSING` | 20 | Gyroscope/accelerometer absent — strong emulator signal |
| `SENSOR_STATIC_VALUES` | 25 | Sensor present but zero variance — emulator spoofing |
| `DEVICE_STATIONARY_DURING_CAPTURE` | 15 | No motion during face capture — tripod/deepfake setup |

### 6.2 Score Computation

```
rawScore = sum of weights for all active flags
score = min(rawScore, 100)
```

### 6.3 Risk Level Thresholds

| Score Range | Level | Recommended Action |
|-------------|-------|--------------------|
| 0–14 | **LOW** | Proceed normally |
| 15–29 | **MEDIUM** | Log, apply enhanced server-side verification, consider soft block |
| 30–54 | **HIGH** | Require step-up authentication, block sensitive operations |
| 55–100 | **CRITICAL** | Hard block session; alert fraud team |

### 6.4 Override Rules (Critical Flags)

Certain flags **automatically elevate to CRITICAL** regardless of score:
- `APP_TAMPERED` → always CRITICAL
- `FRIDA_DETECTED` → always HIGH or above
- `VIRTUAL_CAMERA` + any other flag → always HIGH or above

### 6.5 Adjusting for Context

The host SDK should be able to override thresholds per use case:
- Identity verification onboarding: stricter (MEDIUM → block)
- Re-authentication on trusted device: more lenient (VPN acceptable)

```kotlin
data class SecurityPolicy(
    val blockLevel: RiskLevel = RiskLevel.HIGH,
    val ignoredFlags: Set<SecurityFlag> = emptySet(),
    val requiredFlags: Set<SecurityFlag> = emptySet()  // block if any of these absent? (future: posture checks)
)
```

---

## 7. Implementation Roadmap

### Phase 0 — Foundation (Sprint 1–2)

**Goal:** Establish library skeleton, CI, and build system.

- [ ] Set up Android library module (`.aar`) with JNI support
- [ ] Set up iOS `xcframework` with Swift + Objective-C bridging
- [ ] Define public API contracts (as per Section 3.3)
- [ ] Set up unit test harnesses (emulator and simulator targets)
- [ ] Configure code obfuscation (R8 rules for Android, build phase script for iOS)

---

### Phase 1 — MVP: Core Device Integrity (Sprint 3–5)

**Priority: Highest impact, highest ROI**

| Check | Platform | Effort |
|-------|----------|--------|
| Root detection (file + native su check) | Android | S |
| Jailbreak detection (file + fork + dyld) | iOS | S |
| Emulator detection (Build props + native files) | Android | S |
| Simulator detection (sysctlbyname) | iOS | XS |
| Frida detection (port 27042 + /proc/maps) | Android | S |
| Frida detection (dyld image list) | iOS | S |
| App signature validation | Android | S |
| Repackaging check (App Attest basic) | iOS | M |
| Basic risk scoring engine | Both | M |
| FLAG_SECURE on sensitive views | Android | XS |
| UIScreen.isCaptured monitoring | iOS | XS |

**Deliverable:** `SecurityEvaluator.evaluate()` returns a `SecurityReport` covering device + hooking + repackaging signals.

---

### Phase 2 — Camera & Network Integrity (Sprint 6–7)

| Check | Platform | Effort |
|-------|----------|--------|
| Virtual camera detection (LENS_FACING_EXTERNAL) | Android | S |
| External camera detection (.external type) | iOS | S |
| Camera sensor metadata anomaly detection | Android | M |
| Proxy detection (system properties) | Android | S |
| Proxy detection (CFNetworkCopySystemProxySettings) | iOS | S |
| VPN detection | Both | S |
| User-installed CA detection | Android | M |
| Certificate pinning integration helper | Both | M |

---

### Phase 3 — Advanced Tampering & Attestation (Sprint 8–10)

| Check | Platform | Effort |
|-------|----------|--------|
| Xposed/LSPosed detection | Android | S |
| Anti-debug (TracerPid + ptrace TRACEME) | Android native | M |
| Anti-debug (PT_DENY_ATTACH) | iOS native | M |
| Magisk socket detection | Android native | M |
| DEX integrity hash check | Android | M |
| Google Play Integrity API integration | Android | M |
| Apple App Attest integration | iOS | M |
| Overlay detection + touch filtering | Android | S |
| Accessibility service enumeration | Android | S |

---

### Phase 4 — Liveness & ML-Based Signals (Sprint 11–14)

**Note:** This phase requires a trained liveness model and has significant ML engineering cost.

| Check | Platform | Effort |
|-------|----------|--------|
| Frame timestamp anomaly detection | Both | M |
| Camera sensor value consistency check | Android | M |
| Passive liveness model (TFLite) | Android | XL |
| Passive liveness model (CoreML) | iOS | XL |
| Active liveness (blink/head turn challenge) | Both | L |
| Deepfake screen detection (moiré pattern) | Both | L |

---

### Phase 5 — Hardening & Evasion Resistance (Sprint 15–16)

- [ ] String encryption in native layer (XOR / AES constants)
- [ ] Control flow obfuscation in JNI code
- [ ] Anti-tampering integrity checks on the security library itself
- [ ] Build reproducibility and SBOM generation
- [ ] Penetration testing engagement with red team
- [ ] Bypass documentation and counter-bypass patches

---

### Effort Sizing Key

| Code | Meaning |
|------|---------|
| XS | < 0.5 day |
| S | 0.5–1 day |
| M | 2–3 days |
| L | 1 week |
| XL | 2–4 weeks |

---

## 8. References & Sources

### Official Documentation

- [Android Camera2 API — CameraCharacteristics](https://developer.android.com/reference/android/hardware/camera2/CameraCharacteristics)
- [Android Play Integrity API](https://developer.android.com/google/play/integrity)
- [Apple DeviceCheck Framework](https://developer.apple.com/documentation/devicecheck)
- [Apple App Attest](https://developer.apple.com/documentation/devicecheck/establishing_your_app_s_integrity)
- [AVCaptureDevice — Apple Developer](https://developer.apple.com/documentation/avfoundation/avcapturedevice)
- [UIScreen.isCaptured — Apple Developer](https://developer.apple.com/documentation/uikit/uiscreen/2921651-iscaptured)
- [Android Network Security Configuration](https://developer.android.com/training/articles/security-config)
- [Android WindowManager.LayoutParams.FLAG_SECURE](https://developer.android.com/reference/android/view/WindowManager.LayoutParams#FLAG_SECURE)

### OWASP

- [OWASP Mobile Application Security Verification Standard (MASVS) v2](https://mas.owasp.org/MASVS/)
- [OWASP Mobile Security Testing Guide (MSTG)](https://mas.owasp.org/MASTG/)
- [OWASP MASVS-RESILIENCE controls](https://mas.owasp.org/MASVS/controls/MASVS-RESILIENCE/)

### Open Source Projects

- [FreeRASP / talsec-security](https://github.com/talsec/Free-RASP-Android)
- [RootBeer — Android root detection](https://github.com/scottyab/rootbeer)
- [IOSSecuritySuite](https://github.com/securing/IOSSecuritySuite)
- [apk-mitm](https://github.com/shroudedcode/apk-mitm)
- [ssl_kill_switch2 (Frida script)](https://github.com/nabla-c0d3/ssl-kill-switch2)

### Research Papers & Blogs

- Citizen Lab / Lookout: *Mobile Threat Landscape Reports 2024*
- *"SoK: Anti-Cheat and the Security Arms Race"* — IEEE S&P 2023 (applicable patterns)
- NowSecure: *Android and iOS Security Research Blog* (nowsecure.com/blog)
- vx-underground / Intezer: deepfake and synthetic media attack research (2024–2025)
- *"FaceGuard: Liveness Detection for Face Anti-Spoofing"* — arXiv 2023
- Guardsquare: *State of Mobile App Security 2024*

### CVEs Referenced

- CVE-2023-32434 — iOS kernel vulnerability exploited by Triangulation (code injection)
- CVE-2024-23225 — iOS memory corruption (used in jailbreak chains)
- CVE-2023-4863 — WebP heap overflow (exploited for Android RCE)
- Magisk Zygisk evasion techniques (no CVE — tracked via XDA/GitHub)
