# Coder Agent Task Index

**Architecture**: `docs/architecture/mobile-security-anti-fraud-architecture.md` (status: approved)
**Generated from**: approved stories S-001 – S-043

Each phase file is a self-contained brief for the `@coder` agent. Each task includes: story reference, files to create/modify, implementation steps, and test requirements.

---

## How to use

Invoke the coder agent per story:

```
@coder implement S-001
Reference: docs/tasks/phase-0-foundation.md § S-001
Architecture: docs/architecture/mobile-security-anti-fraud-architecture.md
```

The agent will:
1. Read the story file (`docs/stories/S-NNN.md`)
2. Read the relevant task brief section below
3. Read the architecture doc for the relevant components
4. Implement, test, update story status to `review`
5. Hand off to `@reviewer`

---

## Phase Map

| Phase | File | Stories | Priority | Total Points |
|-------|------|---------|----------|-------------|
| **Phase 0** — Foundation | `phase-0-foundation.md` | S-001, S-002, S-003, S-004, S-005 | Must | 16 |
| **Phase 1** — MVP | `phase-1-mvp.md` | S-006–S-015, S-037 | Must | 35 |
| **Phase 2** — Camera & Network | `phase-2-camera-network.md` | S-016–S-027 | Must/Should | 27 |
| **Phase 3** — Advanced | `phase-3-advanced.md` | S-028–S-036, S-038–S-039 | Should | 37 |
| **Phase 4** — Liveness | `phase-4-liveness.md` | S-040–S-043 | Could | 34 |

---

## Story → Task Quick Reference

| Story | Title | Phase file | Priority | Points |
|-------|-------|-----------|----------|--------|
| S-001 | Android Library Module Setup | phase-0-foundation.md | Must | 3 |
| S-002 | iOS xcframework Setup | phase-0-foundation.md | Must | 3 |
| S-003 | Unified `evaluate()` API | phase-0-foundation.md | Must | 5 |
| S-004 | SecurityConfig Check Toggles | phase-0-foundation.md | Must | 2 |
| S-005 | Code Obfuscation Configuration | phase-0-foundation.md | Must | 3 |
| S-006 | Root Detection (Android) | phase-1-mvp.md | Must | 5 |
| S-007 | Jailbreak Detection (iOS) | phase-1-mvp.md | Must | 5 |
| S-008 | Emulator Detection (Android) | phase-1-mvp.md | Must | 3 |
| S-009 | Simulator Detection (iOS) | phase-1-mvp.md | Must | 1 |
| S-010 | Frida Detection (Both) | phase-1-mvp.md | Must | 3 |
| S-011 | Xposed/LSPosed Detection (Android) | phase-1-mvp.md | Must | 2 |
| S-012 | Substrate/libhooker Detection (iOS) | phase-1-mvp.md | Must | 2 |
| S-013 | Anti-Debug Detection (Both) | phase-1-mvp.md | Must | 3 |
| S-014 | APK Signature / Repackaging (Android) | phase-1-mvp.md | Must | 3 |
| S-015 | iOS Code Signature Validation | phase-1-mvp.md | Must | 3 |
| S-016 | Virtual Camera Detection (Android) | phase-2-camera-network.md | Must | 2 |
| S-017 | External Camera Detection (iOS) | phase-2-camera-network.md | Must | 2 |
| S-018 | Camera Sensor Metadata Anomaly (Android) | phase-2-camera-network.md | Should | 3 |
| S-019 | Frame-Level Sensor Metadata (Android) | phase-2-camera-network.md | Should | 5 |
| S-020 | Proxy Detection (Both) | phase-2-camera-network.md | Must | 2 |
| S-021 | VPN Detection (Both) | phase-2-camera-network.md | Should | 2 |
| S-022 | User-Installed CA Detection (Android) | phase-2-camera-network.md | Must | 3 |
| S-023 | Certificate Pinning Helper (Both) | phase-2-camera-network.md | Must | 5 |
| S-024 | FLAG_SECURE & Screen Prevention (Android) | phase-2-camera-network.md | Must | 1 |
| S-025 | Screen Capture Detection (iOS) | phase-2-camera-network.md | Must | 2 |
| S-026 | Accessibility Service Detection (Android) | phase-2-camera-network.md | Should | 2 |
| S-027 | Touch Filtering / Tapjacking (Android) | phase-2-camera-network.md | Must | 1 |
| S-028 | Sensor Hardware Presence (Both) | phase-3-advanced.md | Must | 2 |
| S-029 | Sensor Static Value Detection (Both) | phase-3-advanced.md | Must | 3 |
| S-030 | Device Motion During Capture (Both) | phase-3-advanced.md | Should | 5 |
| S-031 | Sensor-Camera Motion Correlation (Both) | phase-3-advanced.md | Could | 8 |
| S-032 | USB Debugging / Wireless ADB (Android) | phase-3-advanced.md | Should | 2 |
| S-033 | Development Build Detection (Android) | phase-3-advanced.md | Should | 1 |
| S-034 | Bootloader Unlock Detection (Android) | phase-3-advanced.md | Should | 2 |
| S-035 | Play Integrity API (Android) | phase-3-advanced.md | Should | 5 |
| S-036 | App Attest Integration (iOS) | phase-3-advanced.md | Should | 5 |
| S-037 | Risk Scoring Engine & SecurityReport | phase-1-mvp.md | Must | 3 |
| S-038 | Configurable Flag Weights & Overrides | phase-3-advanced.md | Should | 5 |
| S-039 | SecurityPolicy Block Level & Overrides | phase-3-advanced.md | Should | 3 |
| S-040 | Frame Timestamp Anomaly Detection (Both) | phase-4-liveness.md | Could | 5 |
| S-041 | Passive Liveness — Android (TFLite) | phase-4-liveness.md | Could | 13 |
| S-042 | Passive Liveness — iOS (CoreML) | phase-4-liveness.md | Could | 13 |
| S-043 | Active Liveness Challenge (Both) | phase-4-liveness.md | Could | 8 |

---

## Recommended Implementation Order Within Each Phase

### Phase 0
S-001 → S-002 (parallel) → S-003 → S-004 → S-005

### Phase 1
S-037 first (scoring engine needed by all), then parallel pairs:
- S-006 + S-007 (root/jailbreak, Android + iOS)
- S-008 + S-009 (emulator/simulator)
- S-010 (Frida, both)
- S-011 + S-012 (Xposed/Substrate)
- S-013 (anti-debug, both)
- S-014 + S-015 (tamper detection)

### Phase 2
- S-016 + S-017 (camera foundation, both platforms) → S-018 → S-019
- S-020 + S-021 + S-022 → S-023 (network module, then pinning)
- S-024 + S-027 → S-025 + S-026 (screen module)

### Phase 3
- S-028 → S-029 → S-030 → S-031 (sensor chain)
- S-032 + S-033 + S-034 (developer mode, all Android, parallel)
- S-035 + S-036 (attestation, parallel)
- S-037 already done; S-038 → S-039 (policy, depends on scoring engine)

### Phase 4
S-040 → S-041 + S-042 (parallel) → S-043

---

## Repository Structure (from architecture §9.1)

```
security-lib/
├── android/
│   ├── security-lib/
│   │   ├── src/main/kotlin/com/security/lib/
│   │   │   ├── SecurityEvaluatorContract.kt
│   │   │   ├── SecurityEvaluator.kt
│   │   │   ├── UISecurityHelper.kt
│   │   │   ├── NetworkSecurityHelper.kt
│   │   │   ├── SecurityConfig.kt
│   │   │   ├── SecurityPolicy.kt
│   │   │   ├── SecurityReport.kt
│   │   │   ├── SecurityFlag.kt
│   │   │   ├── RiskLevel.kt
│   │   │   ├── aggregation/
│   │   │   │   ├── SignalAggregator.kt
│   │   │   │   ├── ScoreEngine.kt
│   │   │   │   └── PolicyEvaluator.kt
│   │   │   ├── modules/
│   │   │   │   ├── SecurityModule.kt        (interface)
│   │   │   │   ├── DeviceIntegrityModule.kt
│   │   │   │   ├── CameraIntegrityModule.kt
│   │   │   │   ├── NetworkIntegrityModule.kt
│   │   │   │   ├── ScreenIntegrityModule.kt
│   │   │   │   ├── SensorIntegrityModule.kt
│   │   │   │   ├── PlatformAttestationModule.kt
│   │   │   │   └── LivenessModule.kt
│   │   │   ├── bridge/
│   │   │   │   └── AndroidBridge.kt
│   │   │   └── liveness/
│   │   │       ├── LivenessInferenceEngine.kt
│   │   │       ├── FaceCropPreprocessor.kt
│   │   │       ├── LivenessChallenge.kt
│   │   │       └── ChallengeResult.kt
│   │   ├── src/main/cpp/
│   │   │   ├── CMakeLists.txt
│   │   │   ├── native_checker.cpp
│   │   │   └── string_vault.h
│   │   ├── consumer-rules.pro
│   │   └── build.gradle.kts
│   └── sample-app/
├── ios/
│   ├── SecurityLib/
│   │   ├── Sources/Swift/
│   │   │   ├── SecurityEvaluating.swift
│   │   │   ├── SecurityEvaluator.swift
│   │   │   ├── UISecurityHelper.swift
│   │   │   ├── NetworkSecurityHelper.swift
│   │   │   ├── SecurityConfig.swift
│   │   │   ├── SecurityPolicy.swift
│   │   │   ├── SecurityReport.swift
│   │   │   ├── SecurityFlag.swift
│   │   │   ├── RiskLevel.swift
│   │   │   ├── Aggregation/
│   │   │   │   ├── SignalAggregator.swift
│   │   │   │   ├── ScoreEngine.swift
│   │   │   │   └── PolicyEvaluator.swift
│   │   │   ├── Modules/
│   │   │   │   ├── SecurityModule.swift     (protocol)
│   │   │   │   ├── DeviceIntegrityModule.swift
│   │   │   │   ├── CameraIntegrityModule.swift
│   │   │   │   ├── NetworkIntegrityModule.swift
│   │   │   │   ├── ScreenIntegrityModule.swift
│   │   │   │   ├── SensorIntegrityModule.swift
│   │   │   │   ├── PlatformAttestationModule.swift
│   │   │   │   └── LivenessModule.swift
│   │   │   └── Liveness/
│   │   │       ├── LivenessInferenceEngine.swift
│   │   │       ├── FaceCropPreprocessor.swift
│   │   │       ├── LivenessChallenge.swift
│   │   │       └── ChallengeResult.swift
│   │   ├── Sources/ObjC/
│   │   │   ├── iOSBridge.h
│   │   │   ├── iOSBridge.m
│   │   │   └── string_vault.h
│   │   └── SecurityLib.xcodeproj
│   ├── Package.swift
│   └── SampleApp/
└── shared/
    └── test-vectors/
```
