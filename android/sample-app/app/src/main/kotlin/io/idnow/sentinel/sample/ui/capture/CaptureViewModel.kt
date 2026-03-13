package io.idnow.sentinel.sample.ui.capture

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityEvaluator
import io.idnow.sentinel.SecurityFlag
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class CaptureViewModel(application: Application) : AndroidViewModel(application) {

    enum class CaptureState { IDLE, CAPTURING }

    var captureState by mutableStateOf(CaptureState.IDLE)
        private set
    var elapsedSeconds by mutableIntStateOf(0)
        private set
    var flags by mutableStateOf<Set<SecurityFlag>?>(null)
        private set

    // Single evaluator for this screen's capture session
    private val evaluator = SecurityEvaluator(getApplication(), SecurityConfig(enableSensorCheck = true))
    private var timerJob: Job? = null

    fun start() {
        flags = null
        elapsedSeconds = 0
        captureState = CaptureState.CAPTURING
        evaluator.startCaptureWindow()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1_000)
                elapsedSeconds++
            }
        }
    }

    fun stop() {
        timerJob?.cancel()
        timerJob = null
        flags = evaluator.stopCaptureWindow()
        captureState = CaptureState.IDLE
    }

    override fun onCleared() {
        if (captureState == CaptureState.CAPTURING) {
            timerJob?.cancel()
            timerJob = null
            evaluator.stopCaptureWindow()
        }
        evaluator.release()
        super.onCleared()
    }
}
