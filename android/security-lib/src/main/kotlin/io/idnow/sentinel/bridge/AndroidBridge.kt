package io.idnow.sentinel.bridge

/**
 * JNI bridge to the native sentinel library.
 * Internal only — not part of the public API.
 */
internal object AndroidBridge {
    external fun checkRoot(): Int
    external fun checkFrida(): Int
    external fun checkDebugger(): Int
    external fun checkEmulator(): Int
    external fun checkXposed(): Int
    external fun checkBootloaderState(): String

    init {
        System.loadLibrary("sentinel")
    }
}
