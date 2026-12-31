package com.ahmedsameh.routerh188a.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ahmedsameh.routerh188a.data.ConnectedDevice
import com.ahmedsameh.routerh188a.data.LanScanState
import com.ahmedsameh.routerh188a.data.LanScanner
import com.ahmedsameh.routerh188a.data.NetworkDiagnostics
import com.ahmedsameh.routerh188a.data.NetworkValidators
import com.ahmedsameh.routerh188a.data.OpenPortResult
import com.ahmedsameh.routerh188a.data.PingSummary
import com.ahmedsameh.routerh188a.data.PingTargetResult
import com.ahmedsameh.routerh188a.data.RouterClient
import com.ahmedsameh.routerh188a.data.RouterConnectionSettings
import com.ahmedsameh.routerh188a.data.RouterSnapshot
import com.ahmedsameh.routerh188a.data.RouterStatus
import com.ahmedsameh.routerh188a.data.SecureCredentialsStore
import com.ahmedsameh.routerh188a.data.ThemeMode
import com.ahmedsameh.routerh188a.data.WifiUpdate
import com.ahmedsameh.routerh188a.data.ZteH188aClient
import com.ahmedsameh.routerh188a.data.ZteRouterSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class RouterTab(val label: String) {
    OVERVIEW("الرئيسية"),
    WIFI("الواي فاي"),
    DEVICES_DNS("الأجهزة وDNS"),
    SETTINGS("الإعدادات"),
}

data class RouterUiState(
    val selectedTab: RouterTab = RouterTab.OVERVIEW,
    val connectionSettings: RouterConnectionSettings = RouterConnectionSettings(),
    val deviceAliases: Map<String, String> = emptyMap(),
    val snapshot: RouterSnapshot? = null,
    val isLoading: Boolean = false,
    val isBusy: Boolean = false,
    val loadError: String? = null,
    val configurationError: String? = null,
    val hideSensitiveInfo: Boolean = true,
    val testResultMessage: String? = null,
    val testResultIsSuccess: Boolean? = null,
    val pingResults: List<PingTargetResult> = emptyList(),
    val pingSummaries: List<PingSummary> = emptyList(),
    val isPinging: Boolean = false,
    val lanScanState: LanScanState = LanScanState(),
    val isScanningLan: Boolean = false,
    val lanScanError: String? = null,
    val portScanHost: String? = null,
    val portScanResults: List<OpenPortResult> = emptyList(),
    val isScanningPorts: Boolean = false,
    val portScanError: String? = null,
    val wifiSaveCount: Int = 0,
    val writesEnabled: Boolean = false,
    val authFailureLatched: Boolean = false,
    val manualLogoutLatched: Boolean = false,
    val lastUpdatedTimeMs: Long? = null,
)

internal data class AutoRefreshGateInput(
    val onboardingCompleted: Boolean,
    val isBusy: Boolean,
    val isLoading: Boolean,
    val hasActiveClient: Boolean,
    val isOnLocalNetwork: Boolean,
    val isAuthFailureLatched: Boolean,
    val isManualLogoutLatched: Boolean = false,
)

internal fun shouldAutoRefresh(input: AutoRefreshGateInput): Boolean =
    input.onboardingCompleted &&
        !input.isBusy &&
        !input.isLoading &&
        input.hasActiveClient &&
        input.isOnLocalNetwork &&
        !input.isAuthFailureLatched &&
        !input.isManualLogoutLatched

internal fun reduceRefreshFailure(
    current: RouterUiState,
    error: Throwable,
    gatewayIp: String,
): RouterUiState = when (error) {
    is TimeoutCancellationException -> current.copy(
        isLoading = false,
        loadError = ZteH188aClient.formatSnapshotTimeoutMessage(),
    )
    is ZteRouterSession.RouterAuthException -> current.copy(
        isLoading = false,
        authFailureLatched = error.shouldLatch,
        loadError = ZteH188aClient.describeNetworkError(error, gatewayIp),
    )
    else -> current.copy(
        isLoading = false,
        loadError = ZteH188aClient.describeNetworkError(error, gatewayIp),
    )
}

internal fun resolveDraftPassword(
    savedGatewayIp: String,
    draftGatewayIp: String,
    typedPassword: String?,
    savedPasswordLoader: () -> String,
): String {
    if (!typedPassword.isNullOrEmpty()) return typedPassword
    if (draftGatewayIp.trim().equals(savedGatewayIp.trim(), ignoreCase = true)) {
        return savedPasswordLoader()
    }
    throw IllegalArgumentException(
        "عند اختبار عنوان بوابة مختلف، أدخل كلمة سر الراوتر يدويًا لحماية بياناتك.",
    )
}

internal fun validateSaveConnectionSettings(
    previousGatewayIp: String,
    nextGatewayIp: String,
    newPassword: String?,
): String? {
    val cleanPrev = previousGatewayIp.trim()
    val cleanNext = nextGatewayIp.trim().ifEmpty {
        com.ahmedsameh.routerh188a.data.RouterConnectionSettings.DEFAULT_GATEWAY_IP
    }
    val gatewayChanged = !cleanPrev.equals(cleanNext, ignoreCase = true)
    if (gatewayChanged && newPassword.isNullOrEmpty()) {
        return "عند تغيير عنوان البوابة، يجب إدخال كلمة سر الراوتر يدويًا حتى لا تُرسل كلمة السر المحفوظة لعنوان جديد."
    }
    return null
}

internal suspend fun runDraftConnectionTest(client: RouterClient): Result<RouterStatus> = try {
    client.testConnection()
} finally {
    withContext(NonCancellable) {
        runCatching { client.logout() }
    }
}

class RouterViewModel(application: Application) : AndroidViewModel(application) {

    private val credentialsStore = SecureCredentialsStore(application.applicationContext)
    private var activeClient: RouterClient? = null
    private var loadJob: Job? = null
    private var autoRefreshJob: Job? = null
    private var pingJob: Job? = null
    private var lanScanJob: Job? = null
    private var portScanJob: Job? = null
    private var isForeground: Boolean = false

    private val _uiState = MutableStateFlow(
        RouterUiState(
            connectionSettings = credentialsStore.loadSettings(),
            deviceAliases = credentialsStore.loadDeviceAliases(),
        ),
    )
    val uiState: StateFlow<RouterUiState> = _uiState.asStateFlow()

    val isOnLocalNetwork: StateFlow<Boolean> = NetworkDiagnostics
        .observeIsOnLocalNetwork(application.applicationContext)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    init {
        val initial = _uiState.value.connectionSettings
        rebuildClient(initial)
        if (initial.onboardingCompleted) {
            refresh(resetSnapshot = false)
        }
    }

    fun onAppForeground() {
        isForeground = true
        if (_uiState.value.connectionSettings.onboardingCompleted) {
            startAutoRefreshLoop()
        }
    }

    fun onAppBackground(isChangingConfigurations: Boolean = false) {
        isForeground = false
        autoRefreshJob?.cancel()
        autoRefreshJob = null
        if (isChangingConfigurations) return
        // Drop the router session when the app leaves the foreground so a
        // captured session token is not left live in memory.
        val client = activeClient
        if (client != null) {
            viewModelScope.launch {
                runCatching { client.logout() }
            }
        }
    }

    private fun startAutoRefreshLoop() {
        autoRefreshJob?.cancel()
        autoRefreshJob = viewModelScope.launch {
            while (isForeground) {
                delay(AUTO_REFRESH_INTERVAL_MS)
                if (!isForeground) break
                val st = _uiState.value
                val gate = AutoRefreshGateInput(
                    onboardingCompleted = st.connectionSettings.onboardingCompleted,
                    isBusy = st.isBusy,
                    isLoading = st.isLoading,
                    hasActiveClient = activeClient != null,
                    isOnLocalNetwork = isOnLocalNetwork.value,
                    isAuthFailureLatched = st.authFailureLatched,
                    isManualLogoutLatched = st.manualLogoutLatched,
                )
                if (shouldAutoRefresh(gate)) {
                    refresh(resetSnapshot = false, userInitiated = false)
                }
            }
        }
    }

    fun completeOnboarding() {
        credentialsStore.completeOnboarding()
        val updated = credentialsStore.loadSettings()
        rebuildClient(updated)
        _uiState.update {
            it.copy(
                connectionSettings = updated,
                selectedTab = RouterTab.SETTINGS,
                loadError = null,
            )
        }
        postMessage("أدخل بيانات الراوتر ثم اضغط اختبار الاتصال.")
        if (isForeground) startAutoRefreshLoop()
    }

    fun selectTab(tab: RouterTab) {
        if (_uiState.value.selectedTab == tab) return
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun toggleSensitiveInfo() {
        _uiState.update { it.copy(hideSensitiveInfo = !it.hideSensitiveInfo) }
    }

    fun postMessage(message: String) {
        _messages.tryEmit(message)
    }

    fun refresh(resetSnapshot: Boolean = false, userInitiated: Boolean = false) {
        val settings = _uiState.value.connectionSettings
        val client = activeClient
        if (!userInitiated && (_uiState.value.authFailureLatched || _uiState.value.manualLogoutLatched)) {
            return
        }
        if (userInitiated && client is ZteH188aClient) {
            client.resetAuthFailure()
        }
        if (client == null) {
            val configErr = _uiState.value.configurationError
                ?: "تعذر إنشاء اتصال بالراوتر. راجع عنوان البوابة في الإعدادات."
            _uiState.update {
                it.copy(
                    isLoading = false,
                    snapshot = if (resetSnapshot) null else it.snapshot,
                    loadError = configErr,
                )
            }
            return
        }

        if (!isOnLocalNetwork.value) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    snapshot = if (resetSnapshot) null else it.snapshot,
                    loadError = "الهاتف غير متصل بشبكة الواي فاي المحلية. اتصل بواي فاي الراوتر ثم أعد المحاولة.",
                )
            }
            return
        }

        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { current ->
                current.copy(
                    isLoading = true,
                    loadError = null,
                    authFailureLatched = if (userInitiated) false else current.authFailureLatched,
                    manualLogoutLatched = if (userInitiated) false else current.manualLogoutLatched,
                    snapshot = if (resetSnapshot) null else current.snapshot,
                )
            }
            try {
                val snap = client.snapshot()
                _uiState.update {
                    it.copy(
                        snapshot = snap,
                        isLoading = false,
                        loadError = null,
                        authFailureLatched = false,
                        manualLogoutLatched = false,
                        lastUpdatedTimeMs = System.currentTimeMillis(),
                    )
                }
            } catch (e: TimeoutCancellationException) {
                _uiState.update { current -> reduceRefreshFailure(current, e, settings.gatewayIp) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { current -> reduceRefreshFailure(current, e, settings.gatewayIp) }
            }
        }
    }

    fun saveWifi(update: WifiUpdate) {
        val client = activeClient ?: run {
            postMessage(_uiState.value.configurationError ?: "لا يوجد اتصال فعلي بالراوتر.")
            return
        }
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            client.updateWifiWithReport(update)
                .onSuccess { outcome ->
                    _uiState.update {
                        it.copy(
                            wifiSaveCount = if (!outcome.isPartial) it.wifiSaveCount + 1 else it.wifiSaveCount,
                            isBusy = false,
                        )
                    }
                    postMessage(outcome.message)
                    refresh(resetSnapshot = false)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false) }
                    postMessage("تعذر الحفظ: ${err.message ?: "خطأ غير معروف"}")
                }
        }
    }

    fun applyDns(primary: String, secondary: String) {
        val client = activeClient ?: run {
            postMessage(_uiState.value.configurationError ?: "لا يوجد اتصال فعلي بالراوتر.")
            return
        }
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            client.updateDns(primary, secondary)
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false) }
                    postMessage("تم تحديث DNS إلى $primary وتأكيده من الراوتر.")
                    refresh(resetSnapshot = false)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false) }
                    postMessage("تعذر تحديث DNS: ${err.message ?: "خطأ"}")
                }
        }
    }

    fun setDeviceBlockedByMac(macAddress: String, displayName: String, blocked: Boolean) {
        val client = activeClient ?: run {
            postMessage(_uiState.value.configurationError ?: "لا يوجد اتصال فعلي بالراوتر.")
            return
        }
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            client.setDeviceBlocked(macAddress, blocked)
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false) }
                    val msg = if (blocked) {
                        "تم حظر $displayName وتأكيد الإضافة في الراوتر."
                    } else {
                        "تم فك حظر $displayName وتأكيد الإزالة من الراوتر."
                    }
                    postMessage(msg)
                    refresh(resetSnapshot = false)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false) }
                    postMessage(
                        if (blocked) "تعذر حظر الجهاز: ${err.message ?: "خطأ"}"
                        else "تعذر فك الحظر: ${err.message ?: "خطأ"}",
                    )
                }
        }
    }

    fun saveDeviceAlias(macAddress: String, alias: String) {
        credentialsStore.saveDeviceAlias(macAddress, alias)
        _uiState.update { it.copy(deviceAliases = credentialsStore.loadDeviceAliases()) }
        postMessage(
            if (alias.isBlank()) "تمت استعادة الاسم الأصلي للجهاز."
            else "تم حفظ اسم الجهاز.",
        )
    }

    fun rebootRouter() {
        val client = activeClient ?: run {
            postMessage(_uiState.value.configurationError ?: "لا يوجد اتصال فعلي بالراوتر.")
            return
        }
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            client.reboot()
                .onSuccess {
                    _uiState.update { current ->
                        current.copy(
                            isBusy = false,
                            loadError = "جارٍ إعادة تشغيل الراوتر… انتظر دقيقة ثم اضغط تحديث.",
                        )
                    }
                    postMessage("تم إرسال أمر إعادة التشغيل للراوتر.")
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false) }
                    postMessage("فشل إعادة التشغيل: ${err.message ?: "خطأ غير معروف"}")
                }
        }
    }

    fun logoutRouter() {
        val client = activeClient ?: return
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            client.logout()
            _uiState.update {
                it.copy(
                    isBusy = false,
                    snapshot = null,
                    lastUpdatedTimeMs = null,
                    manualLogoutLatched = true,
                    loadError = "تم تسجيل الخروج من جلسة الراوتر ومسح ملفات الجلسة من الذاكرة.",
                )
            }
            postMessage("تم تسجيل الخروج من الراوتر.")
        }
    }

    fun saveConnectionSettings(
        gatewayIp: String,
        username: String,
        newPassword: String?,
    ) {
        val previousGateway = _uiState.value.connectionSettings.gatewayIp.trim()
        val validationError = validateSaveConnectionSettings(
            previousGatewayIp = previousGateway,
            nextGatewayIp = gatewayIp,
            newPassword = newPassword,
        )
        if (validationError != null) {
            _uiState.update {
                it.copy(
                    testResultMessage = validationError,
                    testResultIsSuccess = false,
                )
            }
            postMessage(validationError)
            return
        }
        val savedOk = credentialsStore.saveSettings(
            gatewayIp = gatewayIp,
            username = username,
            newPassword = newPassword,
        )
        val updatedSettings = credentialsStore.loadSettings()
        val gatewayChanged = !previousGateway.equals(updatedSettings.gatewayIp.trim(), ignoreCase = true)
        rebuildClient(updatedSettings)
        _uiState.update {
            it.copy(
                connectionSettings = updatedSettings,
                testResultMessage = null,
                testResultIsSuccess = null,
                pingResults = emptyList(),
            )
        }
        if (!savedOk) {
            postMessage("تم حفظ الإعدادات، لكن تعذر تشفير كلمة السر في Keystore.")
        } else if (_uiState.value.configurationError != null) {
            postMessage(_uiState.value.configurationError!!)
        } else if (gatewayChanged) {
            postMessage("تم حفظ عنوان البوابة الجديد وتحديث تثبيت الشهادة لهذا العنوان.")
        } else {
            postMessage("تم حفظ الإعدادات وتحديث الاتصال.")
        }
        refresh(resetSnapshot = true, userInitiated = true)
    }

    fun testConnectionDraft(
        gatewayIp: String,
        username: String,
        typedPassword: String?,
    ) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(isBusy = true, testResultMessage = null, testResultIsSuccess = null)
            }
            val result = try {
                if (!isOnLocalNetwork.value) {
                    throw IllegalStateException("الهاتف غير متصل بالواي فاي المحلي. اتصل بشبكة الراوتر أولًا.")
                }
                val draftHost = gatewayIp.trim()
                val savedHost = _uiState.value.connectionSettings.gatewayIp
                val effectivePassword = resolveDraftPassword(
                    savedGatewayIp = savedHost,
                    draftGatewayIp = draftHost,
                    typedPassword = typedPassword,
                    savedPasswordLoader = { credentialsStore.loadPasswordOrThrow() },
                )
                val draftClient = ZteH188aClient(
                    gatewayIp = draftHost,
                    username = username,
                    passwordProvider = { effectivePassword },
                    // Read existing pin for this host (if any), but never overwrite
                    // the saved router pin from an unsaved draft connection test.
                    pinProvider = { credentialsStore.loadCertificatePin(draftHost) },
                    pinSaver = {},
                )
                runDraftConnectionTest(draftClient)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }

            result
                .onSuccess { st ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            testResultMessage = "نجح الاتصال: ${st.firmware} • وقت التشغيل ${st.uptime}",
                            testResultIsSuccess = true,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            testResultMessage = ZteH188aClient.describeNetworkError(err, gatewayIp.trim()),
                            testResultIsSuccess = false,
                        )
                    }
                }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        credentialsStore.saveThemeMode(mode)
        _uiState.update { it.copy(connectionSettings = credentialsStore.loadSettings()) }
    }

    fun setSecurityOptions(requireLock: Boolean, enableFlagSecure: Boolean) {
        credentialsStore.saveSecurityOptions(requireLock, enableFlagSecure)
        _uiState.update { it.copy(connectionSettings = credentialsStore.loadSettings()) }
    }

    fun clearSavedPassword() {
        credentialsStore.clearPassword()
        val updatedSettings = credentialsStore.loadSettings()
        rebuildClient(updatedSettings)
        _uiState.update { it.copy(connectionSettings = updatedSettings) }
        postMessage("تم مسح كلمة السر المحفوظة.")
        refresh(resetSnapshot = true)
    }

    fun runPingDiagnostics() {
        pingJob?.cancel()
        pingJob = viewModelScope.launch {
            _uiState.update { it.copy(isPinging = true) }
            try {
                val summaries = NetworkDiagnostics.measureContinuousLatencies(
                    gatewayIp = _uiState.value.connectionSettings.gatewayIp,
                    rounds = 4,
                )
                val flatResults = summaries.map { summary ->
                    PingTargetResult(
                        label = summary.label,
                        host = summary.host,
                        reachable = summary.reachable,
                        latencyMs = summary.avgMs,
                    )
                }
                _uiState.update {
                    it.copy(
                        pingResults = flatResults,
                        pingSummaries = summaries,
                        isPinging = false,
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isPinging = false) }
                throw e
            }
        }
    }

    fun startLanScan() {
        if (!isOnLocalNetwork.value) {
            postMessage("اتصل بشبكة الواي فاي المحلية أولًا لبدء فحص الشبكة.")
            _uiState.update {
                it.copy(lanScanError = "الهاتف غير متصل بشبكة واي فاي محلية.")
            }
            return
        }
        lanScanJob?.cancel()
        lanScanJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isScanningLan = true,
                    lanScanError = null,
                    lanScanState = LanScanState(subnet = it.lanScanState.subnet, scanned = 0, total = 254),
                )
            }
            try {
                val finalState = LanScanner.discoverSubnet(
                    gatewayIp = _uiState.value.connectionSettings.gatewayIp,
                    onProgress = { progress ->
                        _uiState.update { it.copy(lanScanState = progress) }
                    },
                )
                _uiState.update {
                    it.copy(
                        lanScanState = finalState,
                        isScanningLan = false,
                    )
                }
                postMessage("اكتمل فحص الشبكة: تم اكتشاف ${finalState.hosts.size} جهاز نشط.")
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isScanningLan = false) }
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isScanningLan = false,
                        lanScanError = e.message ?: "تعذر إكمال فحص الشبكة المحلية.",
                    )
                }
            }
        }
    }

    fun cancelLanScan() {
        lanScanJob?.cancel()
        lanScanJob = null
        _uiState.update { it.copy(isScanningLan = false) }
    }

    fun runPortScan(host: String) {
        val cleanHost = host.trim()
        if (!NetworkValidators.isPrivateLanIpv4(cleanHost)) {
            postMessage("فحص المنافذ متاح لعناوين الشبكة المحلية الخاصة فقط.")
            return
        }
        portScanJob?.cancel()
        portScanJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    portScanHost = cleanHost,
                    portScanResults = emptyList(),
                    isScanningPorts = true,
                    portScanError = null,
                )
            }
            try {
                val results = LanScanner.scanPorts(cleanHost)
                _uiState.update {
                    it.copy(
                        portScanResults = results,
                        isScanningPorts = false,
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isScanningPorts = false) }
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isScanningPorts = false,
                        portScanError = e.message ?: "تعذر فحص المنافذ.",
                    )
                }
            }
        }
    }

    fun clearPortScan() {
        portScanJob?.cancel()
        portScanJob = null
        _uiState.update {
            it.copy(
                portScanHost = null,
                portScanResults = emptyList(),
                isScanningPorts = false,
                portScanError = null,
            )
        }
    }

    override fun onCleared() {
        lanScanJob?.cancel()
        portScanJob?.cancel()
        pingJob?.cancel()
        super.onCleared()
    }

    fun resolveDisplayName(device: ConnectedDevice): String {
        val normalized = NetworkValidators.normalizeMac(device.macAddress)
        return _uiState.value.deviceAliases[normalized] ?: device.name
    }

    /** Returns a names-only LTR diagnostics report (no secrets, tokens, MACs, SSIDs, or IPs). */
    fun diagnosticsReport(): String =
        (activeClient as? ZteH188aClient)?.diagnosticsReport()
            ?: "LinePulse Diagnostics (names only)\npageType: NO_CLIENT"

    /** Clears the first-use certificate pin (new/replaced router). */
    fun clearCertificatePin() {
        credentialsStore.clearCertificatePin()
        rebuildClient(_uiState.value.connectionSettings)
        postMessage("تم مسح تثبيت شهادة الراوتر. سيتم تثبيت شهادة الاتصال القادم من جديد.")
    }

    private fun rebuildClient(settings: RouterConnectionSettings) {
        val previousClient = activeClient
        if (previousClient != null) {
            viewModelScope.launch {
                runCatching { previousClient.logout() }
            }
        }
        val host = settings.gatewayIp.trim()
        try {
            val client = ZteH188aClient(
                gatewayIp = host,
                username = settings.username,
                // Lazy: the stored password is decrypted only when a login
                // actually happens (on IO), never at client construction.
                passwordProvider = { credentialsStore.loadPasswordOrThrow() },
                pinProvider = { credentialsStore.loadCertificatePin(host) },
                pinSaver = { credentialsStore.saveCertificatePin(it, host) },
            )
            activeClient = client
            _uiState.update {
                it.copy(
                    configurationError = null,
                    writesEnabled = client.writesEnabled,
                    authFailureLatched = false,
                    manualLogoutLatched = false,
                )
            }
        } catch (e: IllegalArgumentException) {
            activeClient = null
            _uiState.update {
                it.copy(
                    configurationError = e.message ?: "عنوان البوابة غير مدعوم.",
                    loadError = e.message ?: "عنوان البوابة غير مدعوم.",
                    writesEnabled = false,
                )
            }
        }
    }

    companion object {
        private const val AUTO_REFRESH_INTERVAL_MS = 60_000L
    }
}
