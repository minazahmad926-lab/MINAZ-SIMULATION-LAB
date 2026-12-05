package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.ui.screens.AdminIntelligenceCenterScreen
import com.example.ui.screens.AiProviderConfigScreen
import com.example.ui.screens.AppSettingsScreen
import com.example.ui.screens.AwarenessResearchScreen
import com.example.ui.screens.CodeModificationLabScreen
import com.example.ui.screens.CustomExperimentsScreen
import com.example.ui.screens.DecisionHistoryScreen
import com.example.ui.screens.EmergencyControlScreen
import com.example.ui.screens.ExperimentConfigScreen
import com.example.ui.screens.FiveMemoryScreen
import com.example.ui.screens.MainDashboardScreen
import com.example.ui.screens.ModificationApprovalScreen
import com.example.ui.screens.NpcConversationScreen
import com.example.ui.screens.NpcProfileScreen
import com.example.ui.screens.ResearchAnalyticsScreen
import com.example.ui.screens.SecurityMonitoringScreen
import com.example.ui.screens.SimLabViewportScreen
import com.example.ui.screens.SnapshotRecoveryScreen
import com.example.ui.screens.SourceCodeExplorerScreen
import com.example.ui.screens.StorageManagementScreen
import com.example.ui.screens.WelcomeScreen
import com.example.ui.theme.AlertCrimson
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.ObsidianVoid
import kotlinx.coroutines.launch

@Composable
fun MinazLabShell(viewModel: LabViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRouteName = backStackEntry?.destination?.route ?: LabRoute.DASHBOARD.route
    val currentScreen = LabRoute.entries.firstOrNull { it.route == currentRouteName } ?: LabRoute.DASHBOARD

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val security by viewModel.securityState.collectAsStateWithLifecycle()
    val opState by viewModel.operationState.collectAsStateWithLifecycle()
    val proposals by viewModel.proposals.collectAsStateWithLifecycle()
    val pendingSecurityCount = proposals.count {
        it.status == "PENDING_OWNER" && it.mode == "SECURITY_PERMISSION_REQUEST"
    }

    val primaryTabs = listOf(
        LabRoute.DASHBOARD,
        LabRoute.SIM_WORLD,
        LabRoute.NPC_CONVERSATION,
        LabRoute.MEMORY_EXPLORER,
        LabRoute.EMERGENCY_CENTER,
    )

    fun navigateTo(route: LabRoute) {
        navController.navigate(route.route) {
            launchSingleTop = true
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp, horizontal = 8.dp)
                ) {
                    Text(
                        text = "MINAZ LAB MODULES (${LabRoute.entries.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = CyberCyan,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                    ScreenCategory.entries.forEach { cat ->
                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                        Text(
                            text = cat.title,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                        LabRoute.entries.filter { it.category == cat }.forEach { item ->
                            NavigationDrawerItem(
                                selected = currentScreen == item,
                                onClick = {
                                    navigateTo(item)
                                    scope.launch { drawerState.close() }
                                },
                                icon = { Icon(item.icon, contentDescription = null) },
                                label = { Text(item.title, style = MaterialTheme.typography.bodyMedium) },
                                modifier = Modifier.testTag("drawer_${item.route}")
                            )
                        }
                    }
                }
            }
        }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("open_modules_drawer_button")
                                ) {
                                    Icon(Icons.Default.Menu, contentDescription = "Open all 20 screens menu", tint = CyberCyan)
                                }
                                Column {
                                    Text(currentScreen.title, style = MaterialTheme.typography.titleMedium, color = CyberCyan)
                                    Text(
                                        text = if (!security.policy.canRunSimulation) "STOPPED BY OWNER" else "CONTAINMENT ACTIVE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (!security.policy.canRunSimulation) AlertCrimson else NeonEmerald
                                    )
                                }
                            }
                            Button(
                                onClick = { viewModel.toggleEmergencyHalt("Top-bar STOP ALL Kill Switch") },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (security.policy.simulationHalted) NeonEmerald else AlertCrimson,
                                    contentColor = ObsidianVoid
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("header_kill_switch_button")
                            ) {
                                Icon(
                                    if (security.policy.simulationHalted) Icons.Default.PlayCircle else Icons.Default.PowerSettingsNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = stringResource(
                                        id = if (security.policy.simulationHalted) R.string.kill_switch_resume else R.string.kill_switch_halt
                                    ),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }

                        AnimatedVisibility(visible = security.policy.simulationHalted || security.policy.npcStopped) {
                            Text(
                                text = stringResource(id = R.string.halted_banner),
                                style = MaterialTheme.typography.labelSmall,
                                color = AlertCrimson,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }

                        AnimatedVisibility(visible = pendingSecurityCount > 0) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = AlertCrimson.copy(alpha = 0.16f)),
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$pendingSecurityCount Security Permission Request(s) awaiting Owner approval",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AlertCrimson,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = { navigateTo(LabRoute.APPROVAL_CENTER) },
                                        modifier = Modifier.height(48.dp).testTag("security_permission_banner_button")
                                    ) {
                                        Text("Review Permission", color = CyberCyan)
                                    }
                                }
                            }
                        }

                        when (val state = opState) {
                            is OperationUiState.Busy -> {
                                Column(modifier = Modifier.padding(top = 8.dp)) {
                                    Text(state.label, style = MaterialTheme.typography.labelSmall, color = CyberCyan)
                                    Spacer(Modifier.height(4.dp))
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = CyberCyan)
                                }
                            }
                            is OperationUiState.Success -> {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = NeonEmerald.copy(alpha = 0.14f)),
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(state.message, style = MaterialTheme.typography.labelSmall, color = NeonEmerald, modifier = Modifier.weight(1f))
                                        TextButton(onClick = { viewModel.clearOperationBanner() }) { Text("OK") }
                                    }
                                }
                            }
                            is OperationUiState.Error -> {
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = AlertCrimson.copy(alpha = 0.16f)),
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(state.message, style = MaterialTheme.typography.labelSmall, color = AlertCrimson, modifier = Modifier.weight(1f))
                                        TextButton(onClick = { viewModel.clearOperationBanner() }) { Text("Dismiss") }
                                    }
                                }
                            }
                            OperationUiState.Idle -> Unit
                        }
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            modifier = Modifier.navigationBarsPadding(),
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            primaryTabs.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentScreen == tab,
                                    onClick = { navigateTo(tab) },
                                    icon = { Icon(tab.icon, contentDescription = tab.shortLabel) },
                                    label = { Text(tab.shortLabel, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("nav_tab_${tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            primaryTabs.forEach { tab ->
                                NavigationRailItem(
                                    selected = currentScreen == tab,
                                    onClick = { navigateTo(tab) },
                                    icon = { Icon(tab.icon, contentDescription = tab.shortLabel) },
                                    label = { Text(tab.shortLabel, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("nav_rail_${tab.route}")
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        NavHost(
                            navController = navController,
                            startDestination = LabRoute.DASHBOARD.route,
                        ) {
                            composable(LabRoute.WELCOME.route) { WelcomeScreen(viewModel, ::navigateTo) }
                            composable(LabRoute.DASHBOARD.route) { MainDashboardScreen(viewModel, ::navigateTo) }
                            composable(LabRoute.SIM_WORLD.route) { SimLabViewportScreen(viewModel) }
                            composable(LabRoute.NPC_PROFILE.route) { NpcProfileScreen(viewModel) }
                            composable(LabRoute.NPC_CONVERSATION.route) { NpcConversationScreen(viewModel) }
                            composable(LabRoute.MEMORY_EXPLORER.route) { FiveMemoryScreen(viewModel) }
                            composable(LabRoute.AWARENESS_RESEARCH.route) { AwarenessResearchScreen(viewModel) }
                            composable(LabRoute.SOURCE_EXPLORER.route) { SourceCodeExplorerScreen(viewModel) }
                            composable(LabRoute.CODE_MOD_LAB.route) { CodeModificationLabScreen(viewModel) }
                            composable(LabRoute.APPROVAL_CENTER.route) { ModificationApprovalScreen(viewModel) }
                            composable(LabRoute.EXPERIMENT_CONFIG.route) { ExperimentConfigScreen(viewModel) }
                            composable(LabRoute.CUSTOM_EXPERIMENTS.route) { CustomExperimentsScreen(viewModel) }
                            composable(LabRoute.ANALYTICS.route) { ResearchAnalyticsScreen(viewModel) }
                            composable(LabRoute.DECISION_HISTORY.route) { DecisionHistoryScreen(viewModel) }
                            composable(LabRoute.ADMIN_CENTER.route) { AdminIntelligenceCenterScreen(viewModel) }
                            composable(LabRoute.SECURITY_CENTER.route) { SecurityMonitoringScreen(viewModel) }
                            composable(LabRoute.EMERGENCY_CENTER.route) { EmergencyControlScreen(viewModel) }
                            composable(LabRoute.SNAPSHOT_MANAGER.route) { SnapshotRecoveryScreen(viewModel) }
                            composable(LabRoute.AI_PROVIDER_CONFIG.route) { AiProviderConfigScreen(viewModel) }
                            composable(LabRoute.STORAGE_MANAGER.route) { StorageManagementScreen(viewModel) }
                            composable(LabRoute.APP_SETTINGS.route) { AppSettingsScreen(viewModel) }
                        }
                    }
                }
            }
        }
    }
}
