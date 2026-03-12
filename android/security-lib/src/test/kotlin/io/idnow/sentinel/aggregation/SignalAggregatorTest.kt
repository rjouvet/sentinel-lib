package io.idnow.sentinel.aggregation

import io.idnow.sentinel.SecurityFlag
import io.idnow.sentinel.modules.SecurityModule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class SignalAggregatorTest {

    @Test
    fun `module that throws returns empty flags`() = runTest {
        val throwingModule = object : SecurityModule {
            override val moduleId = "throwing"
            override val isEnabled = true
            override suspend fun check(): Set<SecurityFlag> = throw RuntimeException("boom")
        }
        val aggregator = SignalAggregator(listOf(throwingModule))
        val result = aggregator.aggregate()
        assertTrue(result.isEmpty())
    }

    @Test
    fun `two enabled modules return union of flags`() = runTest {
        val module1 = object : SecurityModule {
            override val moduleId = "m1"
            override val isEnabled = true
            override suspend fun check() = setOf(SecurityFlag.DEVICE_ROOTED)
        }
        val module2 = object : SecurityModule {
            override val moduleId = "m2"
            override val isEnabled = true
            override suspend fun check() = setOf(SecurityFlag.FRIDA_DETECTED)
        }
        val aggregator = SignalAggregator(listOf(module1, module2))
        val result = aggregator.aggregate()
        assertEquals(setOf(SecurityFlag.DEVICE_ROOTED, SecurityFlag.FRIDA_DETECTED), result)
    }

    @Test
    fun `disabled module contributes no flags`() = runTest {
        val disabledModule = object : SecurityModule {
            override val moduleId = "disabled"
            override val isEnabled = false
            override suspend fun check() = setOf(SecurityFlag.DEVICE_ROOTED)
        }
        val aggregator = SignalAggregator(listOf(disabledModule))
        val result = aggregator.aggregate()
        assertTrue(result.isEmpty())
    }
}
