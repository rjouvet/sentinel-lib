package io.idnow.sentinel.modules

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityFlag
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

internal class SensorIntegrityModule(
    private val config: SecurityConfig,
    private val context: Context
) : SecurityModule {

    override val moduleId = "sensor_integrity"

    override val isEnabled: Boolean
        get() = config.enableSensorCheck

    override suspend fun check(): Set<SecurityFlag> {
        val flags = mutableSetOf<SecurityFlag>()
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

        // S-028: Hardware presence check
        val hasGyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null
        val hasAccelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null

        if (!hasGyroscope || !hasAccelerometer) {
            flags.add(SecurityFlag.SENSOR_HARDWARE_MISSING)
        }

        // S-029: Static value detection — only if gyroscope is present
        if (hasGyroscope) {
            val samples = collectGyroscopeSamples(sensorManager, maxSamples = 20, timeoutMs = 2000)
            if (samples.size >= 20 && isStaticVariance(samples)) {
                flags.add(SecurityFlag.SENSOR_STATIC_VALUES)
            }
        }

        return flags
    }

    private suspend fun collectGyroscopeSamples(
        sensorManager: SensorManager,
        maxSamples: Int,
        timeoutMs: Long
    ): List<Float> {
        val gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE) ?: return emptyList()

        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val samples = mutableListOf<Float>()
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(event: SensorEvent) {
                        samples.add(event.values[0]) // X axis
                        if (samples.size >= maxSamples) {
                            sensorManager.unregisterListener(this)
                            if (cont.isActive) cont.resume(samples.toList())
                        }
                    }
                    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
                }
                sensorManager.registerListener(listener, gyroscope, SensorManager.SENSOR_DELAY_FASTEST)
                cont.invokeOnCancellation { sensorManager.unregisterListener(listener) }
            }
        } ?: emptyList()
    }

    /** Returns true if variance of [values] is below the static threshold (1e-9). */
    internal fun isStaticVariance(values: List<Float>): Boolean {
        if (values.size < 2) return false
        val mean = values.average()
        val variance = values.sumOf { (it - mean) * (it - mean) } / values.size
        return variance < 1e-9
    }
}
