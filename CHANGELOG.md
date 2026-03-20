# Changelog

All notable changes to Sentinel are documented here.
Format: [Keep a Changelog](https://keepachangelog.com/en/1.0.0/).

## [Unreleased]

### Added

#### Phase 0 — Foundation
- Android library module setup with NDK/JNI scaffolding (S-001)
- iOS Swift Package setup with ObjC bridge (S-002)
- Unified `evaluate()` async API (`SecurityEvaluatorContract` / `SecurityEvaluating`) (S-003)
- `SecurityConfig` per-module enable/disable toggles (S-004)
- Code obfuscation configuration — ProGuard / R8 consumer rules (S-005)

#### Phase 1 — MVP
- Risk scoring engine, `ScoreEngine`, and `SecurityReport` (S-037)
- Root detection (Android) (S-006)
- Jailbreak detection (iOS) (S-007)
- Emulator detection (Android) (S-008)
- Simulator detection (iOS) (S-009)
- Frida detection — both platforms (S-010)
- Xposed/LSPosed detection (Android) (S-011)
- Substrate/libhooker detection (iOS) (S-012)
- Anti-debug detection — both platforms (S-013)
- APK signature / repackaging detection (Android) (S-014)
- iOS code signature validation (S-015)

#### Phase 2 — Camera & Network
- Virtual camera detection (Android) (S-016)
- External camera detection (iOS) (S-017)
- Camera sensor metadata anomaly detection (Android) (S-018)
- Frame-level sensor metadata validation (Android) (S-019)
- Proxy detection — both platforms (S-020)
- VPN detection — both platforms (S-021)
- User-installed CA detection (Android) (S-022)
- Certificate pinning helper — both platforms (S-023)
- `FLAG_SECURE` and screen prevention (Android) (S-024)
- Screen capture detection (iOS) (S-025)
- Accessibility service detection (Android) (S-026)
- Touch filtering / tapjacking prevention (Android) (S-027)

#### Phase 3 — Advanced
- Sensor hardware presence check — both platforms (S-028)
- Sensor static value detection — both platforms (S-029)
- Device motion during capture — both platforms (S-030)
- Sensor-camera motion correlation — both platforms (S-031)
- USB debugging / wireless ADB detection (Android) (S-032)
- Development build detection (Android) (S-033)
- Bootloader unlock detection (Android) (S-034)
- Play Integrity API integration (Android) (S-035)
- App Attest integration (iOS) (S-036)
- Configurable flag weights and overrides via `SecurityPolicy.customWeights` (S-038)
- `SecurityPolicy` block level and ignored flags (S-039)

#### Phase 4 — Liveness
- Frame timestamp anomaly detection — both platforms (S-040)
- Passive liveness inference engine — Android TFLite (S-041) _pending model delivery_
- Passive liveness inference engine — iOS CoreML (S-042) _pending model delivery_
- Active liveness challenge (blink / head turn / smile) — both platforms (S-043) _pending model delivery_
