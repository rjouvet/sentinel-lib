#import "SecurityBridge.h"
#include <TargetConditionals.h>

int sec_check_jailbreak(void) {
    return 0; // Stub — real checks in S-007
}

int sec_check_simulator(void) {
#if TARGET_OS_SIMULATOR
    return 1;
#else
    return 0;
#endif
}

int sec_check_frida(void) {
    return 0; // Stub — real checks in S-010
}

int sec_check_debugger(void) {
    return 0; // Stub — real checks in S-013
}

int sec_check_signature(void) {
    return 0; // Stub — real checks in S-015
}
