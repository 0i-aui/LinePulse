package com.ahmedsameh.routerh188a.ui.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ahmedsameh.routerh188a.data.ConnectedDevice
import com.ahmedsameh.routerh188a.data.DnsPreset
import com.ahmedsameh.routerh188a.ui.components.AlertBanner
import com.ahmedsameh.routerh188a.data.DnsPresets
import com.ahmedsameh.routerh188a.data.NetworkValidators
import com.ahmedsameh.routerh188a.data.PingTargetResult
import com.ahmedsameh.routerh188a.data.RouterSnapshot
import com.ahmedsameh.routerh188a.data.SectionState
import com.ahmedsameh.routerh188a.ui.JetBrainsMonoFontFamily
import com.ahmedsameh.routerh188a.ui.LocalRouterColors
import com.ahmedsameh.routerh188a.ui.SectionStateLabels
import com.ahmedsameh.routerh188a.ui.components.ElevatedSectionCard
import com.ahmedsameh.routerh188a.ui.components.LtrTextField
import com.ahmedsameh.routerh188a.ui.components.StatusPill
import com.ahmedsameh.routerh188a.ui.components.copySensitiveToClipboard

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
    writesEnabled: Boolean = false,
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
    val context = LocalContext.current
    val ext = LocalRouterColors.current

    var searchQuery by remember { mutableStateOf("") }
    var deviceFilter by remember { mutableStateOf(DeviceFilter.ALL) }
    var primaryDns by remember(snapshot?.primaryDns) {
        mutableStateOf(snapshot?.primaryDns?.takeUnless { it == RouterSnapshot.ABSENT_VALUE } ?: "")
    }
    var secondaryDns by remember(snapshot?.secondaryDns) {
        mutableStateOf(snapshot?.secondaryDns?.takeUnless { it == RouterSnapshot.ABSENT_VALUE } ?: "")
    }

    val devicesState = snapshot?.sectionState("devices") ?: SectionState.UNKNOWN
    val dnsState = snapshot?.sectionState("dns") ?: SectionState.UNKNOWN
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
    val filteredDevices = remember(allDevices, normalizedAliases, deviceFilter, searchQuery, hideSensitiveInfo) {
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
                dev.ipMasked.contains(q, ignoreCase = true) ||
                dev.macMasked.contains(q, ignoreCase = true) ||
                (!hideSensitiveInfo && (
                    dev.ipAddress.contains(q, ignoreCase = true) ||
                        dev.macAddress.contains(q, ignoreCase = true)
                    ))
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
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // SEARCH & FILTERS
        item(key = "devices_header") {
            ElevatedSectionCard(
                title = SectionStateLabels.formatDevicesHeaderTitle(devicesState, allDevices.size),
                icon = Icons.Rounded.Devices,
                trailing = {
                    // Preserves 48dp minimum touch target
                    IconButton(
                        onClick = onManualBlockClick,
                        enabled = writesEnabled && !isBusy,
                        modifier = Modifier.testTag("manual_block_mac_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = if (writesEnabled) {
                                "حظر MAC يدويًا"
                            } else {
                                "حظر MAC يدويًا (معطّل في البيتا)"
                            },
                            tint = if (writesEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            },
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
                            label = {
                                Text(
                                    if (devicesState == SectionState.LOADED) "${filter.label} ($count)"
                                    else "${filter.label} (--)",
                                )
                            },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "ملاحظة: الظهور في جدول DHCP لا يضمن اتصال الجهاز حاليًا.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // DEVICE LIST
        if (devicesState != SectionState.LOADED) {
            item(key = "devices_error_or_unknown") {
                AlertBanner(
                    icon = Icons.Rounded.Info,
                    title = if (devicesState == SectionState.FAILED) "تعذرت قراءة قائمة الأجهزة" else "حالة الأجهزة غير معروفة",
                    message = snapshot?.sectionErrors?.get("devices")
                        ?: "لم تُقرأ قائمة الأجهزة من جدول DHCP في الراوتر.",
                    containerColor = ext.warningContainer,
                    contentColor = ext.onWarningContainer,
                )
            }
        } else if (filteredDevices.isEmpty()) {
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
            items(filteredDevices, key = { NetworkValidators.normalizeMac(it.macAddress) }) { device ->
                val alias = normalizedAliases[NetworkValidators.normalizeMac(device.macAddress)]
                DeviceCard(
                    device = device,
                    alias = alias,
                    hideSensitiveInfo = hideSensitiveInfo,
                    isBusy = isBusy,
                    writesEnabled = writesEnabled,
                    onRename = { onRenameDevice(device) },
                    onCopyMac = {
                        copySensitiveToClipboard(context, "MAC Address", device.macAddress)
                        onCopiedMessage("تم نسخ MAC (كمحتوى حساس)")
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
                if (dnsState != SectionState.LOADED) {
                    AlertBanner(
                        icon = Icons.Rounded.Info,
                        title = if (dnsState == SectionState.FAILED) "تعذرت قراءة إعدادات DNS" else "حالة DNS غير معروفة",
                        message = snapshot?.sectionErrors?.get("dns")
                            ?: "لم تُقرأ إعدادات DNS من الراوتر.",
                        containerColor = ext.warningContainer,
                        contentColor = ext.onWarningContainer,
                    )
                    Spacer(Modifier.height(10.dp))
                }
                AlertBanner(
                    icon = Icons.Rounded.Info,
                    title = "نسخة البيتا للقراءة فقط",
                    message = "تطبيق DNS وNextDNS معطّل في البيتا حتى إثبات طلب الحفظ من الراوتر. يعمل NextDNS عبر DNS الـLAN فقط بدون مفتاح API، مع حفظ القيم السابقة واسترجاعها وإعادة القراءة بعد التعديل. تنبيه: IPv6 DNS أو Private DNS (DoT) أو VPN قد تتجاوز DNS الخاص بالراوتر.",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Spacer(Modifier.height(10.dp))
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
                                    enabled = writesEnabled && !isBusy,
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
                    enabled = writesEnabled && !isBusy,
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
                    enabled = writesEnabled && !isBusy,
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
                    enabled = writesEnabled && !isBusy && primaryDns.isNotBlank() && primaryValid && secondaryValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("apply_dns_button"),
                ) {
                    Text(
                        if (writesEnabled) "تطبيق إعدادات DNS" else "تطبيق إعدادات DNS (معطّل في البيتا)",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        // TCP CONNECT LATENCY DIAGNOSTICS
        item(key = "ping_diagnostics") {
            ElevatedSectionCard(
                title = "فحص زمن اتصال TCP (منفذ 443)",
                icon = Icons.Rounded.NetworkCheck,
            ) {
                Text(
                    text = "يقيس زمن اتصال TCP بالمنفذ 443 للراوتر محليًا وخوادم DNS خارجية (1.1.1.1 و8.8.8.8 و9.9.9.9) عند الضغط على الزر فقط.",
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
                Spacer(Modifier.height(12.dp))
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
                        Text("بدء فحص زمن اتصال TCP")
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
    writesEnabled: Boolean,
    onRename: () -> Unit,
    onCopyMac: () -> Unit,
    onToggleBlock: () -> Unit,
) {
    val ext = LocalRouterColors.current
    val displayName = alias ?: device.name
    val displayedMac = if (hideSensitiveInfo) device.macMasked else device.macAddress
    val displayedIp = if (hideSensitiveInfo) device.ipMasked else device.ipAddress
    val deviceIcon = when {
        device.isBlocked -> Icons.Rounded.Block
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
                    enabled = writesEnabled && !isBusy,
                    border = BorderStroke(
                        1.dp,
                        if (!writesEnabled) {
                            MaterialTheme.colorScheme.outlineVariant
                        } else if (device.isBlocked) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    ),
                ) {
                    Text(
                        text = when {
                            !writesEnabled -> "الحظر معطّل"
                            device.isBlocked -> "فك الحظر"
                            else -> "حظر الجهاز"
                        },
                        color = when {
                            !writesEnabled -> MaterialTheme.colorScheme.onSurfaceVariant
                            device.isBlocked -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.error
                        },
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
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalRouterColors.current
    Surface(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.55f)
            .clip(MaterialTheme.shapes.medium)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            ),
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
            Text(
                text = preset.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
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
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = "(${result.host})",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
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
