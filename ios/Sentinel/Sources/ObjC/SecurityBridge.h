#ifndef SecurityBridge_h
#define SecurityBridge_h

// Jailbreak detection
int sec_check_jailbreak(void);
int sec_check_simulator(void);

// Frida / hooking detection
int sec_check_frida(void);

// Anti-debug
int sec_check_debugger(void);
// Call once at library init — prevents debugger attachment after this point
void sec_deny_attach(void);

// Signature validation (returns 0 = valid, non-zero = tampered)
int sec_check_signature(void);

// Substrate/libhooker/TweakInject detection (separate signal from jailbreak)
int sec_check_substrate(void);

#endif /* SecurityBridge_h */
