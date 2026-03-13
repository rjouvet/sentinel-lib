#include <jni.h>
#include <unistd.h>
#include <fcntl.h>
#include <sys/socket.h>
#include <sys/un.h>
#include <cstring>
#include <sys/system_properties.h>
#include "string_vault.h"

// Bitmask values for checkRoot() return
#define ROOT_SU_BINARY     (1 << 0)
#define ROOT_MAGISK_SOCKET (1 << 1)
#define ROOT_DEBUGGABLE    (1 << 2)
#define ROOT_SYSTEM_WRITABLE (1 << 3)

static bool checkSuBinary() {
    // Decode and check each su path
    char buf[64];

    DEOBFSTR(OBF_SU_SYSTEM_BIN, buf);
    if (access(buf, F_OK) == 0) return true;

    DEOBFSTR(OBF_SU_SYSTEM_XBIN, buf);
    if (access(buf, F_OK) == 0) return true;

    DEOBFSTR(OBF_SU_SBIN, buf);
    if (access(buf, F_OK) == 0) return true;

    DEOBFSTR(OBF_SU_BIN, buf);
    if (access(buf, F_OK) == 0) return true;

    DEOBFSTR(OBF_SU_MAGISK_CORE, buf);
    if (access(buf, F_OK) == 0) return true;

    return false;
}

static bool checkMagiskSocket() {
    int sock = socket(AF_UNIX, SOCK_STREAM, 0);
    if (sock < 0) return false;

    struct sockaddr_un addr{};
    addr.sun_family = AF_UNIX;
    // Abstract socket: first byte is '\0', then the name
    char name[32];
    DEOBFSTR(OBF_MAGISK_SOCKET, name);
    addr.sun_path[0] = '\0';
    strncpy(addr.sun_path + 1, name, sizeof(addr.sun_path) - 2);
    socklen_t len = offsetof(struct sockaddr_un, sun_path) + 1 + strlen(name);

    // Non-blocking connect — we only care if the socket exists
    bool found = (connect(sock, (struct sockaddr*)&addr, len) == 0);
    close(sock);
    return found;
}

static bool checkDebuggable() {
    char buf[PROP_VALUE_MAX];
    char propName[32];
    DEOBFSTR(OBF_RO_DEBUGGABLE, propName);
    if (__system_property_get(propName, buf) > 0) {
        return buf[0] == '1';
    }
    return false;
}

static bool checkSystemWritable() {
    char buf[32];
    DEOBFSTR(OBF_SYSTEM_PATH, buf);
    return access(buf, W_OK) == 0;
}

static bool checkQemuFiles() {
    char buf[64];
    DEOBFSTR(OBF_QEMU_PIPE, buf);
    if (access(buf, F_OK) == 0) return true;
    DEOBFSTR(OBF_GOLDFISH_DIR, buf);
    if (access(buf, F_OK) == 0) return true;
    DEOBFSTR(OBF_QEMU_PROPS, buf);
    if (access(buf, F_OK) == 0) return true;
    return false;
}

extern "C" {

JNIEXPORT jint JNICALL
Java_io_idnow_sentinel_bridge_AndroidBridge_checkRoot(JNIEnv*, jobject) {
    jint result = 0;
    if (checkSuBinary())       result |= ROOT_SU_BINARY;
    if (checkMagiskSocket())   result |= ROOT_MAGISK_SOCKET;
    if (checkDebuggable())     result |= ROOT_DEBUGGABLE;
    if (checkSystemWritable()) result |= ROOT_SYSTEM_WRITABLE;
    return result;
}

JNIEXPORT jint JNICALL
Java_io_idnow_sentinel_bridge_AndroidBridge_checkFrida(JNIEnv*, jobject) {
    return 0; // Stub — S-010
}

JNIEXPORT jint JNICALL
Java_io_idnow_sentinel_bridge_AndroidBridge_checkDebugger(JNIEnv*, jobject) {
    return 0; // Stub — S-013
}

JNIEXPORT jint JNICALL
Java_io_idnow_sentinel_bridge_AndroidBridge_checkEmulator(JNIEnv*, jobject) {
    return checkQemuFiles() ? 1 : 0;
}

JNIEXPORT jstring JNICALL
Java_io_idnow_sentinel_bridge_AndroidBridge_checkBootloaderState(JNIEnv* env, jobject) {
    return env->NewStringUTF("green"); // Stub — S-034
}

} // extern "C"
