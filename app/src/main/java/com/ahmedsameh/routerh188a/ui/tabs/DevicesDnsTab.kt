package com.ahmedsameh.routerh188a.ui.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ahmedsameh.routerh188a.data.ConnectedDevice
import com.ahmedsameh.routerh188a.data.DnsPreset
import com.ahmedsameh.routerh188a.data.DnsPresets
import com.ahmedsameh.routerh188a.data.NetworkValidators
import com.ahmedsameh.routerh188a.data.PingTargetResult
import com.ahmedsameh.routerh188a.data.RouterSnapshot
import com.ahmedsameh.routerh188a.ui.JetBrainsMonoFontFamily
import com.ahmedsameh.routerh188a.ui.LocalRouterColors
import com.ahmedsameh.routerh188a.ui.components.ElevatedSectionCard
import com.ahmedsameh.routerh188a.ui.components.LtrTextField
import com.ahmedsameh.routerh188a.ui.components.StatusPill

private enum class DeviceFilter(val label: String) {
    ALL("الكل"),
    ONLINE("متصل"),
    BLOCKED("محظور"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DevicesAndDnsTab(
    snapshot: RouterSnapshot?,
    listState: LazyListState,
    deviceAliases: Map<String, String>,
    isBusy: Boolean,
    hideSensitiveInfo: Boolean,
    pingResults: List<PingTargetResult>,
    isPinging: Boolean,
    onCopiedMessage: (String) -> Unit,
    onManualBlockClick: () -> Unit,
    onRenameDevice: (ConnectedDevice) -> Unit,
    onToggleBlock: (ConnectedDevice, Boolean) -> Unit,
    onApplyDns: (String, String) -> Unit,
    onRunPing: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val ext = LocalRouterColors.current

    var searchQuery by remember { mutableStateOf("") }
    var deviceFilter by remember { mutableStateOf(DeviceFilter.ALL) }
    var primaryDns by remember(snapshot?.primaryDns) {
        mutableStateOf(snapshot?.primaryDns?.takeUnless { it == "—" } ?: "")
    }
    var secondaryDns by remember(snapshot?.secondaryDns) {
        mutableStateOf(snapshot?.secondaryDns?.takeUnless { it == "—" } ?: "")
    }

    val allDevices = snapshot?.devices.orEmpty()
    val normalizedAliases = remember(deviceAliases) {
        deviceAliases.mapKeys { NetworkValidators.normalizeMac(it.key) }
    }
    val (onlineCount, blockedCount) = remember(allDevices) {
        var online = 0
        var blocked = 0
        for (dev in allDevices) {
            if (dev.isBlocked) blocked++
            else if (dev.isOnline) online++
        }
        online to blocked
    }
    val filteredDevices = remember(allDevices, normalizedAliases, deviceFilter, searchQuery) {
        val q = searchQuery.trim()
        allDevices.filter { dev ->
            val alias = normalizedAliases[NetworkValidators.normalizeMac(dev.macAddress)]
            val displayName = alias ?: dev.name
            val matchesFilter = when (deviceFilter) {
                DeviceFilter.ALL -> true
                DeviceFilter.ONLINE -> dev.isOnline && !dev.isBlocked
                DeviceFilter.BLOCKED -> dev.isBlocked
            }
            val matchesSearch = q.isEmpty() ||
                displayName.contains(q, ignoreCase = true) ||
                dev.name.contains(q, ignoreCase = true) ||
                dev.ipAddress.contains(q, ignoreCase = true) ||
                dev.ipMasked.contains(q, ignoreCase = true) ||
                dev.macMasked.contains(q, ignoreCase = true) ||
                dev.macAddress.contains(q, ignoreCase = true)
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
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // SEARCH & FILTERS
        item(key = "devices_header") {
            ElevatedSectionCard(
                title = "الأجهزة المتصلة (${allDevices.size})",
                icon = Icons.Rounded.Devices,
                trailing = {
                    // Preserves 48dp minimum touch target
                    IconButton(
                        onClick = onManualBlockClick,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("manual_block_mac_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "حظر MAC يدويًا",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث بالاسم أو IP أو MAC") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "مسح البحث")
                            }
                        }
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("device_search_input"),
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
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
            }
        }

        // DEVICE LIST
        if (filteredDevices.isEmpty()) {
            item(key = "devices_empty") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, ext.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SearchOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(36.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "لا توجد أجهزة مطابقة",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "جرّب تغيير الفلتر أو مسح نص البحث.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(filteredDevices, key = { it.macAddress }) { device ->
                val alias = normalizedAliases[NetworkValidators.normalizeMac(device.macAddress)]
                DeviceCard(
                    device = device,
                    alias = alias,
                    hideSensitiveInfo = hideSensitiveInfo,
                    isBusy = isBusy,
                    onRename = { onRenameDevice(device) },
                    onCopyMac = {
                        clipboard.setText(AnnotatedString(device.macAddress))
                        onCopiedMessage("تم نسخ MAC: ${device.macAddress}")
                    },
                    onToggleBlock = { onToggleBlock(device, !device.isBlocked) },
                )
            }
        }

        // DNS PRESETS GRID
        item(key = "dns_presets") {
            ElevatedSectionCard(
                title = "إعدادات DNS السريعة",
                icon = Icons.Rounded.Dns,
            ) {
                Text(
                    text = "اختر مزود DNS جاهز بضغطة واحدة أو أدخل عناوين مخصصة:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DnsPresets.all.chunked(2).forEach { rowPresets ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowPresets.forEach { preset ->
                                DnsPresetCard(
                                    preset = preset,
                                    selected = primaryDns.trim() == preset.primary,
                                    onClick = {
                                        primaryDns = preset.primary
                                        secondaryDns = preset.secondary
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (rowPresets.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                LtrTextField(
                    value = primaryDns,
                    onValueChange = { primaryDns = it },
                    label = "DNS الأساسي",
                    keyboardType = KeyboardType.Number,
                    isError = !primaryValid,
                    supportingText = if (!primaryValid) "صيغة IPv4 غير صالحة" else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dns_primary_input"),
                )
                Spacer(Modifier.height(8.dp))
                LtrTextField(
                    value = secondaryDns,
                    onValueChange = { secondaryDns = it },
                    label = "DNS الاحتياطي (اختياري)",
                    keyboardType = KeyboardType.Number,
                    isError = !secondaryValid,
                    supportingText = if (!secondaryValid) "صيغة IPv4 غير صالحة" else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dns_secondary_input"),
                )
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { onApplyDns(primaryDns.trim(), secondaryDns.trim()) },
                    enabled = !isBusy && primaryDns.isNotBlank() && primaryValid && secondaryValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("apply_dns_button"),
                ) {
                    Text("تطبيق إعدادات DNS", fontWeight = FontWeight.Bold)
                }
            }
        }

        // PING LATENCY DIAGNOSTICS + FASTEST DNS CTA
        item(key = "ping_diagnostics") {
            val fastestDnsResult = remember(pingResults) {
                pingResults
                    .filter { it.dnsPreset != null && it.reachable && it.latencyMs != null }
                    .minByOrNull { it.latencyMs ?: Int.MAX_VALUE }
            }
            ElevatedSectionCard(
                title = "فحص الاستجابة وأسرع DNS",
                icon = Icons.Rounded.NetworkCheck,
            ) {
                Text(
                    text = "قياس زمن الوصول للراوتر وخوادم DNS العالمية لاختيار الأسرع لألعابك وتصفحك.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (pingResults.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        pingResults.forEach { res ->
                            PingResultRow(result = res)
                        }
                    }
                }
                if (fastestDnsResult?.dnsPreset != null && fastestDnsResult.latencyMs != null) {
                    val best = fastestDnsResult.dnsPreset
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            primaryDns = best.primary
                            secondaryDns = best.secondary
                            onApplyDns(best.primary, best.secondary)
                        },
                        enabled = !isBusy && !isPinging,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("apply_fastest_dns_button"),
                    ) {
                        Text(
                            text = "تطبيق الأسرع: ${best.name} (${fastestDnsResult.latencyMs} ms)",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onRunPing,
                    enabled = !isPinging,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("run_ping_button"),
                ) {
                    if (isPinging) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("جارٍ الفحص…")
                    } else {
                        Icon(Icons.Rounded.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("بدء فحص الاستجابة")
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceCard(
    device: ConnectedDevice,
    alias: String?,
    hideSensitiveInfo: Boolean,
    isBusy: Boolean,
    onRename: () -> Unit,
    onCopyMac: () -> Unit,
    onToggleBlock: () -> Unit,
) {
    val ext = LocalRouterColors.current
    val displayName = alias ?: device.name
    val lowerName = displayName.lowercase()
    val displayedMac = if (hideSensitiveInfo) device.macMasked else device.macAddress
    val displayedIp = if (hideSensitiveInfo) device.ipMasked else device.ipAddress
    val deviceIcon = when {
        device.isBlocked -> Icons.Rounded.Block
        lowerName.contains("phone") || lowerName.contains("pixel") || lowerName.contains("galaxy") || lowerName.contains("iphone") || lowerName.contains("android") -> Icons.Rounded.PhoneAndroid
        lowerName.contains("laptop") || lowerName.contains("macbook") || lowerName.contains("pc") || lowerName.contains("desktop") -> Icons.Rounded.Laptop
        lowerName.contains("tv") || lowerName.contains("chromecast") || lowerName.contains("roku") -> Icons.Rounded.Tv
        lowerName.contains("playstation") || lowerName.contains("ps5") || lowerName.contains("ps4") || lowerName.contains("xbox") -> Icons.Rounded.SportsEsports
        device.connectionType.contains("LAN", ignoreCase = true) -> Icons.Rounded.Lan
        device.connectionType.contains("Wi-Fi", ignoreCase = true) -> Icons.Rounded.Wifi
        else -> Icons.Rounded.Devices
    }
    val tint = if (device.isBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val badgeBg = if (device.isBlocked) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, ext.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(badgeBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = deviceIcon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        device.isBlocked -> MaterialTheme.colorScheme.error
                                        device.isOnline -> ext.onlineDot
                                        else -> MaterialTheme.colorScheme.outline
                                    },
                                ),
                        )
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (alias != null && alias != device.name) {
                        Text(
                            text = device.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = "${device.connectionType} • $displayedIp",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = displayedMac,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Full 48dp minimum touch targets preserved
                    IconButton(onClick = onRename) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "تسمية الجهاز",
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    IconButton(onClick = onCopyMac) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "نسخ MAC",
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                OutlinedButton(
                    onClick = onToggleBlock,
                    enabled = !isBusy,
                    border = BorderStroke(
                        1.dp,
                        if (device.isBlocked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text(
                        text = if (device.isBlocked) "فك الحظر" else "حظر الجهاز",
                        color = if (device.isBlocked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun DnsPresetCard(
    preset: DnsPreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalRouterColors.current
    Surface(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else ext.cardBorder,
        ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = preset.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (preset.badge.isNotEmpty()) {
                    StatusPill(
                        text = preset.badge,
                        containerColor = if (selected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        contentColor = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = preset.primary,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = preset.description,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PingResultRow(result: PingTargetResult) {
    val ext = LocalRouterColors.current
    val latency = result.latencyMs
    val color = when {
        !result.reachable || latency == null -> MaterialTheme.colorScheme.error
        latency < 40 -> MaterialTheme.colorScheme.tertiary
        latency < 120 -> ext.warning
        else -> MaterialTheme.colorScheme.error
    }
    val progress = when {
        !result.reachable || latency == null -> 0f
        else -> (latency / 200f).coerceIn(0.06f, 1f)
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(color),
                )
                Text(
                    text = result.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = "(${result.host})",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            StatusPill(
                text = if (result.reachable && latency != null) "$latency ms" else "غير متاح",
                containerColor = color.copy(alpha = 0.14f),
                contentColor = color,
                monospace = result.reachable,
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50)),
        )
    }
}
