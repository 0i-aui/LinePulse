package com.ahmedsameh.routerh188a.ui.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ahmedsameh.routerh188a.data.LineHistoryPoint
import com.ahmedsameh.routerh188a.data.NetworkDiagnostics
import com.ahmedsameh.routerh188a.data.QuotaConfig
import com.ahmedsameh.routerh188a.data.RouterSnapshot
import com.ahmedsameh.routerh188a.ui.JetBrainsMonoFontFamily
import com.ahmedsameh.routerh188a.ui.LocalRouterColors
import com.ahmedsameh.routerh188a.ui.components.AlertBanner
import com.ahmedsameh.routerh188a.ui.components.ElevatedSectionCard
import com.ahmedsameh.routerh188a.ui.components.HealthScoreRing
import com.ahmedsameh.routerh188a.ui.components.InfoRow
import com.ahmedsameh.routerh188a.ui.components.LineTrendSparkline
import com.ahmedsameh.routerh188a.ui.components.QuickActionTile
import com.ahmedsameh.routerh188a.ui.components.SpeedGaugeCard
import com.ahmedsameh.routerh188a.ui.components.StatusPill
import com.ahmedsameh.routerh188a.ui.components.UsageBreakdownBar
import com.ahmedsameh.routerh188a.ui.components.formatDecimal1
import com.ahmedsameh.routerh188a.ui.components.formatTimeShort
import com.ahmedsameh.routerh188a.ui.components.formatUsage

@Composable
fun OverviewTab(
    snapshot: RouterSnapshot?,
    lineHistory: List<LineHistoryPoint>,
    quota: QuotaConfig,
    listState: LazyListState,
    isLoading: Boolean,
    loadError: String?,
    hideSensitiveInfo: Boolean,
    showMobileDataWarning: Boolean,
    onCopiedMessage: (String) -> Unit,
    onRetry: () -> Unit,
    onEditQuota: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWifi: () -> Unit,
    onOpenDevices: () -> Unit,
    onReconnectClick: () -> Unit,
    onRebootClick: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val clipboard = LocalClipboardManager.current
    val ext = LocalRouterColors.current
    val healthReport = remember(snapshot?.dsl) { snapshot?.dsl?.evaluateHealth() }
    val onlineCount = remember(snapshot?.devices) {
        snapshot?.devices?.count { it.isOnline && !it.isBlocked } ?: 0
    }
    val downHistory = remember(lineHistory) { lineHistory.map { it.downstreamMbps } }
    val snrHistory = remember(lineHistory) { lineHistory.map { it.noiseMarginDb } }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (showMobileDataWarning) {
            item(key = "mobile_data_warning") {
                AlertBanner(
                    icon = Icons.Rounded.WifiOff,
                    title = "الهاتف غير متصل بالواي فاي",
                    message = "أنت تستخدم بيانات الموبايل حاليًا. اتصل بشبكة واي فاي الراوتر للوصول إليه محليًا.",
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }

        if (snapshot?.isMockData == true) {
            item(key = "demo_banner") {
                AlertBanner(
                    icon = Icons.Rounded.Info,
                    title = "وضع المعاينة التجريبي",
                    message = "البيانات المعروضة تجريبية. للاتصال براوتر فودافون الحقيقي افتح الإعدادات.",
                    containerColor = ext.warningContainer,
                    contentColor = ext.onWarningContainer,
                    action = {
                        TextButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("demo_open_settings_button"),
                        ) {
                            Text("إعدادات", color = ext.onWarningContainer, fontWeight = FontWeight.Bold)
                        }
                    },
                )
            }
        }

        if (loadError != null) {
            item(key = "load_error") {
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        }
                    }
                }
            }
        }

        if (snapshot == null && isLoading) {
            item(key = "loading_state") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 72.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(strokeWidth = 3.dp)
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "جارٍ قراءة بيانات الراوتر…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            return@LazyColumn
        }

        val data = snapshot ?: return@LazyColumn
        val health = healthReport ?: return@LazyColumn

        // HERO ROUTER STATUS CARD
        item(key = "hero_status") {
            RouterHeroCard(
                snapshot = data,
                hideSensitiveInfo = hideSensitiveInfo,
                onCopyWanIp = {
                    NetworkDiagnostics.copyToClipboard(
                        context = context,
                        label = "WAN IP",
                        text = data.status.wanIp,
                        sensitive = false,
                    )
                    onCopiedMessage("تم نسخ WAN IP")
                },
            )
        }

        // QUICK ACTIONS ROW (Router Chef shortcuts)
        item(key = "quick_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickActionTile(
                    icon = Icons.Rounded.Sync,
                    label = "تغيير IP",
                    tint = MaterialTheme.colorScheme.secondary,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    onClick = onReconnectClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_reconnect_button"),
                )
                QuickActionTile(
                    icon = Icons.Rounded.PowerSettingsNew,
                    label = "ريستارت",
                    tint = MaterialTheme.colorScheme.primary,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                    onClick = onRebootClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_reboot_button"),
                )
                QuickActionTile(
                    icon = Icons.Rounded.ContentCopy,
                    label = "تقرير 888",
                    tint = MaterialTheme.colorScheme.tertiary,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.75f),
                    onClick = {
                        val report = data.buildSupportReport(hideSensitiveInfo = hideSensitiveInfo)
                        clipboard.setText(AnnotatedString(report))
                        onCopiedMessage("تم نسخ تقرير الخط لدعم فودافون")
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_report_button"),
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
        item(key = "speed_gauges") {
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
                    modifier = Modifier.weight(1f),
                )
                SpeedGaugeCard(
                    title = "الرفع",
                    speedMbps = data.dsl.upstreamMbps,
                    maxMbps = data.dsl.maxUpstreamMbps,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    icon = Icons.Rounded.ArrowUpward,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // VODAFONE QUOTA CALCULATOR CARD (Router Chef Pro extra)
        item(key = "quota_calculator") {
            val pctRemaining = ((1f - quota.usedFraction) * 100f).toInt().coerceIn(0, 100)
            val quotaColor = when {
                pctRemaining >= 40 -> MaterialTheme.colorScheme.tertiary
                pctRemaining >= 20 -> ext.warning
                else -> MaterialTheme.colorScheme.error
            }
            ElevatedSectionCard(
                title = "حاسبة الباقة الشهرية",
                icon = Icons.Rounded.DataUsage,
                trailing = {
                    TextButton(
                        onClick = onEditQuota,
                        modifier = Modifier.testTag("edit_quota_button"),
                    ) {
                        Text("تعديل", fontWeight = FontWeight.Bold)
                    }
                },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column {
                        Text(
                            text = "المتبقي من باقة ${quota.totalGb} GB",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = "${formatDecimal1(quota.remainingGb)} GB",
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = quotaColor,
                            )
                        }
                    }
                    StatusPill(
                        text = "$pctRemaining% متبقي",
                        containerColor = quotaColor.copy(alpha = 0.14f),
                        contentColor = quotaColor,
                    )
                }
                Spacer(Modifier.height(10.dp))
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { (1f - quota.usedFraction).coerceIn(0f, 1f) },
                    color = quotaColor,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(9.dp)
                        .clip(RoundedCornerShape(50)),
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "المسموح يوميًا: ${formatDecimal1(quota.dailyBudgetGb)} GB",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "باقي ${quota.daysLeftInCycle} يوم للتجديد",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // DSL HEALTH SCORE & DIAGNOSTICS
        item(key = "dsl_health") {
            val scoreColor = when {
                health.score >= 85 -> MaterialTheme.colorScheme.tertiary
                health.score >= 60 -> ext.warning
                else -> MaterialTheme.colorScheme.error
            }
            ElevatedSectionCard(
                title = "جودة خط الإنترنت",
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    HealthScoreRing(
                        score = health.score,
                        label = health.overallLabel,
                        ringColor = scoreColor,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        InfoRow("SNR التنزيل", "${data.dsl.noiseMarginDb} dB", ltrValue = true, valueColor = scoreColor)
                        InfoRow("التوهين", "${data.dsl.attenuationDb} dB", ltrValue = true)
                        InfoRow("الباقة الأنسب", data.dsl.recommendedVodafoneTier(), monospace = false)
                    }
                }

                if (data.dsl.upstreamNoiseMarginDb > 0.0 ||
                    data.dsl.upstreamAttenuationDb > 0.0 ||
                    data.dsl.crcErrors > 0 ||
                    data.dsl.fecErrors > 0
                ) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    if (data.dsl.upstreamNoiseMarginDb > 0.0) {
                        InfoRow("SNR الرفع", "${data.dsl.upstreamNoiseMarginDb} dB", ltrValue = true)
                    }
                    if (data.dsl.upstreamAttenuationDb > 0.0) {
                        InfoRow("التوهين (رفع)", "${data.dsl.upstreamAttenuationDb} dB", ltrValue = true)
                    }
                    if (data.dsl.crcErrors > 0) {
                        InfoRow(
                            "أخطاء CRC",
                            data.dsl.crcErrors.toString(),
                            ltrValue = true,
                            valueColor = if (data.dsl.crcErrors >= 100) MaterialTheme.colorScheme.error else ext.warning,
                        )
                    }
                    if (data.dsl.fecErrors > 0) {
                        InfoRow("أخطاء FEC", data.dsl.fecErrors.toString(), ltrValue = true)
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    health.notes.forEach { note ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = if (health.score >= 85) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
                                contentDescription = null,
                                tint = scoreColor,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(16.dp),
                            )
                            Text(
                                text = note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    text = "استقرار سرعة التنزيل (${lineHistory.size} قراءة)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                LineTrendSparkline(
                    values = downHistory,
                    lineColor = MaterialTheme.colorScheme.primary,
                    unit = "Mbps",
                )
                if (snrHistory.size >= 2) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "استقرار SNR (هامش الضوضاء)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    LineTrendSparkline(
                        values = snrHistory,
                        lineColor = scoreColor,
                        unit = "dB",
                    )
                }
            }
        }

        // NETWORK SUMMARY & USAGE
        item(key = "network_summary") {
            ElevatedSectionCard(
                title = "ملخص الشبكة والجلسة",
                icon = Icons.Rounded.Wifi,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MiniSummaryTile(
                        icon = Icons.Rounded.Wifi,
                        label = "واي فاي 2.4G",
                        value = data.wifi.ssid,
                        onClick = onOpenWifi,
                        modifier = Modifier.weight(1f),
                    )
                    MiniSummaryTile(
                        icon = Icons.Rounded.Devices,
                        label = "الأجهزة المتصلة",
                        value = "$onlineCount / ${data.wifi.maxDevices}",
                        onClick = onOpenDevices,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                // Fixed bidi layout: keep Arabic status pill separate from LTR 5GHz SSID
                data.wifi.ssid5g?.let { ssid5 ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "شبكة 5 GHz",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            StatusPill(
                                text = if (data.wifi.enabled5g) "مفعّلة" else "معطّلة",
                                containerColor = if (data.wifi.enabled5g) {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                contentColor = if (data.wifi.enabled5g) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = ssid5,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                InfoRow("DNS الأساسي", data.primaryDns, ltrValue = true)
                InfoRow("استهلاك الجلسة", formatUsage(data.usageTodayMb), ltrValue = true)
                if (data.rxMb > 0 || data.txMb > 0) {
                    Spacer(Modifier.height(8.dp))
                    UsageBreakdownBar(rxMb = data.rxMb, txMb = data.txMb)
                }
            }
        }

        // HARDWARE INFO
        item(key = "hardware_info") {
            ElevatedSectionCard(
                title = "معلومات الجهاز",
                icon = Icons.Rounded.Router,
                trailing = {
                    StatusPill(
                        text = formatTimeShort(data.capturedAtMs),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        monospace = true,
                    )
                },
            ) {
                InfoRow("الموديل", data.status.model, ltrValue = true)
                InfoRow("الفيرموير", data.status.firmware, ltrValue = true)
                InfoRow("حالة الخط", data.dsl.lineStatus, ltrValue = true)
                InfoRow("السيريال", data.status.serialNumber, ltrValue = true)
            }
        }
    }
}

@Composable
private fun RouterHeroCard(
    snapshot: RouterSnapshot,
    hideSensitiveInfo: Boolean,
    onCopyWanIp: () -> Unit,
) {
    val ext = LocalRouterColors.current
    val wanDisplay = if (hideSensitiveInfo) snapshot.status.wanIpMasked else snapshot.status.wanIp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(
                Brush.linearGradient(
                    colors = listOf(ext.heroStart, ext.heroEnd),
                ),
            ),
    ) {
        // Subtle atmospheric signal arcs drawn in background Canvas
        Canvas(modifier = Modifier.matchParentSize()) {
            val origin = Offset(size.width * 0.14f, size.height * 0.5f)
            val arcColor = ext.heroAccent.copy(alpha = 0.13f)
            listOf(42.dp, 74.dp, 108.dp, 144.dp).forEach { r ->
                drawCircle(
                    color = arcColor,
                    radius = r.toPx(),
                    center = origin,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
        }

        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(
                    text = if (snapshot.isMockData) "وضع المعاينة" else "متصل بالراوتر",
                    containerColor = Color.White.copy(alpha = 0.12f),
                    contentColor = Color.White,
                    dotColor = if (snapshot.isMockData) Color(0xFFFBBF24) else ext.onlineDot,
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
                        text = snapshot.status.model,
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
