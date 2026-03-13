package io.idnow.sentinel.sample.ui.capture

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun CaptureScreen(vm: CaptureViewModel = viewModel()) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Capture Window", style = MaterialTheme.typography.titleLarge)
        Text(
            "startCaptureWindow() / stopCaptureWindow() demonstrate sensor-motion analysis during a face capture session.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(16.dp))

        when (vm.captureState) {
            CaptureViewModel.CaptureState.IDLE -> {
                Button(onClick = vm::start, modifier = Modifier.fillMaxWidth()) {
                    Text("Start Capture Window")
                }
            }
            CaptureViewModel.CaptureState.CAPTURING -> {
                Text("Capturing\u2026", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Text("${vm.elapsedSeconds}s elapsed", style = MaterialTheme.typography.bodyLarge, fontFamily = FontFamily.Monospace)
                Text(
                    "Move the device to generate sensor data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = vm::stop, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                    Text("Stop Capture Window")
                }
            }
        }

        // Results
        vm.flags?.let { flags ->
            HorizontalDivider()
            Text("Result:", style = MaterialTheme.typography.titleSmall)
            if (flags.isEmpty()) {
                Text("No flags detected", color = MaterialTheme.colorScheme.primary)
            } else {
                flags.forEach { Text("\u2022 ${it.name}", fontFamily = FontFamily.Monospace) }
            }
        }
    }
}
