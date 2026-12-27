package com.ahmedsameh.routerh188a.ui.tabs

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.ahmedsameh.routerh188a.data.NetworkDiagnostics
import com.ahmedsameh.routerh188a.data.NetworkValidators
import com.ahmedsameh.routerh188a.data.RouterSnapshot
import com.ahmedsameh.routerh188a.data.WifiUpdate
import com.ahmedsameh.routerh188a.data.ZteH188aParser
import com.ahmedsameh.routerh188a.ui.LocalRouterColors
import com.ahmedsameh.routerh188a.ui.components.AlertBanner
import com.ahmedsameh.routerh188a.ui.components.ElevatedSectionCard
import com.ahmedsameh.routerh188a.ui.components.LtrTextField
import com.ahmedsameh.routerh188a.ui.components.StatusPill
import kotlin.math.abs
import kotlin.math.roundToInt

private val SPEED_OPTIONS: List<Int?> = listOf(null, 2, 5, 10, 15, 25)
private val CHANNEL_24G_OPTIONS = listOf("Auto") + (1..13).map { it.toString() }
private val RECOMMENDED_24G_CHANNELS = setOf("1", "6", "11")
private val CHANNEL_5G_OPTIONS = listOf("Auto", "36", "40", "44", "48", "149", "153", "157", "161")
private val POWER_OPTIONS = listOf(20, 40, 60, 80, 100)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WifiTab(
    snapshot: RouterSnapshot?,
    listState: LazyListState,
    isBusy: Boolean,
    saveSuccessCount: Int,
    onCopiedMessage: (String) -> Unit,
    onSaveWifi: (WifiUpdate) -> Unit,
) {
    val wifi = snapshot?.wifi
    val context = LocalContext.current

    var ssid by remember(wifi?.ssid) { mutableStateOf(wifi?.ssid ?: "") }
    var newPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var wifiEnabled by remember(wifi?.enabled) { mutableStateOf(wifi?.enabled ?: true) }
    var hiddenSsid by remember(wifi?.hidden) { mutableStateOf(wifi?.hidden ?: false) }
    var selectedChannel by remember(wifi?.channel) { mutableStateOf(wifi?.channel ?: "Auto") }
    var selectedPower by remember(wifi?.signalPercent) {
        mutableIntStateOf(
            POWER_OPTIONS.minByOrNull { abs(it - (wifi?.signalPercent ?: 100)) } ?: 100,
        )
    }

    var ssid5g by remember(wifi?.ssid5g) { mutableStateOf(wifi?.ssid5g ?: "") }
    var enabled5g by remember(wifi?.enabled5g) { mutableStateOf(wifi?.enabled5g ?: false) }
    var selectedChannel5g by remember(wifi?.channel5g) { mutableStateOf(wifi?.channel5g ?: "Auto") }
    var hidden5g by remember(wifi?.hidden5g) { mutableStateOf(wifi?.hidden5g ?: false) }
    var password5g by remember { mutableStateOf("") }
    var showPassword5g by remember { mutableStateOf(false) }

    var maxDevices by remember(wifi?.maxDevices) { mutableFloatStateOf((wifi?.maxDevices ?: 32).toFloat()) }
    var selectedSpeedLimit by remember(wifi?.speedLimitMbps) { mutableStateOf(wifi?.speedLimitMbps) }

    LaunchedEffect(saveSuccessCount) {
        if (saveSuccessCount > 0) {
            newPassword = ""
            password5g = ""
        }
    }

    val ssidBytes = remember(ssid) { ssid.trim().toByteArray(Charsets.UTF_8).size }
    val ssidValid = NetworkValidators.isValidSsid(ssid)
    val passValid = newPassword.isEmpty() || NetworkValidators.isValidWifiPassword(newPassword)

    val ssid5gBytes = remember(ssid5g) { ssid5g.trim().toByteArray(Charsets.UTF_8).size }
    val show5gSection = wifi?.ssid5g != null || snapshot?.isMockData == true
    val ssid5gValid = !show5gSection || ssid5g.isBlank() || NetworkValidators.isValidSsid(ssid5g)
    val pass5gValid = password5g.isEmpty() || NetworkValidators.isValidWifiPassword(password5g)

    val ext = LocalRouterColors.current
    val initialPower = remember(wifi?.signalPercent) {
        POWER_OPTIONS.minByOrNull { abs(it - (wifi?.signalPercent ?: 100)) } ?: 100
    }
    val hasUnsavedChanges = remember(
        wifi,
        ssid,
        newPassword,
        wifiEnabled,
        hiddenSsid,
        selectedChannel,
        selectedPower,
        ssid5g,
        enabled5g,
        selectedChannel5g,
        hidden5g,
        password5g,
        maxDevices,
        selectedSpeedLimit,
    ) {
        wifi != null && (
            ssid != wifi.ssid ||
                newPassword.isNotEmpty() ||
                wifiEnabled != wifi.enabled ||
                hiddenSsid != wifi.hidden ||
                !selectedChannel.equals(wifi.channel, ignoreCase = true) ||
                selectedPower != initialPower ||
                (show5gSection && ssid5g != (wifi.ssid5g ?: "")) ||
                (show5gSection && enabled5g != wifi.enabled5g) ||
                (show5gSection && !selectedChannel5g.equals(wifi.channel5g, ignoreCase = true)) ||
                (show5gSection && hidden5g != wifi.hidden5g) ||
                password5g.isNotEmpty() ||
                maxDevices.roundToInt() != wifi.maxDevices ||
                selectedSpeedLimit != wifi.speedLimitMbps
            )
    }

    val canSave = !isBusy && snapshot != null && ssidValid && passValid && ssid5gValid && pass5gValid

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (hasUnsavedChanges) {
            item(key = "unsaved_banner") {
                AlertBanner(
                    icon = Icons.Rounded.Save,
                    title = "لديك تعديلات غير محفوظة",
                    message = "اضغط حفظ بالأسفل لتطبيق الإعدادات على الراوتر.",
                    containerColor = ext.warningContainer,
                    contentColor = ext.onWarningContainer,
                    action = {
                        androidx.compose.material3.TextButton(
                            onClick = {
                                wifi?.let {
                                    ssid = it.ssid
                                    newPassword = ""
                                    wifiEnabled = it.enabled
                                    hiddenSsid = it.hidden
                                    selectedChannel = it.channel
                                    selectedPower = initialPower
                                    ssid5g = it.ssid5g ?: ""
                                    enabled5g = it.enabled5g
                                    selectedChannel5g = it.channel5g
                                    hidden5g = it.hidden5g
                                    password5g = ""
                                    maxDevices = it.maxDevices.toFloat()
                                    selectedSpeedLimit = it.speedLimitMbps
                                }
                            },
                            modifier = Modifier.testTag("reset_wifi_changes_button"),
                        ) {
                            Text("تراجع", color = ext.onWarningContainer, fontWeight = FontWeight.Bold)
                        }
                    },
                )
            }
        }
        // BAND OVERVIEW CHIPS
        if (wifi != null) {
            item(key = "band_summary") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusPill(
                        text = if (wifiEnabled) "2.4 GHz مفعّل" else "2.4 GHz معطّل",
                        containerColor = if (wifiEnabled) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        contentColor = if (wifiEnabled) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        dotColor = if (wifiEnabled) MaterialTheme.colorScheme.tertiary else null,
                    )
                    if (show5gSection) {
                        StatusPill(
                            text = if (enabled5g) "5 GHz مفعّل" else "5 GHz معطّل",
                            containerColor = if (enabled5g) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            contentColor = if (enabled5g) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            dotColor = if (enabled5g) MaterialTheme.colorScheme.secondary else null,
                        )
                    }
                }
            }
        }

        // 2.4 GHz CARD
        item(key = "wifi_24g") {
            ElevatedSectionCard(
                title = "شبكة 2.4 GHz",
                icon = Icons.Rounded.Wifi,
                trailing = {
                    Switch(
                        checked = wifiEnabled,
                        onCheckedChange = { wifiEnabled = it },
                        modifier = Modifier.testTag("wifi_24g_switch"),
                    )
                },
            ) {
                Text(
                    text = "القناة: ${if (selectedChannel.equals("Auto", ignoreCase = true)) "تلقائي" else "Ch $selectedChannel"} • قوة الإشارة: $selectedPower%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(12.dp))

                LtrTextField(
                    value = ssid,
                    onValueChange = { ssid = it },
                    label = "اسم الشبكة (SSID)",
                    isError = !ssidValid,
                    supportingText = if (!ssidValid) {
                        "يجب أن يكون بين 1 و32 بايت UTF-8 (الحالي: $ssidBytes)"
                    } else {
                        "$ssidBytes / 32 بايت"
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wifi_24g_ssid_input"),
                )

                Spacer(Modifier.height(8.dp))

                LtrTextField(
                    value = newPassword,
                    onValueChange = { newPassword = it },
                    label = "كلمة سر جديدة (اختياري)",
                    isError = !passValid,
                    supportingText = if (!passValid) {
                        "يجب أن تكون بين 8 و63 حرفًا (الحالي: ${newPassword.length})"
                    } else {
                        "اتركها فارغة للإبقاء على كلمة السر الحالية"
                    },
                    visualTransformation = if (showPassword) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPassword) "إخفاء كلمة السر" else "إظهار كلمة السر",
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("wifi_24g_password_input"),
                )

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "إخفاء اسم الشبكة (Hidden SSID)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "لن تظهر الشبكة تلقائيًا في قائمة البحث",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = hiddenSsid,
                        onCheckedChange = { hiddenSsid = it },
                        modifier = Modifier.testTag("wifi_24g_hidden_switch"),
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                Text(
                    text = "قناة البث (يفضل 1 أو 6 أو 11)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CHANNEL_24G_OPTIONS, key = { it }) { ch ->
                        val isBest = ch in RECOMMENDED_24G_CHANNELS
                        FilterChip(
                            selected = selectedChannel.equals(ch, ignoreCase = true),
                            onClick = { selectedChannel = ch },
                            label = {
                                Text(
                                    when {
                                        ch == "Auto" -> "تلقائي"
                                        isBest -> "Ch $ch ★"
                                        else -> "Ch $ch"
                                    },
                                )
                            },
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SignalCellularAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "قوة البث (Tx Power)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    POWER_OPTIONS.forEach { power ->
                        FilterChip(
                            selected = selectedPower == power,
                            onClick = { selectedPower = power },
                            label = { Text("$power%") },
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val escapedSsid = ZteH188aParser.escapeWifiQrField(ssid.trim())
                            val qrPayload = if (newPassword.isNotEmpty()) {
                                val escapedPass = ZteH188aParser.escapeWifiQrField(newPassword)
                                "WIFI:T:WPA;S:$escapedSsid;P:$escapedPass;H:$hiddenSsid;;"
                            } else {
                                "SSID: ${ssid.trim()}"
                            }
                            NetworkDiagnostics.copyToClipboard(
                                context = context,
                                label = "Wi-Fi QR",
                                text = qrPayload,
                                sensitive = newPassword.isNotEmpty(),
                            )
                            onCopiedMessage(
                                if (newPassword.isNotEmpty()) "تم نسخ بيانات الواي فاي بصيغة QR" else "تم نسخ اسم الشبكة",
                            )
                        },
                        enabled = ssid.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("copy_wifi_qr_button"),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (newPassword.isNotEmpty()) "نسخ (QR)" else "نسخ الاسم")
                    }
                    OutlinedButton(
                        onClick = {
                            val shareText = buildString {
                                append("الشبكة: ${ssid.trim()}")
                                if (newPassword.isNotEmpty()) {
                                    append("\nكلمة السر: $newPassword")
                                }
                            }
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            runCatching {
                                context.startActivity(Intent.createChooser(intent, "مشاركة بيانات الواي فاي"))
                            }.onFailure {
                                onCopiedMessage("لا يوجد تطبيق متاح لمشاركة البيانات.")
                            }
                        },
                        enabled = ssid.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("share_wifi_button"),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("مشاركة")
                    }
                }
            }
        }

        // 5 GHz CARD
        if (show5gSection) {
            item(key = "wifi_5g") {
                ElevatedSectionCard(
                    title = "شبكة 5 GHz (السرعة العالية)",
                    icon = Icons.Rounded.WifiTethering,
                    trailing = {
                        Switch(
                            checked = enabled5g,
                            onCheckedChange = { enabled5g = it },
                            modifier = Modifier.testTag("wifi_5g_switch"),
                        )
                    },
                ) {
                    Text(
                        text = "مناسبة للألعاب والبث القريب • القناة: ${
                            if (selectedChannel5g.equals("Auto", ignoreCase = true)) "تلقائي" else "Ch $selectedChannel5g"
                        }",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    AnimatedVisibility(visible = enabled5g) {
                        Column {
                            Spacer(Modifier.height(12.dp))
                            LtrTextField(
                                value = ssid5g,
                                onValueChange = { ssid5g = it },
                                label = "اسم شبكة 5 GHz",
                                isError = !ssid5gValid,
                                supportingText = if (!ssid5gValid) {
                                    "يجب أن يكون بين 1 و32 بايت UTF-8 (الحالي: $ssid5gBytes)"
                                } else {
                                    "$ssid5gBytes / 32 بايت"
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wifi_5g_ssid_input"),
                            )
                            Spacer(Modifier.height(8.dp))
                            LtrTextField(
                                value = password5g,
                                onValueChange = { password5g = it },
                                label = "كلمة سر 5 GHz (اختياري)",
                                isError = !pass5gValid,
                                supportingText = if (!pass5gValid) {
                                    "يجب أن تكون بين 8 و63 حرفًا (الحالي: ${password5g.length})"
                                } else null,
                                visualTransformation = if (showPassword5g) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                trailingIcon = {
                                    IconButton(onClick = { showPassword5g = !showPassword5g }) {
                                        Icon(
                                            imageVector = if (showPassword5g) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (showPassword5g) "إخفاء كلمة السر" else "إظهار كلمة السر",
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wifi_5g_password_input"),
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "إخفاء شبكة 5 GHz (Hidden SSID)",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Switch(
                                    checked = hidden5g,
                                    onCheckedChange = { hidden5g = it },
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "قناة 5 GHz",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(CHANNEL_5G_OPTIONS, key = { it }) { ch ->
                                    FilterChip(
                                        selected = selectedChannel5g.equals(ch, ignoreCase = true),
                                        onClick = { selectedChannel5g = ch },
                                        label = { Text(if (ch == "Auto") "تلقائي" else "Ch $ch") },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // LIMITS CARD
        item(key = "wifi_limits") {
            ElevatedSectionCard(
                title = "حد الأجهزة والسرعة",
                icon = Icons.Rounded.Speed,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Devices,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Text("الحد الأقصى للأجهزة المتصلة", style = MaterialTheme.typography.bodyMedium)
                    }
                    StatusPill(
                        text = "${maxDevices.roundToInt()} جهاز",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Slider(
                    value = maxDevices,
                    onValueChange = { maxDevices = it },
                    valueRange = 1f..64f,
                    steps = 62,
                    modifier = Modifier.testTag("wifi_max_devices_slider"),
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )

                Text(
                    text = "تحديد سرعة الواي فاي",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SPEED_OPTIONS.forEach { limit ->
                        FilterChip(
                            selected = selectedSpeedLimit == limit,
                            onClick = { selectedSpeedLimit = limit },
                            label = {
                                Text(if (limit == null) "بدون حد" else "$limit Mbps")
                            },
                        )
                    }
                }
            }
        }

        // SAVE ACTION
        item(key = "wifi_save") {
            Button(
                onClick = {
                    onSaveWifi(
                        WifiUpdate(
                            ssid = ssid,
                            password = newPassword.takeIf { it.isNotEmpty() },
                            maxDevices = maxDevices.roundToInt(),
                            speedLimitMbps = selectedSpeedLimit,
                            enabled = wifiEnabled,
                            signalPercent = selectedPower,
                            channel = selectedChannel,
                            hidden = hiddenSsid,
                            ssid5g = ssid5g.takeIf { it.isNotBlank() },
                            password5g = password5g.takeIf { it.isNotEmpty() },
                            enabled5g = enabled5g,
                            channel5g = selectedChannel5g,
                            hidden5g = hidden5g,
                        ),
                    )
                },
                enabled = canSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_wifi_button"),
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("حفظ إعدادات الواي فاي", fontWeight = FontWeight.Bold)
            }
        }
    }
}
