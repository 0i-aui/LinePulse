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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ahmedsameh.routerh188a.data.DailyUsageDelta
import com.ahmedsameh.routerh188a.data.RouterSnapshot
import com.ahmedsameh.routerh188a.ui.JetBrainsMonoFontFamily
import com.ahmedsameh.routerh188a.ui.LocalRouterColors
import com.ahmedsameh.routerh188a.ui.components.AlertBanner
import com.ahmedsameh.routerh188a.ui.components.ElevatedSectionCard
import com.ahmedsameh.routerh188a.ui.components.HealthScoreRing
import com.ahmedsameh.routerh188a.ui.components.InfoRow
import com.ahmedsameh.routerh188a.ui.components.QuickActionTile
import com.ahmedsameh.routerh188a.ui.components.SpeedGaugeCard
import com.ahmedsameh.routerh188a.ui.components.StatusPill
import com.ahmedsameh.routerh188a.ui.components.UsageBreakdownBar
import com.ahmedsameh.routerh188a.ui.components.copySensitiveToClipboard
import com.ahmedsameh.routerh188a.ui.components.formatUsage

@Composable
fun OverviewTab(
    snapshot: RouterSnapshot?,
    dailyUsageDelta: DailyUsageDelta?,
    listState: LazyListState,
    isLoading: Boolean,
    loadError: String?,
    hideSensitiveInfo: Boolean,
    showMobileDataWarning: Boolean,
    onCopiedMessage: (String) -> Unit,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWifi: () -> Unit,
    onOpenDevices: () -> Unit,
    onReconnectClick: () -> Unit,
    onRebootClick: () -> Unit,
) {
    val context = LocalContext.current
    val ext = LocalRouterColors.current
    // Fixed: remember outside conditional let to keep Compose slot table stable.
    val healthReport = remember(snapshot?.dsl) { snapshot?.dsl?.evaluateHealth() }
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

        if (snapshot?.sectionErrors?.isNotEmpty() == true) {
            item(key = "partial_errors") {
                val labels = snapshot.sectionErrors.keys.joinToString("، ") { key ->
                    when (key) {
                        "status" -> "حالة الجهاز"
                        "wan" -> "بيانات WAN"
                        "dsl" -> "خط DSL"
                        "wifi" -> "الواي فاي"
                        "devices" -> "الأجهزة"
                        "dns" -> "DNS"
                        "mac_filter" -> "قائمة الحظر"
                        else -> key
                    }
                }
                AlertBanner(
                    icon = Icons.Rounded.Warning,
                    title = "تحميل جزئي للبيانات",
                    message = "تعذر قراءة بعض الأقسام من الراوتر: $labels. باقي البيانات المعروضة حقيقية من آخر قراءة.",
                    containerColor = ext.warningContainer,
                    contentColor = ext.onWarningContainer,
                )
            }
        }

        // HERO ROUTER STATUS CARD
        item(key = "hero_status") {
            RouterHeroCard(
                snapshot = data,
                hideSensitiveInfo = hideSensitiveInfo,
                onCopyWanIp = {
                    copySensitiveToClipboard(context, "WAN IP", data.status.wanIp)
                    onCopiedMessage("تم نسخ WAN IP (كمحتوى حساس)")
                },
            )
        }

        // QUICK ACTIONS ROW
        item(key = "quick_actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickActionTile(
                    icon = Icons.Rounded.Sync,
                    label = "تغيير IP",
                    tint = MaterialTheme.colorScheme.secondary,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    onClick = onReconnectClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_reconnect_button"),
                )
                QuickActionTile(
                    icon = Icons.Rounded.PowerSettingsNew,
                    label = "إعادة تشغيل",
                    tint = MaterialTheme.colorScheme.primary,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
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
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        InfoRow("SNR التنزيل", "${data.dsl.noiseMarginDb} dB", ltrValue = true, valueColor = scoreColor)
                        InfoRow("التوهين", "${data.dsl.attenuationDb} dB", ltrValue = true)
                        if (data.dsl.crcErrors > 0) {
                            InfoRow(
                                "أخطاء CRC",
                                data.dsl.crcErrors.toString(),
                                ltrValue = true,
                                valueColor = if (data.dsl.crcErrors >= 100) MaterialTheme.colorScheme.error else ext.warning,
                            )
                        }
                    }
                }

                if (data.dsl.upstreamNoiseMarginDb > 0.0 || data.dsl.upstreamAttenuationDb > 0.0) {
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
            }
        }

        // NETWORK SUMMARY & USAGE
        item(key = "network_summary") {
            ElevatedSectionCard(
                title = "ملخص الشبكة والاستهلاك",
                icon = Icons.Rounded.DataUsage,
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
                data.wifi.ssid5g?.let { ssid5 ->
                    InfoRow(
                        "شبكة 5 GHz",
                        if (data.wifi.enabled5g) ssid5 else "$ssid5 (معطلة)",
                        ltrValue = true,
                    )
                }
                InfoRow("DNS الأساسي", data.primaryDns, ltrValue = true)
                InfoRow("استهلاك منذ آخر اتصال", formatUsage(data.usageTodayMb), ltrValue = true)
                if (!data.isMockData) {
                    val dailyText = if (dailyUsageDelta?.hasMeasuredDelta == true) {
                        formatUsage(dailyUsageDelta.totalMb)
                    } else {
                        "قيد القياس محليًا"
                    }
                    InfoRow(
                        "المُقدّر اليوم (فرق العدادات)",
                        dailyText,
                        ltrValue = dailyUsageDelta?.hasMeasuredDelta == true,
                    )
                }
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
