package io.idnow.sentinel.sample.ui.camera

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun CameraScreen(vm: CameraViewModel = viewModel()) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("Camera Evaluation", style = MaterialTheme.typography.titleLarge) }
        item {
            Text(
                "Tap a camera to call evaluateCamera(). No preview is opened — this evaluates camera metadata.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (vm.cameraIds.isEmpty()) {
            item { Text("No cameras found.", style = MaterialTheme.typography.bodyMedium) }
        }

        items(vm.cameraIds, key = { it }) { cameraId ->
            val flags = vm.results[cameraId]
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Text("Camera $cameraId", style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
                        Button(
                            onClick = { vm.evaluate(cameraId) },
                            enabled = vm.evaluating == null
                        ) { Text("Evaluate") }
                    }
                    when {
                        vm.evaluating == cameraId -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        flags != null && flags.isEmpty() -> Text("No flags", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                        flags != null -> flags.forEach { flag ->
                            Text("• ${flag.name}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
}
