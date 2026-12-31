package com.sitepulse.monitor

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sitepulse.monitor.ui.MainViewModel
import com.sitepulse.monitor.ui.screens.AlertsScreen
import com.sitepulse.monitor.ui.screens.DashboardScreen
import com.sitepulse.monitor.ui.screens.SettingsScreen
import com.sitepulse.monitor.ui.screens.SitesScreen
import com.sitepulse.monitor.ui.theme.SitePulseTheme

private data class NavTab(val label: String, val icon: ImageVector)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: MainViewModel = viewModel()
            val state by vm.uiState.collectAsState()
            val snackbarHostState = remember { SnackbarHostState() }
            var currentTab by remember { mutableIntStateOf(0) }

            val notifLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                vm.showToast(if (granted) "已开启手机通知权限" else "未授予通知权限，可在系统设置中开启")
            }

            LaunchedEffect(Unit) {
                vm.toast.collect { msg ->
                    snackbarHostState.showSnackbar(msg)
                }
            }

            val tabs = remember {
                listOf(
                    NavTab("总览", Icons.Rounded.ShowChart),
                    NavTab("站点", Icons.Rounded.Language),
                    NavTab("告警", Icons.Rounded.NotificationsActive),
                    NavTab("设置", Icons.Rounded.Settings)
                )
            }

            SitePulseTheme(themeMode = state.settings.themeMode) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            tabs.forEachIndexed { idx, tab ->
                                NavigationBarItem(
                                    selected = currentTab == idx,
                                    onClick = { currentTab = idx },
                                    icon = {
                                        if (idx == 2 && state.records.isNotEmpty()) {
                                            BadgedBox(badge = {
                                                Badge { Text("${minOf(state.records.size, 99)}") }
                                            }) {
                                                Icon(tab.icon, contentDescription = tab.label)
                                            }
                                        } else {
                                            Icon(tab.icon, contentDescription = tab.label)
                                        }
                                    },
                                    label = { Text(tab.label) }
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (currentTab) {
                            0 -> DashboardScreen(
                                state = state,
                                onSelectSite = vm::selectSite,
                                onRefresh = vm::manualRefresh,
                                onSimulateSpike = vm::simulateSpike,
                                onSimulateDrop = vm::simulateDrop,
                                onGoToSites = { currentTab = 1 }
                            )
                            1 -> SitesScreen(
                                state = state,
                                onSelectAndOpen = {
                                    vm.selectSite(it)
                                    currentTab = 0
                                },
                                onSaveSite = vm::upsertSite,
                                onDeleteSite = vm::deleteSite,
                                onTestConnection = vm::testSiteConnection
                            )
                            2 -> AlertsScreen(
                                state = state,
                                onSaveRule = vm::upsertRule,
                                onDeleteRule = vm::deleteRule,
                                onSaveChannel = vm::upsertChannel,
                                onDeleteChannel = vm::deleteChannel,
                                onTestChannel = vm::testChannelPush,
                                onClearRecords = vm::clearRecords,
                                onShowToast = vm::showToast
                            )
                            else -> SettingsScreen(
                                state = state,
                                onRefreshIntervalChange = vm::updateRefreshInterval,
                                onBackgroundToggle = vm::updateBackgroundCheck,
                                onThemeChange = vm::updateThemeMode,
                                onExportJson = vm::exportConfigJson,
                                onImportJson = vm::importConfigJson,
                                onResetDefaults = vm::resetAllDefaults,
                                onRequestNotificationPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
