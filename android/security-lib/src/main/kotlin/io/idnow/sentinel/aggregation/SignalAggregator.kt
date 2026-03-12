package io.idnow.sentinel.aggregation

import android.util.Log
import io.idnow.sentinel.BuildConfig
import io.idnow.sentinel.SecurityFlag
import io.idnow.sentinel.modules.SecurityModule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeout

internal class SignalAggregator(private val modules: List<SecurityModule>) {

    suspend fun aggregate(): Set<SecurityFlag> = coroutineScope {
        modules
            .filter { it.isEnabled }
            .map { module ->
                async {
                    runModule(module)
                }
            }
            .flatMap { it.await() }
            .toSet()
    }

    private suspend fun runModule(module: SecurityModule): Set<SecurityFlag> {
        return try {
            withTimeout(MODULE_TIMEOUT_MS) {
                module.check()
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (BuildConfig.DEBUG) {
                Log.e(TAG, "Module ${module.moduleId} failed: ${e.message}", e)
            }
            emptySet()
        }
    }

    companion object {
        private const val TAG = "Sentinel/SignalAggregator"
        private const val MODULE_TIMEOUT_MS = 150L
    }
}
