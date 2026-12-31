package com.ahmedsameh.routerh188a.ui.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ahmedsameh.routerh188a.data.RouterSnapshot
import com.ahmedsameh.routerh188a.data.SectionState
import com.ahmedsameh.routerh188a.data.ZteH188aClient
import com.ahmedsameh.routerh188a.data.ZteH188aParser
import com.ahmedsameh.routerh188a.ui.JetBrainsMonoFontFamily
import com.ahmedsameh.routerh188a.ui.LocalRouterColors
import com.ahmedsameh.routerh188a.ui.SectionStateLabels
import com.ahmedsameh.routerh188a.ui.components.AlertBanner
import com.ahmedsameh.routerh188a.ui.components.ElevatedSectionCard
import com.ahmedsameh.routerh188a.ui.components.InfoRow
import com.ahmedsameh.routerh188a.ui.components.OverviewSkeleton
import com.ahmedsameh.routerh188a.ui.components.QuickActionTile
import com.ahmedsameh.routerh188a.ui.components.SpeedGaugeCard
import com.ahmedsameh.routerh188a.ui.components.StatusPill
import com.ahmedsameh.routerh188a.ui.components.UtilizationBar
import com.ahmedsameh.routerh188a.ui.components.copySensitiveToClipboard
import com.ahmedsameh.routerh188a.ui.components.formatClockTime

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverviewTab(
    snapshot: RouterSnapshot?,
    listState: LazyListState,
    isLoading: Boolean,
    loadError: String?,
    hideSensitiveInfo: Boolean,
    showMobileDataWarning: Boolean,
    writesEnabled: Boolean = false,
    lastUpdatedTimeMs: Long? = null,
    onCopiedMessage: (String) -> Unit,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWifi: () -> Unit,
    onOpenDevices: () -> Unit,
    onRebootClick: () -> Unit,
    onCopyDiagnostics: () -> Unit = {},
) {
    val context = LocalContext.current
    val ext = LocalRouterColors.current
    val onlineCount = remember(snapshot?.devices) {
        snapshot?.devices?.count { it.isOnline && !it.isBlocked } ?: 0
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (showMobileDataWarning) {
            item(key = "mobile_data_warning", contentType = "banner") {
                AlertBanner(
                    icon = Icons.Rounded.WifiOff,
                    title = "الهاتف غير متصل بالواي فاي",
                    message = "أنت تستخدم بيانات الموبايل حاليًا. اتصل بشبكة واي فاي الراوتر للوصول إليه محليًا.",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }

        if (loadError != null) {
            item(key = "load_error", contentType = "error") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = "حالة الاتصال بالراوتر",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = loadError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Spacer(Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = onRetry,
                                enabled = !isLoading,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError,
                                ),
                                modifier = Modifier.testTag("retry_connection_button"),
                            ) {
                                Text("إعادة المحاولة")
                            }
                            OutlinedButton(
                                onClick = onOpenSettings,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.4f)),
                            ) {
                                Text("إعدادات الاتصال", color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                            OutlinedButton(
                                onClick = onCopyDiagnostics,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.4f)),
                                modifier = Modifier.testTag("copy_diagnostics_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("نسخ التشخيص", color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }
                }
            }
        }

        if (snapshot == null && isLoading) {
            item(key = "loading_state", contentType = "skeleton") {
                OverviewSkeleton()
            }
            return@LazyColumn
        }

        val data = snapshot ?: return@LazyColumn

        val dslState = data.sectionState("dsl")
        val wifiState = data.sectionState("wifi_status")
        val radioState = data.sectionState("wifi_radio")
        val devicesState = data.sectionState("devices")
        val dnsState = data.sectionState("dns")
        val failedKeys = (data.sectionErrors.keys - ZteH188aClient.TIMEOUT_SECTION_KEY).toList()
        val unknownKeys = data.sectionStates.filterValues { it == SectionState.UNKNOWN }.keys.toList()
        val timeoutMessage = data.sectionErrors[ZteH188aClient.TIMEOUT_SECTION_KEY]

        if (data.sectionErrors.isNotEmpty() || unknownKeys.isNotEmpty()) {
            item(key = "partial_errors", contentType = "banner") {
                AlertBanner(
                    icon = Icons.Rounded.Warning,
                    title = if (timeoutMessage != null) "انتهت مهلة القراءة جزئيًا" else "تحميل جزئي للبيانات",
                    message = SectionStateLabels.formatPartialBannerMessage(
                        failedKeys = failedKeys,
                        unknownKeys = unknownKeys,
                        timeoutMessage = timeoutMessage,
                    ),
                    containerColor = ext.warningContainer,
                    contentColor = ext.onWarningContainer,
                    action = {
                        OutlinedButton(
                            onClick = onCopyDiagnostics,
                            border = BorderStroke(1.dp, ext.onWarningContainer.copy(alpha = 0.4f)),
                            modifier = Modifier.testTag("partial_copy_diagnostics_button"),
                        ) {
                            Text("نسخ التشخيص", color = ext.onWarningContainer)
                        }
                    },
                )
            }
        }

        // HERO ROUTER STATUS CARD
        item(key = "hero_status", contentType = "hero") {
            RouterHeroCard(
                snapshot = data,
                hideSensitiveInfo = hideSensitiveInfo,
                isStale = loadError != null,
                lastUpdatedTimeMs = lastUpdatedTimeMs,
                onCopyWanIp = {
                    copySensitiveToClipboard(context, "WAN IP", data.status.wanIp)
                    onCopiedMessage("تم نسخ WAN IP (كمحتوى حساس)")
                },
            )
        }

        // QUICK ACTIONS ROW
        item(key = "quick_actions", contentType = "quick_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickActionTile(
                    icon = Icons.Rounded.PowerSettingsNew,
                    label = if (writesEnabled) "إعادة تشغيل" else "إعادة التشغيل (بيتا)",
                    tint = MaterialTheme.colorScheme.primary,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    enabled = writesEnabled,
                    onClick = onRebootClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_reboot_button"),
                )
                QuickActionTile(
                    icon = Icons.Rounded.Settings,
                    label = "الإعدادات",
                    tint = MaterialTheme.colorScheme.onSurface,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_settings_button"),
                )
            }
        }

        // DUAL SPEED GAUGES
        item(key = "speed_gauges", contentType = "speed_gauges") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SpeedGaugeCard(
                    title = "التنزيل",
                    speedMbps = data.dsl.downstreamMbps,
                    maxMbps = data.dsl.maxDownstreamMbps,
                    accentColor = MaterialTheme.colorScheme.primary,
                    icon = Icons.Rounded.ArrowDownward,
                    hasValue = data.dsl.hasDownstreamRate,
                    modifier = Modifier.weight(1f),
                )
                SpeedGaugeCard(
                    title = "الرفع",
                    speedMbps = data.dsl.upstreamMbps,
                    maxMbps = data.dsl.maxUpstreamMbps,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    icon = Icons.Rounded.ArrowUpward,
                    hasValue = data.dsl.hasUpstreamRate,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // DSL LINE (raw values as reported by the router; no invented scoring)
        item(key = "dsl_line", contentType = "section_card") {
            ElevatedSectionCard(
                title = "خط الإنترنت",
                icon = Icons.Rounded.Speed,
                trailing = {
                    StatusPill(
                        text = data.dsl.modulation,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        monospace = true,
                    )
                },
            ) {
                val absent = RouterSnapshot.ABSENT_VALUE
                if (dslState != SectionState.LOADED) {
                    Text(
                        text = if (dslState == SectionState.FAILED) {
                            "تعذرت قراءة بيانات خط DSL من الراوتر."
                        } else {
                            "لم تُقرأ بيانات خط DSL من الراوتر."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.warning,
                    )
                    Spacer(Modifier.height(6.dp))
                }
                InfoRow("حالة الخط", SectionStateLabels.formatValueOrState(dslState, data.dsl.lineStatus), ltrValue = dslState == SectionState.LOADED)
                InfoRow(
                    "سرعة التنزيل الحالية",
                    if (data.dsl.hasDownstreamRate) "${data.dsl.downstreamMbps} Mb/s" else absent,
                    ltrValue = true,
                )
                InfoRow(
                    "سرعة الرفع الحالية",
                    if (data.dsl.hasUpstreamRate) "${data.dsl.upstreamMbps} Mb/s" else absent,
                    ltrValue = true,
                )
                InfoRow(
                    "السرعة القصوى (تنزيل/رفع)",
                    "${if (data.dsl.hasMaxDownstreamRate) data.dsl.maxDownstreamMbps else absent} / ${if (data.dsl.hasMaxUpstreamRate) data.dsl.maxUpstreamMbps else absent} Mb/s",
                    ltrValue = true,
                )
                val showDownUtil = data.dsl.hasDownstreamRate && data.dsl.hasMaxDownstreamRate && data.dsl.maxDownstreamMbps > 0.0
                val showUpUtil = data.dsl.hasUpstreamRate && data.dsl.hasMaxUpstreamRate && data.dsl.maxUpstreamMbps > 0.0
                if (showDownUtil || showUpUtil) {
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (showDownUtil) {
                            UtilizationBar(
                                label = "نسبة سرعة التنزيل من الأقصى",
                                currentMbps = data.dsl.downstreamMbps,
                                maxMbps = data.dsl.maxDownstreamMbps,
                                accentColor = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (showUpUtil) {
                            UtilizationBar(
                                label = "نسبة سرعة الرفع من الأقصى",
                                currentMbps = data.dsl.upstreamMbps,
                                maxMbps = data.dsl.maxUpstreamMbps,
                                accentColor = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                InfoRow(
                    "SNR التنزيل",
                    SectionStateLabels.formatDslDb(
                        hasValue = data.dsl.hasNoiseMargin,
                        value = data.dsl.noiseMarginDb,
                        isRaw = data.dsl.noiseMarginIsRaw,
                    ),
                    ltrValue = true,
                )
                InfoRow(
                    "SNR الرفع",
                    SectionStateLabels.formatDslDb(
                        hasValue = data.dsl.hasUpstreamNoiseMargin,
                        value = data.dsl.upstreamNoiseMarginDb,
                        isRaw = data.dsl.upstreamNoiseMarginIsRaw,
                    ),
                    ltrValue = true,
                )
                InfoRow(
                    "التوهين (تنزيل/رفع)",
                    SectionStateLabels.formatDslDbPair(
                        hasFirst = data.dsl.hasAttenuation,
                        first = data.dsl.attenuationDb,
                        firstIsRaw = data.dsl.attenuationIsRaw,
                        hasSecond = data.dsl.hasUpstreamAttenuation,
                        second = data.dsl.upstreamAttenuationDb,
                        secondIsRaw = data.dsl.upstreamAttenuationIsRaw,
                    ),
                    ltrValue = true,
                )
                InfoRow(
                    "أخطاء CRC",
                    if (data.dsl.hasCrcErrors) data.dsl.crcErrors.toString() else absent,
                    ltrValue = true,
                )
                data.dsl.scalingNote?.let { note ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "تنبيه وحدة القياس: $note",
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.warning,
                    )
                }
            }
        }

        // NETWORK SUMMARY & USAGE
        item(key = "network_summary", contentType = "section_card") {
            ElevatedSectionCard(
                title = "ملخص الشبكة",
                icon = Icons.Rounded.DataUsage,
            ) {
                val ssid24Display = SectionStateLabels.formatValueOrState(
                    wifiState,
                    if (hideSensitiveInfo) ZteH188aParser.maskSsid(data.wifi.ssid) else data.wifi.ssid,
                )
                val devicesCountDisplay = SectionStateLabels.formatDevicesCountLabel(devicesState, onlineCount)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MiniSummaryTile(
                        icon = Icons.Rounded.Wifi,
                        label = "واي فاي 2.4G",
                        value = ssid24Display,
                        onClick = onOpenWifi,
                        modifier = Modifier.weight(1f),
                    )
                    MiniSummaryTile(
                        icon = Icons.Rounded.Devices,
                        label = "الأجهزة المتصلة",
                        value = devicesCountDisplay,
                        onClick = onOpenDevices,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                data.wifi.ssid5g?.let { ssid5 ->
                    val ssid5Display = if (hideSensitiveInfo) ZteH188aParser.maskSsid(ssid5) else ssid5
                    val value5g = when {
                        wifiState != SectionState.LOADED -> SectionStateLabels.formatValueOrState(wifiState, ssid5Display)
                        radioState != SectionState.LOADED -> "$ssid5Display (حالة التشغيل غير مؤكدة)"
                        data.wifi.enabled5g -> ssid5Display
                        else -> "$ssid5Display (معطلة)"
                    }
                    InfoRow(
                        "شبكة 5 GHz",
                        value5g,
                        ltrValue = wifiState == SectionState.LOADED && radioState == SectionState.LOADED,
                    )
                }
                InfoRow("DNS الأساسي", SectionStateLabels.formatValueOrState(dnsState, data.primaryDns), ltrValue = dnsState == SectionState.LOADED)
                InfoRow("DNS الاحتياطي", SectionStateLabels.formatValueOrState(dnsState, data.secondaryDns), ltrValue = dnsState == SectionState.LOADED)
            }
        }

        // FIREWALL STATUS (HAR-verified read-only: firewall_homepage_lua.lua)
        data.firewall?.let { fw ->
            item(key = "firewall_status", contentType = "section_card") {
                val levelLabel = when (fw.level.lowercase(java.util.Locale.US)) {
                    "high" -> "مرتفع (High)"
                    "middle", "medium" -> "متوسط (Middle)"
                    "low" -> "منخفض (Low)"
                    else -> fw.level
                }
                val antiAttackText = when (fw.antiAttackEnabled) {
                    true -> "مفعّل"
                    false -> "معطّل"
                    null -> RouterSnapshot.ABSENT_VALUE
                }
                ElevatedSectionCard(
                    title = "جدار الحماية (Firewall)",
                    icon = Icons.Rounded.Security,
                    trailing = {
                        StatusPill(
                            text = antiAttackText,
                            containerColor = when (fw.antiAttackEnabled) {
                                true -> MaterialTheme.colorScheme.tertiaryContainer
                                false -> ext.warningContainer
                                null -> MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            contentColor = when (fw.antiAttackEnabled) {
                                true -> MaterialTheme.colorScheme.onTertiaryContainer
                                false -> ext.onWarningContainer
                                null -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            dotColor = when (fw.antiAttackEnabled) {
                                true -> ext.onlineDot
                                false -> ext.warning
                                null -> null
                            },
                        )
                    },
                ) {
                    InfoRow("مستوى الحماية", levelLabel, ltrValue = false)
                    InfoRow("الحماية من الهجمات (AntiAttack)", antiAttackText, ltrValue = false)
                }
            }
        }

        // HARDWARE INFO
        item(key = "hardware_info", contentType = "section_card") {
            ElevatedSectionCard(
                title = "معلومات الجهاز",
                icon = Icons.Rounded.Router,
            ) {
                InfoRow("الموديل (من الراوتر)", data.status.model, ltrValue = true)
                InfoRow("الفيرموير", data.status.firmware, ltrValue = true)
                InfoRow("حالة الخط", data.dsl.lineStatus, ltrValue = true)
                InfoRow("السيريال (مموّه)", data.status.serialNumber, ltrValue = true)
            }
        }
    }
}

@Composable
private fun RouterHeroCard(
    snapshot: RouterSnapshot,
    hideSensitiveInfo: Boolean,
    isStale: Boolean,
    lastUpdatedTimeMs: Long?,
    onCopyWanIp: () -> Unit,
) {
    val ext = LocalRouterColors.current
    val wanDisplay = if (hideSensitiveInfo) snapshot.status.wanIpMasked else snapshot.status.wanIp
    val heroAccent = ext.heroAccent
    val formattedLastUpdated = remember(lastUpdatedTimeMs) {
        lastUpdatedTimeMs?.let { formatClockTime(it) }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(
                Brush.linearGradient(
                    colors = listOf(ext.heroStart, ext.heroEnd),
                ),
            )
            .drawWithCache {
                val origin = Offset(size.width * 0.14f, size.height * 0.5f)
                val arcColor = heroAccent.copy(alpha = 0.13f)
                val stroke = Stroke(width = 1.5.dp.toPx())
                val radii = floatArrayOf(42.dp.toPx(), 74.dp.toPx(), 108.dp.toPx(), 144.dp.toPx())
                onDrawBehind {
                    for (r in radii) {
                        drawCircle(
                            color = arcColor,
                            radius = r,
                            center = origin,
                            style = stroke,
                        )
                    }
                }
            },
    ) {

        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(
                    text = if (isStale) "آخر قراءة (قد تكون قديمة)" else "متصل بالراوتر",
                    containerColor = Color.White.copy(alpha = 0.12f),
                    contentColor = Color.White,
                    dotColor = if (isStale) ext.warning else ext.onlineDot,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(14.dp),
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = snapshot.status.uptime,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                            ),
                            color = Color.White.copy(alpha = 0.85f),
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ext.heroAccent.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SignalCellularAlt,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = snapshot.status.model.takeUnless { it == RouterSnapshot.ABSENT_VALUE }
                            ?: "LinePulse • H188A",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = snapshot.status.connectionState,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White.copy(alpha = 0.08f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "WAN IP",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.72f),
                    )
                    Spacer(Modifier.width(10.dp))
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = wanDisplay,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (snapshot.status.wanIp != "--") {
                        // 48dp minimum touch target preserved (no .size(<48.dp) on IconButton)
                        IconButton(
                            onClick = onCopyWanIp,
                            modifier = Modifier.testTag("copy_wan_ip_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "نسخ WAN IP",
                                tint = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
            if (formattedLastUpdated != null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "آخر تحديث ",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.65f),
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = formattedLastUpdated,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                            ),
                            color = Color.White.copy(alpha = 0.78f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniSummaryTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(6.dp))
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
