package io.idnow.sentinel.sample.ui.home

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityEvaluator
import io.idnow.sentinel.SecurityReport
import kotlinx.coroutines.launch

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    // Config toggles mirroring SecurityConfig fields
    var enableRootCheck by mutableStateOf(true)
    var enableEmulatorCheck by mutableStateOf(true)
    var enableTamperCheck by mutableStateOf(true)
    var enableCameraCheck by mutableStateOf(true)
    var enableNetworkCheck by mutableStateOf(true)
    var enableScreenCheck by mutableStateOf(true)
    var enableSensorCheck by mutableStateOf(true)
    var enableAttestation by mutableStateOf(false)
    var enableLiveness by mutableStateOf(false)

    var isLoading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun runEvaluation(onResult: (SecurityReport) -> Unit) {
        viewModelScope.launch {
            isLoading = true
            error = null
            try {
                val config = SecurityConfig(
                    enableRootCheck = enableRootCheck,
                    enableEmulatorCheck = enableEmulatorCheck,
                    enableTamperCheck = enableTamperCheck,
                    enableCameraCheck = enableCameraCheck,
                    enableNetworkCheck = enableNetworkCheck,
                    enableScreenCheck = enableScreenCheck,
                    enableSensorCheck = enableSensorCheck,
                    enableAttestation = enableAttestation,
                    enableLiveness = enableLiveness
                )
                val evaluator = SecurityEvaluator(getApplication(), config)
                val report = evaluator.evaluate()
                onResult(report)
            } catch (e: Exception) {
                error = e.message ?: "Evaluation failed"
            } finally {
                isLoading = false
            }
        }
    }
}
