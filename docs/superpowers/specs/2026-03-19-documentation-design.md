# Design Spec: Sentinel Technical Documentation

## Meta
- **Status**: draft
- **Date**: 2026-03-19
- **Author**: Documenter Agent + Analyst Agent
- **Version**: 1.0

---

## 1. Goal

Produce comprehensive technical documentation for the Sentinel security library covering both SDK integrators (B2B developers embedding Sentinel) and IDnow internal engineers (maintaining and extending the library).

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

#### `README.md`
Entry point for all audiences.
- One-line description + platform/license badges
- What Sentinel does (3-sentence summary: on-device security signal aggregator, zero-PII, embeds into existing identity SDK)
- Quickstart: minimal 10-line integration for Android (Kotlin) and iOS (Swift), side by side
- Module overview table: 8 modules, what each detects, platform coverage
- Navigation links to all other docs

#### `docs/integration-guide.md`
Step-by-step guide for SDK integrators.
1. Prerequisites — min SDK versions (Android API 26+, iOS 14+), required permissions
2. Installation — Gradle AAR dependency and Swift Package Manager setup
3. Basic setup — `SecurityConfig`, `evaluate()`, reading `SecurityReport`
4. Camera integration — `evaluateCamera()`, `startCaptureWindow()` / `submitFrame()` / `stopCaptureWindow()` lifecycle with Mermaid sequence diagram
5. Policy configuration — `SecurityPolicy`: `blockLevel`, `ignoredFlags`, `customWeights`
6. UI hardening — `UISecurityHelper.secureWindow()`, `secureView()` (Android)
7. Network pinning — `NetworkSecurityHelper.createPinnedOkHttpClient()`, certificate rotation guidance
8. Attestation (opt-in) — Play Integrity (Android) / App Attest (iOS), nonce delivery pattern
9. Liveness (opt-in) — model path wiring, `evaluateLiveness()`, `startLivenessChallenge()`
10. Handling the report — `isBlocked()`, forwarding to backend, what NOT to do (no PII in logs)

All code examples shown in Kotlin + Swift side-by-side. Sequence diagrams in Mermaid.

#### `docs/api-reference.md`
Exhaustive API reference, structured by type.
1. `SecurityEvaluatorContract` (Android) / `SecurityEvaluating` (iOS) — every method, parameters, return types, threading rules, p95 timing
2. `SecurityConfig` — every property, default value, platform notes
3. `SecurityPolicy` — `blockLevel`, `ignoredFlags`, `customWeights`
4. `SecurityReport` — fields, `isBlocked()` semantics
5. `RiskLevel` — ordinal stability contract, score range mapping (LOW 0–24, MEDIUM 25–49, HIGH 50–74, CRITICAL 75–100)
6. `UISecurityHelper` — Android only, both methods
7. `NetworkSecurityHelper` — Android only, pinning hash format, rotation guidance
8. Liveness types — `ChallengeResult` (Success / Failure / Timeout)

Each entry follows: signature → description → parameters → returns → notes/exceptions.

#### `docs/security-flags.md`
Flag reference for both audiences.
1. Master table — all 25 flags: Android enum name, iOS case name, module, default weight, platform, severity
2. Flag descriptions — grouped by module, each with: trigger condition, false-positive risk, recommended response (block / warn / log only)
3. Score engine explanation — weight summation to 0–100 score, `RiskLevel` threshold mapping
4. Customisation guide — when and why to override weights or ignore flags (e.g. `VPN_ACTIVE` for corporate users)

#### `docs/architecture/overview.md`
Internal engineer entry point into the architecture layer.
1. Design philosophy — 3 non-negotiable constraints: adversarial runtime, 300 ms budget, zero-PII
2. Layer diagram (Mermaid) — Native C++ → Kotlin/Swift modules → Aggregation layer → Public API
3. Module map — 8 internal modules, flags emitted, key implementation notes
4. Aggregation pipeline — `SignalAggregator` → `ScoreEngine` → `PolicyEvaluator` → `SecurityReport`
5. Native layer rationale — why JNI/C++ is the root of trust, what lives there
6. Testing strategy — 152/152 JVM unit tests, Camera2 pure-value pattern, MockK constraints, physical device requirements
7. ADR index — ADR-001 through ADR-007 with one-line summaries and links

#### `CHANGELOG.md`
Keep a Changelog format.
- `[Unreleased]` section listing all 43 stories as Added items, grouped by phase
- Liveness section annotated as pending model delivery

---

## 4. Content Conventions

- **Code examples**: Kotlin and Swift shown side-by-side using fenced code blocks with language tags
- **Diagrams**: Mermaid for all sequence and architecture diagrams
- **Platform annotations**: `[Android]` / `[iOS]` / `[Both]` tags where behaviour differs
- **Cross-links**: Use relative paths (`../api-reference.md`) not absolute URLs
- **Tone**: Professional and precise (IDnow voice). No marketing language.
- **No PII examples**: All code examples use placeholder data

---

## 5. Out of Scope

- Javadoc / KDoc / DocC inline documentation (separate effort)
- Public website / documentation portal
- Instrumented test documentation (requires physical device test run)
- Liveness model training or ML pipeline documentation

---

## 6. Success Criteria

- [ ] An SDK integrator can install, configure, and call `evaluate()` using only `README.md` + `integration-guide.md`
- [ ] Every public type and method is documented in `api-reference.md`
- [ ] Every `SecurityFlag` has a trigger description, false-positive note, and recommended response
- [ ] Internal engineers can understand the full aggregation pipeline from `architecture/overview.md` without reading source code
- [ ] No broken links between documents
- [ ] All code examples reflect actual API signatures (verified against source)
