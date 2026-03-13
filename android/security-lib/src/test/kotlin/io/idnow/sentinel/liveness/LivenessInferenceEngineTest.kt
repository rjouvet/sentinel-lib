package io.idnow.sentinel.liveness

import android.content.res.AssetManager
import android.graphics.Bitmap
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test

class LivenessInferenceEngineTest {

    @Test
    fun `returns 0_5f when TFLite not on classpath`() {
        // TFLite is not on the test classpath → getOrCreateInterpreter() returns null → 0.5f returned
        // before bitmapToFloatArray() is ever called, so a relaxed Bitmap mock is sufficient.
        val mockAssets = mockk<AssetManager>(relaxed = true)
        val engine = LivenessInferenceEngine("nonexistent_model.tflite", mockAssets)
        val bitmap = mockk<Bitmap>(relaxed = true)
        val result = engine.runInference(bitmap)
        // TFLite is not on the test classpath → neutral score returned, no crash
        assertEquals(0.5f, result, 0.001f)
    }
}
