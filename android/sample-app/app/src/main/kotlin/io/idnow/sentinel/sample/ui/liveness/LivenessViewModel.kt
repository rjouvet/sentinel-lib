package io.idnow.sentinel.sample.ui.liveness

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.idnow.sentinel.SecurityConfig
import io.idnow.sentinel.SecurityEvaluator
import io.idnow.sentinel.SecurityFlag
import io.idnow.sentinel.liveness.ChallengeResult
import kotlinx.coroutines.launch

class LivenessViewModel(application: Application) : AndroidViewModel(application) {

    var passiveFlags by mutableStateOf<Set<SecurityFlag>?>(null)
        private set
    var challengeResult by mutableStateOf<ChallengeResult?>(null)
        private set
    var isRunning by mutableStateOf(false)
        private set

    private val evaluator = SecurityEvaluator(
        getApplication(),
        SecurityConfig(enableLiveness = true)
    )

    /**
     * Calls evaluateLiveness() with a blank 1x1 Bitmap.
     * With no model path set, the library returns empty (liveness disabled for scoring).
     * On a real integration, pass an actual camera frame here.
     */
    fun simulatePassiveFrame() {
        viewModelScope.launch {
            isRunning = true
            val blankBitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
            passiveFlags = evaluator.evaluateLiveness(blankBitmap)
            isRunning = false
        }
    }

    /**
     * Calls startLivenessChallenge() with a null-frame provider.
     * The challenge will time out because no real frames are provided.
     * On a real integration, connect a live camera frame source.
     */
    fun startActiveChallenge() {
        viewModelScope.launch {
            isRunning = true
            // null frameProvider → challenge times out (no face detected → Timeout result)
            challengeResult = evaluator.startLivenessChallenge(frameProvider = { null })
            isRunning = false
        }
    }

    override fun onCleared() {
        super.onCleared()
        evaluator.release()
    }
}
