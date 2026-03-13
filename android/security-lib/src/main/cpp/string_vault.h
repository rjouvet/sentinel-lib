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

// Root detection paths — XOR-obfuscated at compile time
// These constants are decoded at call-site using DEOBFSTR, never stored as plaintext
static constexpr auto OBF_SU_SYSTEM_BIN    = OBFSTR("/system/bin/su");
static constexpr auto OBF_SU_SYSTEM_XBIN   = OBFSTR("/system/xbin/su");
static constexpr auto OBF_SU_SBIN          = OBFSTR("/sbin/su");
static constexpr auto OBF_SU_BIN           = OBFSTR("/su/bin/su");
static constexpr auto OBF_SU_MAGISK_CORE   = OBFSTR("/magisk/.core/bin/su");
static constexpr auto OBF_SYSTEM_PATH      = OBFSTR("/system");
static constexpr auto OBF_RO_DEBUGGABLE    = OBFSTR("ro.debuggable");
static constexpr auto OBF_MAGISK_SOCKET    = OBFSTR("magisk_service");

// Emulator detection paths
static constexpr auto OBF_QEMU_PIPE    = OBFSTR("/dev/qemu_pipe");
static constexpr auto OBF_GOLDFISH_DIR = OBFSTR("/sys/qemu_trace");
static constexpr auto OBF_QEMU_PROPS   = OBFSTR("/sys/devices/goldfish_battery/capacity");

// Frida detection constants (S-010)
static constexpr auto OBF_FRIDA_PORT_ADDR = OBFSTR("127.0.0.1");
static constexpr auto OBF_FRIDA_MAPS_1    = OBFSTR("frida");
static constexpr auto OBF_FRIDA_MAPS_2    = OBFSTR("gum-js-loop");
static constexpr auto OBF_FRIDA_MAPS_3    = OBFSTR("gmain");
static constexpr auto OBF_PROC_MAPS       = OBFSTR("/proc/self/maps");
static constexpr auto OBF_FRIDA_PIPE      = OBFSTR("/tmp/frida-");

// Xposed/LSPosed indicator strings (S-011)
static constexpr auto OBF_XPOSED_BRIDGE  = OBFSTR("XposedBridge");
static constexpr auto OBF_LSPOSED        = OBFSTR("LSPosed");

// Anti-debug indicator strings (S-013)
static constexpr auto OBF_PROC_STATUS  = OBFSTR("/proc/self/status");
static constexpr auto OBF_TRACER_PID   = OBFSTR("TracerPid:");

// Bootloader state property (S-034)
static constexpr auto OBF_VERIFIED_BOOT_STATE = OBFSTR("ro.boot.verifiedbootstate");
