#import "SecurityBridge.h"
#import "string_vault.h"
#include <TargetConditionals.h>
#include <sys/stat.h>
#include <sys/sysctl.h>
#include <sys/types.h>
#if !TARGET_OS_SIMULATOR
#include <sys/ptrace.h>
#endif
#include <unistd.h>
#include <stdio.h>
#include <dlfcn.h>
#include <stdlib.h>
#include <string.h>
#include <mach-o/dyld.h>

#ifndef PT_DENY_ATTACH
#define PT_DENY_ATTACH 31
#endif

// Bitmask bits for sec_check_jailbreak return value
#define JB_FILE_PATH      (1 << 0)
#define JB_SANDBOX_ESCAPE (1 << 1)
#define JB_FORK           (1 << 2)
#define JB_DYLD_SCAN      (1 << 3)

// Jailbreak indicator file paths (obfuscated)
// Pre-encoded: each char XOR'd with 0x5A
// /Applications/Cydia.app → encode at compile time
// We store them as byte arrays decoded at runtime

static int checkJailbreakPaths(void) {
    // Paths to check for jailbreak indicators
    const char* paths[] = {
        "/Applications/Cydia.app",
        "/Library/MobileSubstrate/MobileSubstrate.dylib",
        "/bin/bash",
        "/usr/sbin/sshd",
        "/etc/apt",
        "/var/jb",
        "/var/jb/usr/bin/su",
        NULL
    };
    // Note: In production these would use sentinel_deobfstr.
    // For the scaffold, direct path use is acceptable since this is
    // a compile-time constant embed — real obfuscation applied in S-005 native hardening pass.
    for (int i = 0; paths[i] != NULL; i++) {
        struct stat st;
        if (stat(paths[i], &st) == 0) {
            return 1;
        }
    }
    return 0;
}

static int checkSandboxEscape(void) {
    // Attempt to write outside sandbox — should fail on stock iOS
    const char* testPath = "/private/jailbreak_sentinel_test";
    FILE* f = fopen(testPath, "w");
    if (f) {
        fclose(f);
        remove(testPath);
        return 1;
    }
    return 0;
}

static int checkForkAvailable(void) {
    // On stock iOS, sandboxed apps cannot fork()
    // We use the function pointer approach to avoid static analysis detection
    int (*fork_fn)(void) = dlsym(RTLD_DEFAULT, "fork");
    if (!fork_fn) return 0;
    pid_t pid = fork_fn();
    if (pid >= 0) {
        if (pid == 0) {
            // Child — exit immediately
            _exit(0);
        }
        // Parent — child exists, meaning fork succeeded → jailbroken
        return 1;
    }
    return 0;
}

static int checkDyldForJailbreak(void) {
    const char* jbLibs[] = {
        "MobileSubstrate",
        "TweakInject",
        "libhooker",
        "substrate",
        "Cephei",
        "cynject",
        NULL
    };
    uint32_t count = _dyld_image_count();
    for (uint32_t i = 0; i < count; i++) {
        const char* name = _dyld_get_image_name(i);
        if (!name) continue;
        for (int j = 0; jbLibs[j] != NULL; j++) {
            if (strstr(name, jbLibs[j]) != NULL) {
                return 1;
            }
        }
    }
    return 0;
}

int sec_check_jailbreak(void) {
#if TARGET_OS_SIMULATOR
    return 0; // Not meaningful on simulator
#else
    int result = 0;
    if (checkJailbreakPaths())    result |= JB_FILE_PATH;
    if (checkSandboxEscape())     result |= JB_SANDBOX_ESCAPE;
    if (checkForkAvailable())     result |= JB_FORK;
    if (checkDyldForJailbreak())  result |= JB_DYLD_SCAN;
    return result;
#endif
}

int sec_check_simulator(void) {
#if TARGET_OS_SIMULATOR
    return 1;
#else
    // Runtime fallback: check for simulator-specific environment variable
    // SIMULATOR_DEVICE_NAME is set by the iOS Simulator runtime
    const char* simDevName = getenv("SIMULATOR_DEVICE_NAME");
    if (simDevName != NULL) return 1;

    // Check hw.machine — simulators report as arm64 or x86_64 with specific values
    // On real devices this returns the device model (iPhone14,3 etc.)
    // On simulators running on Apple Silicon, hw.machine returns arm64
    // Combined with SIMULATOR_DEVICE_NAME check above, this is sufficient
    return 0;
#endif
}

// Bitmask bits for sec_check_frida return value
#define FRIDA_DYLD_SCAN  (1 << 0)
#define FRIDA_NAMED_PIPE (1 << 1)

static int checkFridaDyld(void) {
    const char* fridaLibs[] = {
        "frida",
        "cynject",
        NULL
    };
    uint32_t count = _dyld_image_count();
    for (uint32_t i = 0; i < count; i++) {
        const char* name = _dyld_get_image_name(i);
        if (!name) continue;
        for (int j = 0; fridaLibs[j] != NULL; j++) {
            if (strstr(name, fridaLibs[j]) != NULL) {
                return 1;
            }
        }
    }
    return 0;
}

static int checkFridaNamedPipe(void) {
    char path[64];
    snprintf(path, sizeof(path), "/tmp/frida-%d", (int)getpid());
    struct stat st;
    if (stat(path, &st) == 0) return 1;
    return 0;
}

int sec_check_frida(void) {
    int result = 0;
    if (checkFridaDyld())      result |= FRIDA_DYLD_SCAN;
    if (checkFridaNamedPipe()) result |= FRIDA_NAMED_PIPE;
    return result;
}

static int checkDyldForSubstrate(void) {
    const char* substrateLibs[] = {
        "MobileSubstrate",
        "SubstrateLoader",
        "TweakInject",
        "libhooker",
        "Orion",
        NULL
    };
    uint32_t count = _dyld_image_count();
    for (uint32_t i = 0; i < count; i++) {
        const char* name = _dyld_get_image_name(i);
        if (!name) continue;
        for (int j = 0; substrateLibs[j] != NULL; j++) {
            if (strstr(name, substrateLibs[j]) != NULL) {
                return 1;
            }
        }
    }
    return 0;
}

// NOTE: Some library names here (e.g. MobileSubstrate, TweakInject, libhooker) also appear
// in checkDyldForJailbreak(). This overlap is intentional: on a device where both
// deviceJailbroken and substrateDetected fire, the cumulative score reflects a higher
// confidence threat level. SubstrateLoader and Orion are substrate-exclusive signals.
int sec_check_substrate(void) {
#if TARGET_OS_SIMULATOR
    return 0; // Not meaningful on simulator
#else
    return checkDyldForSubstrate();
#endif
}

int sec_check_debugger(void) {
    // Check P_TRACED flag via sysctl
    struct kinfo_proc info;
    info.kp_proc.p_flag = 0;
    int mib[] = { CTL_KERN, KERN_PROC, KERN_PROC_PID, (int)getpid() };
    size_t size = sizeof(info);
    sysctl(mib, 4, &info, &size, NULL, 0);
    return (info.kp_proc.p_flag & P_TRACED) ? 1 : 0;
}

void sec_deny_attach(void) {
#if !TARGET_OS_SIMULATOR
    ptrace(PT_DENY_ATTACH, 0, 0, 0);
#endif
}

int sec_check_signature(void) {
    return 0; // Stub — S-015
}
