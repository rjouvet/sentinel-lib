# ADR-005: Platform Attestation as Opt-In vs Mandatory

## Status
Accepted

## Context
Google Play Integrity API (Android) and Apple App Attest (iOS) provide hardware-backed device attestation — the strongest available signal that a device is genuine and uncompromised. Both require:

1. **Network connectivity** — they make a round-trip to Google/Apple servers
2. **A server-side nonce** — the host SDK backend must generate and deliver a fresh nonce per session
3. **Server-side token verification** — the opaque token must be sent to Google/Apple's verification endpoint by the host SDK's backend

This means attestation cannot function purely on-device. It also adds latency (100–500 ms), requires API keys and service account setup, and may be rate-limited (Play Integrity has a quota).

The question is whether attestation should be **mandatory** (always executed, failing gracefully when offline) or **opt-in** (disabled by default, enabled by integrators who have set up the backend integration).

## Decision
Platform attestation is **opt-in**, controlled by `SecurityConfig.enableAttestation = true` and requiring a non-null `attestationNonce`.

When opt-in:
- The attestation call runs within `evaluate()` with a 2-second timeout
- If it fails (network error, quota, timeout), `attestationToken = null` is returned — no penalty to the score
- If the attestation verdict indicates failure (`MEETS_DEVICE_INTEGRITY = false`), `DEVICE_INTEGRITY_FAILED` flag is added and contributes 40 pts

When opt-out (default):
- No Play Integrity / App Attest call is made
- Zero latency impact
- No Google Play Services dependency in the critical path

The nonce delivery mechanism (how the host SDK's backend delivers the nonce to the mobile client before `evaluate()` is called) is **outside the scope of this library** and must be solved by the integrating backend team.

## Alternatives Considered

| Option | Pros | Cons |
|--------|------|------|
| **Mandatory attestation** | Every evaluation is hardware-verified; strongest possible signal | Breaks offline; adds 100–500 ms always; requires backend setup before library can be used at all; blocks integrators who cannot set up attestation |
| **Opt-in attestation (chosen)** | Zero impact on integrators who don't use it; no backend dependency for core checks; flexible | Integrators who skip it miss the strongest signal; must be clearly documented as strongly recommended |
| **Opt-in with a fallback mock nonce** | Allows testing without backend setup | Mock nonce produces a non-verifiable token — could lull integrators into false sense of security |

## Consequences
- **Positive**: Core library works fully offline with no backend dependency
- **Positive**: Integrators can ship Phase 1 (MVP) without solving the nonce delivery problem
- **Positive**: No Google Play Services dependency in the default build (important for Huawei/AOSP devices)
- **Negative**: Integrators who skip attestation lose the hardware-backed bypass-resistance layer
- **Negative**: The nonce delivery mechanism must be documented and solved by each integrator independently — creates an integration gap
- **Risks**: An integrator ships to production without attestation enabled. Mitigate by: (a) logging a WARNING in debug builds when `enableAttestation = false`, (b) documenting recommended setup in the integration guide, (c) adding `DEVICE_INTEGRITY_FAILED` monitoring to the fraud dashboard.

## Open Question (PRD §10)
The nonce delivery mechanism is unresolved. Recommended approach: the host SDK's session initiation API endpoint should return a fresh nonce alongside the session token. The mobile client stores the nonce in memory and passes it to `SecurityConfig.attestationNonce` before calling `evaluate()`. This requires backend team coordination — tracked as a PRD open question.
