package io.idnow.sentinel.modules

import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityFlag
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import io.mockk.mockk

class LivenessModuleTest {

    @Test
    fun `isEnabled false when enableLiveness false`() {
        val module = LivenessModule(SecurityConfig(enableLiveness = false), mockk(relaxed = true))
        assertFalse(module.isEnabled)
    }

    @Test
    fun `isEnabled true when enableLiveness true`() {
        val module = LivenessModule(SecurityConfig(enableLiveness = true), mockk(relaxed = true))
        assertTrue(module.isEnabled)
    }

    @Test
    fun `check returns empty regardless of config — frame must come via evaluateLiveness`() = runTest {
        val module = LivenessModule(SecurityConfig(enableLiveness = true, livenessModelPath = "model.tflite"), mockk(relaxed = true))
        assertTrue(module.check().isEmpty())
    }

    @Test
    fun `check returns empty when livenessModelPath null`() = runTest {
        val module = LivenessModule(SecurityConfig(enableLiveness = true, livenessModelPath = null), mockk(relaxed = true))
        assertTrue(module.check().isEmpty())
    }
}
