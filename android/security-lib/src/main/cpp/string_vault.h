#pragma once
#include <cstddef>
#include <array>

// XOR key for compile-time string obfuscation
constexpr char XOR_KEY = 0x5A;

// Obfuscate a string literal at compile time via XOR
#define OBFSTR(s) ([]() { \
    constexpr size_t len = sizeof(s) - 1; \
    std::array<char, len + 1> arr{}; \
    for (size_t i = 0; i < len; ++i) arr[i] = s[i] ^ XOR_KEY; \
    arr[len] = '\0'; \
    return arr; \
}())

// Decode an obfuscated array back to a stack buffer
// Usage: char buf[N]; DEOBFSTR(obf, buf);
#define DEOBFSTR(arr, buf) do { \
    for (size_t _i = 0; _i < arr.size() - 1; ++_i) buf[_i] = arr[_i] ^ XOR_KEY; \
    buf[arr.size() - 1] = '\0'; \
} while(0)
