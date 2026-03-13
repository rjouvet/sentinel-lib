package io.idnow.sentinel.sample.ui.liveness

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.idnow.sentinel.liveness.ChallengeResult

@Composable
fun LivenessScreen(vm: LivenessViewModel = viewModel()) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Liveness", style = MaterialTheme.typography.titleLarge)

        // Passive section
        Text("Passive Liveness", style = MaterialTheme.typography.titleMedium)
        Text(
            "Calls evaluateLiveness() with a blank frame. A real integration passes an actual camera frame with a loaded TFLite model.",
            style = MaterialTheme.typography.bodySmall,
            fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = vm::simulatePassiveFrame,
            enabled = !vm.isRunning,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Simulate Frame") }

        vm.passiveFlags?.let { flags ->
            if (flags.isEmpty()) {
                Text("Result: empty (no model path set)", color = MaterialTheme.colorScheme.primary)
            } else {
                flags.forEach { Text("\u2022 ${it.name}", fontFamily = FontFamily.Monospace) }
            }
        }

        HorizontalDivider()

        // Active challenge section
        Text("Active Liveness Challenge", style = MaterialTheme.typography.titleMedium)
        Text(
            "Calls startLivenessChallenge() with a null frame provider \u2192 times out. A real integration provides a live camera stream.",
            style = MaterialTheme.typography.bodySmall,
            fontStyle = FontStyle.Italic,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = vm::startActiveChallenge,
            enabled = !vm.isRunning,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (vm.isRunning) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Text("Start Challenge")
            }
        }

        vm.challengeResult?.let { result ->
            Text("Challenge Result:", style = MaterialTheme.typography.titleSmall)
            val resultText = when (result) {
                is ChallengeResult.Success -> "Success: ${result.challengeType}"
                is ChallengeResult.Failure -> "Failure: ${result.flag}"
                ChallengeResult.Timeout   -> "Timeout (expected with blank frames)"
            }
            Text(resultText, fontFamily = FontFamily.Monospace)
        }
    }
}
