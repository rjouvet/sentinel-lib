package io.idnow.sentinel

import android.content.Context
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import io.idnow.sentinel.aggregation.PolicyEvaluator
import io.idnow.sentinel.aggregation.SignalAggregator
import io.idnow.sentinel.modules.CameraIntegrityModule
import io.idnow.sentinel.modules.DeviceIntegrityModule
import io.idnow.sentinel.modules.NetworkIntegrityModule
import io.idnow.sentinel.modules.PlatformAttestationModule
import io.idnow.sentinel.modules.ScreenIntegrityModule
import io.idnow.sentinel.modules.SecurityModule
import io.idnow.sentinel.modules.LivenessModule
import io.idnow.sentinel.modules.SensorIntegrityModule
import java.util.concurrent.CopyOnWriteArrayList

class SecurityEvaluator(
    context: Context,
    private val config: SecurityConfig = SecurityConfig(),
    private val policy: SecurityPolicy = SecurityPolicy()
) : SecurityEvaluatorContract {

    private val context: Context = context.applicationContext

    // --- S-030: Capture window state machine ---

    private val sensorManager: SensorManager by lazy {
        this.context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }

    private enum class CaptureState { IDLE, CAPTURING }

    private val captureStateRef = java.util.concurrent.atomic.AtomicReference(CaptureState.IDLE)
    internal val captureSamples = CopyOnWriteArrayList<Triple<Float, Float, Float>>()
    @Volatile private var captureListener: SensorEventListener? = null
    private val captureHandler: Handler by lazy { Handler(Looper.getMainLooper()) }
    private val autoStopRunnable: Runnable by lazy { Runnable { stopCapture() } }

    // --- S-031: Face centroid buffer for video injection correlation ---
    internal val faceCentroids = CopyOnWriteArrayList<Pair<Float, Float>>()

    private val faceDetectorOptions by lazy {
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setMinFaceSize(0.1f)
            .build()
    }

    // Nullable var instead of lazy val so release() can close and null it out.
    // Accessed only from the thread that calls submitFrame() and release() — same-thread
    // requirement per the contract — so no additional synchronization is needed.
    private var faceDetector: com.google.mlkit.vision.face.FaceDetector? = null

    private fun getOrCreateFaceDetector(): com.google.mlkit.vision.face.FaceDetector {
        return faceDetector ?: FaceDetection.getClient(faceDetectorOptions).also { faceDetector = it }
    }

    private fun stopCapture() {
        if (!captureStateRef.compareAndSet(CaptureState.CAPTURING, CaptureState.IDLE)) return
        captureListener?.let { sensorManager.unregisterListener(it) }
        captureListener = null
        captureHandler.removeCallbacks(autoStopRunnable)
    }

    override suspend fun evaluate(): SecurityReport {
        val attestationModule = if (config.enableAttestation) {
            PlatformAttestationModule(config, context)
        } else {
            null
        }
        val modules: List<SecurityModule> = buildModuleList(attestationModule)
        val aggregator = SignalAggregator(modules)
        val rawFlags = aggregator.aggregate()
        val token = attestationModule?.lastToken
        return PolicyEvaluator.evaluate(rawFlags, policy, attestationToken = token)
    }

    override fun evaluateCamera(cameraId: String): Set<SecurityFlag> {
        return CameraIntegrityModule(config, context).evaluateSingle(cameraId)
    }

    override fun startCaptureWindow() {
        captureHandler.removeCallbacks(autoStopRunnable)
        captureSamples.clear()
        faceCentroids.clear()
        captureStateRef.set(CaptureState.CAPTURING)
        val gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        if (gyroscope != null) {
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    if (captureStateRef.get() == CaptureState.CAPTURING) {
                        captureSamples.add(Triple(event.values[0], event.values[1], event.values[2]))
                    }
                }
                override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
            }
            captureListener = listener
            val registered = sensorManager.registerListener(listener, gyroscope, SensorManager.SENSOR_DELAY_FASTEST)
            if (!registered && BuildConfig.DEBUG) {
                throw IllegalStateException("Failed to register gyroscope listener")
            }
        }
        captureHandler.postDelayed(autoStopRunnable, 30_000L)
    }

    override fun submitFrame(bitmap: Bitmap) {
        if (captureStateRef.get() != CaptureState.CAPTURING) return
        // Rotation is 0 — callers are expected to supply an upright (pre-rotated) bitmap.
        // If the camera delivers landscape frames, rotate before calling submitFrame().
        val image = InputImage.fromBitmap(bitmap, 0)
        getOrCreateFaceDetector().process(image)
            .addOnSuccessListener { faces ->
                if (captureStateRef.get() == CaptureState.CAPTURING && faces.isNotEmpty()) {
                    val face = faces.first()
                    val cx = face.boundingBox.centerX().toFloat() / bitmap.width
                    val cy = face.boundingBox.centerY().toFloat() / bitmap.height
                    faceCentroids.add(Pair(cx, cy))
                }
            }
        // Failures silently ignored — face not detected or MLKit unavailable
    }

    override fun release() {
        faceDetector?.close()
        faceDetector = null
    }

    override fun stopCaptureWindow(): Set<SecurityFlag> {
        if (BuildConfig.DEBUG) {
            check(captureStateRef.get() == CaptureState.CAPTURING) {
                "stopCaptureWindow() called without prior startCaptureWindow()"
            }
        }
        stopCapture()
        val samples = captureSamples.toList()
        val centroids = faceCentroids.toList()
        return evaluateCaptureBuffer(samples, centroids)
    }

    /**
     * Evaluates the variance of a capture buffer to detect a stationary device,
     * and correlates face centroid variance to detect video injection.
     * Exposed as internal for direct testing without sensor hardware or MLKit.
     */
    internal fun evaluateCaptureBuffer(
        gyroSamples: List<Triple<Float, Float, Float>>,
        faceCentroids: List<Pair<Float, Float>> = emptyList()
    ): Set<SecurityFlag> {
        val flags = mutableSetOf<SecurityFlag>()

        // S-030: stationary device detection
        if (gyroSamples.size >= 30) {
            val xVar = variance(gyroSamples.map { it.first })
            val yVar = variance(gyroSamples.map { it.second })
            val zVar = variance(gyroSamples.map { it.third })
            if (xVar + yVar + zVar < 1e-8) {
                flags.add(SecurityFlag.DEVICE_STATIONARY_DURING_CAPTURE)
            }
        }

        // S-031: video injection correlation
        // Condition: face centroid variance HIGH (face moving in frame) AND sensor variance near-zero
        if (faceCentroids.size >= 10 && gyroSamples.size >= 30) {
            val cxVar = variance(faceCentroids.map { it.first })
            val cyVar = variance(faceCentroids.map { it.second })
            val faceVariance = cxVar + cyVar

            val xVar = variance(gyroSamples.map { it.first })
            val yVar = variance(gyroSamples.map { it.second })
            val zVar = variance(gyroSamples.map { it.third })
            val sensorVariance = xVar + yVar + zVar

            // Moving face (high centroid variance) on stationary device (near-zero gyro variance)
            if (faceVariance > 1e-3 && sensorVariance < 1e-8) {
                flags.add(SecurityFlag.VIDEO_INJECTION_SUSPECTED)
            }
        }

        return flags
    }

    private fun variance(values: List<Float>): Double {
        if (values.size < 2) return Double.MAX_VALUE
        val mean = values.average()
        return values.sumOf { (it - mean) * (it - mean) } / values.size
    }

    /**
     * Builds the list of enabled security modules for this evaluation.
     * Each module implementation checks [SecurityConfig] via its [SecurityModule.isEnabled] property.
     * Modules are added story by story (S-006 onwards).
     */
    private fun buildModuleList(attestationModule: PlatformAttestationModule? = null): List<SecurityModule> {
        return listOfNotNull(
            DeviceIntegrityModule(config, context),
            CameraIntegrityModule(config, context),
            ScreenIntegrityModule(config, context),
            NetworkIntegrityModule(config, context),
            SensorIntegrityModule(config, context),
            attestationModule,
            if (config.enableLiveness) LivenessModule(config, context) else null
        )
    }

    /**
     * Run an active liveness challenge.
     * Phase 4 addition — requires enableLiveness = true.
     * @param frameProvider called repeatedly to get frames
     * @return ChallengeResult (Success/Failure/Timeout)
     */
    override suspend fun startLivenessChallenge(
        frameProvider: suspend () -> android.graphics.Bitmap?
    ): io.idnow.sentinel.liveness.ChallengeResult {
        if (!config.enableLiveness) return io.idnow.sentinel.liveness.ChallengeResult.Timeout
        return io.idnow.sentinel.liveness.LivenessChallenge().execute(frameProvider)
    }

    /**
     * Evaluate liveness for a single frame.
     * Crops the largest face, runs TFLite inference, and returns flags.
     * Returns [SecurityFlag.LIVENESS_CHECK_FAILED] if score < 0.5 or no face detected.
     * Returns empty set if [SecurityConfig.enableLiveness] is false or [SecurityConfig.livenessModelPath] is null.
     */
    override suspend fun evaluateLiveness(bitmap: android.graphics.Bitmap): Set<SecurityFlag> {
        if (!config.enableLiveness || config.livenessModelPath == null) return emptySet()
        val preprocessor = io.idnow.sentinel.liveness.FaceCropPreprocessor()
        val cropped = preprocessor.detectAndCrop(bitmap) ?: return setOf(SecurityFlag.LIVENESS_CHECK_FAILED)
        val engine = io.idnow.sentinel.liveness.LivenessInferenceEngine(config.livenessModelPath, context.assets)
        return try {
            val score = engine.runInference(cropped)
            if (score < 0.5f) setOf(SecurityFlag.LIVENESS_CHECK_FAILED) else emptySet()
        } finally {
            engine.close()
        }
    }
}
