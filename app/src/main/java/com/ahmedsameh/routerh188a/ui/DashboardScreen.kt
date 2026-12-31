package com.ahmedsameh.routerh188a.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ahmedsameh.routerh188a.data.ConnectedDevice
import com.ahmedsameh.routerh188a.data.NetworkValidators
import com.ahmedsameh.routerh188a.ui.components.StatusPill
import com.ahmedsameh.routerh188a.ui.tabs.DevicesAndDnsTab
import com.ahmedsameh.routerh188a.ui.tabs.OverviewTab
import com.ahmedsameh.routerh188a.ui.tabs.PortScanDialog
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
    onRequestSensitiveAuth: (String, () -> Unit) -> Unit = { _, action -> action() },
) {
    if (!uiState.connectionSettings.onboardingCompleted) {
        OnboardingScreen(
            onContinue = { viewModel.completeOnboarding() },
        )
        return
    }

    val context = LocalContext.current
    val ext = LocalRouterColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val copyDiagnostics: () -> Unit = remember(viewModel, context) {
        {
            val report = viewModel.diagnosticsReport()
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("LinePulse Diagnostics", report))
            viewModel.postMessage("تم نسخ تقرير التشخيص.")
        }
    }
    val onOpenSettings: () -> Unit = remember(viewModel) { { viewModel.selectTab(RouterTab.SETTINGS) } }
    val onOpenWifi: () -> Unit = remember(viewModel) { { viewModel.selectTab(RouterTab.WIFI) } }
    val onOpenDevices: () -> Unit = remember(viewModel) { { viewModel.selectTab(RouterTab.DEVICES_DNS) } }
    val onRetry: () -> Unit = remember(viewModel) { { viewModel.refresh(resetSnapshot = false, userInitiated = true) } }

    val overviewListState = rememberLazyListState()
    val wifiListState = rememberLazyListState()
    val devicesListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()

    var showRebootDialog by remember { mutableStateOf(false) }
    var showManualBlockDialog by remember { mutableStateOf(false) }
    var manualMacInput by remember { mutableStateOf("") }
    var deviceToBlock by remember { mutableStateOf<ConnectedDevice?>(null) }
    var deviceToRename by remember { mutableStateOf<ConnectedDevice?>(null) }
    var aliasInput by remember { mutableStateOf("") }
    var pendingDnsChange by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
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
                onRequestSensitiveAuth("حظر جهاز") {
                    viewModel.setDeviceBlockedByMac(target.macAddress, displayName, true)
                }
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
                onRequestSensitiveAuth("حظر جهاز يدويًا") {
                    viewModel.setDeviceBlockedByMac(mac, mac, true)
                }
            },
            onDismiss = {
                showManualBlockDialog = false
                manualMacInput = ""
            },
        )
    }

    if (showRebootDialog) {
        RebootRouterDialog(
            onConfirm = {
                showRebootDialog = false
                onRequestSensitiveAuth("إعادة تشغيل الراوتر") {
                    viewModel.rebootRouter()
                }
            },
            onDismiss = { showRebootDialog = false },
        )
    }

    pendingDnsChange?.let { (primary, secondary) ->
        ApplyDnsDialog(
            currentPrimary = uiState.snapshot?.primaryDns ?: "غير متاح",
            newPrimary = primary,
            newSecondary = secondary,
            onConfirm = {
                pendingDnsChange = null
                onRequestSensitiveAuth("تعديل إعدادات DNS") {
                    viewModel.applyDns(primary, secondary)
                }
            },
            onDismiss = { pendingDnsChange = null },
        )
    }

    uiState.portScanHost?.let { targetHost ->
        PortScanDialog(
            host = targetHost,
            results = uiState.portScanResults,
            isScanning = uiState.isScanningPorts,
            errorMessage = uiState.portScanError,
            hideSensitiveInfo = uiState.hideSensitiveInfo,
            isGateway = targetHost == uiState.connectionSettings.gatewayIp,
            onRescan = { viewModel.runPortScan(targetHost) },
            onDismiss = viewModel::clearPortScan,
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "LinePulse",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val hasConnectionProblem = (
                                    uiState.configurationError != null ||
                                        !isOnLocalNetwork ||
                                        (uiState.loadError != null && uiState.snapshot == null)
                                    )
                                StatusPill(
                                    text = when {
                                        uiState.configurationError != null -> "بوابة غير مدعومة"
                                        !isOnLocalNetwork -> "خارج شبكة الواي فاي"
                                        else -> uiState.connectionSettings.gatewayIp
                                    },
                                    containerColor = when {
                                        hasConnectionProblem -> MaterialTheme.colorScheme.errorContainer
                                        else -> MaterialTheme.colorScheme.tertiaryContainer
                                    },
                                    contentColor = when {
                                        hasConnectionProblem -> MaterialTheme.colorScheme.onErrorContainer
                                        else -> MaterialTheme.colorScheme.onTertiaryContainer
                                    },
                                    dotColor = when {
                                        hasConnectionProblem -> MaterialTheme.colorScheme.error
                                        else -> ext.onlineDot
                                    },
                                    monospace = !hasConnectionProblem,
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { viewModel.toggleSensitiveInfo() },
                            modifier = Modifier.testTag("toggle_privacy_button"),
                        ) {
                            Icon(
                                imageVector = if (uiState.hideSensitiveInfo) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (uiState.hideSensitiveInfo) "إظهار البيانات الحساسة" else "إخفاء البيانات الحساسة",
                            )
                        }
                        IconButton(
                            onClick = { viewModel.refresh(resetSnapshot = false, userInitiated = true) },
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
                            onClick = { showRebootDialog = true },
                            enabled = uiState.writesEnabled && uiState.snapshot != null && !uiState.isBusy,
                            modifier = Modifier.testTag("topbar_reboot_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PowerSettingsNew,
                                contentDescription = if (uiState.writesEnabled) {
                                    "إعادة تشغيل"
                                } else {
                                    "إعادة التشغيل (معطّلة في البيتا)"
                                },
                                tint = if (uiState.writesEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                },
                            )
                        }
                    },
                )
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        RouterTab.entries.forEach { tab ->
                            val selected = uiState.selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tab.iconFor(selected),
                                        contentDescription = tab.label,
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                            )
                        }
                    }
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
                                        contentDescription = tab.label,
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
                    AnimatedVisibility(
                        visible = uiState.isBusy,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    PullToRefreshBox(
                        isRefreshing = uiState.isLoading && uiState.snapshot != null,
                        onRefresh = {
                            if (!uiState.isLoading && !uiState.isBusy) {
                                viewModel.refresh(resetSnapshot = false, userInitiated = true)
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
                                    label = "tab_crossfade",
                                ) { tab ->
                                    when (tab) {
                                        RouterTab.OVERVIEW -> OverviewTab(
                                            snapshot = uiState.snapshot,
                                            listState = overviewListState,
                                            isLoading = uiState.isLoading,
                                            loadError = uiState.loadError,
                                            hideSensitiveInfo = uiState.hideSensitiveInfo,
                                            showMobileDataWarning = !isOnLocalNetwork,
                                            writesEnabled = uiState.writesEnabled,
                                            lastUpdatedTimeMs = uiState.lastUpdatedTimeMs,
                                            onCopiedMessage = viewModel::postMessage,
                                            onRetry = onRetry,
                                            onOpenSettings = onOpenSettings,
                                            onOpenWifi = onOpenWifi,
                                            onOpenDevices = onOpenDevices,
                                            onRebootClick = { showRebootDialog = true },
                                            onCopyDiagnostics = copyDiagnostics,
                                        )

                                        RouterTab.WIFI -> WifiTab(
                                            snapshot = uiState.snapshot,
                                            listState = wifiListState,
                                            isBusy = uiState.isBusy,
                                            writesEnabled = uiState.writesEnabled,
                                            hideSensitiveInfo = uiState.hideSensitiveInfo,
                                            saveSuccessCount = uiState.wifiSaveCount,
                                            onCopiedMessage = viewModel::postMessage,
                                            onSaveWifi = { update ->
                                                onRequestSensitiveAuth("حفظ إعدادات الواي فاي") {
                                                    viewModel.saveWifi(update)
                                                }
                                            },
                                        )

                                        RouterTab.DEVICES_DNS -> DevicesAndDnsTab(
                                            snapshot = uiState.snapshot,
                                            listState = devicesListState,
                                            deviceAliases = uiState.deviceAliases,
                                            isBusy = uiState.isBusy,
                                            writesEnabled = uiState.writesEnabled,
                                            hideSensitiveInfo = uiState.hideSensitiveInfo,
                                            pingResults = uiState.pingResults,
                                            pingSummaries = uiState.pingSummaries,
                                            isPinging = uiState.isPinging,
                                            lanScanState = uiState.lanScanState,
                                            isScanningLan = uiState.isScanningLan,
                                            lanScanError = uiState.lanScanError,
                                            gatewayIp = uiState.connectionSettings.gatewayIp,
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
                                                    onRequestSensitiveAuth("فك حظر جهاز") {
                                                        viewModel.setDeviceBlockedByMac(
                                                            device.macAddress,
                                                            viewModel.resolveDisplayName(device),
                                                            false,
                                                        )
                                                    }
                                                }
                                            },
                                            onApplyDns = { primary, secondary ->
                                                pendingDnsChange = primary to secondary
                                            },
                                            onRunPing = viewModel::runPingDiagnostics,
                                            onStartLanScan = viewModel::startLanScan,
                                            onCancelLanScan = viewModel::cancelLanScan,
                                            onScanPorts = viewModel::runPortScan,
                                        )

                                        RouterTab.SETTINGS -> SettingsTab(
                                            connectionSettings = uiState.connectionSettings,
                                            listState = settingsListState,
                                            isBusy = uiState.isBusy,
                                            writesEnabled = uiState.writesEnabled,
                                            testResultMessage = uiState.testResultMessage,
                                            testResultIsSuccess = uiState.testResultIsSuccess,
                                            onMessage = viewModel::postMessage,
                                            onSaveAndTest = { gw, user, pass ->
                                                onRequestSensitiveAuth("حفظ إعدادات الاتصال") {
                                                    viewModel.saveConnectionSettings(gw, user, pass)
                                                }
                                            },
                                            onTestConnection = { gw, user, typedPass ->
                                                if (typedPass.isNullOrEmpty() && uiState.connectionSettings.hasSavedPassword) {
                                                    onRequestSensitiveAuth("اختبار الاتصال بكلمة السر المحفوظة") {
                                                        viewModel.testConnectionDraft(gw, user, typedPass)
                                                    }
                                                } else {
                                                    viewModel.testConnectionDraft(gw, user, typedPass)
                                                }
                                            },
                                            onThemeModeChange = viewModel::setThemeMode,
                                            onSecurityOptionsChange = { requireLock, enableFlagSecure ->
                                                val disablingLock = uiState.connectionSettings.requireLockForSensitiveActions && !requireLock
                                                if (disablingLock) {
                                                    onRequestSensitiveAuth("تعطيل قفل الإجراءات الحساسة") {
                                                        viewModel.setSecurityOptions(false, enableFlagSecure)
                                                    }
                                                } else {
                                                    viewModel.setSecurityOptions(requireLock, enableFlagSecure)
                                                }
                                            },
                                            canLogout = uiState.snapshot != null,
                                            onLogout = viewModel::logoutRouter,
                                            onClearPassword = {
                                                onRequestSensitiveAuth("مسح كلمة سر الراوتر المحفوظة") {
                                                    viewModel.clearSavedPassword()
                                                }
                                            },
                                            onRebootClick = { showRebootDialog = true },
                                            onClearCertificatePin = {
                                                onRequestSensitiveAuth("إعادة تعيين تثبيت شهادة الراوتر") {
                                                    viewModel.clearCertificatePin()
                                                }
                                            },
                                            routerFirmware = uiState.snapshot?.status?.firmware,
                                            onCopyDiagnostics = copyDiagnostics,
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
