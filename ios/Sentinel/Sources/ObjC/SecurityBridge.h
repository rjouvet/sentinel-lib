#ifndef SecurityBridge_h
#define SecurityBridge_h

// Jailbreak detection
int sec_check_jailbreak(void);
int sec_check_simulator(void);

// Frida / hooking detection
int sec_check_frida(void);

// Anti-debug
int sec_check_debugger(void);

// Signature validation (returns 0 = valid, non-zero = tampered)
int sec_check_signature(void);

#endif /* SecurityBridge_h */
