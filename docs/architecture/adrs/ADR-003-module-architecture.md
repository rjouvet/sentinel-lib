# ADR-003: Module-Per-Threat Architecture vs Monolithic Checker

## Status
Accepted

## Context
The library must perform ~40 distinct checks across 10 threat categories. Two structural approaches were considered:

**Option A — Monolithic**: One large class (`SecurityChecker`) with all checks as private methods, invoked sequentially or in parallel.

**Option B — Module-per-threat**: Each threat category is a separate class implementing a `SecurityModule` interface. The `SignalAggregator` discovers and runs them.

The choice affects testability, extensibility, performance isolation, and the ability to disable specific checks without recompiling.

## Decision
Adopt the **module-per-threat architecture** (Option B). Each of the following threat categories is a separate `SecurityModule` implementation:

- `DeviceIntegrityModule`
- `CameraIntegrityModule`
- `NetworkIntegrityModule`
- `ScreenIntegrityModule`
- `SensorIntegrityModule`
- `PlatformAttestationModule`
- `LivenessModule` (Phase 4, opt-in)

The `SignalAggregator` holds a list of `SecurityModule` instances filtered by `SecurityConfig` flags. It runs all modules in parallel and collects results.

## Alternatives Considered

| Option | Pros | Cons |
|--------|------|------|
| **Monolithic checker** | Simple to understand; one file | Hard to unit-test individual checks; disabling a check requires conditional branches scattered throughout; harder to extend |
| **Module-per-threat (chosen)** | Each module independently testable; new modules added without touching aggregator; clear ownership per module | Slightly more boilerplate; requires module interface definition |
| **Plugin/SPI pattern** | Dynamic loading; third-party modules | Over-engineered; dynamic loading is a security risk (malicious plugin injection); not needed for the scope |

## Consequences
- **Positive**: Each module is independently unit-testable with no dependencies on other modules
- **Positive**: Adding a new detection (e.g., clone/parallel-space detection) requires only adding a new `SecurityModule` class and registering it — no changes to existing code
- **Positive**: A module that crashes is isolated; the `SignalAggregator` catches exceptions per-module (see ADR cross-reference: error handling in architecture doc Section 10.1)
- **Positive**: `SecurityConfig` disable flags map cleanly to module instantiation — a disabled module is simply not added to the aggregator's list
- **Negative**: Adds ~7 interface implementations and a `SignalAggregator` coordinator class (~300 lines total)
- **Risks**: If module state leaks between `evaluate()` calls, results could be contaminated. Mitigate by making module instances stateless (created fresh per-evaluation) or explicitly resetting state at the start of each call.
