package com.example.ui.screens

import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentContainerView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.AiExecutionMode
import com.example.simulation.LabGlSurfaceView
import com.example.simulation.WeatherType
import com.example.simulation.World2DMapCanvas
import com.example.simulation.WorldEventType
import com.example.ui.LabViewModel
import com.example.ui.ViewportRendererMode
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.ElectricAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianVoid
import org.godotengine.godot.GodotFragment

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SimLabViewportScreen(viewModel: LabViewModel) {
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val beacons by viewModel.beacons.collectAsStateWithLifecycle()
    val objects by viewModel.interactiveObjects.collectAsStateWithLifecycle()
    val config by viewModel.primaryConfig.collectAsStateWithLifecycle()
    val security by viewModel.securityState.collectAsStateWithLifecycle()
    val aiMode by viewModel.aiMode.collectAsStateWithLifecycle()
    val rendererMode by viewModel.rendererMode.collectAsStateWithLifecycle()
    val lastDecision by viewModel.lastDecision.collectAsStateWithLifecycle()
    val agentProfiles by viewModel.agentProfiles.collectAsStateWithLifecycle()
    val activePath by viewModel.activePath.collectAsStateWithLifecycle()
    val agentPaths by viewModel.agentPaths.collectAsStateWithLifecycle()
    val worldSnapshots by viewModel.worldSnapshots.collectAsStateWithLifecycle()
    val generatedAssets by viewModel.generatedAssets.collectAsStateWithLifecycle()
    val settlements by viewModel.settlements.collectAsStateWithLifecycle()

    var stimulusInput by remember { mutableStateOf("") }
    var glViewRef by remember { mutableStateOf<LabGlSurfaceView?>(null) }
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Renderer Mode Selector (2D City Map vs GLES 3D vs Godot 4 Native)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                ViewportRendererMode.entries.forEach { mode ->
                    FilterChip(
                        selected = rendererMode == mode,
                        onClick = { viewModel.setRendererMode(mode) },
                        label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = {
                            Icon(Icons.Default.ViewInAr, contentDescription = null, modifier = Modifier.size(14.dp))
                        },
                        modifier = Modifier.testTag("renderer_chip_${mode.name.lowercase()}")
                    )
                }
            }
            Text(
                text = "v${telemetry.activeConfigVersion} · ${telemetry.experimentMode.code}",
                style = MaterialTheme.typography.labelSmall,
                color = CyberCyan
            )
        }

        // Simulation Viewport (2D Tactical City Map / GLES 3D / Godot 4 3D)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(270.dp)
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                .background(ObsidianVoid)
        ) {
            when (rendererMode) {
                ViewportRendererMode.CITY_2D -> {
                    World2DMapCanvas(
                        telemetry = telemetry,
                        config = config,
                        buildings = viewModel.labEngine.cityBuildings,
                        roads = viewModel.labEngine.cityRoads,
                        trees = viewModel.labEngine.cityTrees,
                        pillars = viewModel.labEngine.pillarPositions,
                        beacons = beacons,
                        objects = objects,
                        isHalted = !security.policy.canRunSimulation,
                        zones = viewModel.labEngine.worldZones,
                        secondaryAgents = agentProfiles,
                        activePath = activePath,
                        agentPaths = agentPaths,
                        generatedAssets = generatedAssets,
                        settlements = settlements,
                    )
                }
                ViewportRendererMode.GLES_3D -> {
                    AndroidView(
                        factory = { ctx ->
                            LabGlSurfaceView(ctx).apply {
                                bindProviders(
                                    telemetryProvider = { viewModel.telemetry.value },
                                    beaconsProvider = { viewModel.beacons.value },
                                    pillarsProvider = { viewModel.labEngine.pillarPositions },
                                    buildingsProvider = { viewModel.labEngine.cityBuildings },
                                    roadsProvider = { viewModel.labEngine.cityRoads },
                                    treesProvider = { viewModel.labEngine.cityTrees },
                                    objectsProvider = { viewModel.interactiveObjects.value },
                                    isHaltedProvider = { !viewModel.securityState.value.policy.canRunSimulation },
                                    secondaryAgentsProvider = { viewModel.agentProfiles.value },
                                    activePathProvider = { viewModel.activePath.value },
                                    generatedAssetsProvider = { viewModel.generatedAssets.value },
                                    settlementsProvider = { viewModel.settlements.value },
                                )
                            }.also { glViewRef = it }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                ViewportRendererMode.GODOT_4 -> {
                    val fragmentActivity = context as? FragmentActivity
                    if (fragmentActivity != null) {
                        val containerId = remember { View.generateViewId() }
                        DisposableEffect(fragmentActivity, containerId) {
                            onDispose {
                                val fm = fragmentActivity.supportFragmentManager
                                fm.findFragmentById(containerId)?.let { existing ->
                                    runCatching {
                                        fm.beginTransaction()
                                            .remove(existing)
                                            .commitNowAllowingStateLoss()
                                    }
                                }
                            }
                        }
                        AndroidView(
                            factory = { ctx ->
                                FragmentContainerView(ctx).apply {
                                    id = containerId
                                    layoutParams = FrameLayout.LayoutParams(
                                        FrameLayout.LayoutParams.MATCH_PARENT,
                                        FrameLayout.LayoutParams.MATCH_PARENT
                                    )
                                }
                            },
                            update = { container ->
                                val fm = fragmentActivity.supportFragmentManager
                                if (fm.findFragmentById(container.id) == null) {
                                    runCatching {
                                        fm.beginTransaction()
                                            .replace(container.id, GodotFragment())
                                            .commitNowAllowingStateLoss()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "Godot 4 Host requires FragmentActivity context.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // HUD Overlay Top-Left
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .background(ObsidianVoid.copy(alpha = 0.74f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "TICK #${telemetry.tickCount} · ${telemetry.activeAction.label}",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (!security.policy.canRunSimulation) MaterialTheme.colorScheme.error else CyberCyan
                )
                Text(
                    text = "${telemetry.activeZoneName} (${"%.1f".format(telemetry.position.x)}, ${"%.1f".format(telemetry.position.z)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val hr = telemetry.simTimeHours.toInt().coerceIn(0, 23)
                val mn = ((telemetry.simTimeHours - hr) * 60).toInt().coerceIn(0, 59)
                Text(
                    text = "%02d:%02d · %s · Vis %.1fm · %.1fx".format(
                        hr, mn, telemetry.weatherType.label, telemetry.visibilityRangeMeters, telemetry.speedMultiplier
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricAmber
                )
                Text(
                    text = if (telemetry.godotRuntimeConnected) "ENGINE: GODOT 4 LIVE (${agentProfiles.size} NPCs)" else "ENGINE: ${rendererMode.label.uppercase()} (${agentProfiles.size} NPCs)",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (telemetry.godotRuntimeConnected) NeonEmerald else CyberCyan
                )
                Text(
                    text = "Body: ${telemetry.morphology.chassis.label} · ${telemetry.morphology.locomotionStyle.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonEmerald
                )
                Text(
                    text = "Assets: ${generatedAssets.size} · Settlements: ${settlements.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyberCyan
                )
            }

            if (rendererMode == ViewportRendererMode.GLES_3D) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .background(ObsidianVoid.copy(alpha = 0.72f), RoundedCornerShape(12.dp)),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { glViewRef?.zoomCamera(-2.0f) }) {
                        Icon(Icons.Default.ZoomIn, contentDescription = "Zoom in 3D camera", tint = CyberCyan)
                    }
                    IconButton(onClick = { glViewRef?.zoomCamera(2.0f) }) {
                        Icon(Icons.Default.ZoomOut, contentDescription = "Zoom out 3D camera", tint = CyberCyan)
                    }
                }
            }
        }

        // Live Telemetry Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricTile(
                label = "AWARENESS",
                value = "${"%.0f".format(telemetry.awarenessLevel * 100)}%",
                progress = telemetry.awarenessLevel,
                accent = ElectricAmber,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "ENERGY",
                value = "${"%.0f".format(telemetry.energy * 100)}%",
                progress = telemetry.energy,
                accent = NeonEmerald,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "BEACONS",
                value = "${beacons.count { it.discovered }}/${beacons.size}",
                progress = beacons.count { it.discovered } / beacons.size.toFloat(),
                accent = CyberCyan,
                modifier = Modifier.weight(1f)
            )
        }

        // Simulation Speed, Weather & World State Persistence Controls
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("World Clock, Speed, Weather & Persistence", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.5f, 1.0f, 2.0f, 4.0f).forEach { spd ->
                        FilterChip(
                            selected = kotlin.math.abs(telemetry.speedMultiplier - spd) < 0.1f,
                            onClick = { viewModel.setSpeedMultiplier(spd) },
                            label = { Text("${"%.1f".format(spd)}x", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("speed_chip_${spd}")
                        )
                    }
                    OutlinedButton(
                        onClick = { viewModel.stepSingleTick() },
                        enabled = security.policy.canRunSimulation,
                        modifier = Modifier.height(48.dp).testTag("step_single_tick_button")
                    ) { Text("+1 Tick") }
                    OutlinedButton(
                        onClick = { viewModel.stepBatchTicks(10) },
                        enabled = security.policy.canRunSimulation,
                        modifier = Modifier.height(48.dp).testTag("step_batch_ticks_button")
                    ) { Text("+10 Ticks") }
                }

                Text("Weather Conditions (${"%.1f".format(telemetry.ambientTempC)}°C)", style = MaterialTheme.typography.labelMedium, color = ElectricAmber)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    WeatherType.entries.forEach { w ->
                        FilterChip(
                            selected = telemetry.weatherType == w,
                            onClick = { viewModel.setWeather(w) },
                            label = { Text(w.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("weather_chip_${w.name.lowercase()}")
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.saveWorldState("Lab Checkpoint #${telemetry.tickCount}") },
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("viewport_save_world_button")
                    ) {
                        Text("Save World")
                    }
                    OutlinedButton(
                        onClick = {
                            worldSnapshots.firstOrNull()?.let { viewModel.loadWorldState(it.id) }
                        },
                        enabled = worldSnapshots.isNotEmpty(),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("viewport_load_world_button")
                    ) {
                        Text("Restore Latest")
                    }
                }
            }
        }

        // Virtual City Landmarks & Interactive Objects
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Virtual City Landmarks & Interactive Objects", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                Text(
                    text = "Buildings: ${viewModel.labEngine.cityBuildings.size} · Roads: ${viewModel.labEngine.cityRoads.size} · Bio-Dome Trees: ${viewModel.labEngine.cityTrees.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    objects.forEach { obj ->
                        AssistChip(
                            onClick = { viewModel.interactWithWorldObject(obj.id) },
                            leadingIcon = { Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("${obj.name} (${obj.interactionCount})", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("interact_${obj.id}")
                        )
                    }
                }
                Text("Trigger Environmental Event", style = MaterialTheme.typography.labelMedium, color = ElectricAmber)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    WorldEventType.entries.forEach { evt ->
                        FilterChip(
                            selected = telemetry.activeWorldEvent == evt,
                            onClick = { viewModel.triggerWorldEvent(evt) },
                            label = { Text(evt.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }

        // Hybrid AI Mode Selector
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Hybrid AI Execution Mode", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = if (security.policy.allowCloudAi) "Cloud OK" else "Cloud Locked",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (security.policy.allowCloudAi) NeonEmerald else MaterialTheme.colorScheme.error
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AiExecutionMode.entries.forEach { mode ->
                        FilterChip(
                            selected = aiMode == mode,
                            onClick = { viewModel.setAiMode(mode) },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("ai_mode_${mode.name.lowercase()}")
                        )
                    }
                }
            }
        }

        // Cognitive Stream & Active Thought
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("NPC Cognitive Stream", style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                    lastDecision?.let { dec ->
                        Text(
                            text = "${dec.providerUsed.label} · ${dec.latencyMs}ms",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricAmber
                        )
                    }
                }
                Text(
                    text = telemetry.activeThought,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Hypothesis: ${telemetry.activeHypothesis}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonEmerald
                )
                Text(
                    text = "Active Params · speed=${"%.2f".format(config.patrolSpeed)}m/s · sensor=${"%.1f".format(config.sensorRange)}m · curiosity=${"%.2f".format(config.curiosityWeight)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Stimulus & Observer Perturbation Controls
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Research Stimulus Injection", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = stimulusInput,
                    onValueChange = { stimulusInput = it },
                    label = { Text("Inject prompt or environment query") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("stimulus_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            val prompt = stimulusInput.trim().ifBlank {
                                "Reflect on current virtual city coordinates and nearest anomaly."
                            }
                            viewModel.injectStimulus(prompt)
                            stimulusInput = ""
                        },
                        enabled = security.policy.canRunSimulation && security.policy.canExecuteAi,
                        colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianVoid),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("inject_stimulus_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Run Cycle")
                    }
                    OutlinedButton(
                        onClick = { viewModel.triggerObserverShift() },
                        enabled = security.policy.canRunSimulation,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("observer_shift_button")
                    ) {
                        Icon(Icons.Default.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Shift Focus")
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    progress: Float,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium, color = accent)
            LinearProgressIndicator(
                progress = { progress.coerceIn(0f, 1f) },
                color = accent,
                trackColor = ObsidianVoid,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
        }
    }
}
