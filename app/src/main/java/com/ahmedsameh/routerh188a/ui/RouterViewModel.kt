package com.ahmedsameh.routerh188a.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ahmedsameh.routerh188a.data.ConnectedDevice
import com.ahmedsameh.routerh188a.data.LineHistoryPoint
import com.ahmedsameh.routerh188a.data.MockRouterClient
import com.ahmedsameh.routerh188a.data.NetworkDiagnostics
import com.ahmedsameh.routerh188a.data.NetworkValidators
import com.ahmedsameh.routerh188a.data.PingTargetResult
import com.ahmedsameh.routerh188a.data.QuotaConfig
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
import kotlinx.coroutines.isActive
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
    val isLoading: Boolean = true,
    val isBusy: Boolean = false,
    val loadError: String? = null,
    val hideSensitiveInfo: Boolean = true,
    val testResultMessage: String? = null,
    val testResultIsSuccess: Boolean? = null,
    val pingResults: List<PingTargetResult> = emptyList(),
    val isPinging: Boolean = false,
    val wifiSaveCount: Int = 0,
    val lineHistory: List<LineHistoryPoint> = emptyList(),
)

class RouterViewModel(application: Application) : AndroidViewModel(application) {

    private val credentialsStore = SecureCredentialsStore(application.applicationContext)
    private var activeClient: RouterClient = createClient(credentialsStore.loadSettings())
    private var loadJob: Job? = null
    private var pingJob: Job? = null
    private var autoRefreshJob: Job? = null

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
        refresh(resetSnapshot = false)
        restartAutoRefreshLoop(_uiState.value.connectionSettings.autoRefreshSeconds)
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
                val snap = activeClient.snapshot()
                _uiState.update { current ->
                    val newPoint = LineHistoryPoint(
                        downstreamMbps = snap.dsl.downstreamMbps,
                        upstreamMbps = snap.dsl.upstreamMbps,
                        noiseMarginDb = snap.dsl.noiseMarginDb,
                        timestampMs = snap.capturedAtMs,
                    )
                    val baseHistory = if (resetSnapshot) emptyList() else current.lineHistory
                    val updatedHistory = (baseHistory + newPoint).takeLast(MAX_HISTORY_POINTS)
                    current.copy(
                        snapshot = snap,
                        isLoading = false,
                        loadError = null,
                        lineHistory = updatedHistory,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        loadError = e.message ?: "تعذر الاتصال بالراوتر.",
                    )
                }
            }
        }
    }

    fun saveWifi(update: WifiUpdate) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            activeClient.updateWifi(update)
                .onSuccess {
                    _uiState.update { it.copy(wifiSaveCount = it.wifiSaveCount + 1, isBusy = false) }
                    postMessage("تم تحديث إعدادات الواي فاي بنجاح.")
                    refresh(resetSnapshot = false)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false) }
                    postMessage("تعذر الحفظ: ${err.message ?: "خطأ غير معروف"}")
                }
        }
    }

    fun applyDns(primary: String, secondary: String) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            activeClient.updateDns(primary, secondary)
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false) }
                    postMessage("تم تحديث DNS إلى $primary")
                    refresh(resetSnapshot = false)
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isBusy = false) }
                    postMessage("تعذر تحديث DNS: ${err.message ?: "خطأ"}")
                }
        }
    }

    fun setDeviceBlocked(device: ConnectedDevice, blocked: Boolean) {
        setDeviceBlockedByMac(device.macAddress, device.name, blocked)
    }

    fun setDeviceBlockedByMac(macAddress: String, displayName: String, blocked: Boolean) {
        if (_uiState.value.isBusy) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            activeClient.setDeviceBlocked(macAddress, blocked)
                .onSuccess {
                    _uiState.update { it.copy(isBusy = false) }
                    postMessage(if (blocked) "تم حظر $displayName" else "تم فك حظر $displayName")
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
        if (_uiState.value.isBusy) return
        val wasMock = _uiState.value.snapshot?.isMockData == true
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            activeClient.reconnectWan()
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
        if (_uiState.value.isBusy) return
        val wasMock = _uiState.value.snapshot?.isMockData == true
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            activeClient.reboot()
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
        activeClient = createClient(updatedSettings)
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
                            testResultMessage = "فشل الاختبار: ${err.message ?: "تعذر الوصول للراوتر"}",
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

    fun setAmoledBlack(enabled: Boolean) {
        credentialsStore.saveAmoledBlack(enabled)
        _uiState.update { it.copy(connectionSettings = credentialsStore.loadSettings()) }
    }

    fun setAutoRefreshSeconds(seconds: Int) {
        credentialsStore.saveAutoRefreshSeconds(seconds)
        val updated = credentialsStore.loadSettings()
        _uiState.update { it.copy(connectionSettings = updated) }
        restartAutoRefreshLoop(updated.autoRefreshSeconds)
        postMessage(
            if (updated.autoRefreshSeconds == 0) "تم إيقاف التحديث التلقائي."
            else "التحديث التلقائي كل ${updated.autoRefreshSeconds} ثانية.",
        )
    }

    fun saveQuotaConfig(quota: QuotaConfig) {
        credentialsStore.saveQuotaConfig(quota)
        _uiState.update { it.copy(connectionSettings = credentialsStore.loadSettings()) }
        postMessage("تم تحديث بيانات الباقة الشهرية.")
    }

    fun clearAllDeviceAliases() {
        credentialsStore.clearAllDeviceAliases()
        _uiState.update { it.copy(deviceAliases = emptyMap()) }
        postMessage("تم مسح جميع أسماء الأجهزة المخصصة.")
    }

    fun clearSavedPassword() {
        credentialsStore.clearPassword()
        val updatedSettings = credentialsStore.loadSettings()
        activeClient = createClient(updatedSettings)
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

    private fun restartAutoRefreshLoop(seconds: Int) {
        autoRefreshJob?.cancel()
        if (seconds <= 0) return
        autoRefreshJob = viewModelScope.launch {
            while (isActive) {
                delay(seconds * 1_000L)
                val s = _uiState.value
                if (!s.isBusy && !s.isLoading) {
                    refresh(resetSnapshot = false)
                }
            }
        }
    }

    private fun createClient(settings: RouterConnectionSettings): RouterClient {
        return if (settings.useDemoMode || !RouterConnectionSettings.isSupportedGatewayIp(settings.gatewayIp)) {
            MockRouterClient()
        } else {
            ZteH188aClient(
                gatewayIp = settings.gatewayIp,
                username = settings.username,
                passwordProvider = { credentialsStore.loadPassword() },
            )
        }
    }

    companion object {
        private const val MAX_HISTORY_POINTS = 14
    }
}
