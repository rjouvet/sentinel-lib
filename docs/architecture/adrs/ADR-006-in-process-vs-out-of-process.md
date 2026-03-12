# ADR-006: In-Process Library vs Out-of-Process Integrity Service

## Status
Accepted

## Context
A fundamental question in mobile RASP (Runtime Application Self-Protection) design is whether security checks should run **within the same process** as the protected app or in a **separate process**.

**In-process**: The library runs as code within the app's process. An attacker who controls the process (via Frida, Xposed, or root) may be able to hook library functions and suppress results.

**Out-of-process**: A separate background service or companion app performs checks and communicates results via IPC (Binder on Android, XPC on iOS). The security checks are isolated from the main app process.

This is a known architectural tension in mobile security: in-process is always somewhat hookable by a sufficiently motivated attacker with the right privileges, but out-of-process has significant practical constraints.

## Decision
The library runs **in-process**. An out-of-process architecture is rejected.

The decision is based on:
1. **iOS restriction**: iOS apps cannot run persistent background services with arbitrary code. An IPC-based integrity daemon is not possible on iOS without a system-level entitlement unavailable to third-party apps.
2. **Android background kill**: Android's battery optimization kills background services. A persistent daemon would require `foreground service` with a visible notification — unacceptable for a security library embedded in an identity SDK.
3. **IPC as new attack surface**: Binder IPC can itself be hooked; the out-of-process boundary provides less protection than intuition suggests.
4. **Play Integrity / App Attest are the authoritative out-of-process check**: For the strongest out-of-process integrity signal, Google and Apple's attestation services are the correct answer — not a custom daemon.

In-process resistance is maximized via the native layer (ADR-001), score computation in native code, and multi-signal aggregation (no single hookable point).

## Alternatives Considered

| Option | Pros | Cons |
|--------|------|------|
| **In-process library (chosen)** | Simple; no IPC latency; works on iOS; consistent on both platforms | Hookable by root/jailbreak-level attacker |
| **Android bound service** | Isolated from app process | Killed by battery optimization; Binder is hookable; adds 10–50 ms IPC overhead; incompatible with iOS parity |
| **Companion app** | Strong isolation | Requires user to install second app; terrible UX; not viable for B2B SDK |
| **Remote attestation only (cloud)** | Strongest signal | Network required; latency; not all checks feasible server-side; Play Integrity already covers this |

## Consequences
- **Positive**: Works identically on Android and iOS; no platform-specific IPC layer
- **Positive**: Zero IPC latency; evaluation stays within the 300 ms budget
- **Positive**: No background service; no user-visible notifications; no battery impact
- **Negative**: A root/jailbreak-level attacker can in principle hook any in-process function. This is accepted and mitigated by: native layer (ADR-001), multi-signal scoring (ADR-004), attestation (ADR-005)
- **Risks**: This architecture will always have a bypass ceiling imposed by the OS security model. It is documented as a known limitation: the library is a detection layer, not an impenetrable barrier. Server-side risk decisions (using the `SecurityReport`) are the final line of defence.
