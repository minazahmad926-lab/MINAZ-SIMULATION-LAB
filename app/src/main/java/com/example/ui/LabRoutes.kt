package com.example.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Approval
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.ui.graphics.vector.ImageVector

enum class ScreenCategory(val title: String) {
    CORE("Core Laboratory"),
    NPC("NPC & Memory"),
    RESEARCH("Code & Experiments"),
    GOVERNANCE("Owner Security & System"),
}

/**
 * Complete screen registry for MINAZ SIMULATION LAB.
 * Note: Screen 2 (Owner Authentication) is rendered by AuthScreen before entering the Lab shell.
 */
enum class LabRoute(
    val route: String,
    val title: String,
    val shortLabel: String,
    val icon: ImageVector,
    val category: ScreenCategory,
) {
    WELCOME("welcome", "Welcome & Initialization", "Welcome", Icons.Default.Home, ScreenCategory.CORE),
    DASHBOARD("dashboard", "Main Research Dashboard", "Dashboard", Icons.Default.Dashboard, ScreenCategory.CORE),
    SIM_WORLD("sim_world", "Simulation World (2D/3D)", "World", Icons.Default.ViewInAr, ScreenCategory.CORE),
    NPC_PROFILE("npc_profile", "NPC Profile & Self-Model", "NPC Profile", Icons.Default.Person, ScreenCategory.NPC),
    NPC_CONVERSATION("npc_conversation", "NPC Conversation", "Converse", Icons.Default.Chat, ScreenCategory.NPC),
    MEMORY_EXPLORER("memory_explorer", "NPC Memory Explorer", "Memory", Icons.Default.Memory, ScreenCategory.NPC),
    AWARENESS_RESEARCH("awareness_research", "Self-Awareness Experiment", "Awareness", Icons.Default.Psychology, ScreenCategory.RESEARCH),
    SOURCE_EXPLORER("source_explorer", "Source Code Explorer", "Source", Icons.Default.Code, ScreenCategory.RESEARCH),
    CODE_MOD_LAB("code_mod_lab", "Code Modification Laboratory", "Mod Lab", Icons.Default.Build, ScreenCategory.RESEARCH),
    APPROVAL_CENTER("approval_center", "Modification Approval Center", "Approvals", Icons.Default.Approval, ScreenCategory.RESEARCH),
    EXPERIMENT_CONFIG("experiment_config", "Experiment Configuration", "Exp Config", Icons.Default.Tune, ScreenCategory.RESEARCH),
    CUSTOM_EXPERIMENTS("custom_experiments", "Custom Experiment Suite", "Exp Suite", Icons.Default.Science, ScreenCategory.RESEARCH),
    ANALYTICS("analytics", "Behavioral Analytics", "Analytics", Icons.Default.Analytics, ScreenCategory.RESEARCH),
    DECISION_HISTORY("decision_history", "Decision History", "Decisions", Icons.Default.History, ScreenCategory.RESEARCH),
    ADMIN_CENTER("admin_center", "Admin Intelligence Center", "Admin Lab", Icons.Default.AdminPanelSettings, ScreenCategory.GOVERNANCE),
    SECURITY_CENTER("security_center", "Security Monitoring Center", "Security", Icons.Default.Security, ScreenCategory.GOVERNANCE),
    EMERGENCY_CENTER("emergency_center", "Emergency Control Center", "Kill Switch", Icons.Default.PowerSettingsNew, ScreenCategory.GOVERNANCE),
    SNAPSHOT_MANAGER("snapshot_manager", "Snapshot & Recovery Manager", "Snapshots", Icons.Default.Restore, ScreenCategory.GOVERNANCE),
    AI_PROVIDER_CONFIG("ai_provider_config", "AI Provider Configuration", "AI Config", Icons.Default.SmartToy, ScreenCategory.GOVERNANCE),
    STORAGE_MANAGER("storage_manager", "Storage Management", "Storage", Icons.Default.Storage, ScreenCategory.GOVERNANCE),
    APP_SETTINGS("app_settings", "Application Settings", "Settings", Icons.Default.Settings, ScreenCategory.GOVERNANCE),
}
