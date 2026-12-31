package com.ahmedsameh.routerh188a.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

data class DiscoveredHost(
    val ip: String,
    val hostname: String?,
    val latencyMs: Long,
    val openPorts: List<Int>,
    val isGateway: Boolean,
    val isSelf: Boolean,
)

data class OpenPortResult(
    val port: Int,
    val service: String,
    val latencyMs: Long,
    val isRisky: Boolean,
    val riskNote: String?,
)

data class LanScanState(
    val subnet: String = "",
    val scanned: Int = 0,
    val total: Int = 254,
    val hosts: List<DiscoveredHost> = emptyList(),
)

/**
 * Pure local LAN discovery and private-IP port scanner.
 * Strictly restricted to RFC 1918 private LAN IPv4 addresses.
 */
object LanScanner {

    private const val DISCOVERY_TCP_TIMEOUT_MS = 220
    private const val DISCOVERY_REACHABLE_TIMEOUT_MS = 180
    private const val PORT_SCAN_TIMEOUT_MS = 450
    private const val DISCOVERY_CONCURRENCY = 28
    private const val PORT_SCAN_CONCURRENCY = 12

    private val DISCOVERY_PORTS = intArrayOf(80, 443, 22, 445, 53, 554, 8008, 8080, 9100, 62078)

    internal data class PortDefinition(
        val port: Int,
        val service: String,
        val isRisky: Boolean = false,
        val riskNote: String? = null,
    )

    internal val COMMON_PORTS: List<PortDefinition> = listOf(
        PortDefinition(21, "FTP", isRisky = true, riskNote = "بروتوكول غير مشفّر — يفضّل تعطيله"),
        PortDefinition(22, "SSH"),
        PortDefinition(23, "Telnet", isRisky = true, riskNote = "اتصال غير مشفّر وخطير أمنيًا"),
        PortDefinition(53, "DNS"),
        PortDefinition(80, "HTTP"),
        PortDefinition(139, "NetBIOS", isRisky = true, riskNote = "مشاركة ملفات قديمة على الشبكة"),
        PortDefinition(443, "HTTPS"),
        PortDefinition(445, "SMB", isRisky = true, riskNote = "مشاركة ملفات Windows — راقب من يصل إليها"),
        PortDefinition(554, "RTSP (كاميرا)"),
        PortDefinition(1883, "MQTT (IoT)"),
        PortDefinition(3306, "MySQL", isRisky = true, riskNote = "قاعدة بيانات مكشوفة على الشبكة"),
        PortDefinition(3389, "RDP", isRisky = true, riskNote = "سطح مكتب بعيد مكشوف على الشبكة"),
        PortDefinition(5000, "UPnP / HTTP"),
        PortDefinition(5357, "WSD"),
        PortDefinition(7547, "TR-069", isRisky = true, riskNote = "منفذ إدارة مزود الخدمة — شائع في استهداف الراوترات"),
        PortDefinition(8008, "Google Cast"),
        PortDefinition(8080, "HTTP-Alt"),
        PortDefinition(8443, "HTTPS-Alt"),
        PortDefinition(9100, "Printer (RAW)"),
    )

    internal fun classifyPort(port: Int, latencyMs: Long): OpenPortResult {
        val def = COMMON_PORTS.firstOrNull { it.port == port }
        return OpenPortResult(
            port = port,
            service = def?.service ?: "TCP/$port",
            latencyMs = latencyMs,
            isRisky = def?.isRisky ?: false,
            riskNote = def?.riskNote,
        )
    }

    /** Extracts "a.b.c" from a valid private IPv4 address, or null otherwise. */
    fun subnetPrefixOf(ip: String): String? {
        val clean = ip.trim()
        if (!NetworkValidators.isPrivateLanIpv4(clean)) return null
        val parts = clean.split('.')
        if (parts.size != 4) return null
        return "${parts[0]}.${parts[1]}.${parts[2]}"
    }

    /** Finds this device's active private LAN IPv4 address, if available. */
    fun findLocalIpv4(): String? = runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
        while (interfaces.hasMoreElements()) {
            val iface = interfaces.nextElement()
            if (!iface.isUp || iface.isLoopback) continue
            val addrs = iface.inetAddresses
            while (addrs.hasMoreElements()) {
                val addr = addrs.nextElement()
                if (addr is Inet4Address && !addr.isLoopbackAddress) {
                    val ip = addr.hostAddress ?: continue
                    if (NetworkValidators.isPrivateLanIpv4(ip)) return ip
                }
            }
        }
        null
    }.getOrNull()

    suspend fun discoverSubnet(
        gatewayIp: String,
        onProgress: (LanScanState) -> Unit,
    ): LanScanState = withContext(Dispatchers.IO) {
        val selfIp = findLocalIpv4()
        val cleanGateway = gatewayIp.trim().takeIf { NetworkValidators.isPrivateLanIpv4(it) }
        val prefix = selfIp?.let(::subnetPrefixOf)
            ?: cleanGateway?.let(::subnetPrefixOf)
            ?: subnetPrefixOf(RouterConnectionSettings.DEFAULT_GATEWAY_IP)
            ?: throw IllegalArgumentException("تعذر تحديد شبكة محلية صالحة للفحص.")

        val subnetLabel = "$prefix.0/24"
        val total = 254
        val scannedCounter = AtomicInteger(0)
        val maxEmitted = AtomicInteger(-1)
        val progressLock = Any()
        val found = ConcurrentHashMap<String, DiscoveredHost>()
        val semaphore = Semaphore(DISCOVERY_CONCURRENCY)

        fun sortedHosts(): List<DiscoveredHost> =
            found.values.sortedWith(
                compareByDescending<DiscoveredHost> { it.isGateway }
                    .thenByDescending { it.isSelf }
                    .thenBy { it.ip.substringAfterLast('.').toIntOrNull() ?: 999 },
            )

        fun emitMonotonic(done: Int, force: Boolean = false) {
            synchronized(progressLock) {
                if (force || done >= maxEmitted.get()) {
                    if (done > maxEmitted.get()) maxEmitted.set(done)
                    onProgress(
                        LanScanState(
                            subnet = subnetLabel,
                            scanned = maxEmitted.get().coerceAtLeast(0),
                            total = total,
                            hosts = sortedHosts(),
                        ),
                    )
                }
            }
        }

        emitMonotonic(0, force = true)

        coroutineScope {
            for (hostId in 1..total) {
                val ip = "$prefix.$hostId"
                launch {
                    semaphore.withPermit {
                        val host = if (ip == selfIp) {
                            DiscoveredHost(
                                ip = ip,
                                hostname = "هذا الهاتف",
                                latencyMs = 1L,
                                openPorts = emptyList(),
                                isGateway = ip == cleanGateway,
                                isSelf = true,
                            )
                        } else {
                            probeHost(ip = ip, isGateway = ip == cleanGateway)
                        }
                        if (host != null) {
                            found[ip] = host
                        }
                        val done = scannedCounter.incrementAndGet()
                        // Throttle UI updates while keeping discovery snappy and immediate on hits.
                        if (host != null || done % 8 == 0 || done == total) {
                            emitMonotonic(done, force = host != null)
                        }
                    }
                }
            }
        }

        val finalState = LanScanState(
            subnet = subnetLabel,
            scanned = total,
            total = total,
            hosts = sortedHosts(),
        )
        onProgress(finalState)
        finalState
    }

    private fun probeHost(ip: String, isGateway: Boolean): DiscoveredHost? {
        if (!NetworkValidators.isPrivateLanIpv4(ip)) return null
        val openPorts = mutableListOf<Int>()
        var bestLatency: Long? = null

        val reachableStart = System.nanoTime()
        val icmpReachable = runCatching {
            InetAddress.getByName(ip).isReachable(DISCOVERY_REACHABLE_TIMEOUT_MS)
        }.getOrDefault(false)
        if (icmpReachable) {
            bestLatency = ((System.nanoTime() - reachableStart) / 1_000_000L).coerceAtLeast(1L)
        }

        for (port in DISCOVERY_PORTS) {
            val latency = tcpConnectLatency(ip, port, DISCOVERY_TCP_TIMEOUT_MS)
            if (latency != null) {
                openPorts.add(port)
                if (bestLatency == null || latency < bestLatency) {
                    bestLatency = latency
                }
                // Once we confirm a non-gateway host is alive, check only 1 extra high-value port.
                if (!isGateway && openPorts.size >= 2) break
            } else if (!icmpReachable && port == 53 && openPorts.isEmpty()) {
                // Keep probing remaining common ports when ICMP didn't answer.
                continue
            }
        }

        if (!icmpReachable && openPorts.isEmpty()) return null

        val hostname = runCatching {
            val resolved = InetAddress.getByName(ip).canonicalHostName
            if (resolved.isNotBlank() && resolved != ip) resolved else null
        }.getOrNull()

        return DiscoveredHost(
            ip = ip,
            hostname = hostname,
            latencyMs = bestLatency ?: 1L,
            openPorts = openPorts,
            isGateway = isGateway,
            isSelf = false,
        )
    }

    /** Scans common TCP ports on a single private LAN IPv4 address. */
    suspend fun scanPorts(host: String): List<OpenPortResult> = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        require(NetworkValidators.isPrivateLanIpv4(cleanHost)) {
            "فحص المنافذ مسموح فقط لعناوين الشبكة المحلية الخاصة."
        }
        val results = ConcurrentHashMap<Int, OpenPortResult>()
        val semaphore = Semaphore(PORT_SCAN_CONCURRENCY)

        coroutineScope {
            for (def in COMMON_PORTS) {
                launch {
                    semaphore.withPermit {
                        val latency = tcpConnectLatency(cleanHost, def.port, PORT_SCAN_TIMEOUT_MS)
                        if (latency != null) {
                            results[def.port] = classifyPort(def.port, latency)
                        }
                    }
                }
            }
        }

        results.values.sortedBy { it.port }
    }

    private fun tcpConnectLatency(host: String, port: Int, timeoutMs: Int): Long? {
        val startNs = System.nanoTime()
        return try {
            Socket().use { socket ->
                socket.soTimeout = timeoutMs
                socket.connect(InetSocketAddress(host, port), timeoutMs)
            }
            ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        } catch (_: Exception) {
            null
        }
    }
}
