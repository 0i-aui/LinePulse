package com.ahmedsameh.routerh188a.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.os.Build
import android.os.PersistableBundle

data class PingTargetResult(
    val label: String,
    val host: String,
    val latencyMs: Int?,
    val reachable: Boolean,
    val dnsPreset: DnsPreset? = null,
)

object NetworkDiagnostics {

    fun copyToClipboard(
        context: Context,
        label: String,
        text: String,
        sensitive: Boolean = false,
    ) {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = ClipData.newPlainText(label, text)
        if (sensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        manager.setPrimaryClip(clip)
    }

    fun isOnLocalNetwork(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        return try {
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } catch (_: SecurityException) {
            true
        }
    }

    fun observeIsOnLocalNetwork(context: Context): Flow<Boolean> = callbackFlow {
        val appContext = context.applicationContext
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            trySend(true)
            close()
            return@callbackFlow
        }

        trySend(isOnLocalNetwork(appContext))

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(isOnLocalNetwork(appContext))
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(isOnLocalNetwork(appContext))
            }

            override fun onLost(network: Network) {
                trySend(isOnLocalNetwork(appContext))
            }
        }

        runCatching { cm.registerDefaultNetworkCallback(callback) }
        awaitClose { runCatching { cm.unregisterNetworkCallback(callback) } }
    }.distinctUntilChanged()

    suspend fun measureLatencies(
        gatewayIp: String,
        timeoutMs: Int = 2_000,
    ): List<PingTargetResult> = withContext(Dispatchers.IO) {
        val routerHost = gatewayIp.trim().ifEmpty { RouterConnectionSettings.DEFAULT_GATEWAY_IP }
        val dnsByPrimary = DnsPresets.all.associateBy { it.primary }
        val targets = listOf(
            Triple("الراوتر", routerHost, 80),
            Triple("Cloudflare", "1.1.1.1", 53),
            Triple("Google DNS", "8.8.8.8", 53),
            Triple("AdGuard DNS", "94.140.14.14", 53),
            Triple("Quad9", "9.9.9.9", 53),
        )
        coroutineScope {
            targets.map { (label, host, port) ->
                async {
                    val latency = measureTcpConnectMs(host, port, timeoutMs)
                    PingTargetResult(
                        label = label,
                        host = host,
                        latencyMs = latency,
                        reachable = latency != null,
                        dnsPreset = dnsByPrimary[host],
                    )
                }
            }.awaitAll()
        }
    }

    private fun measureTcpConnectMs(host: String, port: Int, timeoutMs: Int): Int? {
        return try {
            val startNs = System.nanoTime()
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).toInt()
            elapsedMs.coerceAtLeast(1)
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
