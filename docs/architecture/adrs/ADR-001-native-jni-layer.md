# ADR-001: Native C/C++ Layer for Security-Sensitive Checks

## Status
Accepted

## Context
The library's device integrity checks (root detection, jailbreak detection, Frida detection, anti-debug) need to be resistant to runtime hooking. On Android, Xposed/LSPosed can intercept any Java/Kotlin method call. On iOS, Substrate/libhooker can hook any Objective-C method or Swift function. If all checks are implemented in Kotlin/Swift, a sophisticated attacker can hook them at the framework level and force them to return clean results without touching the actual check logic.

The alternative — implementing all checks in native C/C++ via JNI (Android) and a C layer (iOS) — provides a layer of resistance because:
1. Xposed/Substrate operate at the Java/ObjC layer, not the native `libc` syscall layer
2. Native symbols can be stripped, making the check logic harder to locate and patch
3. String constants (file paths, socket names) can be XOR-obfuscated at compile time

The tradeoff is increased engineering complexity: JNI adds boilerplate, requires two build pipelines, and makes debugging harder.

## Decision
All checks that access the file system (su paths, jailbreak paths), open sockets (Magisk socket, Frida port), read `/proc/self/maps`, or call `ptrace` will be implemented in C/C++ and invoked via JNI on Android and via a C function bridged to Swift on iOS.

Checks that only use structured platform APIs (camera metadata, sensor data, network capabilities) will remain in Kotlin/Swift, as these APIs have no meaningful hook surface that would allow suppression of the check result.

The score computation (weight lookup, level assignment) will also be implemented in native code to prevent a hook that zeroes the final score.

## Alternatives Considered

| Option | Pros | Cons |
|--------|------|------|
| **Kotlin/Swift only** | Simple; one language; easy to debug | Hookable by Xposed/Substrate; string constants visible in bytecode |
| **Native C/C++ for all checks** | Maximum resistance | Major overengineering; camera/sensor APIs not accessible from C |
| **Native C/C++ for sensitive checks only (chosen)** | Good balance of security and maintainability | Adds JNI complexity; requires C build pipeline |
| **Out-of-process service** | Isolates checks from app process | Requires IPC; adds latency; OS may kill background service; not possible for iOS |

## Consequences
- **Positive**: Java/Kotlin-layer hooks (Xposed, LSPosed) cannot intercept file system, socket, and ptrace checks
- **Positive**: String constants in native code are obfuscatable at compile time with zero runtime cost
- **Positive**: Score computation in native layer prevents hook-based score suppression
- **Negative**: JNI boilerplate adds ~500 lines of glue code
- **Negative**: Native crashes (SIGSEGV) produce harder-to-diagnose crash reports than JVM exceptions
- **Negative**: Requires CMake in the Android build pipeline and a C compiler on the iOS build agent
- **Risks**: A sufficiently motivated attacker with kernel access (Zygisk + custom kernel) can bypass even native checks. Play Integrity attestation (ADR-005) is the backstop for this scenario.
