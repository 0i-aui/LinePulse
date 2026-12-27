package com.ahmedsameh.routerh188a.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ahmedsameh.routerh188a.BuildConfig
import com.ahmedsameh.routerh188a.data.ConnectedDevice
import com.ahmedsameh.routerh188a.data.DnsPresets
import com.ahmedsameh.routerh188a.data.NetworkDiagnostics
import com.ahmedsameh.routerh188a.data.NetworkValidators
import com.ahmedsameh.routerh188a.data.PingTargetResult
import com.ahmedsameh.routerh188a.data.RouterClient
import com.ahmedsameh.routerh188a.data.RouterConnectionSettings
import com.ahmedsameh.routerh188a.data.RouterSnapshot
import com.ahmedsameh.routerh188a.data.RouterStatus
import com.ahmedsameh.routerh188a.data.ThemeMode
import com.ahmedsameh.routerh188a.data.WifiUpdate
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private enum class RouterTab(val label: String, val icon: ImageVector) {
    OVERVIEW("الرئيسية", Icons.Default.Router),
    WIFI("الواي فاي", Icons.Default.Wifi),
    DEVICES_DNS("الأجهزة و DNS", Icons.Default.Devices),
    SETTINGS("الإعدادات", Icons.Default.Settings),
}

private enum class DeviceFilter(val label: String) {
    ALL("الكل"),
    ONLINE("متصل"),
    BLOCKED("محظور"),
}

// Hoisted so the Wi-Fi tab does not rebuild these lists on every recomposition.
private val SpeedLimitOptions: List<Int?> = listOf(null, 2, 5, 10, 15, 25)
private val ChannelOptions24g: List<String> = listOf("Auto") + (1..13).map(Int::toString)
private val ChannelOptions5g: List<String> =
    listOf("Auto", "36", "40", "44", "48", "149", "153", "157", "161")
private val PowerOptions: List<Int> = listOf(20, 40, 60, 80, 100)
private val GatewayPresets: List<String> = listOf("192.168.1.1", "192.168.0.1", "192.168.1.254")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouterDashboard(
    client: RouterClient,
    connectionSettings: RouterConnectionSettings = RouterConnectionSettings(),
    deviceAliases: Map<String, String> = emptyMap(),
    isOnLocalNetwork: Boolean = true,
    onSaveConnectionSettings: (
        gatewayIp: String,
        username: String,
        newPassword: String?,
        useDemoMode: Boolean,
    ) -> Unit = { _, _, _, _ -> },
    onTestConnectionDraft: suspend (
        gatewayIp: String,
        username: String,
        typedPassword: String?,
        useDemoMode: Boolean,
    ) -> Result<RouterStatus> = { _, _, _, _ -> client.testConnection() },
    onThemeModeChange: (ThemeMode) -> Unit = {},
    onClearSavedPassword: () -> Unit = {},
    onSaveDeviceAlias: (macAddress: String, alias: String) -> Unit = { _, _ -> },
) {
    // Saved across rotation and process death so the user stays where they were.
    var selectedTab by rememberSaveable { mutableStateOf(RouterTab.OVERVIEW) }
    val overviewListState = rememberLazyListState()
    val wifiListState = rememberLazyListState()
    val devicesListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()
    var snapshot by remember { mutableStateOf<RouterSnapshot?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var isBusy by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var showRebootDialog by remember { mutableStateOf(false) }
    var showReconnectDialog by remember { mutableStateOf(false) }
    var showManualBlockDialog by remember { mutableStateOf(false) }
    var manualMacInput by remember { mutableStateOf("") }
    var deviceToBlock by remember { mutableStateOf<ConnectedDevice?>(null) }
    var deviceToRename by remember { mutableStateOf<ConnectedDevice?>(null) }
    var aliasInput by remember { mutableStateOf("") }
    var testResultMessage by remember { mutableStateOf<String?>(null) }
    var hideSensitiveInfo by rememberSaveable { mutableStateOf(true) }
    var wifiSaveCount by remember { mutableIntStateOf(0) }
    var lastUpdatedLabel by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    // On this phone the back key should leave a tab, not kill the app.
    BackHandler(enabled = selectedTab != RouterTab.OVERVIEW) {
        selectedTab = RouterTab.OVERVIEW
    }

    LaunchedEffect(client) {
        snapshot = null
    }

    LaunchedEffect(client, refreshKey) {
        isLoading = true
        loadError = null
        try {
            snapshot = client.snapshot()
            lastUpdatedLabel = SimpleDateFormat("HH:mm", Locale.US).format(Date())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            loadError = e.message ?: "تعذر الاتصال بالراوتر."
        } finally {
            isLoading = false
        }
    }

    // Refresh when the user comes back to the app.
    var firstResume by remember { mutableStateOf(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (firstResume) {
            firstResume = false
        } else if (!connectionSettings.useDemoMode) {
            refreshKey++
        }
    }

    // Refresh when the phone gets back on the router's Wi-Fi.
    var wasOnLan by remember { mutableStateOf(isOnLocalNetwork) }
    LaunchedEffect(isOnLocalNetwork) {
        if (isOnLocalNetwork && !wasOnLan && !connectionSettings.useDemoMode) {
            refreshKey++
        }
        wasOnLan = isOnLocalNetwork
    }

    fun showMessage(msg: String) {
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    if (deviceToRename != null) {
        val target = deviceToRename!!
        AlertDialog(
            onDismissRequest = { deviceToRename = null },
            icon = { Icon(Icons.Default.Edit, contentDescription = null) },
            title = { Text("تسمية الجهاز") },
            text = {
                Column {
                    Text(
                        text = "اسم مخصص للجهاز (${target.macMasked}) يُحفظ محليًا على هاتفك:",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = aliasInput,
                        onValueChange = { aliasInput = it },
                        label = { Text("الاسم المخصص (اتركه فارغًا للاستعادة)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveDeviceAlias(target.macAddress, aliasInput)
                        deviceToRename = null
                        showMessage("تم حفظ اسم الجهاز.")
                    },
                ) {
                    Text("حفظ")
                }
            },
            dismissButton = {
                TextButton(onClick = { deviceToRename = null }) {
                    Text("إلغاء")
                }
            },
        )
    }

    if (deviceToBlock != null) {
        val target = deviceToBlock!!
        AlertDialog(
            onDismissRequest = { deviceToBlock = null },
            icon = { Icon(Icons.Default.Block, contentDescription = null) },
            title = { Text("حظر الجهاز؟") },
            text = {
                Text("سيتم منع الجهاز \"${target.name}\" (${target.macMasked}) من الاتصال بالواي فاي حتى تفك حظره.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        deviceToBlock = null
                        scope.launch {
                            isBusy = true
                            client.setDeviceBlocked(target.macAddress, true)
                                .onSuccess {
                                    showMessage("تم حظر ${target.name}")
                                    refreshKey++
                                }
                                .onFailure { err ->
                                    showMessage("تعذر حظر الجهاز: ${err.message ?: "خطأ"}")
                                }
                            isBusy = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("حظر")
                }
            },
            dismissButton = {
                TextButton(onClick = { deviceToBlock = null }) {
                    Text("إلغاء")
                }
            },
        )
    }

    if (showManualBlockDialog) {
        val macValid = NetworkValidators.isValidMac(manualMacInput)
        AlertDialog(
            onDismissRequest = { showManualBlockDialog = false },
            icon = { Icon(Icons.Default.Block, contentDescription = null) },
            title = { Text("حظر جهاز يدويًا (MAC)") },
            text = {
                Column {
                    Text(
                        text = "أدخل عنوان MAC الخاص بالجهاز المراد حظره:",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(10.dp))
                    LtrTextField(
                        value = manualMacInput,
                        onValueChange = { manualMacInput = it },
                        label = "AA:BB:CC:DD:EE:FF",
                        isError = manualMacInput.isNotBlank() && !macValid,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val mac = manualMacInput.trim()
                        showManualBlockDialog = false
                        manualMacInput = ""
                        scope.launch {
                            isBusy = true
                            client.setDeviceBlocked(mac, true)
                                .onSuccess {
                                    showMessage("تم حظر العنوان $mac")
                                    refreshKey++
                                }
                                .onFailure { err ->
                                    showMessage("تعذر الحظر: ${err.message ?: "خطأ"}")
                                }
                            isBusy = false
                        }
                    },
                    enabled = macValid,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("حظر")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showManualBlockDialog = false
                    manualMacInput = ""
                }) {
                    Text("إلغاء")
                }
            },
        )
    }

    if (showReconnectDialog) {
        AlertDialog(
            onDismissRequest = { showReconnectDialog = false },
            icon = { Icon(Icons.Default.Sync, contentDescription = null) },
            title = { Text("إعادة ربط الإنترنت (تغيير IP)؟") },
            text = {
                Text(
                    if (snapshot?.isMockData == true) {
                        "أنت في وضع المعاينة التجريبي. سيتم محاكاة تغيير عنوان WAN IP فقط."
                    } else {
                        "سيتم فصل جلسة الإنترنت (PPPoE) وإعادة الاتصال خلال ~10 ثوانٍ للحصول على IP جديد دون إعادة تشغيل الراوتر بالكامل."
                    },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showReconnectDialog = false
                        scope.launch {
                            isBusy = true
                            client.reconnectWan()
                                .onSuccess {
                                    showMessage("تم إرسال أمر إعادة ربط الإنترنت.")
                                    refreshKey++
                                }
                                .onFailure { err ->
                                    showMessage("تعذر إعادة الربط: ${err.message ?: "خطأ"}")
                                }
                            isBusy = false
                        }
                    },
                ) {
                    Text("إعادة الربط")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReconnectDialog = false }) {
                    Text("إلغاء")
                }
            },
        )
    }

    if (showRebootDialog) {
        AlertDialog(
            onDismissRequest = { showRebootDialog = false },
            icon = { Icon(Icons.Default.PowerSettingsNew, contentDescription = null) },
            title = { Text("إعادة تشغيل الراوتر؟") },
            text = {
                Text(
                    if (snapshot?.isMockData == true) {
                        "أنت في وضع المعاينة التجريبي. سيتم محاكاة إعادة التشغيل فقط."
                    } else {
                        "سيتم فصل الإنترنت والواي فاي لمدة دقيقة إلى دقيقتين حتى يعيد الراوتر التشغيل."
                    },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRebootDialog = false
                        scope.launch {
                            isBusy = true
                            client.reboot()
                                .onSuccess {
                                    showMessage(
                                        if (snapshot?.isMockData == true) {
                                            "تمت محاكاة إعادة التشغيل (وضع المعاينة)."
                                        } else {
                                            "تم إرسال أمر إعادة التشغيل للراوتر."
                                        },
                                    )
                                }
                                .onFailure { err ->
                                    showMessage("فشل إعادة التشغيل: ${err.message ?: "خطأ غير معروف"}")
                                }
                            isBusy = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) {
                    Text("إعادة التشغيل")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRebootDialog = false }) {
                    Text("إلغاء")
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Router H188A",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (connectionSettings.useDemoMode) {
                                "وضع المعاينة (Demo)"
                            } else {
                                "راوتر فودافون • ${connectionSettings.gatewayIp}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (connectionSettings.useDemoMode) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.tertiary
                            },
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { hideSensitiveInfo = !hideSensitiveInfo },
                    ) {
                        Icon(
                            imageVector = if (hideSensitiveInfo) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (hideSensitiveInfo) "إظهار البيانات الحساسة" else "إخفاء البيانات الحساسة",
                        )
                    }
                    IconButton(
                        onClick = { refreshKey++ },
                        enabled = !isLoading && !isBusy,
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "تحديث")
                        }
                    }
                    IconButton(
                        onClick = { showRebootDialog = true },
                        enabled = snapshot != null && !isBusy,
                    ) {
                        Icon(Icons.Default.PowerSettingsNew, contentDescription = "إعادة تشغيل")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar {
                RouterTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = {
                            if (selectedTab != tab) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedTab = tab
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = {
                            Text(
                                text = tab.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            PullToRefreshBox(
                isRefreshing = isLoading && snapshot != null,
                onRefresh = {
                    if (!isLoading && !isBusy) refreshKey++
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                // A direct switch is cheaper than a crossfade on this SoC:
                // no second tab tree is composed and drawn during the change.
                when (val tab = selectedTab) {
                        RouterTab.OVERVIEW -> OverviewTab(
                            snapshot = snapshot,
                            listState = overviewListState,
                            isLoading = isLoading,
                            loadError = loadError,
                            hideSensitiveInfo = hideSensitiveInfo,
                            showMobileDataWarning = !connectionSettings.useDemoMode && !isOnLocalNetwork,
                            lastUpdatedLabel = lastUpdatedLabel,
                            onCopiedMessage = ::showMessage,
                            onRetry = { refreshKey++ },
                            onOpenSettings = { selectedTab = RouterTab.SETTINGS },
                            onReconnectClick = { showReconnectDialog = true },
                            onRebootClick = { showRebootDialog = true },
                        )

                        RouterTab.WIFI -> WifiTab(
                            snapshot = snapshot,
                            listState = wifiListState,
                            isBusy = isBusy,
                            isLoading = isLoading,
                            loadError = loadError,
                            onRetry = { refreshKey++ },
                            saveSuccessCount = wifiSaveCount,
                            onCopiedMessage = ::showMessage,
                            onSaveWifi = { update ->
                                scope.launch {
                                    isBusy = true
                                    client.updateWifi(update)
                                        .onSuccess {
                                            wifiSaveCount++
                                            showMessage("تم تحديث إعدادات الواي فاي بنجاح.")
                                            refreshKey++
                                        }
                                        .onFailure { err ->
                                            showMessage("تعذر الحفظ: ${err.message ?: "خطأ غير معروف"}")
                                        }
                                    isBusy = false
                                }
                            },
                        )

                        RouterTab.DEVICES_DNS -> DevicesAndDnsTab(
                            snapshot = snapshot,
                            listState = devicesListState,
                            gatewayIp = connectionSettings.gatewayIp,
                            deviceAliases = deviceAliases,
                            isBusy = isBusy,
                            isLoading = isLoading,
                            loadError = loadError,
                            onRetry = { refreshKey++ },
                            hideSensitiveInfo = hideSensitiveInfo,
                            onCopiedMessage = ::showMessage,
                            onManualBlockClick = { showManualBlockDialog = true },
                            onRenameDevice = { device ->
                                deviceToRename = device
                                aliasInput = deviceAliases[NetworkValidators.normalizeMac(device.macAddress)] ?: ""
                            },
                            onToggleBlock = { device, block ->
                                if (block) {
                                    deviceToBlock = device
                                } else {
                                    scope.launch {
                                        isBusy = true
                                        client.setDeviceBlocked(device.macAddress, false)
                                            .onSuccess {
                                                showMessage("تم فك حظر ${device.name}")
                                                refreshKey++
                                            }
                                            .onFailure { err ->
                                                showMessage("تعذر فك الحظر: ${err.message ?: "خطأ"}")
                                            }
                                        isBusy = false
                                    }
                                }
                            },
                            onApplyDns = { primary, secondary ->
                                scope.launch {
                                    isBusy = true
                                    client.updateDns(primary, secondary)
                                        .onSuccess {
                                            showMessage("تم تحديث DNS إلى $primary")
                                            refreshKey++
                                        }
                                        .onFailure { err ->
                                            showMessage("تعذر تحديث DNS: ${err.message ?: "خطأ"}")
                                        }
                                    isBusy = false
                                }
                            },
                        )

                        RouterTab.SETTINGS -> SettingsTab(
                            connectionSettings = connectionSettings,
                            listState = settingsListState,
                            isBusy = isBusy,
                            testResultMessage = testResultMessage,
                            onSaveAndTest = { ip, user, pass, demo ->
                                testResultMessage = null
                                onSaveConnectionSettings(ip, user, pass, demo)
                                if (demo) {
                                    showMessage("تم تفعيل وضع المعاينة التجريبي.")
                                } else {
                                    showMessage("تم حفظ الإعدادات وتحديث الاتصال.")
                                }
                            },
                            onTestConnection = { ip, user, pass, demo ->
                                scope.launch {
                                    isBusy = true
                                    testResultMessage = null
                                    onTestConnectionDraft(ip, user, pass, demo)
                                        .onSuccess { st: RouterStatus ->
                                            testResultMessage = "نجح الاتصال: ${st.model} (${st.firmware}) • وقت التشغيل ${st.uptime}"
                                        }
                                        .onFailure { err ->
                                            testResultMessage = "فشل الاختبار: ${err.message ?: "تعذر الوصول للراوتر"}"
                                        }
                                    isBusy = false
                                }
                            },
                            onThemeModeChange = onThemeModeChange,
                            onClearPassword = {
                                onClearSavedPassword()
                                showMessage("تم مسح كلمة السر المحفوظة.")
                            },
                            onRebootClick = { showRebootDialog = true },
                        )
                }
            }
        }
    }
}

@Composable
private fun OverviewTab(
    snapshot: RouterSnapshot?,
    listState: LazyListState,
    isLoading: Boolean,
    loadError: String?,
    hideSensitiveInfo: Boolean,
    showMobileDataWarning: Boolean,
    lastUpdatedLabel: String?,
    onCopiedMessage: (String) -> Unit,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onReconnectClick: () -> Unit,
    onRebootClick: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (showMobileDataWarning) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Wifi,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "الهاتف غير متصل بالواي فاي",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = "أنت تستخدم بيانات الموبايل (LTE) حاليًا. اتصل بشبكة واي فاي الراوتر للوصول إليه محليًا.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }
        }

        if (snapshot?.isMockData == true) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "وضع المعاينة التجريبي",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = "هذه بيانات تجريبية. للاتصال براوتر فودافون الحقيقي افتح الإعدادات.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        TextButton(onClick = onOpenSettings) {
                            Text("الإعدادات")
                        }
                    }
                }
            }
        }

        if (loadError != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "تعذر الاتصال بالراوتر",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = loadError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onRetry, enabled = !isLoading) {
                                Text("إعادة المحاولة")
                            }
                            OutlinedButton(onClick = onOpenSettings) {
                                Text("إعدادات الاتصال")
                            }
                        }
                    }
                }
            }
        }

        if (snapshot == null && isLoading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("جارٍ قراءة بيانات الراوتر…")
                    }
                }
            }
            return@LazyColumn
        }

        val data = snapshot ?: return@LazyColumn
        val health = data.dsl.evaluateHealth()

        if (!data.isMockData && !data.status.firmware.contains("H188A", ignoreCase = true)) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "الفيرموير غير مطابق",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = "الراوتر المتصل ليس H188A V2.1.1P9N3_VDF. بعض الإعدادات قد لا تعمل.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionCard(title = "حالة الراوتر") {
                val wanOnline = data.status.wanIp != "--"
                Text(
                    text = if (wanOnline) "● الإنترنت متصل" else "● لا يوجد اتصال بالإنترنت",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (wanOnline) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                LabelValue("الموديل", data.status.model)
                LabelValue("الفيرموير", data.status.firmware, ltrValue = true)
                LabelValue("الحالة", data.status.connectionState)
                lastUpdatedLabel?.let { LabelValue("آخر تحديث", it, ltrValue = true) }
                LabelValue("وقت التشغيل", data.status.uptime, ltrValue = true)
                LabelValue("السيريال", data.status.serialNumber, ltrValue = true)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        LabelValue(
                            "WAN IP",
                            if (hideSensitiveInfo) data.status.wanIpMasked else data.status.wanIp,
                            ltrValue = true,
                        )
                    }
                    if (data.status.wanIp != "--") {
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(data.status.wanIp))
                                onCopiedMessage("تم نسخ WAN IP")
                            },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "نسخ WAN IP",
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionCard(title = "خط الإنترنت (DSL / VDSL)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SpeedMetricCard(
                        title = "التنزيل",
                        speedMbps = data.dsl.downstreamMbps,
                        maxMbps = data.dsl.maxDownstreamMbps,
                        icon = Icons.Default.ArrowDownward,
                        modifier = Modifier.weight(1f),
                    )
                    SpeedMetricCard(
                        title = "الرفع",
                        speedMbps = data.dsl.upstreamMbps,
                        maxMbps = data.dsl.maxUpstreamMbps,
                        icon = Icons.Default.ArrowUpward,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                LabelValue("حالة الخط", data.dsl.lineStatus, ltrValue = true)
                LabelValue("التعديل (Modulation)", data.dsl.modulation, ltrValue = true)
                LabelValue("هامش الضوضاء (SNR تنزيل)", "${data.dsl.noiseMarginDb} dB (${health.snrLabel})", ltrValue = true)
                if (data.dsl.upstreamNoiseMarginDb > 0.0) {
                    LabelValue("هامش الضوضاء (SNR رفع)", "${data.dsl.upstreamNoiseMarginDb} dB", ltrValue = true)
                }
                LabelValue("التوهين (تنزيل)", "${data.dsl.attenuationDb} dB", ltrValue = true)
                if (data.dsl.upstreamAttenuationDb > 0.0) {
                    LabelValue("التوهين (رفع)", "${data.dsl.upstreamAttenuationDb} dB", ltrValue = true)
                }
                if (data.dsl.crcErrors > 0) {
                    LabelValue("أخطاء CRC", data.dsl.crcErrors.toString(), ltrValue = true)
                }
            }
        }

        item {
            SectionCard(title = "تشخيص جودة الخط (${health.score}/100 • ${health.overallLabel})") {
                LinearProgressIndicator(
                    progress = { health.score / 100f },
                    modifier = Modifier.fillMaxWidth(),
                    color = when {
                        health.score >= 85 -> MaterialTheme.colorScheme.tertiary
                        health.score >= 60 -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.error
                    },
                )
                Spacer(Modifier.height(10.dp))
                LabelValue("تقييم SNR", health.snrLabel)
                LabelValue("تقييم التوهين", health.attenuationLabel)
                Spacer(Modifier.height(6.dp))
                health.notes.forEach { note ->
                    Text(
                        text = "• $note",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }
        }

        item {
            SectionCard(title = "ملخص سريع") {
                LabelValue("شبكة 2.4 GHz", data.wifi.ssid, ltrValue = true)
                data.wifi.ssid5g?.let { ssid5 ->
                    LabelValue(
                        "شبكة 5 GHz",
                        if (data.wifi.enabled5g) ssid5 else "$ssid5 (معطلة)",
                        ltrValue = true,
                    )
                }
                val onlineCount = data.devices.count { it.isOnline && !it.isBlocked }
                LabelValue("الأجهزة المتصلة", "$onlineCount / ${data.wifi.maxDevices}")
                LabelValue("DNS الأساسي", data.primaryDns, ltrValue = true)
                LabelValue("استهلاك الجلسة", formatUsage(data.usageTodayMb), ltrValue = true)
                if (data.rxMb > 0 || data.txMb > 0) {
                    LabelValue(
                        "تفاصيل الاستهلاك",
                        "↓ ${formatUsage(data.rxMb)}  •  ↑ ${formatUsage(data.txMb)}",
                        ltrValue = true,
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onReconnectClick,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("تغيير IP")
                }
                Button(
                    onClick = onRebootClick,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                ) {
                    Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("إعادة التشغيل")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WifiTab(
    snapshot: RouterSnapshot?,
    listState: LazyListState,
    isBusy: Boolean,
    isLoading: Boolean,
    loadError: String?,
    onRetry: () -> Unit,
    saveSuccessCount: Int,
    onCopiedMessage: (String) -> Unit,
    onSaveWifi: (WifiUpdate) -> Unit,
) {
    if (snapshot == null) {
        TabPlaceholder(isLoading = isLoading, loadError = loadError, onRetry = onRetry)
        return
    }
    val wifi = snapshot.wifi
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var ssid by remember(wifi?.ssid) { mutableStateOf(wifi?.ssid ?: "") }
    var newPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var wifiEnabled by remember(wifi?.enabled) { mutableStateOf(wifi?.enabled ?: true) }
    var hiddenSsid by remember(wifi?.hidden) { mutableStateOf(wifi?.hidden ?: false) }
    var selectedChannel by remember(wifi?.channel) { mutableStateOf(wifi?.channel ?: "Auto") }
    var selectedPower by remember(wifi?.signalPercent) {
        mutableIntStateOf(
            listOf(20, 40, 60, 80, 100).minByOrNull { kotlin.math.abs(it - (wifi?.signalPercent ?: 100)) } ?: 100,
        )
    }
    var ssid5g by remember(wifi?.ssid5g) { mutableStateOf(wifi?.ssid5g ?: "") }
    var enabled5g by remember(wifi?.enabled5g) { mutableStateOf(wifi?.enabled5g ?: false) }
    var selectedChannel5g by remember(wifi?.channel5g) { mutableStateOf(wifi?.channel5g ?: "Auto") }
    var hidden5g by remember(wifi?.hidden5g) { mutableStateOf(wifi?.hidden5g ?: false) }
    var password5g by remember { mutableStateOf("") }
    var showPassword5g by remember { mutableStateOf(false) }
    var maxDevices by remember(wifi?.maxDevices) { mutableFloatStateOf((wifi?.maxDevices ?: 32).toFloat()) }
    var selectedSpeedLimit by remember(wifi?.speedLimitMbps) { mutableStateOf(wifi?.speedLimitMbps) }

    LaunchedEffect(saveSuccessCount) {
        if (saveSuccessCount > 0) {
            newPassword = ""
            password5g = ""
        }
    }

    val speedOptions = SpeedLimitOptions
    val channelOptions = ChannelOptions24g
    val channel5gOptions = ChannelOptions5g
    val powerOptions = PowerOptions

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            SectionCard(title = "شبكة 2.4 GHz") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "تشغيل شبكة 2.4 GHz",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "القناة: ${wifi?.channel ?: "Auto"} • قوة الإشارة: ${wifi?.signalPercent ?: 100}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = wifiEnabled,
                        onCheckedChange = { wifiEnabled = it },
                    )
                }

                Spacer(Modifier.height(12.dp))

                LtrTextField(
                    value = ssid,
                    onValueChange = { ssid = it },
                    label = "اسم الشبكة (SSID)",
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(10.dp))

                LtrTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    label = "كلمة سر جديدة (اختياري — اتركها فارغة للإبقاء)",
                    visualTransformation = if (showPassword) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "إظهار/إخفاء",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "إخفاء اسم الشبكة (Hidden SSID)",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = hiddenSsid,
                        onCheckedChange = { hiddenSsid = it },
                    )
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Text(
                    text = "قناة البث (Channel)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(6.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(channelOptions) { ch ->
                        FilterChip(
                            selected = selectedChannel.equals(ch, ignoreCase = true),
                            onClick = { selectedChannel = ch },
                            label = { Text(if (ch == "Auto") "تلقائي" else "Ch $ch") },
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "قوة الإشارة (Tx Power)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    powerOptions.forEach { power ->
                        FilterChip(
                            selected = selectedPower == power,
                            onClick = { selectedPower = power },
                            label = { Text("$power%") },
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val qrPayload = if (newPassword.isNotEmpty()) {
                                "WIFI:T:WPA;S:${ssid.trim()};P:$newPassword;H:$hiddenSsid;;"
                            } else {
                                "SSID: ${ssid.trim()}"
                            }
                            clipboard.setText(AnnotatedString(qrPayload))
                            onCopiedMessage(
                                if (newPassword.isNotEmpty()) "تم نسخ بيانات الواي فاي بصيغة QR" else "تم نسخ اسم الشبكة",
                            )
                        },
                        enabled = ssid.isNotBlank(),
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (newPassword.isNotEmpty()) "نسخ (QR)" else "نسخ الاسم")
                    }
                    OutlinedButton(
                        onClick = {
                            val shareText = buildString {
                                append("الشبكة: ${ssid.trim()}")
                                if (newPassword.isNotEmpty()) {
                                    append("\nكلمة السر: $newPassword")
                                }
                            }
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(intent, "مشاركة بيانات الواي فاي"))
                        },
                        enabled = ssid.isNotBlank(),
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("مشاركة")
                    }
                }
            }
        }

        if (wifi?.ssid5g != null || snapshot?.isMockData == true) {
            item {
                SectionCard(title = "شبكة 5 GHz (السرعة العالية)") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "تشغيل شبكة 5 GHz",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "مناسبة للألعاب والبث القريب • القناة: ${wifi?.channel5g ?: "Auto"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = enabled5g,
                            onCheckedChange = { enabled5g = it },
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    LtrTextField(
                        value = ssid5g,
                        onValueChange = { ssid5g = it },
                        label = "اسم شبكة 5 GHz",
                        enabled = enabled5g,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(Modifier.height(8.dp))

                    LtrTextField(
                        value = password5g,
                        onValueChange = { password5g = it },
                        label = "كلمة سر 5 GHz (اختياري)",
                        enabled = enabled5g,
                        visualTransformation = if (showPassword5g) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(onClick = { showPassword5g = !showPassword5g }) {
                                Icon(
                                    imageVector = if (showPassword5g) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = "إظهار/إخفاء",
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "إخفاء شبكة 5 GHz (Hidden SSID)",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Switch(
                            checked = hidden5g,
                            onCheckedChange = { hidden5g = it },
                            enabled = enabled5g,
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "قناة 5 GHz",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(6.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(channel5gOptions) { ch ->
                            FilterChip(
                                selected = selectedChannel5g.equals(ch, ignoreCase = true),
                                onClick = { selectedChannel5g = ch },
                                enabled = enabled5g,
                                label = { Text(if (ch == "Auto") "تلقائي" else "Ch $ch") },
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionCard(title = "حد الأجهزة والسرعة") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("الحد الأقصى للأجهزة المتصلة")
                    AssistChip(
                        onClick = {},
                        label = { Text("${maxDevices.roundToInt()} جهاز") },
                    )
                }
                Slider(
                    value = maxDevices,
                    onValueChange = { maxDevices = it },
                    valueRange = 1f..64f,
                    steps = 62,
                )

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Speed,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "تحديد سرعة الواي فاي",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    speedOptions.forEach { limit ->
                        FilterChip(
                            selected = selectedSpeedLimit == limit,
                            onClick = { selectedSpeedLimit = limit },
                            label = {
                                Text(if (limit == null) "بدون حد" else "$limit Mbps")
                            },
                        )
                    }
                }
            }
        }

        item {
            Button(
                onClick = {
                    onSaveWifi(
                        WifiUpdate(
                            ssid = ssid,
                            password = newPassword.takeIf { it.isNotEmpty() },
                            maxDevices = maxDevices.roundToInt(),
                            speedLimitMbps = selectedSpeedLimit,
                            enabled = wifiEnabled,
                            signalPercent = selectedPower,
                            channel = selectedChannel,
                            hidden = hiddenSsid,
                            ssid5g = ssid5g.takeIf { it.isNotBlank() },
                            password5g = password5g.takeIf { it.isNotEmpty() },
                            enabled5g = enabled5g,
                            channel5g = selectedChannel5g,
                            hidden5g = hidden5g,
                        ),
                    )
                },
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("حفظ إعدادات الواي فاي")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DevicesAndDnsTab(
    snapshot: RouterSnapshot?,
    listState: LazyListState,
    gatewayIp: String,
    deviceAliases: Map<String, String>,
    isBusy: Boolean,
    isLoading: Boolean,
    loadError: String?,
    onRetry: () -> Unit,
    hideSensitiveInfo: Boolean,
    onCopiedMessage: (String) -> Unit,
    onManualBlockClick: () -> Unit,
    onRenameDevice: (ConnectedDevice) -> Unit,
    onToggleBlock: (ConnectedDevice, Boolean) -> Unit,
    onApplyDns: (String, String) -> Unit,
) {
    if (snapshot == null) {
        TabPlaceholder(isLoading = isLoading, loadError = loadError, onRetry = onRetry)
        return
    }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var deviceFilter by rememberSaveable { mutableStateOf(DeviceFilter.ALL) }
    var primaryDns by remember(snapshot?.primaryDns) {
        mutableStateOf(snapshot?.primaryDns?.takeUnless { it == "—" } ?: "")
    }
    var secondaryDns by remember(snapshot?.secondaryDns) {
        mutableStateOf(snapshot?.secondaryDns?.takeUnless { it == "—" } ?: "")
    }
    var pingResults by remember { mutableStateOf<List<PingTargetResult>>(emptyList()) }
    var isPinging by remember { mutableStateOf(false) }

    val allDevices = snapshot?.devices.orEmpty()
    val devices = remember(allDevices, deviceAliases, deviceFilter, searchQuery) {
        allDevices.filter { dev ->
            val alias = deviceAliases[NetworkValidators.normalizeMac(dev.macAddress)]
            val displayName = alias ?: dev.name
            val matchesFilter = when (deviceFilter) {
                DeviceFilter.ALL -> true
                DeviceFilter.ONLINE -> dev.isOnline && !dev.isBlocked
                DeviceFilter.BLOCKED -> dev.isBlocked
            }
            val matchesSearch = searchQuery.isBlank() ||
                displayName.contains(searchQuery, ignoreCase = true) ||
                dev.name.contains(searchQuery, ignoreCase = true) ||
                dev.ipMasked.contains(searchQuery, ignoreCase = true) ||
                dev.macMasked.contains(searchQuery, ignoreCase = true) ||
                dev.macAddress.contains(searchQuery, ignoreCase = true)
            matchesFilter && matchesSearch
        }
    }

    val primaryValid = primaryDns.isBlank() || NetworkValidators.isValidIpv4(primaryDns)
    val secondaryValid = secondaryDns.isBlank() || NetworkValidators.isValidIpv4(secondaryDns)

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            SectionCard(title = "الأجهزة (${allDevices.size})") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث بالاسم أو IP أو MAC") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        val onlineCount = allDevices.count { it.isOnline && !it.isBlocked }
                        val blockedCount = allDevices.count { it.isBlocked }
                        DeviceFilter.entries.forEach { filter ->
                            val count = when (filter) {
                                DeviceFilter.ALL -> allDevices.size
                                DeviceFilter.ONLINE -> onlineCount
                                DeviceFilter.BLOCKED -> blockedCount
                            }
                            FilterChip(
                                selected = deviceFilter == filter,
                                onClick = { deviceFilter = filter },
                                label = { Text("${filter.label} ($count)") },
                            )
                        }
                    }
                    IconButton(
                        onClick = onManualBlockClick,
                        enabled = !isBusy,
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "حظر MAC يدويًا",
                        )
                    }
                }
            }
        }

        if (devices.isEmpty()) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "لا توجد أجهزة مطابقة.",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(devices, key = { it.macAddress }, contentType = { "device" }) { device ->
                val alias = deviceAliases[NetworkValidators.normalizeMac(device.macAddress)]
                val displayName = alias ?: device.name
                val displayedMac = if (hideSensitiveInfo) device.macMasked else device.macAddress
                val deviceIcon = when {
                    device.isBlocked -> Icons.Default.Block
                    device.connectionType.contains("LAN", ignoreCase = true) -> Icons.Default.Lan
                    device.connectionType.contains("Wi-Fi", ignoreCase = true) -> Icons.Default.Wifi
                    else -> Icons.Default.Devices
                }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = deviceIcon,
                            contentDescription = null,
                            tint = if (device.isBlocked) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = "${device.connectionType} • ${device.ipMasked}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = displayedMac,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        IconButton(
                            onClick = { onRenameDevice(device) },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "تسمية الجهاز",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(device.macAddress))
                                onCopiedMessage("تم نسخ MAC: ${device.macAddress}")
                            },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "نسخ MAC",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        OutlinedButton(
                            onClick = { onToggleBlock(device, !device.isBlocked) },
                            enabled = !isBusy,
                        ) {
                            Text(if (device.isBlocked) "فك الحظر" else "حظر")
                        }
                    }
                }
            }
        }

        item {
            SectionCard(title = "إعدادات DNS السريعة") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "اختر DNS جاهز بضغطة واحدة",
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    DnsPresets.all.forEach { preset ->
                        val selected = primaryDns.trim() == preset.primary
                        FilterChip(
                            selected = selected,
                            onClick = {
                                primaryDns = preset.primary
                                secondaryDns = preset.secondary
                            },
                            label = { Text(preset.name) },
                        )
                    }
                }
                DnsPresets.all.firstOrNull { it.primary == primaryDns.trim() }?.let { activePreset ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = activePreset.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }

                Spacer(Modifier.height(10.dp))
                LtrTextField(
                    value = primaryDns,
                    onValueChange = { primaryDns = it },
                    label = "DNS الأساسي",
                    keyboardType = KeyboardType.Number,
                    isError = !primaryValid,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                LtrTextField(
                    value = secondaryDns,
                    onValueChange = { secondaryDns = it },
                    label = "DNS الاحتياطي",
                    keyboardType = KeyboardType.Number,
                    isError = !secondaryValid,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { onApplyDns(primaryDns.trim(), secondaryDns.trim()) },
                    enabled = !isBusy && primaryDns.isNotBlank() && primaryValid && secondaryValid,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("تطبيق إعدادات DNS")
                }
            }
        }

        item {
            SectionCard(title = "فحص سرعة الاستجابة (Ping)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.NetworkCheck,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "قياس زمن الوصول للراوتر والإنترنت",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                if (pingResults.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    pingResults.forEach { res ->
                        val valueText = if (res.reachable && res.latencyMs != null) {
                            "${res.host} • ${res.latencyMs} ms"
                        } else {
                            "${res.host} • غير متاح"
                        }
                        LabelValue(res.label, valueText, ltrValue = true)
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            isPinging = true
                            pingResults = NetworkDiagnostics.measureLatencies(gatewayIp)
                            isPinging = false
                        }
                    },
                    enabled = !isPinging,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (isPinging) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("جارٍ الفحص…")
                    } else {
                        Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("بدء فحص الاستجابة")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsTab(
    connectionSettings: RouterConnectionSettings,
    listState: LazyListState,
    isBusy: Boolean,
    testResultMessage: String?,
    onSaveAndTest: (
        gatewayIp: String,
        username: String,
        newPassword: String?,
        useDemoMode: Boolean,
    ) -> Unit,
    onTestConnection: (
        gatewayIp: String,
        username: String,
        typedPassword: String?,
        useDemoMode: Boolean,
    ) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onClearPassword: () -> Unit,
    onRebootClick: () -> Unit,
) {
    val context = LocalContext.current
    var useDemoMode by remember(connectionSettings.useDemoMode) {
        mutableStateOf(connectionSettings.useDemoMode)
    }
    var gatewayIp by remember(connectionSettings.gatewayIp) {
        mutableStateOf(connectionSettings.gatewayIp)
    }
    var username by remember(connectionSettings.username) {
        mutableStateOf(connectionSettings.username)
    }
    var passwordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val gatewayValid = NetworkValidators.isValidIpv4(gatewayIp)
    val gatewayPresets = GatewayPresets

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            SectionCard(title = "الاتصال براوتر فودافون H188A") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "وضع المعاينة التجريبي (Demo)",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "عطّله للاتصال الفعلي بالراوتر عبر الشبكة المحلية",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = useDemoMode,
                        onCheckedChange = { useDemoMode = it },
                    )
                }

                Spacer(Modifier.height(12.dp))

                LtrTextField(
                    value = gatewayIp,
                    onValueChange = { gatewayIp = it },
                    label = "عنوان الراوتر (Gateway IP)",
                    keyboardType = KeyboardType.Number,
                    enabled = !useDemoMode,
                    isError = !useDemoMode && !gatewayValid,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!useDemoMode) {
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        gatewayPresets.forEach { presetIp ->
                            FilterChip(
                                selected = gatewayIp.trim() == presetIp,
                                onClick = { gatewayIp = presetIp },
                                label = { Text(presetIp) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                LtrTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = "اسم المستخدم (مثل vodafone)",
                    enabled = !useDemoMode,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                LtrTextField(
                    value = passwordInput,
                    onValueChange = { passwordInput = it },
                    label = if (connectionSettings.hasSavedPassword) {
                        "كلمة سر جديدة (محفوظة مشفرة — اتركها فارغة للإبقاء)"
                    } else {
                        "كلمة سر الراوتر"
                    },
                    enabled = !useDemoMode,
                    visualTransformation = if (showPassword) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "إظهار/إخفاء",
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (connectionSettings.hasSavedPassword) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "كلمة السر مشفرة محليًا عبر Android Keystore",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = onClearPassword) {
                            Text("مسح")
                        }
                    }
                }

                if (testResultMessage != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = testResultMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (testResultMessage.startsWith("نجح")) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            onSaveAndTest(
                                gatewayIp.trim(),
                                username.trim(),
                                passwordInput.takeIf { it.isNotEmpty() },
                                useDemoMode,
                            )
                            passwordInput = ""
                        },
                        enabled = !isBusy && (useDemoMode || gatewayValid),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (useDemoMode) "حفظ وضع المعاينة" else "حفظ واتصال")
                    }
                    OutlinedButton(
                        onClick = {
                            onTestConnection(
                                gatewayIp.trim(),
                                username.trim(),
                                passwordInput.takeIf { it.isNotEmpty() },
                                useDemoMode,
                            )
                        },
                        enabled = !isBusy && (useDemoMode || gatewayValid),
                    ) {
                        Text("اختبار")
                    }
                }
            }
        }

        item {
            SectionCard(title = "المظهر") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = connectionSettings.themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            label = { Text(mode.label) },
                        )
                    }
                }
            }
        }

        item {
            SectionCard(title = "إجراءات النظام") {
                Button(
                    onClick = onRebootClick,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.PowerSettingsNew, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("إعادة تشغيل الراوتر")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        val targetIp = gatewayIp.trim().takeIf { NetworkValidators.isValidIpv4(it) }
                            ?: RouterConnectionSettings.DEFAULT_GATEWAY_IP
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("http://$targetIp"))
                        context.startActivity(intent)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("فتح صفحة الراوتر في المتصفح")
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("ضبط المصنع (المرحلة الثانية)")
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("إعداد ISP (المرحلة الثانية)")
                }
            }
        }

        item {
            SectionCard(title = "حول التطبيق") {
                LabelValue("الإصدار", BuildConfig.VERSION_NAME, ltrValue = true)
                LabelValue("الجهاز المستهدف", "Vodafone ZTE ZXHN H188A", ltrValue = true)
                LabelValue("الفيرموير", "H188A V2.1.1P9N3_VDF", ltrValue = true)
            }
        }
    }
}

@Composable
private fun TabPlaceholder(
    isLoading: Boolean,
    loadError: String?,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (isLoading) {
            CircularProgressIndicator()
            Spacer(Modifier.height(14.dp))
            Text("جارٍ قراءة بيانات الراوتر…", style = MaterialTheme.typography.titleSmall)
        } else {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(32.dp),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "لا توجد بيانات من الراوتر",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            if (loadError != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = loadError,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(14.dp))
            OutlinedButton(onClick = onRetry) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("إعادة المحاولة")
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            content()
        }
    }
}

@Composable
private fun SpeedMetricCard(
    title: String,
    speedMbps: Double,
    maxMbps: Double,
    icon: ImageVector,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(title, style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.height(6.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = "$speedMbps Mbps",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (maxMbps > 0.0) {
                    Text(
                        text = "Max: $maxMbps Mbps",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    val targetRatio = (speedMbps / maxMbps).toFloat().coerceIn(0f, 1f)
                    val animatedRatio by animateFloatAsState(
                        targetValue = targetRatio,
                        animationSpec = tween(durationMillis = 350),
                        label = "speed_ratio",
                    )
                    LinearProgressIndicator(
                        progress = { animatedRatio },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun LabelValue(
    label: String,
    value: String,
    ltrValue: Boolean = false,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (ltrValue) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun LtrTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isError: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            enabled = enabled,
            isError = isError,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            visualTransformation = visualTransformation,
            trailingIcon = trailingIcon,
            modifier = modifier,
        )
    }
}

private fun formatUsage(mb: Int): String {
    return when {
        mb >= 1024 * 1024 -> {
            val tb = kotlin.math.round((mb / (1024.0 * 1024.0)) * 100.0) / 100.0
            "$tb TB"
        }
        mb >= 1024 -> {
            val gb = kotlin.math.round((mb / 1024.0) * 100.0) / 100.0
            "$gb GB"
        }
        else -> "$mb MB"
    }
}
