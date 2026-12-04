package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.MemoryTier
import com.example.ui.LabViewModel
import com.example.ui.signOutOwner
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald

@Composable
fun ResearchAnalyticsScreen(viewModel: LabViewModel) {
    val experiments by viewModel.experiments.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val proposals by viewModel.proposals.collectAsStateWithLifecycle()
    val latencyHistory by viewModel.aiLatencyHistory.collectAsStateWithLifecycle()
    val security by viewModel.securityState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val tierCounts = remember(memories) {
        MemoryTier.entries.map { tier ->
            tier to memories.count { it.tier == tier.name }
        }
    }

    val awarenessScores = remember(experiments) {
        experiments.reversed().map { it.awarenessScore.toFloat() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Research Analytics", style = MaterialTheme.typography.headlineSmall)

        // Summary KPIs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnalyticsKpiCard("Memories", memories.size.toString(), CyberCyan, Modifier.weight(1f))
            AnalyticsKpiCard("Probes", experiments.size.toString(), ElectricAmber, Modifier.weight(1f))
            AnalyticsKpiCard(
                "Sandbox Pass",
                "${proposals.count { it.firewallPassed }}/${proposals.size}",
                NeonEmerald,
                Modifier.weight(1f)
            )
        }

        // Awareness Progression Curve
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Awareness Index Trajectory", style = MaterialTheme.typography.titleMedium, color = ElectricAmber)
                if (awarenessScores.isEmpty()) {
                    Text(
                        "Run Self-Awareness probes to chart awareness calibration over time.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                    ) {
                        val w = size.width
                        val h = size.height
                        val stepX = if (awarenessScores.size <= 1) w else w / (awarenessScores.size - 1).toFloat()
                        val path = Path()
                        awarenessScores.forEachIndexed { idx, score ->
                            val x = idx * stepX
                            val y = h - (score.coerceIn(0f, 1f) * (h - 20f)) - 10f
                            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            drawCircle(color = CyberCyan, radius = 6f, center = Offset(x, y))
                        }
                        if (awarenessScores.size >= 2) {
                            drawPath(
                                path = path,
                                color = ElectricAmber,
                                style = Stroke(width = 4f, cap = StrokeCap.Round)
                            )
                        }
                    }
                }
            }
        }

        // Five-Memory Distribution Bar Chart
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Five-Memory Distribution", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                val maxCount = (tierCounts.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                ) {
                    val barWidth = (size.width / (tierCounts.size * 1.8f)).coerceAtLeast(18f)
                    val gap = (size.width - barWidth * tierCounts.size) / (tierCounts.size + 1)
                    tierCounts.forEachIndexed { idx, (tier, count) ->
                        val ratio = count.toFloat() / maxCount.toFloat()
                        val barH = (size.height - 16f) * ratio
                        val x = gap + idx * (barWidth + gap)
                        val barColor = when (tier) {
                            MemoryTier.REFLECTIVE -> ElectricAmber
                            MemoryTier.PROCEDURAL -> NeonEmerald
                            else -> CyberCyan
                        }
                        drawRect(
                            color = barColor,
                            topLeft = Offset(x, size.height - barH),
                            size = Size(barWidth, barH)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    tierCounts.forEach { (tier, count) ->
                        Text(
                            text = "${tier.name.take(4)}:$count",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Hybrid AI Latency Log
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Hybrid AI Provider Latency", style = MaterialTheme.typography.titleMedium, color = NeonEmerald)
                if (latencyHistory.isEmpty()) {
                    Text(
                        "No cognitive cycles measured yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    latencyHistory.takeLast(6).reversed().forEach { (provider, ms) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(provider, style = MaterialTheme.typography.labelSmall)
                            Text("${ms} ms", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                        }
                    }
                }
            }
        }

        // Owner Account & Sign Out
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Authenticated Owner", style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                    Text(security.policy.ownerDisplayName.ifBlank { "Lab Owner" }, style = MaterialTheme.typography.titleMedium)
                    Text(security.policy.ownerEmail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(
                    onClick = { signOutOwner(credentialManager, scope) },
                    modifier = Modifier.height(48.dp).testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = AlertCrimson)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(id = R.string.sign_out))
                }
            }
        }
    }
}

@Composable
private fun AnalyticsKpiCard(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineSmall, color = accent)
        }
    }
}
