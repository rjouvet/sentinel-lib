package io.idnow.sentinel.bridge

/**
 * JNI bridge to the native sentinel library.
 * Internal only — not part of the public API.
 */
internal object AndroidBridge : NativeBridge {
    external override fun checkRoot(): Int
    external override fun checkFrida(): Int
    external override fun checkDebugger(): Int
    external override fun checkEmulator(): Int
    external override fun checkXposed(): Int
    external override fun checkBootloaderState(): String

    init {
        try {
            System.loadLibrary("sentinel")
        } catch (_: UnsatisfiedLinkError) {
            // Native library not available in JVM unit-test environments.
            // Callers should inject a NativeBridge mock rather than using this object directly.
        }
    }
}
