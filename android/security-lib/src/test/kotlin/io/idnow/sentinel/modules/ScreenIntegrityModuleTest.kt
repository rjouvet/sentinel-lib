package io.idnow.sentinel.modules

import android.content.Context
import android.view.accessibility.AccessibilityManager
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityFlag
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenIntegrityModuleTest {

    private val mockContext = mockk<Context>(relaxed = true)
    private val mockAccessibilityManager = mockk<AccessibilityManager>(relaxed = true)

    private fun setupAccessibilityManager(isEnabled: Boolean) {
        every { mockContext.getSystemService(Context.ACCESSIBILITY_SERVICE) } returns mockAccessibilityManager
        every { mockAccessibilityManager.isEnabled } returns isEnabled
    }

    @Test
    fun `accessibility enabled returns ACCESSIBILITY_ACTIVE flag`() = runTest {
        setupAccessibilityManager(isEnabled = true)
        val module = ScreenIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertTrue(SecurityFlag.ACCESSIBILITY_ACTIVE in flags)
    }

    @Test
    fun `accessibility disabled returns no ACCESSIBILITY_ACTIVE flag`() = runTest {
        setupAccessibilityManager(isEnabled = false)
        val module = ScreenIntegrityModule(SecurityConfig(), mockContext)
        val flags = module.check()
        assertFalse(SecurityFlag.ACCESSIBILITY_ACTIVE in flags)
    }

    @Test
    fun `module disabled when enableScreenCheck false`() {
        val config = SecurityConfig(enableScreenCheck = false)
        val module = ScreenIntegrityModule(config, mockContext)
        assertFalse(module.isEnabled)
    }

    @Test
    fun `module enabled when enableScreenCheck true`() {
        val config = SecurityConfig(enableScreenCheck = true)
        val module = ScreenIntegrityModule(config, mockContext)
        assertTrue(module.isEnabled)
    }
}
