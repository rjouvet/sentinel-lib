# Sentinel — Mobile Security Library

On-device fraud signal detection and risk scoring for Android and iOS.
Zero-UI · Zero-network · Zero-PII · Embeds into your identity verification SDK.

![Android](https://img.shields.io/badge/Android-API_26%2B-green)
![iOS](https://img.shields.io/badge/iOS-14%2B-blue)
![Tests](https://img.shields.io/badge/Android_tests-152%2F152-brightgreen)

## What it does

Sentinel is a dual-platform security utility library that detects fraud signals on Android and iOS devices. It runs seven detection modules — device integrity, camera integrity, network integrity, screen integrity, sensor integrity, platform attestation, and liveness — and aggregates their results into a `SecurityReport` with a 0–100 risk score and a `RiskLevel` (LOW / MEDIUM / HIGH / CRITICAL). It contains no UI, makes no network calls of its own, and collects no personal data.

## Quickstart

**Android (Kotlin)**

```kotlin
val config = SecurityConfig(expectedSignatureSha256 = "YOUR_CERT_SHA256")
val evaluator: SecurityEvaluatorContract = SecurityEvaluator(context, config)
val report = evaluator.evaluate()  // suspend fun, call from a coroutine
if (report.isBlocked(SecurityPolicy())) { /* abort */ }
```

**iOS (Swift)**

```swift
let config = SecurityConfig()
let evaluator: SecurityEvaluating = SecurityEvaluator(config: config)
let report = await evaluator.evaluate()
if report.isBlocked(by: SecurityPolicy()) { /* abort */ }
```

## Modules

| Module | Detects | Platform |
|--------|---------|----------|
| Device Integrity | Root, jailbreak, emulator/simulator, tampering, debugger, Frida/Xposed/Substrate, bootloader | Both |
| Camera Integrity | Virtual cameras, sensor metadata anomalies, frame timestamp anomalies / video injection | Both |
| Network Integrity | Proxies, VPN, user-installed CA certificates | Both |
| Screen Integrity | Screen recording, overlays, accessibility services | Both |
| Sensor Integrity | Missing sensors, static sensor values, device stationary during capture | Both |
| Platform Attestation | Play Integrity (Android) / App Attest (iOS) — opt-in | Both |
| Liveness | Passive liveness (TFLite/CoreML), active challenge — opt-in | Both |

## Documentation

- [Integration Guide](docs/integration-guide.md) — step-by-step setup for SDK integrators
- [API Reference](docs/api-reference.md) — all public types and methods
- [Security Flags](docs/security-flags.md) — security flags reference (25 Android / 24 iOS), weights, score engine, customisation
- [Architecture Overview](docs/architecture/overview.md) — layer diagram, module map, ADR index
- [Changelog](CHANGELOG.md)
