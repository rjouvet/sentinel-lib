#include <jni.h>
#include <unistd.h>
#include <fcntl.h>
#include <sys/socket.h>
#include <sys/un.h>
#include <netinet/in.h>
#include <arpa/inet.h>
#include <sys/select.h>
#include <stdio.h>
#include <cstring>
#include <sys/system_properties.h>
#include <sys/ptrace.h>
#include <errno.h>
#include <pthread.h>
#include "string_vault.h"

// Bitmask values for checkRoot() return
#define ROOT_SU_BINARY     (1 << 0)
#define ROOT_MAGISK_SOCKET (1 << 1)
#define ROOT_DEBUGGABLE    (1 << 2)
#define ROOT_SYSTEM_WRITABLE (1 << 3)

// Bitmask values for checkFrida() return
#define FRIDA_TCP_PORT   (1 << 0)
#define FRIDA_MAPS_SCAN  (1 << 1)
#define FRIDA_NAMED_PIPE (1 << 2)

// Bitmask values for checkDebugger() return
#define DEBUGGER_TRACER_PID (1 << 0)
#define DEBUGGER_PTRACE     (1 << 1)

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

static int checkFridaTcpPort() {
    int sock = socket(AF_INET, SOCK_STREAM, 0);
    if (sock < 0) return 0;

    struct sockaddr_in addr{};
    addr.sin_family = AF_INET;
    addr.sin_port = htons(27042); // frida-server default port

    char ipBuf[16];
    DEOBFSTR(OBF_FRIDA_PORT_ADDR, ipBuf);
    addr.sin_addr.s_addr = inet_addr(ipBuf);

    // Set socket non-blocking for connect
    int flags = fcntl(sock, F_GETFL, 0);
    fcntl(sock, F_SETFL, flags | O_NONBLOCK);

    int connected = 0;
    int ret = connect(sock, (struct sockaddr*)&addr, sizeof(addr));
    if (ret == 0) {
        connected = 1;
    } else {
        // Wait for connect to complete or timeout using select
        fd_set wfds;
        FD_ZERO(&wfds);
        FD_SET(sock, &wfds);
        struct timeval timeout;
        timeout.tv_sec = 0;
        timeout.tv_usec = 100000; // 100ms
        int sel = select(sock + 1, NULL, &wfds, NULL, &timeout);
        if (sel > 0) {
            int err = 0;
            socklen_t errlen = sizeof(err);
            getsockopt(sock, SOL_SOCKET, SO_ERROR, &err, &errlen);
            if (err == 0) connected = 1;
        }
    }

    close(sock);
    return connected;
}

static int checkFridaMaps() {
    char mapsPath[32];
    DEOBFSTR(OBF_PROC_MAPS, mapsPath);
    FILE* f = fopen(mapsPath, "r");
    if (!f) return 0;

    char line[256];
    char ind1[16], ind2[16], ind3[16];
    DEOBFSTR(OBF_FRIDA_MAPS_1, ind1);
    DEOBFSTR(OBF_FRIDA_MAPS_2, ind2);
    DEOBFSTR(OBF_FRIDA_MAPS_3, ind3);

    int found = 0;
    while (!found && fgets(line, sizeof(line), f)) {
        if (strstr(line, ind1) || strstr(line, ind2) || strstr(line, ind3)) {
            found = 1;
        }
    }
    fclose(f);
    return found;
}

static int checkXposedMaps() {
    char mapsPath[32];
    DEOBFSTR(OBF_PROC_MAPS, mapsPath);
    FILE* f = fopen(mapsPath, "r");
    if (!f) return 0;

    char line[256];
    char xposedBridge[16];
    char lsposed[16];
    DEOBFSTR(OBF_XPOSED_BRIDGE, xposedBridge);
    DEOBFSTR(OBF_LSPOSED, lsposed);

    int found = 0;
    while (!found && fgets(line, sizeof(line), f)) {
        if (strstr(line, xposedBridge) || strstr(line, lsposed)) {
            found = 1;
        }
    }
    fclose(f);
    return found;
}

static int checkFridaNamedPipe() {
    char pipePrefix[16];
    DEOBFSTR(OBF_FRIDA_PIPE, pipePrefix);
    char pipePath[64];
    snprintf(pipePath, sizeof(pipePath), "%s%d", pipePrefix, (int)getpid());
    return (access(pipePath, F_OK) == 0) ? 1 : 0;
}

static int checkTracerPid() {
    char statusPath[32];
    DEOBFSTR(OBF_PROC_STATUS, statusPath);
    FILE* f = fopen(statusPath, "r");
    if (!f) return 0;

    char line[128];
    char tracerKey[16];
    DEOBFSTR(OBF_TRACER_PID, tracerKey);

    int found = 0;
    while (fgets(line, sizeof(line), f)) {
        if (strstr(line, tracerKey)) {
            // Parse the integer after "TracerPid:\t"
            const char* p = line + strlen(tracerKey);
            while (*p == ' ' || *p == '\t') ++p;
            if (*p != '0' && *p != '\n' && *p != '\0') found = 1;
            break;
        }
    }
    fclose(f);
    return found;
}

static int g_ptrace_result = 0;
static pthread_once_t g_ptrace_once = PTHREAD_ONCE_INIT;

static void runPtraceCheck() {
    // PTRACE_TRACEME returns -1 with EPERM if a tracer is already attached.
    // It sets PT_TRACED on success, so it can only be called once per process.
    if (ptrace(PTRACE_TRACEME, 0, 0, 0) == -1) {
        g_ptrace_result = (errno == EPERM) ? 1 : 0;
    }
    // On success: no debugger at call time. Result stays 0.
    // NOTE: PT_TRACED is now set; the TracerPid check handles detection of
    // debuggers that attach after this point.
}

static int checkPtrace() {
    pthread_once(&g_ptrace_once, runPtraceCheck);
    return g_ptrace_result;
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
    jint result = 0;
    if (checkFridaTcpPort())   result |= FRIDA_TCP_PORT;
    if (checkFridaMaps())      result |= FRIDA_MAPS_SCAN;
    if (checkFridaNamedPipe()) result |= FRIDA_NAMED_PIPE;
    return result;
}

JNIEXPORT jint JNICALL
Java_io_idnow_sentinel_bridge_AndroidBridge_checkDebugger(JNIEnv*, jobject) {
    jint result = 0;
    if (checkTracerPid()) result |= DEBUGGER_TRACER_PID;
    if (checkPtrace())    result |= DEBUGGER_PTRACE;
    return result;
}

JNIEXPORT jint JNICALL
Java_io_idnow_sentinel_bridge_AndroidBridge_checkEmulator(JNIEnv*, jobject) {
    return checkQemuFiles() ? 1 : 0;
}

JNIEXPORT jint JNICALL
Java_io_idnow_sentinel_bridge_AndroidBridge_checkXposed(JNIEnv*, jobject) {
    return checkXposedMaps() ? 1 : 0;
}

JNIEXPORT jstring JNICALL
Java_io_idnow_sentinel_bridge_AndroidBridge_checkBootloaderState(JNIEnv* env, jobject) {
    char buf[PROP_VALUE_MAX];
    char propName[64];
    DEOBFSTR(OBF_VERIFIED_BOOT_STATE, propName);
    if (__system_property_get(propName, buf) > 0) {
        return env->NewStringUTF(buf);
    }
    return env->NewStringUTF("unknown");
}

} // extern "C"
