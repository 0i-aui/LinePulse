package com.ahmedsameh.routerh188a

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.ahmedsameh.routerh188a.data.MockRouterClient
import com.ahmedsameh.routerh188a.data.NetworkDiagnostics
import com.ahmedsameh.routerh188a.data.RouterClient
import com.ahmedsameh.routerh188a.data.SecureCredentialsStore
import com.ahmedsameh.routerh188a.data.ZteH188aClient
import com.ahmedsameh.routerh188a.ui.RouterDashboard
import com.ahmedsameh.routerh188a.ui.RouterH188aTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val credentialsStore = remember { SecureCredentialsStore(applicationContext) }
            var settings by remember { mutableStateOf(credentialsStore.loadSettings()) }
            var deviceAliases by remember { mutableStateOf(credentialsStore.loadDeviceAliases()) }
            var clientVersion by remember { mutableIntStateOf(0) }
            val isOnLocalNetwork by remember {
                NetworkDiagnostics.observeIsOnLocalNetwork(applicationContext)
            }.collectAsState(initial = true)

            // Theme changes must not rebuild the client (that would drop the
            // router session and reload every tab).
            val client: RouterClient = remember(
                settings.useDemoMode,
                settings.gatewayIp,
                settings.username,
                clientVersion,
            ) {
                if (settings.useDemoMode) {
                    MockRouterClient()
                } else {
                    ZteH188aClient(
                        gatewayIp = settings.gatewayIp,
                        username = settings.username,
                        passwordProvider = credentialsStore::loadPassword,
                    )
                }
            }

            RouterH188aTheme(themeMode = settings.themeMode) {
                RouterDashboard(
                    client = client,
                    connectionSettings = settings,
                    deviceAliases = deviceAliases,
                    isOnLocalNetwork = isOnLocalNetwork,
                    onSaveConnectionSettings = { gatewayIp, username, newPassword, useDemoMode ->
                        credentialsStore.saveSettings(
                            gatewayIp = gatewayIp,
                            username = username,
                            newPassword = newPassword,
                            useDemoMode = useDemoMode,
                        )
                        settings = credentialsStore.loadSettings()
                        clientVersion++
                    },
                    onTestConnectionDraft = { gatewayIp, username, typedPassword, useDemoMode ->
                        if (useDemoMode) {
                            MockRouterClient().testConnection()
                        } else {
                            val effectivePassword = typedPassword?.takeIf { it.isNotEmpty() }
                            ZteH188aClient(
                                gatewayIp = gatewayIp,
                                username = username,
                                passwordProvider = {
                                    effectivePassword ?: credentialsStore.loadPassword()
                                },
                            ).testConnection()
                        }
                    },
                    onThemeModeChange = { newMode ->
                        credentialsStore.saveThemeMode(newMode)
                        settings = credentialsStore.loadSettings()
                    },
                    onClearSavedPassword = {
                        credentialsStore.clearPassword()
                        settings = credentialsStore.loadSettings()
                        clientVersion++
                    },
                    onSaveDeviceAlias = { mac, alias ->
                        credentialsStore.saveDeviceAlias(mac, alias)
                        deviceAliases = credentialsStore.loadDeviceAliases()
                    },
                )
            }
        }
    }
}
