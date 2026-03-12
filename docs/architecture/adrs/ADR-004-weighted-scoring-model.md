# ADR-004: Weighted Flag Scoring vs Binary Pass/Fail

## Status
Accepted

## Context
The library must communicate risk to the host SDK. Two models were considered:

**Option A — Binary**: `evaluate()` returns `true` (safe) or `false` (unsafe). Internally the library applies hardcoded rules to decide the outcome.

**Option B — Weighted scoring**: `evaluate()` returns a `SecurityReport` with a numeric score (0–100), an enum risk level (LOW/MEDIUM/HIGH/CRITICAL), and the full set of active flags. The host SDK decides what to do based on its own policy.

The identity verification context is important here: the same library must serve a bank's onboarding flow (strict: block on MEDIUM) and a low-risk re-authentication flow (lenient: block only on CRITICAL). The library cannot know the business context — only the integrator does.

Additionally, the fraud team (Persona 2 in the PRD) needs granular signal data for investigation, not just a pass/fail verdict.

## Decision
Adopt the **weighted scoring model** (Option B) with the following structure:

- Each `SecurityFlag` has a default weight (table in Architecture Section 6.3)
- `score = min(Σ active_flag_weights, 100)`
- `RiskLevel` is assigned from score thresholds: 0–14 → LOW, 15–29 → MEDIUM, 30–54 → HIGH, 55–100 → CRITICAL
- Critical override rules force CRITICAL/HIGH for specific flags regardless of score (e.g., `APP_TAMPERED` always → CRITICAL)
- `SecurityPolicy` allows the integrator to override the block threshold and suppress specific flags

The weight table is embedded in the native layer (see ADR-007) and versioned with the library. Integrators can adjust per-flag weights and ignored flags via `SecurityPolicy.customWeights`.

## Alternatives Considered

| Option | Pros | Cons |
|--------|------|------|
| **Binary pass/fail** | Simple for integrator; no policy decisions needed | One size does not fit all contexts; no fraud investigation signal; can't express "suspicious but not blocked" |
| **Weighted score with integrator policy (chosen)** | Flexible; supports multiple risk profiles; provides investigation signal | Requires integrator to understand the model; score thresholds need documentation |
| **Multiple named tiers (LOW/MEDIUM/HIGH/CRITICAL) without score** | Simpler than raw score | Loses granularity within a tier; harder to tune |
| **Server-side scoring (library returns raw flags only)** | Server can adjust weights dynamically | Requires network call; adds latency; breaks offline requirement |

## Consequences
- **Positive**: One library binary can serve multiple product risk profiles through `SecurityPolicy`
- **Positive**: `SecurityReport.flags` gives fraud analysts granular data for session investigation
- **Positive**: Integrators can make nuanced decisions (e.g., "VPN is acceptable for our use case — ignore it")
- **Positive**: `isBlocked(policy)` convenience method keeps integrator code simple despite the richer model
- **Negative**: Integrators must understand the scoring model to configure it correctly — documentation burden
- **Negative**: Weight table changes (minor version) may shift scores for integrators relying on specific thresholds — changelog must document weight changes explicitly
- **Risks**: Integrators may set `blockLevel = CRITICAL` to reduce friction, effectively disabling protection. Document recommended minimum block levels per use case (identity verification onboarding: HIGH; re-auth: HIGH; low-risk check: MEDIUM).
