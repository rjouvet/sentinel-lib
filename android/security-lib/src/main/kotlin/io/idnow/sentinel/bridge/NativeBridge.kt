package io.idnow.sentinel.bridge

/**
 * Abstraction over JNI native checks.
 * Allows [io.idnow.sentinel.modules.DeviceIntegrityModule] to be tested without
 * a built native library — tests inject a [mockk] of this interface instead.
 */
internal interface NativeBridge {
    fun checkRoot(): Int
    fun checkFrida(): Int
    fun checkDebugger(): Int
    fun checkEmulator(): Int
    fun checkXposed(): Int
    fun checkBootloaderState(): String
}
