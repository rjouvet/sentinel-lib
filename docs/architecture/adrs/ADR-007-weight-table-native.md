# ADR-007: Score Weight Table in Native Layer vs Configurable JSON/Remote Config

## Status
Accepted

## Context
The scoring model (per-flag weights, level thresholds, critical override rules) must be stored somewhere. Three options were identified:

1. **Hardcoded in Kotlin/Swift**: Simple, but the weight lookup function is trivially hookable. An attacker could hook `ScoreEngine.getWeight(flag)` to always return 0.
2. **Hardcoded in native C/C++**: The weight lookup runs in the native layer where Java/Swift hooks cannot intercept it (consistent with ADR-001). Changing weights requires a library release.
3. **Remote config / JSON**: Weights are loaded from a server or a bundled JSON file at runtime. Allows tuning without a library release, but introduces a network dependency and a new attack surface (attacker modifies the JSON to zero all weights).

Additionally, `SecurityPolicy.customWeights` allows per-call weight overrides at the Kotlin/Swift layer — but this is an explicit integrator override, not the baseline table.

## Decision
The **default weight table and critical override rules are embedded in the native C/C++ layer** as compile-time constants.

The `ScoreEngine` in native code contains a `static const int FLAG_WEIGHTS[]` array indexed by flag ordinal, and a `static const bool CRITICAL_OVERRIDES[]` bitmask. These are part of the library binary and cannot be modified at runtime without patching the binary (which would be caught by `APP_TAMPERED`).

The `SecurityPolicy.customWeights` mechanism at the Kotlin/Swift layer allows integrators to **override** the native defaults for specific flags. This override is applied in the `PolicyEvaluator` after the native score is computed — it is an additive policy layer, not a replacement of the native baseline.

Weight table changes are released as MINOR version bumps with a changelog entry listing the changed values.

## Alternatives Considered

| Option | Pros | Cons |
|--------|------|------|
| **Hardcoded in Kotlin/Swift** | Easy to read and modify | Hookable; weight lookup is a single hookable function |
| **Hardcoded in native C/C++ (chosen)** | Not interceptable by Java/Swift hooks; resistant to `APP_TAMPERED` scenario | Requires library release to change weights; two-layer system (native default + policy override) is slightly complex |
| **Bundled JSON file** | Easy to update without code change | JSON parsing function is hookable; attacker can modify the file; adds disk I/O to `evaluate()` |
| **Remote config (Firebase / custom)** | Weights tunable without release | Network dependency; remote config endpoint is new attack surface; breaks offline requirement |

## Consequences
- **Positive**: Weight lookups cannot be intercepted by Xposed/Substrate-level hooks
- **Positive**: If the binary is tampered (`APP_TAMPERED` scenario), the weights cannot have been selectively modified without triggering the signature check
- **Positive**: `SecurityPolicy.customWeights` still allows per-deployment tuning without a library release for common adjustments (e.g., lowering VPN weight for an enterprise deployment)
- **Negative**: Adjusting a default weight (e.g., reducing `ACCESSIBILITY_ACTIVE` weight due to false positives) requires cutting a library release
- **Negative**: The two-layer model (native defaults + policy overrides) must be clearly documented so integrators understand what `customWeights` does and does not override
- **Risks**: If an integrator sets `customWeights[APP_TAMPERED] = 0`, they could suppress the most critical flag. Mitigate by: (a) critical override rules (`APP_TAMPERED → CRITICAL`) being enforced in native code, not in `PolicyEvaluator`; (b) `customWeights` cannot override the level, only the score contribution — the level override is native-only.
