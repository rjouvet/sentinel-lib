package io.idnow.sentinel.liveness

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.util.Log

/**
 * TFLite-based liveness inference engine.
 * Uses reflection to avoid a hard compile-time dependency on TFLite.
 * If the TFLite runtime is not present on the classpath, returns 0.5f (neutral).
 *
 * Input: 112×112 RGB Bitmap
 * Output: Float score in [0.0, 1.0] — higher = more likely live
 */
internal class LivenessInferenceEngine(
    private val modelPath: String,
    private val assetManager: AssetManager
) {
    private var interpreter: Any? = null

    /**
     * Run inference. Returns 0.5f (neutral) if TFLite is unavailable or on any error.
     */
    fun runInference(bitmap: Bitmap): Float {
        return try {
            val interp = getOrCreateInterpreter() ?: return 0.5f
            val input = bitmapToFloatArray(bitmap)
            val output = Array(1) { FloatArray(1) }
            // Call Interpreter.run(input, output) via reflection
            interp.javaClass.getMethod("run", Any::class.java, Any::class.java)
                .invoke(interp, input, output)
            output[0][0].coerceIn(0f, 1f)
        } catch (e: Exception) {
            Log.d("Sentinel", "TFLite inference failed: ${e.message}")
            0.5f
        }
    }

    fun close() {
        try {
            interpreter?.javaClass?.getMethod("close")?.invoke(interpreter)
        } catch (_: Exception) {}
        interpreter = null
    }

    private fun getOrCreateInterpreter(): Any? {
        if (interpreter != null) return interpreter
        return try {
            val interpreterClass = Class.forName("org.tensorflow.lite.Interpreter")
            val buf = loadModelBuffer()
            interpreter = interpreterClass.getDeclaredConstructor(java.nio.ByteBuffer::class.java)
                .newInstance(buf)
            interpreter
        } catch (e: ClassNotFoundException) {
            Log.d("Sentinel", "TFLite not available: ${e.message}")
            null
        } catch (e: NoClassDefFoundError) {
            Log.d("Sentinel", "TFLite not available: ${e.message}")
            null
        }
    }

    private fun loadModelBuffer(): java.nio.ByteBuffer {
        val inputStream = assetManager.open(modelPath)
        val bytes = inputStream.readBytes()
        inputStream.close()
        val buffer = java.nio.ByteBuffer.allocateDirect(bytes.size)
        buffer.put(bytes)
        buffer.rewind()
        return buffer
    }

    private fun bitmapToFloatArray(bitmap: Bitmap): Array<Array<Array<FloatArray>>> {
        val scaled = if (bitmap.width == 112 && bitmap.height == 112) bitmap
                     else Bitmap.createScaledBitmap(bitmap, 112, 112, true)
        val input = Array(1) { Array(112) { Array(112) { FloatArray(3) } } }
        for (y in 0 until 112) {
            for (x in 0 until 112) {
                val pixel = scaled.getPixel(x, y)
                input[0][y][x][0] = ((pixel shr 16 and 0xFF) / 127.5f) - 1f
                input[0][y][x][1] = ((pixel shr 8 and 0xFF) / 127.5f) - 1f
                input[0][y][x][2] = ((pixel and 0xFF) / 127.5f) - 1f
            }
        }
        return input
    }
}
