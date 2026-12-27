package com.ahmedsameh.routerh188a.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ahmedsameh.routerh188a.data.ConnectedDevice
import com.ahmedsameh.routerh188a.data.NetworkValidators
import com.ahmedsameh.routerh188a.ui.components.StatusPill
import com.ahmedsameh.routerh188a.ui.tabs.DevicesAndDnsTab
import com.ahmedsameh.routerh188a.ui.tabs.OverviewTab
import com.ahmedsameh.routerh188a.ui.tabs.SettingsTab
import com.ahmedsameh.routerh188a.ui.tabs.WifiTab

private fun RouterTab.iconFor(selected: Boolean) = when (this) {
    RouterTab.OVERVIEW -> if (selected) Icons.Rounded.Router else Icons.Outlined.Router
    RouterTab.WIFI -> if (selected) Icons.Rounded.Wifi else Icons.Outlined.Wifi
    RouterTab.DEVICES_DNS -> if (selected) Icons.Rounded.Devices else Icons.Outlined.Devices
    RouterTab.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouterDashboard(
    viewModel: RouterViewModel,
    uiState: RouterUiState,
    isOnLocalNetwork: Boolean,
) {
    val ext = LocalRouterColors.current
    val haptics = LocalHapticFeedback.current
    val snackbarHostState = remember { SnackbarHostState() }

    val overviewListState = rememberLazyListState()
    val wifiListState = rememberLazyListState()
    val devicesListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()

    var showRebootDialog by remember { mutableStateOf(false) }
    var showReconnectDialog by remember { mutableStateOf(false) }
    var showManualBlockDialog by remember { mutableStateOf(false) }
    var showQuotaDialog by remember { mutableStateOf(false) }
    var manualMacInput by remember { mutableStateOf("") }
    var deviceToBlock by remember { mutableStateOf<ConnectedDevice?>(null) }
    var deviceToRename by remember { mutableStateOf<ConnectedDevice?>(null) }
    var aliasInput by remember { mutableStateOf("") }

    // Android 17 Predictive Back: return to Overview tab before exiting app
    BackHandler(enabled = uiState.selectedTab != RouterTab.OVERVIEW) {
        viewModel.selectTab(RouterTab.OVERVIEW)
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    if (showQuotaDialog) {
        QuotaEditorDialog(
            initialQuota = uiState.connectionSettings.quota,
            onConfirm = { newQuota ->
                viewModel.saveQuotaConfig(newQuota)
                showQuotaDialog = false
            },
            onDismiss = { showQuotaDialog = false },
        )
    }

    deviceToRename?.let { target ->
        RenameDeviceDialog(
            device = target,
            aliasInput = aliasInput,
            onAliasChange = { aliasInput = it },
            onConfirm = {
                viewModel.saveDeviceAlias(target.macAddress, aliasInput)
                deviceToRename = null
            },
            onDismiss = { deviceToRename = null },
        )
    }

    deviceToBlock?.let { target ->
        val displayName = viewModel.resolveDisplayName(target)
        BlockDeviceDialog(
            device = target,
            displayName = displayName,
            onConfirm = {
                deviceToBlock = null
                viewModel.setDeviceBlockedByMac(target.macAddress, displayName, true)
            },
            onDismiss = { deviceToBlock = null },
        )
    }

    if (showManualBlockDialog) {
        ManualBlockMacDialog(
            macInput = manualMacInput,
            onMacChange = { manualMacInput = it },
            onConfirm = {
                val mac = manualMacInput.trim()
                showManualBlockDialog = false
                manualMacInput = ""
                viewModel.setDeviceBlockedByMac(mac, mac, true)
            },
            onDismiss = {
                showManualBlockDialog = false
                manualMacInput = ""
            },
        )
    }

    if (showReconnectDialog) {
        ReconnectWanDialog(
            isMockData = uiState.snapshot?.isMockData == true,
            onConfirm = {
                showReconnectDialog = false
                viewModel.reconnectWan()
            },
            onDismiss = { showReconnectDialog = false },
        )
    }

    if (showRebootDialog) {
        RebootRouterDialog(
            isMockData = uiState.snapshot?.isMockData == true,
            onConfirm = {
                showRebootDialog = false
                viewModel.rebootRouter()
            },
            onDismiss = { showRebootDialog = false },
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                    title = {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Router H188A",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                StatusPill(
                                    text = if (uiState.connectionSettings.useDemoMode) {
                                        "وضع المعاينة"
                                    } else {
                                        uiState.connectionSettings.gatewayIp
                                    },
                                    containerColor = if (uiState.connectionSettings.useDemoMode) {
                                        ext.warningContainer
                                    } else {
                                        MaterialTheme.colorScheme.tertiaryContainer
                                    },
                                    contentColor = if (uiState.connectionSettings.useDemoMode) {
                                        ext.onWarningContainer
                                    } else {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    },
                                    dotColor = if (uiState.connectionSettings.useDemoMode) {
                                        ext.warning
                                    } else {
                                        ext.onlineDot
                                    },
                                    pulseDot = true,
                                    monospace = !uiState.connectionSettings.useDemoMode,
                                )
                                if (uiState.connectionSettings.autoRefreshSeconds > 0) {
                                    StatusPill(
                                        text = "${uiState.connectionSettings.autoRefreshSeconds}s",
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        monospace = true,
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.toggleSensitiveInfo()
                            },
                            modifier = Modifier.testTag("toggle_privacy_button"),
                        ) {
                            Icon(
                                imageVector = if (uiState.hideSensitiveInfo) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (uiState.hideSensitiveInfo) "إظهار البيانات الحساسة" else "إخفاء البيانات الحساسة",
                            )
                        }
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.refresh(resetSnapshot = false)
                            },
                            enabled = !uiState.isLoading && !uiState.isBusy,
                            modifier = Modifier.testTag("refresh_button"),
                        ) {
                            if (uiState.isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(Icons.Rounded.Refresh, contentDescription = "تحديث")
                            }
                        }
                        IconButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                showRebootDialog = true
                            },
                            enabled = uiState.snapshot != null && !uiState.isBusy,
                            modifier = Modifier.testTag("topbar_reboot_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PowerSettingsNew,
                                contentDescription = "إعادة تشغيل",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    },
                )
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    OneUiFloatingBottomBar(
                        selectedTab = uiState.selectedTab,
                        onSelectTab = { tab ->
                            if (tab != uiState.selectedTab) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.selectTab(tab)
                            }
                        },
                    )
                }
            },
        ) { padding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        RouterTab.entries.forEach { tab ->
                            val selected = uiState.selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tab.iconFor(selected),
                                        contentDescription = null,
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    if (uiState.isBusy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    PullToRefreshBox(
                        isRefreshing = uiState.isLoading && uiState.snapshot != null,
                        onRefresh = {
                            if (!uiState.isLoading && !uiState.isBusy) {
                                viewModel.refresh(resetSnapshot = false)
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.TopCenter,
                        ) {
                            Box(
                                modifier = Modifier
                                    .widthIn(max = 840.dp)
                                    .fillMaxSize(),
                            ) {
                                Crossfade(
                                    targetState = uiState.selectedTab,
                                    animationSpec = tween(durationMillis = 180),
                                    label = "router_tab_crossfade",
                                ) { tab ->
                                    when (tab) {
                                        RouterTab.OVERVIEW -> OverviewTab(
                                            snapshot = uiState.snapshot,
                                            lineHistory = uiState.lineHistory,
                                            quota = uiState.connectionSettings.quota,
                                            listState = overviewListState,
                                            isLoading = uiState.isLoading,
                                            loadError = uiState.loadError,
                                            hideSensitiveInfo = uiState.hideSensitiveInfo,
                                            showMobileDataWarning = !uiState.connectionSettings.useDemoMode && !isOnLocalNetwork,
                                            onCopiedMessage = viewModel::postMessage,
                                            onRetry = { viewModel.refresh(resetSnapshot = false) },
                                            onEditQuota = { showQuotaDialog = true },
                                            onOpenSettings = { viewModel.selectTab(RouterTab.SETTINGS) },
                                            onOpenWifi = { viewModel.selectTab(RouterTab.WIFI) },
                                            onOpenDevices = { viewModel.selectTab(RouterTab.DEVICES_DNS) },
                                            onReconnectClick = { showReconnectDialog = true },
                                            onRebootClick = { showRebootDialog = true },
                                        )

                                        RouterTab.WIFI -> WifiTab(
                                            snapshot = uiState.snapshot,
                                            listState = wifiListState,
                                            isBusy = uiState.isBusy,
                                            saveSuccessCount = uiState.wifiSaveCount,
                                            onCopiedMessage = viewModel::postMessage,
                                            onSaveWifi = viewModel::saveWifi,
                                        )

                                        RouterTab.DEVICES_DNS -> DevicesAndDnsTab(
                                            snapshot = uiState.snapshot,
                                            listState = devicesListState,
                                            deviceAliases = uiState.deviceAliases,
                                            isBusy = uiState.isBusy,
                                            hideSensitiveInfo = uiState.hideSensitiveInfo,
                                            pingResults = uiState.pingResults,
                                            isPinging = uiState.isPinging,
                                            onCopiedMessage = viewModel::postMessage,
                                            onManualBlockClick = { showManualBlockDialog = true },
                                            onRenameDevice = { device ->
                                                deviceToRename = device
                                                aliasInput = uiState.deviceAliases[
                                                    NetworkValidators.normalizeMac(device.macAddress)
                                                ] ?: ""
                                            },
                                            onToggleBlock = { device, block ->
                                                if (block) {
                                                    deviceToBlock = device
                                                } else {
                                                    viewModel.setDeviceBlockedByMac(
                                                        device.macAddress,
                                                        viewModel.resolveDisplayName(device),
                                                        false,
                                                    )
                                                }
                                            },
                                            onApplyDns = viewModel::applyDns,
                                            onRunPing = viewModel::runPingDiagnostics,
                                        )

                                        RouterTab.SETTINGS -> SettingsTab(
                                            connectionSettings = uiState.connectionSettings,
                                            listState = settingsListState,
                                            isBusy = uiState.isBusy,
                                            testResultMessage = uiState.testResultMessage,
                                            testResultIsSuccess = uiState.testResultIsSuccess,
                                            aliasCount = uiState.deviceAliases.size,
                                            onMessage = viewModel::postMessage,
                                            onSaveAndTest = viewModel::saveConnectionSettings,
                                            onTestConnection = viewModel::testConnectionDraft,
                                            onThemeModeChange = viewModel::setThemeMode,
                                            onAmoledBlackChange = viewModel::setAmoledBlack,
                                            onAutoRefreshChange = viewModel::setAutoRefreshSeconds,
                                            onEditQuota = { showQuotaDialog = true },
                                            onClearAliases = viewModel::clearAllDeviceAliases,
                                            onClearPassword = viewModel::clearSavedPassword,
                                            onRebootClick = { showRebootDialog = true },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OneUiFloatingBottomBar(
    selectedTab: RouterTab,
    onSelectTab: (RouterTab) -> Unit,
) {
    val ext = LocalRouterColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(32.dp),
            color = ext.navBarGlass,
            border = BorderStroke(1.dp, ext.cardBorder),
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RouterTab.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    val pillColor by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "nav_pill_bg",
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(durationMillis = 160),
                        label = "nav_pill_fg",
                    )
                    val interactionSource = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .clickable(
                                interactionSource = interactionSource,
                                indication = ripple(bounded = true),
                                onClick = { onSelectTab(tab) },
                            )
                            .testTag("nav_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = pillColor,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = tab.iconFor(selected),
                                    contentDescription = null,
                                    tint = contentColor,
                                    modifier = Modifier.size(21.dp),
                                )
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = contentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
