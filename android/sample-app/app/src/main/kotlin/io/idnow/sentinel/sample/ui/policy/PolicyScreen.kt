package io.idnow.sentinel.sample.ui.policy

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.idnow.sentinel.RiskLevel
import io.idnow.sentinel.SecurityFlag
import io.idnow.sentinel.SecurityReport

@Composable
fun PolicyScreen(lastReport: SecurityReport?, vm: PolicyViewModel = viewModel()) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Text("Policy", style = MaterialTheme.typography.titleLarge) }

        // Block level picker
        item {
            Text("Block Level", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RiskLevel.entries.forEach { level ->
                    FilterChip(
                        selected = vm.blockLevel == level,
                        onClick = { vm.blockLevel = level },
                        label = { Text(level.name) }
                    )
                }
            }
        }

        // Ignored flags
        item { Text("Ignored Flags", style = MaterialTheme.typography.titleSmall) }

        items(SecurityFlag.entries.toList()) { flag ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(flag.name, Modifier.weight(1f), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                Switch(
                    checked = vm.ignoredFlags[flag] == true,
                    onCheckedChange = { vm.ignoredFlags[flag] = it }
                )
            }
        }

        // Apply button
        item {
            HorizontalDivider()
            if (lastReport == null) {
                Text(
                    "Run an evaluation first (Home tab).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Button(
                    onClick = { vm.applyToReport(lastReport) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Apply to Last Report") }
            }

            vm.isBlocked?.let { blocked ->
                Spacer(Modifier.height(8.dp))
                val (label, color) = if (blocked)
                    "BLOCKED" to MaterialTheme.colorScheme.error
                else
                    "ALLOWED" to MaterialTheme.colorScheme.primary
                Text(label, style = MaterialTheme.typography.titleMedium, color = color)
            }
        }
    }
}
