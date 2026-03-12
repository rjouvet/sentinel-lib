#pragma once
#include <stddef.h>

// XOR key for compile-time string obfuscation
#define XOR_KEY 0x5A

// NOTE: A full compile-time XOR macro requires C++ constexpr.
// For the C/ObjC layer, we use a simpler runtime helper instead.
// Real obfuscation applied in S-005.
static inline void deobfstr(const char* obf, char* buf, size_t len) {
    for (size_t i = 0; i < len; ++i) buf[i] = obf[i] ^ XOR_KEY;
    buf[len] = '\0';
}
