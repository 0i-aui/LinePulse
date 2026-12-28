package com.ahmedsameh.routerh188a.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ahmedsameh.routerh188a.data.ConnectedDevice
import com.ahmedsameh.routerh188a.data.DailyUsageDelta
import com.ahmedsameh.routerh188a.data.MockRouterClient
import com.ahmedsameh.routerh188a.data.NetworkDiagnostics
import com.ahmedsameh.routerh188a.data.NetworkValidators
import com.ahmedsameh.routerh188a.data.PingTargetResult
import com.ahmedsameh.routerh188a.data.RouterClient
import com.ahmedsameh.routerh188a.data.RouterConnectionSettings
import com.ahmedsameh.routerh188a.data.RouterSnapshot
import com.ahmedsameh.routerh188a.data.SecureCredentialsStore
import com.ahmedsameh.routerh188a.data.ThemeMode
import com.ahmedsameh.routerh188a.data.WifiUpdate
import com.ahmedsameh.routerh188a.data.ZteH188aClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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
    val dailyUsageDelta: DailyUsageDelta? = null,
    val isLoading: Boolean = false,
    val isBusy: Boolean = false,
    val loadError: String? = null,
    val configurationError: String? = null,
    val hideSensitiveInfo: Boolean = true,
    val testResultMessage: String? = null,
    val testResultIsSuccess: Boolean? = null,
    val pingResults: List<PingTargetResult> = emptyList(),
    val isPinging: Boolean = false,
    val wifiSaveCount: Int = 0,
)

class RouterViewModel(application: Application) : AndroidViewModel(application) {

    private val credentialsStore = SecureCredentialsStore(application.applicationContext)
    private var activeClient: RouterClient? = null
    private var loadJob: Job? = null
    private var autoRefreshJob: Job? = null
    private var pingJob: Job? = null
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

    fun onAppBackground() {
        isForeground = false
        autoRefreshJob?.cancel()
        autoRefreshJob = null
    }

    private fun startAutoRefreshLoop() {
        autoRefreshJob?.cancel()
        autoRefreshJob = viewModelScope.launch {
            while (isForeground) {
                delay(AUTO_REFRESH_INTERVAL_MS)
                if (!isForeground) break
                val st = _uiState.value
                if (st.connectionSettings.onboardingCompleted &&
                    !st.connectionSettings.useDemoMode &&
                    !st.isBusy &&
                    !st.isLoading &&
                    activeClient != null &&
                    isOnLocalNetwork.value
                ) {
                    refresh(resetSnapshot = false)
                }
            }
        }
    }

    fun completeOnboarding(useDemoMode: Boolean) {
        credentialsStore.completeOnboarding(useDemoMode)
        val updated = credentialsStore.loadSettings()
        rebuildClient(updated)
        _uiState.update {
            it.copy(
                connectionSettings = updated,
                selectedTab = if (useDemoMode) RouterTab.OVERVIEW else RouterTab.SETTINGS,
                loadError = null,
            )
        }
        if (useDemoMode) {
            postMessage("تم تفعيل وضع المعاينة التجريبي.")
            refresh(resetSnapshot = true)
        } else {
            postMessage("أدخل بيانات الراوتر ثم اضغط اختبار الاتصال.")
            if (isForeground) startAutoRefreshLoop()
        }
    }

    fun selectTab(tab: RouterTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun toggleSensitiveInfo() {
        _uiState.update { it.copy(hideSensitiveInfo = !it.hideSensitiveInfo) }
    }

    fun postMessage(message: String) {
        _messages.tryEmit(message)
    }

    fun refresh(resetSnapshot: Boolean = false) {
        val settings = _uiState.value.connectionSettings
        val client = activeClient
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

        if (!settings.useDemoMode && !isOnLocalNetwork.value) {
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
                    snapshot = if (resetSnapshot) null else current.snapshot,
                )
            }
            try {
                val snap = client.snapshot()
                val dailyDelta = if (!snap.isMockData && !snap.sectionErrors.containsKey("wan")) {
                    credentialsStore.recordUsageSample(snap.rxMb, snap.txMb)
                } else {
                    _uiState.value.dailyUsageDelta
                }
                _uiState.update {
                    it.copy(
                        snapshot = snap,
                        dailyUsageDelta = dailyDelta,
                        isLoading = false,
                        loadError = null,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        loadError = ZteH188aClient.describeNetworkError(e, settings.gatewayIp),
                    )
                }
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
        val wasMock = _uiState.value.snapshot?.isMockData == true
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            client.updateDns(primary, secondary)
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false) }
                    postMessage(
                        if (wasMock) "تمت محاكاة تحديث DNS إلى $primary (وضع المعاينة)."
                        else "تم تحديث DNS إلى $primary وتأكيده من الراوتر.",
                    )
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
        val wasMock = _uiState.value.snapshot?.isMockData == true
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            client.setDeviceBlocked(macAddress, blocked)
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false) }
                    val msg = when {
                        wasMock && blocked -> "تمت محاكاة حظر $displayName (وضع المعاينة)."
                        wasMock -> "تمت محاكاة فك حظر $displayName (وضع المعاينة)."
                        blocked -> "تم حظر $displayName وتأكيد الإضافة في الراوتر."
                        else -> "تم فك حظر $displayName وتأكيد الإزالة من الراوتر."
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

    fun reconnectWan() {
        val client = activeClient ?: run {
            postMessage(_uiState.value.configurationError ?: "لا يوجد اتصال فعلي بالراوتر.")
            return
        }
        if (_uiState.value.isBusy) return
        val wasMock = _uiState.value.snapshot?.isMockData == true
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            client.reconnectWan()
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false) }
                    postMessage(
                        if (wasMock) "تمت محاكاة تغيير WAN IP (وضع المعاينة)."
                        else "تم إرسال أمر إعادة ربط الإنترنت. جاري التحديث…",
                    )
                    refresh(resetSnapshot = false)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false) }
                    postMessage("تعذر إعادة الربط: ${err.message ?: "خطأ"}")
                }
        }
    }

    fun rebootRouter() {
        val client = activeClient ?: run {
            postMessage(_uiState.value.configurationError ?: "لا يوجد اتصال فعلي بالراوتر.")
            return
        }
        if (_uiState.value.isBusy) return
        val wasMock = _uiState.value.snapshot?.isMockData == true
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            client.reboot()
                .onSuccess {
                    _uiState.update { current ->
                        current.copy(
                            isBusy = false,
                            loadError = if (wasMock) current.loadError else "جارٍ إعادة تشغيل الراوتر… انتظر دقيقة ثم اضغط تحديث.",
                        )
                    }
                    postMessage(
                        if (wasMock) "تمت محاكاة إعادة التشغيل (وضع المعاينة)."
                        else "تم إرسال أمر إعادة التشغيل للراوتر.",
                    )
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
        useDemoMode: Boolean,
    ) {
        val savedOk = credentialsStore.saveSettings(
            gatewayIp = gatewayIp,
            username = username,
            newPassword = newPassword,
            useDemoMode = useDemoMode,
        )
        val updatedSettings = credentialsStore.loadSettings()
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
        } else if (useDemoMode) {
            postMessage("تم تفعيل وضع المعاينة التجريبي.")
        } else if (_uiState.value.configurationError != null) {
            postMessage(_uiState.value.configurationError!!)
        } else {
            postMessage("تم حفظ الإعدادات وتحديث الاتصال.")
        }
        refresh(resetSnapshot = true)
    }

    fun testConnectionDraft(
        gatewayIp: String,
        username: String,
        typedPassword: String?,
        useDemoMode: Boolean,
    ) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(isBusy = true, testResultMessage = null, testResultIsSuccess = null)
            }
            val result = try {
                if (useDemoMode) {
                    MockRouterClient().testConnection()
                } else {
                    if (!isOnLocalNetwork.value) {
                        throw IllegalStateException("الهاتف غير متصل بالواي فاي المحلي. اتصل بشبكة الراوتر أولًا.")
                    }
                    val effectivePassword = typedPassword?.takeIf { it.isNotEmpty() }
                        ?: credentialsStore.loadPassword()
                    ZteH188aClient(
                        gatewayIp = gatewayIp,
                        username = username,
                        password = effectivePassword,
                    ).testConnection()
                }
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
                            testResultMessage = "نجح الاتصال: ${st.model} (${st.firmware}) • وقت التشغيل ${st.uptime}",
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
        if (!updatedSettings.useDemoMode) {
            refresh(resetSnapshot = true)
        }
    }

    fun runPingDiagnostics() {
        pingJob?.cancel()
        pingJob = viewModelScope.launch {
            _uiState.update { it.copy(isPinging = true) }
            try {
                val results = NetworkDiagnostics.measureLatencies(_uiState.value.connectionSettings.gatewayIp)
                _uiState.update { it.copy(pingResults = results, isPinging = false) }
            } catch (e: CancellationException) {
                _uiState.update { it.copy(isPinging = false) }
                throw e
            }
        }
    }

    fun resolveDisplayName(device: ConnectedDevice): String {
        val normalized = NetworkValidators.normalizeMac(device.macAddress)
        return _uiState.value.deviceAliases[normalized] ?: device.name
    }

    /**
     * Never silently falls back to MockRouterClient for unsupported gateway IPs.
     */
    private fun rebuildClient(settings: RouterConnectionSettings) {
        if (settings.useDemoMode) {
            activeClient = MockRouterClient()
            _uiState.update { it.copy(configurationError = null) }
            return
        }
        try {
            activeClient = ZteH188aClient(
                gatewayIp = settings.gatewayIp,
                username = settings.username,
                password = credentialsStore.loadPassword(),
            )
            _uiState.update { it.copy(configurationError = null) }
        } catch (e: IllegalArgumentException) {
            activeClient = null
            _uiState.update {
                it.copy(
                    configurationError = e.message ?: "عنوان البوابة غير مدعوم.",
                    loadError = e.message ?: "عنوان البوابة غير مدعوم.",
                )
            }
        }
    }

    companion object {
        private const val AUTO_REFRESH_INTERVAL_MS = 60_000L
    }
}
