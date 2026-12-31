package com.ahmedsameh.routerh188a.ui.tabs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Troubleshoot
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ahmedsameh.routerh188a.data.DiscoveredHost
import com.ahmedsameh.routerh188a.data.LanScanState
import com.ahmedsameh.routerh188a.data.OpenPortResult
import com.ahmedsameh.routerh188a.data.PingSummary
import com.ahmedsameh.routerh188a.ui.JetBrainsMonoFontFamily
import com.ahmedsameh.routerh188a.ui.LocalRouterColors
import com.ahmedsameh.routerh188a.ui.components.AlertBanner
import com.ahmedsameh.routerh188a.ui.components.ElevatedSectionCard
import com.ahmedsameh.routerh188a.ui.components.StatusPill

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LanScannerCard(
    scanState: LanScanState,
    isScanning: Boolean,
    errorMessage: String?,
    gatewayIp: String,
    hideSensitiveInfo: Boolean,
    onStartScan: () -> Unit,
    onCancelScan: () -> Unit,
    onScanPorts: (String) -> Unit,
) {
    val ext = LocalRouterColors.current
    val targetProgress = if (scanState.total > 0) {
        (scanState.scanned.toFloat() / scanState.total.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow),
        label = "lan_scan_progress",
    )

    ElevatedSectionCard(
        title = "ماسح الشبكة المحلية (LAN)",
        icon = Icons.Rounded.Radar,
        trailing = {
            if (scanState.subnet.isNotBlank()) {
                StatusPill(
                    text = if (hideSensitiveInfo) "LAN /24" else scanState.subnet,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    monospace = !hideSensitiveInfo,
                )
            }
        },
    ) {
        Text(
            text = "يكتشف الأجهزة النشطة فعليًا على الواي فاي بدون الحاجة لتسجيل الدخول إلى الراوتر (يكتشف أيضًا الأجهزة ذات IP ثابت).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = if (isScanning) onCancelScan else onStartScan,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("lan_scan_button"),
            ) {
                Icon(
                    imageVector = if (isScanning) Icons.Rounded.Stop else Icons.Rounded.Radar,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isScanning) "إيقاف الفحص" else "فحص الشبكة الآن",
                    fontWeight = FontWeight.Bold,
                )
            }
            OutlinedButton(
                onClick = { onScanPorts(gatewayIp) },
                enabled = gatewayIp.isNotBlank(),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("scan_gateway_ports_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("منافذ الراوتر")
            }
        }

        AnimatedVisibility(visible = isScanning || scanState.scanned > 0) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (isScanning) {
                            "جارٍ المسح: ${scanState.scanned} / ${scanState.total}"
                        } else {
                            "تم اكتشاف ${scanState.hosts.size} جهاز نشط"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isScanning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (isScanning) {
                        StatusPill(
                            text = "${(targetProgress * 100).toInt()}%",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            monospace = true,
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                )
            }
        }

        errorMessage?.let { err ->
            Spacer(Modifier.height(10.dp))
            AlertBanner(
                icon = Icons.Rounded.Warning,
                title = "تعذر فحص الشبكة",
                message = err,
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        }

        if (scanState.hosts.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                scanState.hosts.forEach { host ->
                    DiscoveredHostRow(
                        host = host,
                        hideSensitiveInfo = hideSensitiveInfo,
                        extCardBorder = ext.cardBorder,
                        onlineDot = ext.onlineDot,
                        onScanPorts = { onScanPorts(host.ip) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiscoveredHostRow(
    host: DiscoveredHost,
    hideSensitiveInfo: Boolean,
    extCardBorder: androidx.compose.ui.graphics.Color,
    onlineDot: androidx.compose.ui.graphics.Color,
    onScanPorts: () -> Unit,
) {
    val displayIp = if (hideSensitiveInfo && !host.isGateway) maskLanIp(host.ip) else host.ip
    val icon = when {
        host.isGateway -> Icons.Rounded.Router
        host.isSelf -> Icons.Rounded.Smartphone
        else -> Icons.Rounded.Radar
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, extCardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (host.isGateway) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.secondaryContainer,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (host.isGateway) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(19.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(onlineDot),
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = displayIp,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (host.isGateway) {
                        StatusPill(
                            text = "راوتر",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    } else if (host.isSelf) {
                        StatusPill(
                            text = "جهازك",
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
                host.hostname?.takeIf { !host.isSelf }?.let { name ->
                    Text(
                        text = name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(3.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    StatusPill(
                        text = "${host.latencyMs} ms",
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        monospace = true,
                    )
                    host.openPorts.forEach { port ->
                        StatusPill(
                            text = ":$port",
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.primary,
                            monospace = true,
                        )
                    }
                }
            }
            // Preserve full 48dp touch target
            IconButton(
                onClick = onScanPorts,
                modifier = Modifier.testTag("scan_host_ports_${host.ip.replace('.', '_')}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Troubleshoot,
                    contentDescription = "فحص المنافذ",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
fun PortScanDialog(
    host: String,
    results: List<OpenPortResult>,
    isScanning: Boolean,
    errorMessage: String?,
    hideSensitiveInfo: Boolean = false,
    isGateway: Boolean = false,
    onRescan: () -> Unit,
    onDismiss: () -> Unit,
) {
    val ext = LocalRouterColors.current
    val riskyCount = results.count { it.isRisky }
    val displayHost = if (hideSensitiveInfo && !isGateway) maskLanIp(host) else host

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("فحص المنافذ والأمان", fontWeight = FontWeight.Bold)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = displayHost,
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isScanning) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 8.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("جارٍ فحص أشهر المنافذ المحلية…", style = MaterialTheme.typography.bodyMedium)
                    }
                } else if (errorMessage != null) {
                    Text(errorMessage, color = MaterialTheme.colorScheme.error)
                } else if (results.isEmpty()) {
                    AlertBanner(
                        icon = Icons.Rounded.Security,
                        title = "لا توجد منافذ شائعة مفتوحة",
                        message = "لم يُكتشف أي منفذ مفتوح من قائمة الـ 19 منفذًا الشائعة على هذا الجهاز.",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                } else {
                    if (riskyCount > 0) {
                        AlertBanner(
                            icon = Icons.Rounded.Warning,
                            title = "تم رصد $riskyCount منفذ حساس",
                            message = "تحقق من عدم الحاجة لهذه الخدمات المفتوحة على الشبكة المحلية.",
                            containerColor = ext.warningContainer,
                            contentColor = ext.onWarningContainer,
                        )
                    }
                    results.forEach { port ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = if (port.isRisky) {
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                            Text(
                                                text = ":${port.port}",
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.Bold,
                                                ),
                                                color = if (port.isRisky) MaterialTheme.colorScheme.error
                                                else MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                        Text(
                                            text = port.service,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    StatusPill(
                                        text = "${port.latencyMs} ms",
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        monospace = true,
                                    )
                                }
                                port.riskNote?.let { note ->
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = note,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق")
            }
        },
        dismissButton = {
            TextButton(onClick = onRescan, enabled = !isScanning) {
                Text("إعادة الفحص")
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PingSummaryRow(summary: PingSummary) {
    val ext = LocalRouterColors.current
    val avg = summary.avgMs
    val color = when {
        !summary.reachable || avg == null -> MaterialTheme.colorScheme.error
        summary.lossPercent > 0 -> ext.warning
        avg < 40 -> MaterialTheme.colorScheme.tertiary
        avg < 120 -> ext.warning
        else -> MaterialTheme.colorScheme.error
    }
    val progress = when {
        !summary.reachable || avg == null -> 0f
        else -> (avg / 200f).coerceIn(0.06f, 1f)
    }
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
        label = "ping_summary_progress",
    )

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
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
                    text = summary.label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = "(${summary.host})",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            StatusPill(
                text = if (summary.reachable && avg != null) "$avg ms" else "غير متاح",
                containerColor = color.copy(alpha = 0.14f),
                contentColor = color,
                monospace = summary.reachable,
            )
        }
        LinearProgressIndicator(
            progress = { animatedProgress },
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50)),
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (summary.minMs != null && summary.maxMs != null) {
                StatusPill(
                    text = "Min ${summary.minMs} / Max ${summary.maxMs} ms",
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    monospace = true,
                )
            }
            summary.jitterMs?.let { jitter ->
                StatusPill(
                    text = "Jitter $jitter ms",
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    monospace = true,
                )
            }
            StatusPill(
                text = "Loss ${summary.lossPercent}%",
                containerColor = if (summary.lossPercent > 0) ext.warningContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = if (summary.lossPercent > 0) ext.onWarningContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
                monospace = true,
            )
        }
    }
}

private fun maskLanIp(ip: String): String {
    val parts = ip.split('.')
    return if (parts.size == 4) "${parts[0]}.${parts[1]}.•••.${parts[3]}" else ip
}
