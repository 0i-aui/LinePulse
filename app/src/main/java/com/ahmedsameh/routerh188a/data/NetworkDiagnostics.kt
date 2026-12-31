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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.math.abs

data class PingTargetResult(
    val label: String,
    val host: String,
    val reachable: Boolean,
    val latencyMs: Long?,
)

data class PingSummary(
    val label: String,
    val host: String,
    val sent: Int,
    val received: Int,
    val lossPercent: Int,
    val minMs: Long?,
    val avgMs: Long?,
    val maxMs: Long?,
    val jitterMs: Long?,
    val samplesMs: List<Long?>,
) {
    val reachable: Boolean get() = received > 0
}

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

    suspend fun measureContinuousLatencies(
        gatewayIp: String,
        rounds: Int = 4,
        gapMs: Long = 120L,
    ): List<PingSummary> = withContext(Dispatchers.IO) {
        val safeRounds = rounds.coerceIn(1, 10)
        val targets = defaultTargets(gatewayIp)
        coroutineScope {
            targets.map { (label, host, port) ->
                async {
                    val samples = ArrayList<Long?>(safeRounds)
                    for (i in 0 until safeRounds) {
                        val res = probeTcp(label, host, port)
                        samples.add(if (res.reachable) res.latencyMs else null)
                        if (i < safeRounds - 1 && gapMs > 0L) {
                            delay(gapMs)
                        }
                    }
                    computePingSummary(label, host, samples)
                }
            }.awaitAll()
        }
    }

    internal fun computePingSummary(
        label: String,
        host: String,
        samples: List<Long?>,
    ): PingSummary {
        val sent = samples.size
        val ok = samples.filterNotNull()
        val received = ok.size
        val lossPercent = if (sent == 0) 100 else (((sent - received) * 100.0) / sent).toInt().coerceIn(0, 100)
        val minMs = ok.minOrNull()
        val maxMs = ok.maxOrNull()
        val avgMs = if (ok.isNotEmpty()) ok.average().toLong() else null
        val deltas = ok.zipWithNext { a, b -> abs(b - a) }
        val jitterMs = if (deltas.isNotEmpty()) deltas.average().toLong() else null
        return PingSummary(
            label = label,
            host = host,
            sent = sent,
            received = received,
            lossPercent = lossPercent,
            minMs = minMs,
            avgMs = avgMs,
            maxMs = maxMs,
            jitterMs = jitterMs,
            samplesMs = samples,
        )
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
