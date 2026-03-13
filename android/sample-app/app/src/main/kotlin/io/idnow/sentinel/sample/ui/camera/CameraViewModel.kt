package io.idnow.sentinel.sample.ui.camera

import android.app.Application
import android.hardware.camera2.CameraManager
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityEvaluator
import io.idnow.sentinel.SecurityFlag

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    // List of camera IDs on this device
    val cameraIds: List<String> by lazy {
        val manager = getApplication<Application>()
            .getSystemService(Context.CAMERA_SERVICE) as CameraManager
        manager.cameraIdList.toList()
    }

    // Results per camera ID
    val results = mutableStateMapOf<String, Set<SecurityFlag>>()

    var evaluating by mutableStateOf<String?>(null)
        private set

    fun evaluate(cameraId: String) {
        evaluating = cameraId
        val evaluator = SecurityEvaluator(getApplication(), SecurityConfig(enableCameraCheck = true))
        results[cameraId] = evaluator.evaluateCamera(cameraId)
        evaluating = null
    }
}
