package io.idnow.sentinel.sample.ui.report

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import io.idnow.sentinel.RiskLevel
import io.idnow.sentinel.SecurityReport
import io.idnow.sentinel.sample.theme.flagDescription
import io.idnow.sentinel.sample.theme.riskLevelColor

@Composable
fun ReportScreen(report: SecurityReport?) {
    if (report == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
            Text(
                "No evaluation run yet.\nGo to Home and tap Run Evaluation.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Security Report", style = MaterialTheme.typography.titleLarge)
        }

        // Risk level badge
        item {
            val color = riskLevelColor(report.level)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = color.copy(alpha = 0.15f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        "Risk Level: ${report.level.name}",
                        style = MaterialTheme.typography.titleMedium,
                        color = color
                    )
                    Text(
                        "Score: ${report.score} / 100",
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        // Attestation token (if present)
        report.attestationToken?.let { token ->
            item {
                Text("Attestation Token", style = MaterialTheme.typography.titleSmall)
                Text(
                    token.take(40) + if (token.length > 40) "\u2026" else "",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Flags
        item {
            val flagCount = report.flags.size
            Text(
                if (flagCount == 0) "No flags detected" else "$flagCount flag(s) detected",
                style = MaterialTheme.typography.titleSmall
            )
        }

        items(report.flags.toList(), key = { it.name }) { flag ->
            FlagRow(flag.name)
        }
    }
}

@Composable
private fun FlagRow(flagName: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
        )
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(flagName, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
            Text(
                flagDescription(flagName),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
