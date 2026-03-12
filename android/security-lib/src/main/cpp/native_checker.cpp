#include <jni.h>
#include <cstring>
#include "string_vault.h"

// Stub implementations — real logic added in S-006 onwards

extern "C" {

JNIEXPORT jint JNICALL
Java_io_idnow_sentinel_bridge_AndroidBridge_checkRoot(JNIEnv*, jobject) {
    return 0;
}

JNIEXPORT jint JNICALL
Java_io_idnow_sentinel_bridge_AndroidBridge_checkFrida(JNIEnv*, jobject) {
    return 0;
}

JNIEXPORT jint JNICALL
Java_io_idnow_sentinel_bridge_AndroidBridge_checkDebugger(JNIEnv*, jobject) {
    return 0;
}

JNIEXPORT jint JNICALL
Java_io_idnow_sentinel_bridge_AndroidBridge_checkEmulator(JNIEnv*, jobject) {
    return 0;
}

JNIEXPORT jstring JNICALL
Java_io_idnow_sentinel_bridge_AndroidBridge_checkBootloaderState(JNIEnv* env, jobject) {
    return env->NewStringUTF("green");
}

} // extern "C"
