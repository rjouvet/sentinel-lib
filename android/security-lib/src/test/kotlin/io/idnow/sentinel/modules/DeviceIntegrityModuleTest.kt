package io.idnow.sentinel.modules

import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityFlag
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class DeviceIntegrityModuleTest {

    private val mockContext = mockk<android.content.Context>(relaxed = true)
    private val mockPackageManager = mockk<android.content.pm.PackageManager>(relaxed = true)
    private val mockContentResolver = mockk<android.content.ContentResolver>(relaxed = true)

    @Before
    fun setUp() {
        mockkObject(io.idnow.sentinel.bridge.AndroidBridge)
        every { mockContext.packageManager } returns mockPackageManager
        every { mockContext.packageName } returns "io.idnow.sentinel.test"
        every { mockContext.contentResolver } returns mockContentResolver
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
        every { io.idnow.sentinel.bridge.AndroidBridge.checkBootloaderState() } returns "green"
        val module = DeviceIntegrityModule(SecurityConfig(), mockContext)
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
        every { io.idnow.sentinel.bridge.AndroidBridge.checkBootloaderState() } returns "green"
        val module = DeviceIntegrityModule(SecurityConfig(), mockContext)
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
        val module = DeviceIntegrityModule(config, mockContext)
        assertFalse(module.isEnabled)
    }

    @Test
    fun `module enabled when any check flag is true`() {
        val config = SecurityConfig(
            enableRootCheck = true,
            enableEmulatorCheck = false,
            enableTamperCheck = false
        )
        val module = DeviceIntegrityModule(config, mockContext)
        assertTrue(module.isEnabled)
    }

    @Test
    fun `emulator detected via native returns DEVICE_EMULATOR`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkRoot() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkEmulator() } returns 1
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkBootloaderState() } returns "green"
        val module = DeviceIntegrityModule(SecurityConfig(enableRootCheck = false, enableEmulatorCheck = true, enableTamperCheck = false), mockContext)
        val flags = module.check()
        assertTrue(SecurityFlag.DEVICE_EMULATOR in flags)
    }

    @Test
    fun `emulator check disabled skips native call`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkBootloaderState() } returns "green"
        val module = DeviceIntegrityModule(SecurityConfig(
            enableRootCheck = false,
            enableEmulatorCheck = false,
            enableTamperCheck = false
        ), mockContext)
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
        every { io.idnow.sentinel.bridge.AndroidBridge.checkBootloaderState() } returns "green"
        val module = DeviceIntegrityModule(SecurityConfig(), mockContext)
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
        every { io.idnow.sentinel.bridge.AndroidBridge.checkBootloaderState() } returns "green"
        val module = DeviceIntegrityModule(SecurityConfig(), mockContext)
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
        every { io.idnow.sentinel.bridge.AndroidBridge.checkBootloaderState() } returns "green"
        val module = DeviceIntegrityModule(SecurityConfig(), mockContext)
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
        every { io.idnow.sentinel.bridge.AndroidBridge.checkBootloaderState() } returns "green"
        val module = DeviceIntegrityModule(SecurityConfig(), mockContext)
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
        every { io.idnow.sentinel.bridge.AndroidBridge.checkBootloaderState() } returns "green"

        val originalClassPath = System.getProperty("java.class.path") ?: ""
        System.setProperty("java.class.path", "/data/app/XposedBridge.jar:$originalClassPath")
        try {
            val module = DeviceIntegrityModule(SecurityConfig(), mockContext)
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
        every { io.idnow.sentinel.bridge.AndroidBridge.checkBootloaderState() } returns "green"
        val module = DeviceIntegrityModule(SecurityConfig(), mockContext)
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
        every { io.idnow.sentinel.bridge.AndroidBridge.checkBootloaderState() } returns "green"
        val module = DeviceIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertFalse(SecurityFlag.DEBUGGER_ATTACHED in flags)
    }

    @Test
    fun `valid signature returns no APP_TAMPERED flag`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkRoot() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkEmulator() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkBootloaderState() } returns "green"

        // SHA-256 of "test_cert_bytes" in base64
        val certBytes = "test_cert_bytes".toByteArray()
        val md = java.security.MessageDigest.getInstance("SHA-256")
        val expectedHash = java.util.Base64.getEncoder().encodeToString(md.digest(certBytes))

        val mockSig = mockk<android.content.pm.Signature>()
        every { mockSig.toByteArray() } returns certBytes

        // API 28+ path
        val mockSigningInfo = mockk<android.content.pm.SigningInfo>()
        every { mockSigningInfo.apkContentsSigners } returns arrayOf(mockSig)
        val mockPkgInfo = mockk<android.content.pm.PackageInfo>()
        every { mockPkgInfo.signingInfo } returns mockSigningInfo
        every { mockPackageManager.getPackageInfo("io.idnow.sentinel.test", android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES) } returns mockPkgInfo

        val config = SecurityConfig(enableTamperCheck = true, expectedSignatureSha256 = expectedHash)
        val module = DeviceIntegrityModule(config, mockContext)
        val flags = module.check()
        assertFalse(SecurityFlag.APP_TAMPERED in flags)
    }

    @Test
    fun `mismatched signature returns APP_TAMPERED flag`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkRoot() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkEmulator() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkBootloaderState() } returns "green"

        val mockSig = mockk<android.content.pm.Signature>()
        every { mockSig.toByteArray() } returns "attacker_cert".toByteArray()

        val mockSigningInfo = mockk<android.content.pm.SigningInfo>()
        every { mockSigningInfo.apkContentsSigners } returns arrayOf(mockSig)
        val mockPkgInfo = mockk<android.content.pm.PackageInfo>()
        every { mockPkgInfo.signingInfo } returns mockSigningInfo
        every { mockPackageManager.getPackageInfo("io.idnow.sentinel.test", android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES) } returns mockPkgInfo

        val config = SecurityConfig(enableTamperCheck = true, expectedSignatureSha256 = "expectedButDifferentHash==")
        val module = DeviceIntegrityModule(config, mockContext)
        val flags = module.check()
        assertTrue(SecurityFlag.APP_TAMPERED in flags)
    }

    @Test
    fun `null expectedSignatureSha256 skips tamper check`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkRoot() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkEmulator() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkBootloaderState() } returns "green"
        val config = SecurityConfig(enableTamperCheck = true, expectedSignatureSha256 = null)
        val module = DeviceIntegrityModule(config, mockContext)
        val flags = module.check()
        assertFalse(SecurityFlag.APP_TAMPERED in flags)
    }

    @Test
    fun `packageManager exception causes APP_TAMPERED flag`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkRoot() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkEmulator() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkBootloaderState() } returns "green"

        every {
            mockPackageManager.getPackageInfo(
                "io.idnow.sentinel.test",
                android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
            )
        } throws android.content.pm.PackageManager.NameNotFoundException("test")

        val config = SecurityConfig(enableTamperCheck = true, expectedSignatureSha256 = "anyExpectedHash==")
        val module = DeviceIntegrityModule(config, mockContext)
        val flags = module.check()
        assertTrue(SecurityFlag.APP_TAMPERED in flags)
    }

    @Test
    fun `USB debugging disabled returns no USB_DEBUGGING_ENABLED flag`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkRoot() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkEmulator() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkBootloaderState() } returns "green"
        val module = DeviceIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertFalse(SecurityFlag.USB_DEBUGGING_ENABLED in flags)
    }

    @Test
    fun `development build not detected on test build returns no DEVELOPMENT_BUILD flag`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkRoot() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkEmulator() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkBootloaderState() } returns "green"
        val module = DeviceIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertFalse(SecurityFlag.DEVELOPMENT_BUILD in flags)
    }

    @Test
    fun `bootloader unlocked returns BOOTLOADER_UNLOCKED flag`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkRoot() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkEmulator() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkBootloaderState() } returns "orange"
        val module = DeviceIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertTrue(SecurityFlag.BOOTLOADER_UNLOCKED in flags)
    }

    @Test
    fun `bootloader green returns no BOOTLOADER_UNLOCKED flag`() = runTest {
        every { io.idnow.sentinel.bridge.AndroidBridge.checkRoot() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkEmulator() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkFrida() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkXposed() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkDebugger() } returns 0
        every { io.idnow.sentinel.bridge.AndroidBridge.checkBootloaderState() } returns "green"
        val module = DeviceIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertFalse(SecurityFlag.BOOTLOADER_UNLOCKED in flags)
    }
}
