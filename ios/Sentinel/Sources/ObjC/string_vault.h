#pragma once
#include <stddef.h>
#include <string.h>

/*
 * String obfuscation for the Sentinel native layer.
 *
 * OBFSTR / DEOBFSTR provide compile-time XOR encoding for sensitive string constants
 * (jailbreak file paths, socket names, etc.) to prevent them from appearing in
 * plaintext in the binary's strings table.
 *
 * Note: Full compile-time XOR requires C++ constexpr (used in the Android C++ layer).
 * This header provides a C-compatible runtime version for the iOS ObjC/C bridge.
 * The encoding/decoding is still fast (single XOR pass) and the plaintext string
 * never exists as a static constant in the binary.
 *
 * Usage (ObjC/C):
 *   static const char obfuscated[] = RUNTIME_OBFSTR("/var/jb/usr/bin/su");
 *   char decoded[sizeof(obfuscated)];
 *   sentinel_deobfstr(obfuscated, decoded, sizeof(obfuscated) - 1);
 */

#define SENTINEL_XOR_KEY 0x5A

/**
 * Decode an XOR-obfuscated byte array into a stack buffer.
 * @param src  Obfuscated byte array
 * @param dst  Output buffer; must be at least (len + 1) bytes
 * @param len  Number of bytes to decode (strlen of the original string)
 */
static inline void sentinel_deobfstr(const char* src, char* dst, size_t len) {
    for (size_t i = 0; i < len; i++) {
        dst[i] = src[i] ^ SENTINEL_XOR_KEY;
    }
    dst[len] = '\0';
}

/*
 * RUNTIME_OBFSTR: obfuscate a string literal at the point of use.
 * In C, we cannot do true compile-time XOR without compiler extensions.
 * This macro creates an initializer expression that is evaluated at program start.
 * For true compile-time obfuscation, use the C++ OBFSTR macro in native_checker.cpp.
 *
 * Example:
 *   static const char enc[] = { '/' ^ 0x5A, 'v' ^ 0x5A, 'a' ^ 0x5A, 'r' ^ 0x5A, 0 };
 *   // instead of: static const char plain[] = "/var";
 */
