# Design Spec: Sentinel Technical Documentation

## Meta
- **Status**: draft
- **Date**: 2026-03-19
- **Author**: Documenter Agent + Analyst Agent
- **Version**: 1.1

---

## 1. Goal

Produce comprehensive technical documentation for the Sentinel security library covering both SDK integrators (B2B developers embedding Sentinel into their own identity verification SDK) and IDnow internal engineers (maintaining and extending the library).

---

## 2. Audience

| Audience | Goal | Entry Point |
|----------|------|-------------|
| SDK Integrators | Understand what Sentinel does, install it, integrate the API, handle reports | `README.md` → `integration-guide.md` → `api-reference.md` |
| IDnow Internal Engineers | Understand architecture, modules, scoring pipeline, testing strategy, ADRs | `README.md` → `architecture/overview.md` → existing ADRs |

---

## 3. Document Set

### 3.1 File Structure

```
README.md                         (new — project root)
CHANGELOG.md                      (new — project root)
docs/
  integration-guide.md            (new)
  api-reference.md                (new)
  security-flags.md               (new)
  architecture/
    overview.md                   (new — entry point for existing ADR set)
    mobile-security-anti-fraud-architecture.md  (existing — unchanged)
    adrs/                         (existing — unchanged)
```

### 3.2 Document Summaries

---

#### `README.md`

Entry point for all audiences.

- One-line description + platform/license badges
- What Sentinel does (3-sentence summary: on-device security signal aggregator, zero-PII, embeds into existing identity SDK)
- Quickstart: minimal 10-line integration for Android (Kotlin) and iOS (Swift), side by side
- Module overview table: 8 modules, what each detects, platform coverage
- Navigation links to all other docs

---

#### `docs/integration-guide.md`

Step-by-step guide for SDK integrators. All code examples shown in Kotlin + Swift side by side. Sequence diagrams in Mermaid. Platform-specific behaviour is explicitly annotated with `[Android]` / `[iOS]` tags.

**Sections:**

1. **Prerequisites** — min SDK versions (Android API 26+, iOS 14+), required permissions, Gradle/SPM dependency setup
2. **Basic setup** — constructing `SecurityConfig` (noting platform differences in property names, see §4.1), running `evaluate()`, reading `SecurityReport`
3. **Camera integration** — pre-capture check and frame submission lifecycle:
   - `evaluateCamera(cameraId: String)` [Android] vs `evaluateCamera(_ device: AVCaptureDevice)` [iOS] — note the different parameter types
   - `startCaptureWindow()` / `submitFrame(bitmap: Bitmap)` [Android] vs `submitFrame(_ pixelBuffer: CVPixelBuffer)` [iOS] / `stopCaptureWindow()` lifecycle with Mermaid sequence diagram
   - Note: Android `stopCaptureWindow()` throws `IllegalStateException` in debug builds if called without a prior `startCaptureWindow()`; iOS does not throw
4. **Policy configuration** — `SecurityPolicy`: `blockLevel`, `ignoredFlags`, `customWeights`; `report.isBlocked(policy)` semantics
5. **UI hardening** — `UISecurityHelper.secureWindow()`, `secureView()` [Android only]
6. **Network pinning** — `NetworkSecurityHelper.createPinnedOkHttpClient()` [Android only], certificate rotation guidance (supply ≥ 2 SHA-256 pins)
7. **Attestation (opt-in)** — Play Integrity [Android] / App Attest [iOS], nonce delivery pattern, ADR-005 reference
8. **Liveness (opt-in)** — model path wiring; `evaluateLiveness(bitmap: Bitmap)` [Android] vs `evaluateLiveness(_ pixelBuffer: CVPixelBuffer)` [iOS]; `startLivenessChallenge(frameProvider: suspend () -> Bitmap?)` [Android] vs `startLivenessChallenge(frameStream: AsyncStream<CMSampleBuffer>)` [iOS] — note the fundamentally different frame-delivery mechanisms (suspend callback vs. async stream); `ChallengeResult` (Success / Failure / Timeout)
9. **Resource lifecycle** — `release()` [Android only, call in `onDestroy()` or `ViewModel.onCleared()`]; iOS uses ARC / `deinit` automatically
10. **Handling the report** — `isBlocked()`, forwarding flags to backend, what NOT to do (no PII in logs)

---

#### `docs/api-reference.md`

Exhaustive reference structured by type. Each entry follows: signature (per platform) → description → parameters → returns → notes/exceptions.

**Types to document:**

1. **`SecurityEvaluatorContract` (Android) / `SecurityEvaluating` (iOS)**

   All methods, with explicit per-platform signatures where they differ:

   | Method | Android signature | iOS signature | Notes |
   |--------|------------------|---------------|-------|
   | `evaluate` | `suspend fun evaluate(): SecurityReport` | `func evaluate() async -> SecurityReport` | < 300 ms p95 |
   | `evaluateCamera` | `fun evaluateCamera(cameraId: String): Set<SecurityFlag>` | `func evaluateCamera(_ device: AVCaptureDevice) -> Set<SecurityFlag>` | Called before opening capture session |
   | `startCaptureWindow` | `fun startCaptureWindow()` | `func startCaptureWindow()` | Resets buffer if already open |
   | `stopCaptureWindow` | `fun stopCaptureWindow(): Set<SecurityFlag>` — throws `IllegalStateException` in debug if no prior `start` | `func stopCaptureWindow() -> Set<SecurityFlag>` — no throw on iOS | |
   | `submitFrame` | `fun submitFrame(bitmap: Bitmap)` | `func submitFrame(_ pixelBuffer: CVPixelBuffer)` | Silently ignored outside capture window |
   | `evaluateLiveness` | `suspend fun evaluateLiveness(bitmap: Bitmap): Set<SecurityFlag>` | `func evaluateLiveness(_ pixelBuffer: CVPixelBuffer) async -> Set<SecurityFlag>` | Returns `LIVENESS_CHECK_FAILED` if score < 0.5 or no face; empty if liveness disabled |
   | `startLivenessChallenge` | `suspend fun startLivenessChallenge(frameProvider: suspend () -> Bitmap?): ChallengeResult` | `func startLivenessChallenge(frameStream: AsyncStream<CMSampleBuffer>) async -> ChallengeResult` | Android uses suspend callback; iOS uses AsyncStream |
   | `release` | `fun release()` — call in `onDestroy()` | **Android only** — iOS uses ARC/deinit | |

2. **`SecurityConfig`**

   Two separate platform structs — documented side by side. Per-property table:

   | Property | Android | iOS | Default | Notes |
   |----------|---------|-----|---------|-------|
   | Root/jailbreak check | `enableRootCheck: Boolean` | `enableJailbreakCheck: Bool` | `true` | Android: root; iOS: jailbreak |
   | Emulator/simulator check | `enableEmulatorCheck: Boolean` | `enableSimulatorCheck: Bool` | `true` | Android: emulator; iOS: simulator |
   | `enableTamperCheck` | `Boolean` | `Bool` | `true` | Both |
   | `enableCameraCheck` | `Boolean` | `Bool` | `true` | Both |
   | `enableNetworkCheck` | `Boolean` | `Bool` | `true` | Both |
   | `enableScreenCheck` | `Boolean` | `Bool` | `true` | Both |
   | `enableSensorCheck` | `Boolean` | `Bool` | `true` | Both |
   | `enableAttestation` | `Boolean` | `Bool` | `false` | Both — opt-in |
   | Signature | `expectedSignatureSha256: String?` | N/A | `null` | Android only |
   | Pinned certs | `pinnedCertificates: List<String>` | `pinnedCertificateSHA256: [String]` | `[]` | Different property names |
   | Pinned hostname | `pinnedHostname: String` | N/A | `"*.idnow.io"` | Android only; iOS uses system trust |
   | Attestation nonce | `attestationNonce: String?` | `attestationNonce: Data?` | `null/nil` | Different types |
   | `enableLiveness` | `Boolean` | `Bool` | `false` | Both — opt-in |
   | `livenessModelPath` | `String?` | `String?` | `null/nil` | Both |

3. **`SecurityPolicy`** — `blockLevel: RiskLevel`, `ignoredFlags: Set<SecurityFlag>`, `customWeights: Map<SecurityFlag, Int>`; how each affects scoring

4. **`SecurityReport`** — `level`, `score`, `flags`, `attestationToken`, `timestampMs`; `isBlocked(policy)` semantics

5. **`RiskLevel`** — `LOW`, `MEDIUM`, `HIGH`, `CRITICAL`; ordinal stability contract; actual score thresholds from `ScoreEngine`:
   - LOW: 0–14
   - MEDIUM: 15–29
   - HIGH: 30–54
   - CRITICAL: ≥ 55
   - Override rules: `APP_TAMPERED` → always `CRITICAL`; `FRIDA_DETECTED` or `DEVICE_INTEGRITY_FAILED` → at least `HIGH`; `VIRTUAL_CAMERA` + any other flag → at least `HIGH`

6. **`UISecurityHelper`** — [Android only] `secureWindow(activity)`, `secureView(view)`

7. **`NetworkSecurityHelper`** — [Android only] `createPinnedOkHttpClient()`, SHA-256 pin format, rotation guidance (≥ 2 pins required)

8. **Liveness types**

   Both platforms share the same liveness result concepts with idiomatic platform representations:

   | Type | Android (`io.idnow.sentinel.liveness`) | iOS |
   |------|----------------------------------------|-----|
   | `ChallengeResult` | `sealed class` with `Success(ChallengeType)`, `Failure(SecurityFlag)`, `Timeout` | `enum` with `.success(ChallengeType)`, `.failure(SecurityFlag)`, `.timeout` |
   | `ChallengeType` | `enum class { BLINK, TURN_LEFT, TURN_RIGHT, SMILE }` | `enum { blink, turnLeft, turnRight, smile }` |

   Note: Android `ChallengeResult` and `ChallengeType` are in the `io.idnow.sentinel.liveness` subpackage — integrators must `import io.idnow.sentinel.liveness.*` in addition to the top-level package.

---

#### `docs/security-flags.md`

Flag reference. Android has **25** flags; iOS has **24**. The difference: `DEVICE_ROOTED` exists only on Android — it has no iOS equivalent. `DEVICE_JAILBROKEN` (Android) and `deviceJailbroken` (iOS) are the same concept and exist on both platforms. Total unique flag concepts: **25**.

**Sections:**

1. **Master table** — all 25 concepts with: Android enum name, iOS case name (or "Android only" / "iOS only"), module, default weight (from `ScoreEngine.defaultWeights`), platform, default severity

   Notable asymmetries to document explicitly:
   - `DEVICE_ROOTED` (Android only) — no iOS equivalent; Android detects root separately from jailbreak
   - `DEVICE_JAILBROKEN` (Android) ↔ `deviceJailbroken` (iOS) — same concept, present on both platforms
   - `DEVICE_EMULATOR` (Android) ↔ `deviceSimulator` (iOS) — same concept, different names

2. **Flag descriptions** — grouped by module (Device Integrity, Camera Integrity, Network, Screen, Sensor, Liveness), each with: trigger condition, false-positive risk, recommended response (block / warn / log only)

3. **Score engine explanation** — weight summation to 0–100 score (capped), `RiskLevel` threshold mapping (as above), override rules

4. **Customisation guide** — when and why to override weights or ignore flags (e.g. `VPN_ACTIVE` for corporate users, `ACCESSIBILITY_ACTIVE` for accessibility-dependent apps)

---

#### `docs/architecture/overview.md`

Internal engineer entry point. Links out to existing ADRs rather than duplicating them.

**Sections:**

1. **Design philosophy** — 3 non-negotiable constraints: adversarial runtime, 300 ms budget, zero-PII
2. **Layer diagram** (Mermaid) — Native C++ → Kotlin/Swift modules → Aggregation layer → Public API
3. **Module map** — 8 internal modules, flags emitted, key implementation notes (e.g. Camera module uses pure-value internal methods to bypass Camera2 API stubs in JVM unit tests)
4. **Aggregation pipeline** — how internal `SignalAggregator` collects module outputs → internal `ScoreEngine` weights them → internal `PolicyEvaluator` applies `SecurityPolicy` → `SecurityReport` produced. Note: `SignalAggregator` and `PolicyEvaluator` are **internal** types, not part of the public API.
5. **Native layer rationale** — why JNI/C++ is the root of trust, what lives there (string vault, process map checks, ADR-001)
6. **Testing strategy** — 152/152 JVM unit tests; Camera2 pure-value pattern (extract primitives, bypass Camera2 API stubs); MockK constraints (no mocking of JNI `external fun`; use interface injection); what requires physical device (Camera2 paths, JNI checks, Play Integrity, sensor variance thresholds)
7. **ADR index** — ADR-001 through ADR-007 with one-line summaries and links

---

#### `CHANGELOG.md`

Keep a Changelog format.

- `[Unreleased]` section listing all 43 stories as Added items, grouped by phase
- Liveness section annotated: models pending delivery from model team; `LivenessInferenceEngine` is wired and waiting

---

## 4. Content Conventions

- **Code examples**: Kotlin and Swift shown side by side using fenced code blocks with language tags
- **Diagrams**: Mermaid for all sequence and architecture diagrams
- **Platform annotations**: `[Android]` / `[iOS]` / `[Both]` tags wherever behaviour, types, or property names differ
- **Cross-links**: Use relative paths (`../api-reference.md`) not absolute URLs
- **Tone**: Professional and precise (IDnow voice). No marketing language.
- **No PII examples**: All code examples use placeholder data
- **Internal vs public**: Clearly distinguish internal types (`SignalAggregator`, `PolicyEvaluator`, `ScoreEngine`, `SecurityModule`) from the public API surface

---

## 5. Out of Scope

- Javadoc / KDoc / DocC inline source documentation (separate effort)
- Public website / documentation portal
- Instrumented test documentation (requires physical device test run first)
- Liveness model training or ML pipeline documentation

---

## 6. Success Criteria

- [ ] An SDK integrator can install, configure, and call `evaluate()` using only `README.md` + `integration-guide.md`
- [ ] Every public type and method is documented in `api-reference.md`, with per-platform signatures where they differ
- [ ] Every `SecurityFlag` concept has an Android name, iOS name (or platform-only annotation), default weight, trigger description, false-positive note, and recommended response
- [ ] Internal engineers can understand the full aggregation pipeline from `architecture/overview.md` without reading source code
- [ ] Score thresholds, override rules, and `RiskLevel` mapping reflect actual `ScoreEngine` implementation (LOW 0–14, MEDIUM 15–29, HIGH 30–54, CRITICAL ≥ 55)
- [ ] All platform API differences (parameter types, missing methods, property names) are explicitly annotated
- [ ] No broken links between documents
- [ ] All code examples reflect actual API signatures (verified against source)
