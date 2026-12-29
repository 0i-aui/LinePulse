package com.ahmedsameh.routerh188a.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

data class PingTargetResult(
    val label: String,
    val host: String,
    val reachable: Boolean,
    val latencyMs: Long?,
)

object NetworkDiagnostics {

    private const val CONNECT_TIMEOUT_MS = 2_000

    fun observeIsOnLocalNetwork(context: Context): Flow<Boolean> = callbackFlow {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        if (cm == null) {
            trySend(false)
            close()
            return@callbackFlow
        }

        fun evaluate(): Boolean {
            val active = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }

        trySend(evaluate())

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(evaluate())
            }

            override fun onLost(network: Network) {
                trySend(evaluate())
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                trySend(evaluate())
            }
        }

        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
            .build()

        runCatching { cm.registerNetworkCallback(request, callback) }
            .onFailure { trySend(false) }

        awaitClose {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }.distinctUntilChanged()

    internal fun defaultTargets(gatewayIp: String): List<Triple<String, String, Int>> {
        val trimmed = gatewayIp.trim()
        val cleanGateway = if (NetworkValidators.isPrivateLanIpv4(trimmed)) {
            trimmed
        } else {
            RouterConnectionSettings.DEFAULT_GATEWAY_IP
        }
        return listOf(
            Triple("الراوتر (HTTPS)", cleanGateway, 443),
            Triple("Cloudflare DNS", "1.1.1.1", 443),
            Triple("Google DNS", "8.8.8.8", 443),
            Triple("Quad9 DNS", "9.9.9.9", 443),
        )
    }

    suspend fun measureLatencies(gatewayIp: String): List<PingTargetResult> = withContext(Dispatchers.IO) {
        val targets = defaultTargets(gatewayIp)
        coroutineScope {
            targets.map { (label, host, port) ->
                async { probeTcp(label, host, port) }
            }.awaitAll()
        }
    }

    private fun probeTcp(label: String, host: String, port: Int): PingTargetResult {
        val startNs = System.nanoTime()
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
            }
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            PingTargetResult(
                label = label,
                host = host,
                reachable = true,
                latencyMs = elapsedMs,
            )
        } catch (_: Exception) {
            PingTargetResult(
                label = label,
                host = host,
                reachable = false,
                latencyMs = null,
            )
        }
    }
}
