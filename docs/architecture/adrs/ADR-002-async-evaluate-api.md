# ADR-002: Single `evaluate()` Coroutine/Async API vs Callback-Based

## Status
Accepted

## Context
The `SecurityEvaluator` must run multiple checks — some fast (Build property reads: < 1 ms), some slow (TCP socket probe: up to 100 ms, sensor variance collection: up to 2 s). The API design must:

1. Not block the main thread
2. Allow modules to run in parallel to meet the 300 ms budget
3. Be ergonomic for the integrator
4. Support a timeout for the entire evaluation so a slow module cannot stall the host SDK

Three patterns were considered: synchronous blocking, callback/listener-based, and async (Kotlin coroutines / Swift async-await).

The sensor variance collection (S-029, S-030) is specifically problematic: it requires collecting ~20 samples over ~1 second. This check cannot complete within the 300 ms `evaluate()` budget. A decision must be made on how to handle it.

## Decision
1. `evaluate()` is a **single async/suspend call** returning a `SecurityReport`. It runs all modules in parallel with a per-module timeout of 150 ms.
2. Checks that cannot complete within 150 ms (specifically sensor variance, S-029, and device-motion-during-capture, S-030) are **excluded from `evaluate()`** and exposed via a separate `startCaptureWindow()` / `stopCaptureWindow()` API that the host SDK calls around the face capture session.
3. Platform attestation (Play Integrity / App Attest) runs within `evaluate()` only when `enableAttestation = true`, and has its own 2-second timeout. If it times out, `attestationToken = null` is returned with no flag penalty.

This design gives integrators a clean, single-call API for the common case while allowing longer-running sensor checks to be wired into the capture lifecycle when needed.

## Alternatives Considered

| Option | Pros | Cons |
|--------|------|------|
| **Synchronous blocking** | Simple for integrator | Blocks main thread; crashes on Android StrictMode; unusable |
| **Callback/listener** | Familiar to older Android developers | Callback hell; harder to compose; no structured concurrency |
| **Single async call — all checks including sensor (chosen variant A)** | One call to remember | Sensor collection forces 1–2 s minimum duration; blows the 300 ms budget |
| **Async `evaluate()` + separate capture window API (chosen)** | Meets 300 ms budget; sensor checks still available | Two-phase API requires integrator to wire up capture lifecycle correctly |
| **Streaming / Flow / AsyncSequence** | Real-time signal delivery | Over-engineered for this use case; integrator complexity; unclear when evaluation is "done" |

## Consequences
- **Positive**: `evaluate()` meets the < 300 ms requirement for core device checks
- **Positive**: Async/await is now idiomatic on both platforms (Kotlin coroutines, Swift structured concurrency)
- **Positive**: Sensor motion checks are still available to integrators who wire up the capture lifecycle
- **Negative**: Two-phase API (`evaluate()` + `startCaptureWindow/stopCaptureWindow`) is slightly more complex than a single call
- **Negative**: Integrators who only call `evaluate()` will miss `DEVICE_STATIONARY_DURING_CAPTURE` — must be documented prominently
- **Risks**: If the coroutine context is cancelled before `evaluate()` completes, partial results are lost. Document that callers should use a non-cancellable scope for security evaluation.
