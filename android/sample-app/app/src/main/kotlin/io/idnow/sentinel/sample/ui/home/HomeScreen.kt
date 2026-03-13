package io.idnow.sentinel.sample.ui.home

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.idnow.sentinel.SecurityReport

@Composable
fun HomeScreen(
    onReportReady: (SecurityReport) -> Unit,
    vm: HomeViewModel = viewModel()
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Security Config", style = MaterialTheme.typography.titleLarge)
        Text(
            "Toggle which checks to run, then tap Run Evaluation.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(8.dp))

        ConfigToggle("Root / Jailbreak check", vm.enableRootCheck)    { vm.enableRootCheck = it }
        ConfigToggle("Emulator / Simulator check", vm.enableEmulatorCheck) { vm.enableEmulatorCheck = it }
        ConfigToggle("Tamper / Signature check", vm.enableTamperCheck) { vm.enableTamperCheck = it }
        ConfigToggle("Camera integrity check", vm.enableCameraCheck)   { vm.enableCameraCheck = it }
        ConfigToggle("Network integrity check", vm.enableNetworkCheck) { vm.enableNetworkCheck = it }
        ConfigToggle("Screen capture check", vm.enableScreenCheck)     { vm.enableScreenCheck = it }
        ConfigToggle("Sensor integrity check", vm.enableSensorCheck)   { vm.enableSensorCheck = it }
        ConfigToggle("Platform attestation (opt-in)", vm.enableAttestation) { vm.enableAttestation = it }
        ConfigToggle("Liveness (opt-in)", vm.enableLiveness)           { vm.enableLiveness = it }

        Spacer(Modifier.height(16.dp))

        vm.error?.let { msg ->
            Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = { vm.runEvaluation(onResult = onReportReady) },
            enabled = !vm.isLoading,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (vm.isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Text("Run Evaluation")
            }
        }
    }
}

@Composable
private fun ConfigToggle(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}
