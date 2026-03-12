# Architecture: Mobile Security Utility Library — Anti-Fraud & Media Injection Prevention

## Meta
- **Status**: approved
- **PRD**: docs/prd/mobile-security-anti-fraud-prd.md
- **Author**: Architect Agent
- **Date**: 2026-03-12
- **Version**: 1.1
- **Review**: Architecture review applied 2026-03-12 — see Section 13

---

## Table of Contents

1. [Overview](#1-overview)
2. [System Context](#2-system-context)
3. [Component Architecture](#3-component-architecture)
4. [Layer Architecture](#4-layer-architecture)
5. [Data Model](#5-data-model)
6. [API Contracts](#6-api-contracts)
7. [Technology Stack](#7-technology-stack)
8. [Security Architecture](#8-security-architecture)
9. [Infrastructure & Deployment](#9-infrastructure--deployment)
10. [Cross-Cutting Concerns](#10-cross-cutting-concerns)
11. [Risks & Mitigations](#11-risks--mitigations)
12. [Architecture Decision Records](#12-architecture-decision-records)
13. [Architecture Review Log](#13-architecture-review-log)

---

## 1. Overview

### Design Philosophy

The library is a **zero-UI, zero-network, embeddable security signal aggregator**. It is not an SDK itself — it is a subsystem designed to be embedded inside an existing identity verification SDK. Every architectural decision flows from three non-negotiable constraints:

1. **Adversarial runtime**: Every public-facing check must assume it is running inside a potentially hostile process — hooks, patches, and memory inspection are expected.
2. **Performance budget**: The entire `evaluate()` call must complete in under 300 ms. Any check that risks blocking longer must be async or time-bounded.
3. **Zero PII**: The library must be incapable of collecting, persisting, or transmitting personal data. The output (`SecurityReport`) contains only an integer score and an enum set.

### Architectural Style

**Layered monolith with a hardened native core.** The library is not a microservice — it is a single compiled binary artifact (AAR / xcframework). Internally it is structured as a set of independent detection modules wired together by an aggregation engine.

The native layer (C/C++) is the root of trust. All checks that touch file system paths, socket connections, process maps, or system properties run in JNI/native code where Java/Swift-layer hooks (Xposed, Substrate) cannot intercept them without kernel access. The Kotlin/Swift layer is a thin API surface and platform bridge.

---

## 2. System Context

### 2.1 Context Diagram

```mermaid
C4Context
    title System Context — Mobile Security Library

    Person(endUser, "End User", "Performs identity verification on mobile device")
    Person(fraudAnalyst, "Fraud Analyst", "Reviews session risk signals")
    Person(sdkIntegrator, "SDK Integrator", "B2B developer embedding the identity SDK")

    System_Boundary(hostSDK, "Host Identity Verification SDK") {
        System(securityLib, "Security Utility Library", "On-device fraud signal detection and risk scoring")
        System(captureModule, "Capture Module", "Camera, document scan, face capture")
        System(verificationFlow, "Verification Flow", "Orchestrates user journey")
    }

    System_Ext(playIntegrity, "Google Play Integrity API", "Hardware-backed device attestation (Android)")
    System_Ext(appAttest, "Apple App Attest", "Hardware-backed app attestation (iOS)")
    System_Ext(fraudBackend, "Fraud Backend", "Receives SecurityReport signals for session analytics")

    Rel(endUser, verificationFlow, "Completes identity check")
    Rel(sdkIntegrator, hostSDK, "Integrates via AAR / xcframework")
    Rel(verificationFlow, securityLib, "Calls evaluate() before capture")
    Rel(verificationFlow, captureModule, "Opens camera session")
    Rel(captureModule, securityLib, "Calls evaluateCamera() and startCaptureWindow()")
    Rel(securityLib, playIntegrity, "Optional: requests integrity token (Android)")
    Rel(securityLib, appAttest, "Optional: requests attestation token (iOS)")
    Rel(hostSDK, fraudBackend, "Forwards SecurityReport with session data")
    Rel(fraudAnalyst, fraudBackend, "Investigates flagged sessions")
```

### 2.2 Deployment Context

The library binary is embedded inside the host SDK binary. There is no separate process, daemon, or background service. All execution happens within the host app's process.

```mermaid
graph LR
    subgraph "App Process (Single Process)"
        direction TB
        subgraph "Host Identity SDK"
            A[Verification Flow] --> B[SecurityEvaluator]
            A --> C[Capture Module]
            C --> B
        end
        subgraph "Security Library"
            B --> D[DeviceIntegrity Module]
            B --> E[CameraIntegrity Module]
            B --> F[NetworkIntegrity Module]
            B --> G[ScreenIntegrity Module]
            B --> H[SensorIntegrity Module]
            B --> I[Attestation Module]
            D --> J[Native Core / JNI]
            E --> J
            F --> K[Platform APIs]
            G --> K
            H --> L[IMU / SensorManager]
            I --> M[Play Integrity / App Attest]
        end
    end
    M --> N[(Google / Apple Servers)]
```

---

## 3. Component Architecture

### 3.1 Component Diagram

```mermaid
graph TD
    subgraph "Public API Layer"
        SEC[SecurityEvaluatorContract / SecurityEvaluating protocol]
        SE[SecurityEvaluator]
        UIH[UISecurityHelper]
        NSH[NetworkSecurityHelper]
        SC[SecurityConfig]
        SP[SecurityPolicy]
        SR[SecurityReport]
        SE -.implements.-> SEC
    end

    subgraph "Module Layer"
        DIM[DeviceIntegrityModule]
        CIM[CameraIntegrityModule]
        NIM[NetworkIntegrityModule]
        SIM[ScreenIntegrityModule]
        SEM[SensorIntegrityModule]
        PAM[PlatformAttestationModule]
        LM[LivenessModule - Phase 4]
    end

    subgraph "Aggregation Layer"
        AGG[SignalAggregator]
        SCO[ScoreEngine]
        POL[PolicyEvaluator]
    end

    subgraph "Native Core"
        NC[NativeChecker - C/C++]
        OBF[StringVault - obfuscated constants]
    end

    subgraph "Platform Bridges"
        AB[AndroidBridge - Kotlin JNI]
        IB[iOSBridge - Swift/ObjC]
    end

    SE --> SC
    SE --> AGG
    SE --> PAM
    AGG --> DIM
    AGG --> CIM
    AGG --> NIM
    AGG --> SIM
    AGG --> SEM
    AGG --> LM
    AGG --> SCO
    SCO --> POL
    POL --> SR
    DIM --> AB
    AB --> NC
    NC --> OBF
    CIM --> IB
    NIM --> IB
    SEM --> IB
    IB --> NC
```

### 3.2 Component Descriptions

| Component | Responsibility | Technology | Layer | Visibility |
|-----------|---------------|------------|-------|------------|
| `SecurityEvaluatorContract` (Android) / `SecurityEvaluating` (iOS) | Protocol/interface defining the public evaluation contract; allows host SDK to mock the evaluator in tests | Kotlin interface / Swift protocol | Public API | `public` |
| `SecurityEvaluator` | Concrete implementation of the evaluation contract; orchestrates the evaluation lifecycle only (`evaluate`, `evaluateCamera`, `startCaptureWindow`, `stopCaptureWindow`) | Kotlin / Swift | Public API | `public` |
| `UISecurityHelper` | UI hardening utilities: `secureWindow()`, `secureView()`, `startCaptureObserver()` / `stopCaptureObserver()` — separated from evaluation logic | Kotlin / Swift (UIKit / WindowManager) | Public API | `public` |
| `NetworkSecurityHelper` | Certificate pinning helper: builds a pinned `OkHttpClient` (Android) or `URLSession` (iOS) backed by native pin storage — separated from evaluation logic | Kotlin (OkHttp) / Swift (URLSession) | Public API | `public` |
| `SecurityConfig` | Fully immutable configuration value object; feature toggles, pin hashes, nonce. All properties are `val` / `let`. | Kotlin data class / Swift struct | Public API | `public` |
| `SecurityPolicy` | Fully immutable runtime policy; block level, ignored flags, custom weights. All properties are `val` / `let`. | Kotlin data class / Swift struct | Public API | `public` |
| `SecurityReport` | Immutable result value object; `RiskLevel`, `score`, `flags`, `attestationToken`, `timestampMs` (caller-injected) | Kotlin data class / Swift struct | Public API | `public` |
| `DeviceIntegrityModule` | Root, jailbreak, emulator, hooking, debugger, repackaging checks | Kotlin/Swift + JNI | Module | `internal` |
| `CameraIntegrityModule` | Virtual camera detection, sensor metadata, frame timestamp checks | Kotlin/Swift | Module | `internal` |
| `NetworkIntegrityModule` | Proxy, VPN, user CA, certificate pinning | Kotlin/Swift | Module | `internal` |
| `ScreenIntegrityModule` | Screen capture detection, overlay detection | Kotlin/Swift | Module | `internal` |
| `SensorIntegrityModule` | Gyroscope/accelerometer presence, variance, motion-during-capture | Kotlin/Swift + CoreMotion | Module | `internal` |
| `PlatformAttestationModule` | Play Integrity API (Android), App Attest (iOS) — opt-in async | Kotlin/Swift | Module | `internal` |
| `LivenessModule` | TFLite/CoreML passive liveness, active challenge — Phase 4 | Kotlin/Swift + TFLite/CoreML | Module | `internal` |
| `SignalAggregator` | Runs all enabled modules in parallel; collects `Set<SecurityFlag>` | Kotlin coroutines / Swift async | Aggregation | `internal` |
| `ScoreEngine` | Computes weighted score, applies override rules | Kotlin/Swift | Aggregation | `internal` |
| `PolicyEvaluator` | Applies `SecurityPolicy` (ignored flags, block level) to produce final `SecurityReport` | Kotlin/Swift | Aggregation | `internal` |
| `NativeChecker` | JNI C/C++ implementation of all file-system, socket, and ptrace checks | C/C++ | Native Core | stripped (no exported symbols) |
| `StringVault` | Compile-time obfuscated string constants (XOR-encoded paths, socket names) | C/C++ | Native Core | stripped |
| `AndroidBridge` | JNI glue: marshals results from `NativeChecker` to Kotlin | Kotlin + JNI | Platform Bridge | `internal` |
| `iOSBridge` | Swift/ObjC wrappers around C functions and platform APIs | Swift + ObjC | Platform Bridge | `internal` |

---

## 4. Layer Architecture

The library follows a **shell-to-core dependency rule**: dependencies point inward — from the Public API shell toward the Native Core. An outer layer may call into an inner layer; an inner layer never calls outward.

The diagram below reads **outside-in** (shell at top, core at bottom):

```
┌───────────────────────────────────────────────────────────┐  ← outermost (shell)
│  Public API Layer                                         │
│  SecurityEvaluatorContract · SecurityEvaluator            │
│  UISecurityHelper · NetworkSecurityHelper                 │
│  SecurityConfig · SecurityPolicy · SecurityReport         │
│  SecurityFlag · RiskLevel                                 │
├───────────────────────────────────────────────────────────┤
│  Aggregation Layer                                        │
│  SignalAggregator · ScoreEngine · PolicyEvaluator         │
├───────────────────────────────────────────────────────────┤
│  Module Layer                                             │
│  DeviceIntegrity · CameraIntegrity · NetworkIntegrity     │
│  ScreenIntegrity · SensorIntegrity · Attestation          │
├───────────────────────────────────────────────────────────┤
│  Platform Bridge                                          │
│  AndroidBridge (Kotlin JNI) · iOSBridge (Swift/ObjC)     │
├───────────────────────────────────────────────────────────┤
│  Native Core (C/C++)                                      │
│  NativeChecker · StringVault                              │
└───────────────────────────────────────────────────────────┘  ← innermost (core)
```

### Dependency Rules

- **Public API** depends on nothing inside the library (pure value objects + contract interface).
- **Aggregation Layer** depends on Module Layer interfaces only (via `SecurityModule` protocol/interface).
- **Module Layer** calls into the Platform Bridge and platform system APIs. Modules never call the Aggregation or Public API layers.
- **Platform Bridge** depends on Native Core only.
- **Native Core** has no library dependencies other than `libc` and Android/iOS system headers.

> **Why the Module Layer sits below Aggregation:** Modules are the detection units — infrastructure detail. The Aggregation Layer orchestrates them without knowing their implementation. This mirrors the Clean Architecture principle: orchestration logic (use-case layer) depends on abstractions of the infrastructure (module interfaces), not the other way around.

### Module Statefulness Rule

**Module instances are created fresh on every `evaluate()` call.** The `SignalAggregator` instantiates all enabled modules at the start of each invocation. No module instance is held as a field on `SecurityEvaluator` or `SignalAggregator` between calls. This eliminates any risk of flag contamination across evaluations.

If profiling shows module construction cost to be significant, a `reset(): Unit` method may be added to the `SecurityModule` interface as a future MINOR change — but the stateless-construction default must not be changed without an explicit ADR.

### Module Interface Contract

Each module implements a common interface:

**Android:**
```kotlin
interface SecurityModule {
    val moduleId: String
    val isEnabled: Boolean
    suspend fun check(): Set<SecurityFlag>
}
```

**iOS:**
```swift
protocol SecurityModule {
    var moduleId: String { get }
    var isEnabled: Bool { get }
    func check() async -> Set<SecurityFlag>
}
```

This interface allows:
- Independent unit testing of each module
- Easy addition of new modules without touching the aggregator
- Mock injection for host SDK integration tests

---

## 5. Data Model

### 5.1 Entity Diagram

```mermaid
classDiagram
    class SecurityEvaluator {
        +config: SecurityConfig
        +evaluate() SecurityReport
        +evaluateCamera(id) Set~SecurityFlag~
        +startCaptureWindow()
        +stopCaptureWindow() Set~SecurityFlag~
        +secureWindow(activity)
        +secureView(view)
        +createPinnedHttpClient() OkHttpClient
    }

    class SecurityConfig {
        +enableRootCheck: Boolean
        +enableEmulatorCheck: Boolean
        +enableTamperCheck: Boolean
        +enableCameraCheck: Boolean
        +enableNetworkCheck: Boolean
        +enableScreenCheck: Boolean
        +enableSensorCheck: Boolean
        +enableAttestation: Boolean
        +expectedSignatureSha256: String?
        +pinnedCertificates: List~String~
        +attestationNonce: String?
    }

    class SecurityPolicy {
        +blockLevel: RiskLevel
        +ignoredFlags: Set~SecurityFlag~
        +customWeights: Map~SecurityFlag,Int~
    }

    class SecurityReport {
        +level: RiskLevel
        +score: Int
        +flags: Set~SecurityFlag~
        +attestationToken: String?
        +isBlocked(policy) Boolean
        +timestamp: Long
    }

    class RiskLevel {
        <<enumeration>>
        LOW
        MEDIUM
        HIGH
        CRITICAL
    }

    class SecurityFlag {
        <<enumeration>>
        DEVICE_ROOTED
        DEVICE_EMULATOR
        DEVICE_JAILBROKEN
        APP_TAMPERED
        FRIDA_DETECTED
        XPOSED_DETECTED
        SUBSTRATE_DETECTED
        DEBUGGER_ATTACHED
        VIRTUAL_CAMERA
        CAMERA_METADATA_SUSPICIOUS
        PROXY_DETECTED
        VPN_ACTIVE
        USER_CA_INSTALLED
        SCREEN_CAPTURED
        OVERLAY_DETECTED
        ACCESSIBILITY_ACTIVE
        USB_DEBUGGING_ENABLED
        DEVELOPMENT_BUILD
        BOOTLOADER_UNLOCKED
        SENSOR_HARDWARE_MISSING
        SENSOR_STATIC_VALUES
        DEVICE_STATIONARY_DURING_CAPTURE
        VIDEO_INJECTION_SUSPECTED
        DEVICE_INTEGRITY_FAILED
        LIVENESS_CHECK_FAILED
    }

    SecurityEvaluator --> SecurityConfig
    SecurityEvaluator --> SecurityReport
    SecurityReport --> RiskLevel
    SecurityReport --> SecurityFlag
    SecurityPolicy --> RiskLevel
    SecurityPolicy --> SecurityFlag
```

### 5.2 Key Entities

| Entity | Description | Storage | Sensitivity |
|--------|-------------|---------|-------------|
| `SecurityConfig` | Caller-provided configuration; lives for the lifetime of one `SecurityEvaluator` instance | In-memory only | Low (contains pin hashes — not PII) |
| `SecurityPolicy` | Runtime policy — block thresholds, ignored flags | In-memory only | None |
| `SecurityReport` | Result of one `evaluate()` call | In-memory; optionally forwarded to host SDK's backend | Low (score + flags only; no device ID, no user ID) |
| `SecurityFlag` | Enum value representing a single detected threat signal | In-memory as `Set<SecurityFlag>` | None |
| Native string constants | Obfuscated paths and socket names baked into `.so`/`.dylib` at compile time | Read-only binary segment | Medium (reveals detection logic if exposed) |
| Attestation token | Opaque JWT/binary blob from Play Integrity or App Attest | In-memory; forwarded to server by host SDK | Medium (device-linked but not user-linked) |
| Sensor sample window | Temporary float array of gyroscope readings during capture | In-memory only; discarded after variance computation | None |

> **GDPR note:** The library is incapable of storing or transmitting PII. It does not access IMEI, MSISDN, GAID, IDFA, or any user-linked identifier. The `SecurityReport` contains no device identifier. Attestation tokens are opaque hardware-linked blobs that the host backend resolves — the library itself never decodes them.

---

## 6. API Contracts

The library exposes a single in-process API (no network, no IPC). The contracts below are the full public surface.

### 6.1 Android Public API (Kotlin)

```kotlin
// ── Contract Interface (M-2) ────────────────────────────────────────────────
// Host SDK code and tests type against this interface, not the concrete class.
interface SecurityEvaluatorContract {
    /** Run all enabled modules and return an aggregated SecurityReport.
     *  Suspends the caller; safe to call from any dispatcher.
     *  Completes in < 300 ms (p95) for core checks.
     */
    suspend fun evaluate(): SecurityReport

    /** Evaluate a specific camera device before opening a capture session. */
    fun evaluateCamera(cameraId: String): Set<SecurityFlag>

    /**
     * Signal the start of a face capture window for sensor-motion analysis.
     * Must be called from the same thread as [stopCaptureWindow].
     * Calling this while a window is already open resets the sample buffer.
     */
    fun startCaptureWindow()

    /**
     * Signal the end of a capture window. Returns sensor-derived flags.
     * Must be called from the same thread as [startCaptureWindow].
     * @throws IllegalStateException in debug builds if called without a prior [startCaptureWindow].
     */
    fun stopCaptureWindow(): Set<SecurityFlag>
}

// ── Entry Point ─────────────────────────────────────────────────────────────
// Uses applicationContext internally to prevent Activity memory leaks (C-2).
class SecurityEvaluator(
    context: Context,
    private val config: SecurityConfig = SecurityConfig()
) : SecurityEvaluatorContract {

    // Always hold applicationContext — never the Activity context.
    private val context: Context = context.applicationContext

    override suspend fun evaluate(): SecurityReport
    override fun evaluateCamera(cameraId: String): Set<SecurityFlag>
    override fun startCaptureWindow()
    override fun stopCaptureWindow(): Set<SecurityFlag>
}

// ── UI Security Utilities (M-1) ─────────────────────────────────────────────
// Separated from SecurityEvaluator — UI hardening has no relation to evaluation.
object UISecurityHelper {
    /** Apply FLAG_SECURE to the given Activity's window. Call before setContentView(). */
    fun secureWindow(activity: Activity)

    /** Enable touch filtering on a security-sensitive View. */
    fun secureView(view: View)
}

// ── Network Security Utilities (M-1) ────────────────────────────────────────
// Separated from SecurityEvaluator — HTTP client construction is infrastructure.
class NetworkSecurityHelper(private val config: SecurityConfig) {
    /** Build an OkHttpClient with certificate pinning backed by native pin storage. */
    fun createPinnedOkHttpClient(): OkHttpClient
}

// ── Configuration ──────────────────────────────────────────────────────────
// All properties are val — SecurityConfig is fully immutable after construction.
data class SecurityConfig(
    val enableRootCheck: Boolean = true,
    val enableEmulatorCheck: Boolean = true,
    val enableTamperCheck: Boolean = true,
    val enableCameraCheck: Boolean = true,
    val enableNetworkCheck: Boolean = true,
    val enableScreenCheck: Boolean = true,
    val enableSensorCheck: Boolean = true,
    val enableAttestation: Boolean = false,
    val expectedSignatureSha256: String? = null,
    val pinnedCertificates: List<String> = emptyList(),
    val attestationNonce: String? = null
)

// ── Policy ─────────────────────────────────────────────────────────────────
// All properties are val — SecurityPolicy is fully immutable after construction.
data class SecurityPolicy(
    val blockLevel: RiskLevel = RiskLevel.HIGH,
    val ignoredFlags: Set<SecurityFlag> = emptySet(),
    val customWeights: Map<SecurityFlag, Int> = emptyMap()
)

// ── Report ─────────────────────────────────────────────────────────────────
// timestampMs is a required parameter — callers (PolicyEvaluator) inject it.
// This keeps SecurityReport deterministic under test (m-1).
data class SecurityReport(
    val level: RiskLevel,
    val score: Int,                      // 0–100
    val flags: Set<SecurityFlag>,
    val attestationToken: String? = null, // Play Integrity JWT
    val timestampMs: Long                // injected by PolicyEvaluator; use System.currentTimeMillis()
) {
    fun isBlocked(policy: SecurityPolicy): Boolean =
        level >= policy.blockLevel
}

// ── Enumerations ───────────────────────────────────────────────────────────
// RiskLevel ordinal order is a stability contract: LOW(0) < MEDIUM(1) < HIGH(2) < CRITICAL(3).
// The >= comparison in SecurityReport.isBlocked() relies on this ordering.
// Reordering values is a breaking change (MAJOR version bump). (m-3)
enum class RiskLevel { LOW, MEDIUM, HIGH, CRITICAL }

enum class SecurityFlag {
    DEVICE_ROOTED, DEVICE_EMULATOR, DEVICE_JAILBROKEN,
    APP_TAMPERED, FRIDA_DETECTED, XPOSED_DETECTED, SUBSTRATE_DETECTED,
    DEBUGGER_ATTACHED, VIRTUAL_CAMERA, CAMERA_METADATA_SUSPICIOUS,
    PROXY_DETECTED, VPN_ACTIVE, USER_CA_INSTALLED,
    SCREEN_CAPTURED, OVERLAY_DETECTED, ACCESSIBILITY_ACTIVE,
    USB_DEBUGGING_ENABLED, DEVELOPMENT_BUILD, BOOTLOADER_UNLOCKED,
    SENSOR_HARDWARE_MISSING, SENSOR_STATIC_VALUES, DEVICE_STATIONARY_DURING_CAPTURE,
    VIDEO_INJECTION_SUSPECTED, DEVICE_INTEGRITY_FAILED, LIVENESS_CHECK_FAILED
}
```

### 6.2 iOS Public API (Swift)

```swift
// ── Contract Protocol (M-2) ─────────────────────────────────────────────────
// Host SDK code and tests type against this protocol, not the concrete class.
public protocol SecurityEvaluating {
    /// Run all enabled modules and return an aggregated SecurityReport.
    /// Safe to call from any actor. Completes in < 300 ms (p95) for core checks.
    func evaluate() async -> SecurityReport

    /// Evaluate a specific camera device before opening a capture session.
    func evaluateCamera(_ device: AVCaptureDevice) -> Set<SecurityFlag>

    /// Signal the start of a face capture window for sensor-motion analysis.
    /// Must be called from the same thread/actor as stopCaptureWindow().
    /// Calling while a window is already open resets the sample buffer.
    func startCaptureWindow()

    /// Signal the end of a capture window. Returns sensor-derived flags.
    /// Must be called from the same thread/actor as startCaptureWindow().
    func stopCaptureWindow() -> Set<SecurityFlag>
}

// ── Entry Point ─────────────────────────────────────────────────────────────
public final class SecurityEvaluator: SecurityEvaluating {
    public init(config: SecurityConfig = SecurityConfig())

    public func evaluate() async -> SecurityReport
    public func evaluateCamera(_ device: AVCaptureDevice) -> Set<SecurityFlag>
    public func startCaptureWindow()
    public func stopCaptureWindow() -> Set<SecurityFlag>
}

// ── UI Security Utilities (M-1) ─────────────────────────────────────────────
// Separated from SecurityEvaluator — UI hardening has no relation to evaluation.
// startCaptureObserver must be called from the main actor (m-4).
public final class UISecurityHelper {
    /// Observe UIScreen capture state changes. Must be called on the main actor.
    /// onChange: true = capture is active, false = capture ended.
    @MainActor
    public func startCaptureObserver(onChange: @escaping (Bool) -> Void)

    @MainActor
    public func stopCaptureObserver()
}

// ── Network Security Utilities (M-1) ────────────────────────────────────────
// Separated from SecurityEvaluator — URLSession construction is infrastructure.
public final class NetworkSecurityHelper {
    public init(config: SecurityConfig)
    /// Build a URLSession with certificate pinning backed by native pin storage.
    public func createPinnedURLSession() -> URLSession
}

// ── Configuration ──────────────────────────────────────────────────────────
// All properties are let — SecurityConfig is fully immutable after construction. (C-1)
public struct SecurityConfig {
    public let enableJailbreakCheck: Bool
    public let enableSimulatorCheck: Bool
    public let enableTamperCheck: Bool
    public let enableCameraCheck: Bool
    public let enableNetworkCheck: Bool
    public let enableScreenCheck: Bool
    public let enableSensorCheck: Bool
    public let enableAttestation: Bool
    public let pinnedCertificateSHA256: [String]
    public let attestationNonce: Data?

    public init(
        enableJailbreakCheck: Bool = true,
        enableSimulatorCheck: Bool = true,
        enableTamperCheck: Bool = true,
        enableCameraCheck: Bool = true,
        enableNetworkCheck: Bool = true,
        enableScreenCheck: Bool = true,
        enableSensorCheck: Bool = true,
        enableAttestation: Bool = false,
        pinnedCertificateSHA256: [String] = [],
        attestationNonce: Data? = nil
    )
}

// ── Policy ─────────────────────────────────────────────────────────────────
// All properties are let — SecurityPolicy is fully immutable after construction. (C-1)
public struct SecurityPolicy {
    public let blockLevel: RiskLevel
    public let ignoredFlags: Set<SecurityFlag>
    public let customWeights: [SecurityFlag: Int]

    public init(
        blockLevel: RiskLevel = .high,
        ignoredFlags: Set<SecurityFlag> = [],
        customWeights: [SecurityFlag: Int] = [:]
    )
}

// ── Report ─────────────────────────────────────────────────────────────────
// timestamp is injected by PolicyEvaluator — not defaulted in the initialiser (m-1).
public struct SecurityReport {
    public let level: RiskLevel
    public let score: Int
    public let flags: Set<SecurityFlag>
    public let attestationToken: Data?
    public let timestamp: Date  // injected by PolicyEvaluator; use Date()

    public func isBlocked(by policy: SecurityPolicy) -> Bool {
        return level >= policy.blockLevel
    }
}

// ── Enumerations ───────────────────────────────────────────────────────────
public enum RiskLevel: Int, Comparable {
    case low = 0, medium = 1, high = 2, critical = 3
    public static func < (lhs: RiskLevel, rhs: RiskLevel) -> Bool {
        lhs.rawValue < rhs.rawValue
    }
}

public enum SecurityFlag: String, CaseIterable, Hashable {
    case deviceJailbroken, deviceSimulator, appTampered
    case fridaDetected, substrateDetected, debuggerAttached
    case xposedDetected
    case virtualCamera, cameraMetadataSuspicious
    case proxyDetected, vpnActive, userCaInstalled
    case screenCaptured, overlayDetected, accessibilityActive
    case usbDebuggingEnabled, developmentBuild, bootloaderUnlocked
    case sensorHardwareMissing, sensorStaticValues, deviceStationaryDuringCapture
    case videoInjectionSuspected, deviceIntegrityFailed, livenessCheckFailed
}
```

#### iOS API Availability Notes (M-6)

`CameraIntegrityModule` uses `AVCaptureDevice.DeviceType.external` which requires iOS 17+. The module must guard this check at runtime and degrade gracefully for iOS 14–16:

```swift
// Inside CameraIntegrityModule (internal)
func check() async -> Set<SecurityFlag> {
    var flags: Set<SecurityFlag> = []

    if #available(iOS 17, *) {
        // Check for .external device type (DroidCam, Continuity Camera etc.)
        let externalSession = AVCaptureDevice.DiscoverySession(
            deviceTypes: [.external], mediaType: .video, position: .unspecified)
        if !externalSession.devices.isEmpty { flags.insert(.virtualCamera) }
    }
    // Fallback available on iOS 14+: sensor physical size and metadata checks
    // (Story S-018) provide coverage for iOS 14–16.
    return flags
}
```

Story S-017 acceptance criteria must document this degradation: on iOS 14–16, `VIRTUAL_CAMERA` detection relies on S-018 metadata checks only; the `.external` device type check is iOS 17+ only.

### 6.3 Scoring Contract (Weight Table)

The weight table is the authoritative mapping embedded in the native layer. It cannot be changed at runtime without a library update.

| Flag | Default Weight | Override Rule |
|------|---------------|---------------|
| `DEVICE_ROOTED` / `DEVICE_JAILBROKEN` | 40 | Level ≥ HIGH |
| `APP_TAMPERED` | 40 | **CRITICAL override** — always CRITICAL |
| `FRIDA_DETECTED` | 35 | Level ≥ HIGH |
| `XPOSED_DETECTED` / `SUBSTRATE_DETECTED` | 30 | — |
| `DEBUGGER_ATTACHED` | 30 | — |
| `DEVICE_EMULATOR` / `DEVICE_SIMULATOR` | 25 | — |
| `BOOTLOADER_UNLOCKED` | 25 | — |
| `SENSOR_STATIC_VALUES` | 25 | — |
| `VIRTUAL_CAMERA` | 30 | Level ≥ HIGH if combined with any other flag |
| `VIDEO_INJECTION_SUSPECTED` | 30 | Level ≥ HIGH |
| `USER_CA_INSTALLED` | 20 | — |
| `SENSOR_HARDWARE_MISSING` | 20 | — |
| `CAMERA_METADATA_SUSPICIOUS` | 20 | — |
| `SCREEN_CAPTURED` | 20 | — |
| `DEVELOPMENT_BUILD` | 15 | — |
| `DEVICE_STATIONARY_DURING_CAPTURE` | 15 | — |
| `PROXY_DETECTED` | 15 | — |
| `OVERLAY_DETECTED` | 15 | — |
| `USB_DEBUGGING_ENABLED` | 10 | — |
| `VPN_ACTIVE` | 10 | — |
| `ACCESSIBILITY_ACTIVE` | 10 | — |
| `DEVICE_INTEGRITY_FAILED` | 40 | Level ≥ HIGH |
| `LIVENESS_CHECK_FAILED` | 35 | — |

**Score formula:** `score = min(Σ active_flag_weights, 100)`

**Level thresholds:** 0–14 → LOW | 15–29 → MEDIUM | 30–54 → HIGH | 55–100 → CRITICAL

---

## 7. Technology Stack

| Layer | Technology | Platform | Rationale |
|-------|-----------|----------|-----------|
| Public API | Kotlin (Android) | Android | Idiomatic, coroutines-native, R8-compatible |
| Public API | Swift (iOS) | iOS | Type-safe, async/await native, Swift Package compatible |
| Device Integrity checks | C/C++ via JNI | Android | Resists Java-layer hooks; direct syscall access |
| Device Integrity checks | Swift + C (bridging) | iOS | Swift for `fork()`/dyld; C for `ptrace`/`sysctl` |
| Camera Integrity | Kotlin Camera2 API | Android | Official Camera2 provides `CameraCharacteristics` |
| Camera Integrity | Swift AVFoundation | iOS | `AVCaptureDevice.DiscoverySession` |
| Network Integrity | Kotlin (Java Security) | Android | `TrustManagerFactory`, `NetworkCapabilities` |
| Network Integrity | Swift (Security.framework, CFNetwork) | iOS | `CFNetworkCopySystemProxySettings`, `SecTrust` |
| Certificate Pinning helper | OkHttp `CertificatePinner` | Android | Widely used; pins backed by native layer |
| Certificate Pinning helper | URLSession delegate | iOS | Standard; custom `urlSession(_:didReceive:)` |
| Sensor Integrity | Kotlin SensorManager | Android | `Sensor.TYPE_GYROSCOPE`, `TYPE_ACCELEROMETER` |
| Sensor Integrity | Swift CoreMotion | iOS | `CMMotionManager` |
| Screen Integrity | Android WindowManager | Android | `FLAG_SECURE`, `filterTouchesWhenObscured` |
| Screen Integrity | UIKit | iOS | `UIScreen.isCaptured`, notification observer |
| Platform Attestation (Android) | Google Play Integrity API | Android | Hardware-backed; replaces SafetyNet |
| Platform Attestation (iOS) | DCAppAttestService | iOS | Hardware-backed (Secure Enclave); iOS 14+ |
| Build system | Android Gradle Plugin + CMake | Android | Standard; CMake for JNI compilation |
| Build system | Xcode + xcodebuild | iOS | xcframework generation |
| Obfuscation (Android) | R8 full mode | Android | Built into AGP; no extra tooling |
| Obfuscation (iOS) | SwiftShield | iOS | OSS; symbol renaming at build time |
| Native string obfuscation | Compile-time XOR macro (C) | Both | Lightweight; keeps sensitive constants out of `strings` output |
| Passive liveness (Phase 4) | TFLite (Android) / CoreML (iOS) | Both | On-device inference; no network dependency |
| Active liveness (Phase 4) | MLKit FaceDetector / Vision | Both | Official Google/Apple face landmark APIs |

---

## 8. Security Architecture

### 8.1 Defense-in-Depth Model

The library implements multiple independent layers. An attacker must defeat **all active layers** to suppress the detection:

```
Layer 1: OS-enforced (code signing, sandboxing, verified boot)
Layer 2: Native JNI checks (resistant to Java/Swift hooks)
Layer 3: Multi-signal aggregation (bypassing one signal does not suppress the score)
Layer 4: Platform attestation (Play Integrity / App Attest — server-verified)
```

### 8.2 Threat Model

| Threat Actor | Capability | Library Response |
|-------------|-----------|-----------------|
| Script kiddie | Off-the-shelf tools (Frida, Magisk) | Detected by standard checks (S-006, S-010) |
| Determined fraudster | Custom Frida scripts, hook framework | Native checks + attestation bypass resistance |
| Security researcher | Binary patching, Zygisk modules | Attestation (Play Integrity) + multi-signal score |
| State-level actor | Custom kernel, hardware tap | Out of scope; mitigated at architecture level by server-side attestation |

### 8.3 Check Placement Policy

| Check Category | Implementation Layer | Rationale |
|---------------|---------------------|-----------|
| Root / JB file paths | Native (C/C++) | Java file APIs hookable by Xposed/Substrate |
| Magisk socket probe | Native (C/C++) | `connect()` syscall not hookable without kernel access |
| ptrace anti-debug | Native (C/C++) | Java `Debug.isDebuggerConnected()` is hookable |
| `/proc/self/maps` scan | Native (C/C++) | Java `BufferedReader` on `/proc` is hookable |
| Frida port probe | Native (C/C++) | Java `Socket` is hookable |
| Camera metadata | Kotlin/Swift | Camera2/AVFoundation provide structured data; harder to hook in meaningful way |
| Network/proxy | Kotlin/Swift | `System.getProperty` and `CFNetwork` are low-risk hook targets |
| Sensor variance | Kotlin/Swift | Sensor APIs are low-risk; variance math is trivially verifiable |
| Score computation | Native (C/C++) | Prevents hook that zeroes the score at the aggregation step |

### 8.4 Data Protection

- **No persistent storage**: The library writes nothing to disk, shared preferences, Keychain, or databases.
- **No network calls** (except opt-in attestation): No data leaves the device unless the integrator explicitly opts in to attestation.
- **No PII in output**: `SecurityReport` contains no device ID, user ID, IMEI, MAC, or IDFA/GAID.
- **Attestation tokens**: Opaque blobs generated by Google/Apple. The library forwards them to the host SDK; it never decodes or logs them.
- **Memory hygiene**: Native string constants are stored in an XOR-obfuscated form and decoded to a stack-local buffer; they are not stored in heap memory longer than necessary.
- **Release build enforcement**: All `Log.d` / `NSLog` / `print` calls gated behind `BuildConfig.DEBUG` / `#if DEBUG` — absent from release binaries.

### 8.5 Obfuscation Strategy

```
┌──────────────────────────────────────────────────────────┐
│ Kotlin/Swift layer                                       │
│  R8 full mode: class/method name minification            │
│  Keep rules: public API only (SecurityEvaluator et al.)  │
│  SwiftShield (iOS): renames internal Swift symbols       │
│  SwiftShield exclusions: all public API types are        │
│  excluded from renaming (use --exclude list)             │
├──────────────────────────────────────────────────────────┤
│ Native layer (C/C++)                                     │
│  CMAKE_BUILD_TYPE=Release: strip all symbols             │
│  String constants: XOR-encoded at compile time via macro │
│  e.g. OBFSTR("/system/bin/su") → decoded at call site    │
│  Function names: not exported (hidden visibility)        │
└──────────────────────────────────────────────────────────┘
```

**Android R8 consumer rules** (`consumer-rules.pro` bundled in the AAR):

```proguard
# Keep the full public API surface
-keep public class com.security.lib.SecurityEvaluator { *; }
-keep public interface com.security.lib.SecurityEvaluatorContract { *; }
-keep public class com.security.lib.UISecurityHelper { *; }
-keep public class com.security.lib.NetworkSecurityHelper { *; }
-keep public class com.security.lib.SecurityConfig { *; }
-keep public class com.security.lib.SecurityPolicy { *; }
-keep public class com.security.lib.SecurityReport { *; }
-keep public enum com.security.lib.SecurityFlag { *; }
-keep public enum com.security.lib.RiskLevel { *; }
# Do NOT keep internal implementation classes — they are intentionally obfuscated
```

---

## 9. Infrastructure & Deployment

### 9.1 Repository Structure

```
security-lib/
├── android/
│   ├── security-lib/               # Android library module
│   │   ├── src/main/
│   │   │   ├── kotlin/             # Kotlin public API + module implementations
│   │   │   └── cpp/                # JNI C/C++ native core
│   │   │       ├── CMakeLists.txt
│   │   │       ├── native_checker.cpp
│   │   │       └── string_vault.h  # XOR macro definitions
│   │   ├── consumer-rules.pro      # R8 keep rules bundled with the AAR (m-2)
│   │   └── build.gradle.kts
│   └── sample-app/                 # Integration test harness
├── ios/
│   ├── SecurityLib/                # iOS framework target
│   │   ├── Sources/
│   │   │   ├── Swift/              # Swift public API + modules
│   │   │   └── ObjC/              # C bridging for ptrace/sysctl
│   │   └── SecurityLib.xcodeproj
│   └── SampleApp/                  # Integration test harness
├── shared/
│   └── test-vectors/               # Shared test inputs (emulator flags, expected scores)
├── docs/
│   ├── briefs/
│   ├── prd/
│   ├── architecture/
│   └── stories/
└── .github/
    └── workflows/
        ├── android-ci.yml
        └── ios-ci.yml
```

### 9.2 CI/CD Pipeline

```mermaid
flowchart LR
    PR[Pull Request] --> lint[Lint + Static Analysis]
    lint --> unit[Unit Tests]
    unit --> native[Native JNI Tests]
    native --> build[Release Build]
    build --> size[Binary Size Check < 500KB]
    size --> sign[Code Signing]
    sign --> publish[Publish to Artifact Registry]
    publish --> integration[Integration Test on Physical Devices]
```

**Pipeline stages:**

| Stage | Tooling | Failure action |
|-------|---------|----------------|
| Lint | ktlint (Android), SwiftLint (iOS) | Block merge |
| Unit tests | JUnit 5 / XCTest | Block merge |
| Native tests | CTest (CMake test runner) | Block merge |
| Release build | Gradle `assembleRelease` / `xcodebuild -configuration Release` | Block merge |
| Binary size gate | Custom script asserting AAR/xcframework < 500 KB | Block merge |
| Device tests | Firebase Test Lab (Android) / Xcode Cloud (iOS) | Block merge |
| Publish | GitHub Packages (AAR) / Swift Package Registry (xcframework) | Auto on `main` merge |

### 9.3 Versioning

- Semantic versioning: `MAJOR.MINOR.PATCH`
- MAJOR: Breaking public API changes
- MINOR: New detection modules or flags (additive)
- PATCH: Bug fixes and detection improvements
- The weight table is versioned separately as `WEIGHT_TABLE_VERSION` — changes to weights are MINOR bumps

### 9.4 Distribution

| Platform | Format | Distribution Channel |
|----------|--------|---------------------|
| Android | `.aar` | Maven Central / private GitHub Packages |
| iOS | `.xcframework` (binary) | Swift Package Manager binary target / CocoaPods podspec |

---

## 10. Cross-Cutting Concerns

### 10.1 Error Handling

- **Module failures are non-fatal**: If any detection module throws an unexpected exception, the `SignalAggregator` catches it, logs it internally (debug builds only), and continues. The module contributes no flags — it is silently skipped. This prevents a crash in one check from blocking the entire evaluation.
- **Attestation failures are always non-fatal**: Play Integrity / App Attest failures (network unavailable, quota exceeded) produce no flag and return `attestationToken = null`. The integrator must handle null gracefully.
- **Native panics**: C/C++ signal handlers are not installed. A native crash propagates to the JVM/runtime as a normal fatal error. Native code is written defensively (all pointers checked, all file handles closed).

```kotlin
// SignalAggregator internal pattern
internal suspend fun runModule(module: SecurityModule): Set<SecurityFlag> {
    return try {
        withTimeout(MODULE_TIMEOUT_MS) { module.check() }
    } catch (e: TimeoutCancellationException) {
        emptySet() // Timed out — skip
    } catch (e: Throwable) {
        if (BuildConfig.DEBUG) Log.e(TAG, "Module ${module.moduleId} failed", e)
        emptySet()
    }
}
```

### 10.2 Concurrency Model

**Android:**
- `evaluate()` is a `suspend fun` — runs on the caller's coroutine context
- All modules run in parallel via `async { }` within a `coroutineScope { }`
- Module timeout: 150 ms per module (total budget: 300 ms with aggregation overhead)
- Sensor variance collection runs on a dedicated `Dispatchers.Default` thread

**iOS:**
- `evaluate()` is `async` — called via `await` from any actor
- All modules run via `async let` within a `withTaskGroup`
- Module timeout: 150 ms per module via `withTimeout`
- Sensor collection uses `CMMotionManager` on its own operation queue

### 10.3 Logging

| Context | Policy |
|---------|--------|
| Release build | No logs emitted. All `Log.d`/`NSLog` calls stripped by `BuildConfig.DEBUG` / `#if DEBUG` |
| Debug build | Module-level debug logs with tag `SecurityLib/[ModuleId]` |
| Error logging (debug) | Caught exceptions logged with full stack trace |
| Crash reporting integration | None — the library does not integrate with Crashlytics, Sentry, etc. |

### 10.4 Thread Safety

- `SecurityEvaluator` is safe to call from any thread/actor.
- `SecurityConfig` and `SecurityPolicy` are fully immutable after construction (`val`/`let` properties only).
- No shared mutable state between concurrent `evaluate()` calls — each invocation creates its own module instances (see Module Statefulness Rule in Section 4).

#### Capture Window State Machine (M-4)

The capture window follows a two-state lifecycle. Violations are asserted in debug builds.

```
         startCaptureWindow()
IDLE ──────────────────────────► CAPTURING
 ▲                                   │
 └───────────────────────────────────┘
         stopCaptureWindow()
```

- `startCaptureWindow()` while CAPTURING: **resets** the sensor sample buffer and restarts collection. Does not throw.
- `stopCaptureWindow()` while IDLE: **throws `IllegalStateException`** in debug builds; returns `emptySet()` silently in release builds.
- `evaluate()` may be called while CAPTURING. The evaluation runs independently; sensor flags from the open window are not included in the `evaluate()` result — they are only returned by `stopCaptureWindow()`.
- Both methods must be called from the **same thread** (Android) or **same actor** (iOS). This is enforced by a `@WorkerThread` / thread-check assertion in debug builds.

#### Sensor Listener Cleanup (m-5)

The sensor listener registered by `startCaptureWindow()` is automatically released after a maximum capture window of **30 seconds**. If `stopCaptureWindow()` has not been called within this budget, the listener is unregistered and the module enters IDLE state. The host SDK must treat a missing `stopCaptureWindow()` result as equivalent to an empty flag set.

On Android, consider wrapping the capture window in a `use {}` block via `AutoCloseable`:
```kotlin
evaluator.startCaptureWindow()
try {
    // ... face capture ...
} finally {
    val flags = evaluator.stopCaptureWindow()
}
```

#### UIKit Main-Thread Constraint (m-4)

`UISecurityHelper.startCaptureObserver()` and `stopCaptureObserver()` on iOS use `NotificationCenter` to observe `UIScreen.capturedDidChangeNotification`. Both methods **must be called from the main actor** (`@MainActor`). Calling from a background thread is undefined behaviour. The API is annotated `@MainActor` to enforce this at the Swift compiler level.

#### Visibility Enforcement (M-5)

Only types listed in the public API (Section 6) are `public`. All implementation types are `internal`:

| Platform | Public types | Internal types |
|----------|-------------|----------------|
| Android | `SecurityEvaluatorContract`, `SecurityEvaluator`, `UISecurityHelper`, `NetworkSecurityHelper`, `SecurityConfig`, `SecurityPolicy`, `SecurityReport`, `SecurityFlag`, `RiskLevel` | Everything else: `DeviceIntegrityModule`, `SignalAggregator`, `ScoreEngine`, `PolicyEvaluator`, `AndroidBridge`, all internal data types |
| iOS | Same surface (public) | `iOSBridge`, all module implementations, aggregation types |

The Android AAR includes a `consumer-rules.pro` that keeps only the public types. Integrators must not depend on internal types — no stability guarantee is provided for them.

### 10.5 Backwards Compatibility

- The public API surface (types and method signatures in `SecurityEvaluator`, `SecurityConfig`, `SecurityPolicy`, `SecurityReport`) is considered stable after v1.0.0
- New `SecurityFlag` enum values are additive — existing integrators that use `when` / `switch` exhaustively must handle unknown cases (document this)
- Weight changes are released as MINOR versions with a changelog entry — integrators relying on specific score thresholds should pin to a minor version

---

## 11. Risks & Mitigations

| Risk | Likelihood | Impact | Mitigation |
|------|-----------|--------|------------|
| Zygisk + MagiskHide bypasses native file checks | High | High | Combine with Play Integrity attestation (S-035); multi-signal scoring reduces single-check dependency |
| iOS rootless jailbreaks (new paths in `/var/jb`) evolve faster than detection | High | High | Maintain a living list of jailbreak paths; MINOR release updates to path list; monitor Dopamine/palera1n GitHub releases |
| Frida detection bypassed by renaming agent or using non-standard port | Medium | High | Port probe is one of multiple Frida signals; `/proc/maps` scan and dyld scan are independent |
| False positive from sensor check on users with tremor conditions (DEVICE_STATIONARY_DURING_CAPTURE) | Medium | Medium | Low weight (15 pts); document recommended policy to use as soft signal only; allow threshold override |
| Binary size exceeds 500 KB budget as modules grow | Low | Medium | CI size gate; split liveness model into separate optional artifact |
| `evaluate()` exceeds 300 ms budget on low-end devices | Medium | Medium | 150 ms per-module timeout; async sensor collection; profiling gate in CI |
| Play Integrity / App Attest API quota exhaustion | Low | Medium | Opt-in only; host SDK caches token per session; graceful degradation documented |
| Legal challenge to distribution of security detection code | Low | High | Legal review before publishing to Maven Central; ADR-007 covers this |
| New Android/iOS OS version breaks a native check | Medium | Medium | OS-specific CI test matrix; monitor Android/iOS betas |
| Attestation nonce delivery mechanism undefined (PRD open question) | High | Medium | ADR-005 decision pending; document as integration prerequisite; provide stub implementation |

---

## 12. Architecture Decision Records

See `docs/architecture/adrs/` for full ADRs. Summary:

| ADR | Title | Status |
|-----|-------|--------|
| ADR-001 | Native C/C++ layer for security-sensitive checks | Accepted |
| ADR-002 | Single `evaluate()` coroutine/async API vs callback-based | Accepted |
| ADR-003 | Module-per-threat architecture vs monolithic checker | Accepted |
| ADR-004 | Weighted flag scoring vs binary pass/fail | Accepted |
| ADR-005 | Platform attestation as opt-in vs mandatory | Accepted |
| ADR-006 | In-process library vs out-of-process integrity service | Accepted |
| ADR-007 | Score weight table in native layer vs configurable JSON | Accepted |

---

## 13. Architecture Review Log

**Review date:** 2026-03-12 | **Version:** 1.0 → 1.1

The following findings were identified in an architecture review against Clean Architecture, Clean Code (SOLID), and Android/iOS mobile best practices. All findings have been resolved in this document (v1.1).

| ID | Severity | Finding | Resolution |
|----|----------|---------|------------|
| C-1 | Critical | iOS `SecurityConfig` and `SecurityPolicy` used mutable `var` properties, violating immutability. | Changed all properties to `let`; added designated `init` with defaulted parameters. |
| C-2 | Critical | Android `SecurityEvaluator` stored the raw `Context` reference, risking Activity memory leaks. | Constructor now internally reassigns to `context.applicationContext`. |
| M-1 | Major | `SecurityEvaluator` violated SRP by mixing evaluation, UI hardening, and HTTP client factory responsibilities. | Extracted `UISecurityHelper` (screen/touch protection) and `NetworkSecurityHelper` (pinned client builder) as separate public types. |
| M-2 | Major | No interface/protocol for `SecurityEvaluator`, preventing host SDK from mocking the evaluator in tests. | Added `SecurityEvaluatorContract` (Android) and `SecurityEvaluating` (iOS) protocols; `SecurityEvaluator` implements them. |
| M-3 | Major | Layer numbering (0 = outermost, 4 = innermost) contradicted the stated "inward dependency rule", causing the description of module → bridge dependencies to read backwards. | Replaced numbered layers with named layers in an outside-in diagram; restated the rule as "shell-to-core" with an explanatory note. |
| M-4 | Major | `startCaptureWindow()` / `stopCaptureWindow()` lifecycle was underdefined: unbalanced calls, concurrent `evaluate()`, and thread constraints were not specified. | Added an explicit two-state machine (IDLE ↔ CAPTURING), defined behaviour for every edge case, added debug assertions, and specified a 30-second auto-stop safety net. |
| M-5 | Major | Visibility of implementation classes was not mandated; accidental `public` exposure would leak internal types. | Added a visibility table in Section 10.4; all non-API types mandated `internal`; `consumer-rules.pro` added to repository structure. |
| M-6 | Major | `AVCaptureDevice.DeviceType.external` (iOS 17+) was used without an `@available` guard, breaking iOS 14–16 targets. | Added `#available(iOS 17, *)` guard in `CameraIntegrityModule` with a documented fallback to S-018 metadata checks; updated S-017 acceptance criteria note. |
| M-7 | Major | ADR-003 identified the module statefulness risk but deferred the decision; no architectural rule was recorded. | Added an explicit Module Statefulness Rule in Section 4: modules are always instantiated fresh per `evaluate()` call. |
| m-1 | Minor | `SecurityReport.timestampMs` used `System.currentTimeMillis()` as a default parameter, making the object non-deterministic in tests. | Made `timestampMs` / `timestamp` a required parameter, injected by `PolicyEvaluator`. |
| m-2 | Minor | `consumer-rules.pro` was absent from the repository structure; integrators' R8 passes could strip public API classes. | Added `consumer-rules.pro` to the repo structure diagram; added the minimum keep rules to Section 8.5. |
| m-3 | Minor | `RiskLevel` ordinal ordering was an implicit stability contract with no documentation; reordering would silently break `>=` comparisons. | Added an explicit KDoc comment on `RiskLevel` (Android) declaring the ordinal order as a breaking-change stability contract. |
| m-4 | Minor | `UISecurityHelper.startCaptureObserver()` uses `NotificationCenter` and `UIScreen`, which require the main thread; constraint was undocumented. | Annotated with `@MainActor`; documented the constraint in Section 10.4. |
| m-5 | Minor | Sensor listener resource leak path was undefined if `stopCaptureWindow()` was never called. | Added a 30-second auto-stop safety mechanism and documented `AutoCloseable` usage pattern in Section 10.4. |
