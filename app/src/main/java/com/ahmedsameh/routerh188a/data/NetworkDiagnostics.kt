package com.ahmedsameh.routerh188a.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

data class PingTargetResult(
    val label: String,
    val host: String,
    val latencyMs: Int?,
    val reachable: Boolean,
)

object NetworkDiagnostics {

    fun isOnLocalNetwork(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    suspend fun measureLatencies(
        gatewayIp: String,
        timeoutMs: Int = 2_500,
    ): List<PingTargetResult> = withContext(Dispatchers.IO) {
        val targets = listOf(
            Triple("الراوتر", gatewayIp.trim().ifEmpty { RouterConnectionSettings.DEFAULT_GATEWAY_IP }, 80),
            Triple("Cloudflare", "1.1.1.1", 53),
            Triple("Google DNS", "8.8.8.8", 53),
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
                    )
                }
            }.awaitAll()
        }
    }

    private fun measureTcpConnectMs(host: String, port: Int, timeoutMs: Int): Int? {
        return runCatching {
            val startNs = System.nanoTime()
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).toInt()
            elapsedMs.coerceAtLeast(1)
        }.getOrNull()
    }
}
