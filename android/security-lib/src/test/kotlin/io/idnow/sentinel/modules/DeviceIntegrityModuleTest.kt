package io.idnow.sentinel.modules

import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityFlag
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class DeviceIntegrityModuleTest {

    @Before
    fun setUp() {
        mockkObject(io.idnow.sentinel.bridge.AndroidBridge)
    }

    @After
    fun tearDown() {
        unmockkObject(io.idnow.sentinel.bridge.AndroidBridge)
    }

    @Test
    fun `root bitmask non-zero returns DEVICE_ROOTED flag`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkRoot() } returns 1
        every { io.idnow.sentinel.bridge.AndroidBridge.checkEmulator() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0
        val module = DeviceIntegrityModule(SecurityConfig())
        val flags = module.check()
        assertTrue(SecurityFlag.DEVICE_ROOTED in flags)
    }

    @Test
    fun `root bitmask zero returns no DEVICE_ROOTED flag`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkRoot() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkEmulator() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0
        val module = DeviceIntegrityModule(SecurityConfig())
        val flags = module.check()
        assertFalse(SecurityFlag.DEVICE_ROOTED in flags)
    }

    @Test
    fun `module disabled when enableRootCheck is false`() {
        val config = SecurityConfig(
            enableRootCheck = false,
            enableEmulatorCheck = false,
            enableTamperCheck = false
        )
        val module = DeviceIntegrityModule(config)
        assertFalse(module.isEnabled)
    }

    @Test
    fun `module enabled when any check flag is true`() {
        val config = SecurityConfig(
            enableRootCheck = true,
            enableEmulatorCheck = false,
            enableTamperCheck = false
        )
        val module = DeviceIntegrityModule(config)
        assertTrue(module.isEnabled)
    }

    @Test
    fun `emulator detected via native returns DEVICE_EMULATOR`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkRoot() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkEmulator() } returns 1
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0
        val module = DeviceIntegrityModule(SecurityConfig(enableRootCheck = false, enableEmulatorCheck = true, enableTamperCheck = false))
        val flags = module.check()
        assertTrue(SecurityFlag.DEVICE_EMULATOR in flags)
    }

    @Test
    fun `emulator check disabled skips native call`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0
        val module = DeviceIntegrityModule(SecurityConfig(
            enableRootCheck = false,
            enableEmulatorCheck = false,
            enableTamperCheck = false
        ))
        val flags = module.check()
        assertFalse(SecurityFlag.DEVICE_EMULATOR in flags)
    }

    @Test
    fun `frida detected returns FRIDA_DETECTED flag`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkRoot() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkEmulator() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 1
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0
        val module = DeviceIntegrityModule(SecurityConfig())
        val flags = module.check()
        assertTrue(SecurityFlag.FRIDA_DETECTED in flags)
    }

    @Test
    fun `frida not detected on clean device`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkRoot() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkEmulator() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0
        val module = DeviceIntegrityModule(SecurityConfig())
        val flags = module.check()
        assertFalse(SecurityFlag.FRIDA_DETECTED in flags)
    }

    @Test
    fun `xposed detected via native returns XPOSED_DETECTED flag`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkRoot() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkEmulator() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 1
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0
        val module = DeviceIntegrityModule(SecurityConfig())
        val flags = module.check()
        assertTrue(SecurityFlag.XPOSED_DETECTED in flags)
    }

    @Test
    fun `xposed not detected on clean device`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkRoot() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkEmulator() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0
        val module = DeviceIntegrityModule(SecurityConfig())
        val flags = module.check()
        assertFalse(SecurityFlag.XPOSED_DETECTED in flags)
    }

    @Test
    fun `xposed detected via kotlin classpath check returns XPOSED_DETECTED flag`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkRoot() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkEmulator() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0

        val originalClassPath = System.getProperty("java.class.path") ?: ""
        System.setProperty("java.class.path", "/data/app/XposedBridge.jar:$originalClassPath")
        try {
            val module = DeviceIntegrityModule(SecurityConfig())
            val flags = module.check()
            assertTrue(SecurityFlag.XPOSED_DETECTED in flags)
        } finally {
            System.setProperty("java.class.path", originalClassPath)
        }
    }

    @Test
    fun `debugger attached returns DEBUGGER_ATTACHED flag`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkRoot() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkEmulator() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 1
        val module = DeviceIntegrityModule(SecurityConfig())
        val flags = module.check()
        assertTrue(SecurityFlag.DEBUGGER_ATTACHED in flags)
        assertFalse(SecurityFlag.FRIDA_DETECTED in flags)
        assertFalse(SecurityFlag.XPOSED_DETECTED in flags)
        assertFalse(SecurityFlag.DEVICE_ROOTED in flags)
    }

    @Test
    fun `no debugger returns no DEBUGGER_ATTACHED flag`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkRoot() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkEmulator() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0
        val module = DeviceIntegrityModule(SecurityConfig())
        val flags = module.check()
        assertFalse(SecurityFlag.DEBUGGER_ATTACHED in flags)
    }
}
