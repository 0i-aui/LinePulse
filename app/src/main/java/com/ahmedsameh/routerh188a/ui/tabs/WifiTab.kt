package com.ahmedsameh.routerh188a.ui.tabs

import android.content.Intent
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import com.ahmedsameh.routerh188a.data.MacVendorLookup
import com.ahmedsameh.routerh188a.data.NetworkValidators
import com.ahmedsameh.routerh188a.data.RouterSnapshot
import com.ahmedsameh.routerh188a.data.SectionState
import com.ahmedsameh.routerh188a.data.WifiUpdate
import com.ahmedsameh.routerh188a.data.ZteH188aParser
import com.ahmedsameh.routerh188a.ui.JetBrainsMonoFontFamily
import com.ahmedsameh.routerh188a.ui.LocalRouterColors
import com.ahmedsameh.routerh188a.ui.SectionStateLabels
import com.ahmedsameh.routerh188a.ui.components.AlertBanner
import com.ahmedsameh.routerh188a.ui.components.ElevatedSectionCard
import com.ahmedsameh.routerh188a.ui.components.LtrTextField
import com.ahmedsameh.routerh188a.ui.components.StatusPill
import com.ahmedsameh.routerh188a.ui.components.copySensitiveToClipboard


@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WifiTab(
    snapshot: RouterSnapshot?,
    listState: LazyListState,
    isBusy: Boolean,
    writesEnabled: Boolean = false,
    hideSensitiveInfo: Boolean = true,
    saveSuccessCount: Int,
    onCopiedMessage: (String) -> Unit,
    onSaveWifi: (WifiUpdate) -> Unit,
) {
    val wifi = snapshot?.wifi
    val wifiStatusState = snapshot?.sectionState("wifi_status") ?: SectionState.UNKNOWN
    val wifiRadioState = snapshot?.sectionState("wifi_radio") ?: SectionState.UNKNOWN
    val context = LocalContext.current
    val ext = LocalRouterColors.current

    var ssid by remember(wifi?.ssid) { mutableStateOf(wifi?.ssid ?: "") }
    var newPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var wifiEnabled by remember(wifi?.enabled) { mutableStateOf(wifi?.enabled ?: true) }

    var ssid5g by remember(wifi?.ssid5g) { mutableStateOf(wifi?.ssid5g ?: "") }
    var enabled5g by remember(wifi?.enabled5g) { mutableStateOf(wifi?.enabled5g ?: false) }
    var password5g by remember { mutableStateOf("") }
    var showPassword5g by remember { mutableStateOf(false) }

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
    val show5gSection = wifi?.ssid5g != null
    val ssid5gValid = !show5gSection || ssid5g.isBlank() || NetworkValidators.isValidSsid(ssid5g)
    val pass5gValid = password5g.isEmpty() || NetworkValidators.isValidWifiPassword(password5g)

    val canSave = writesEnabled && !isBusy && snapshot != null && ssidValid && passValid && ssid5gValid && pass5gValid

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (snapshot != null && wifiStatusState != SectionState.LOADED) {
            item(key = "wifi_state_banner", contentType = "banner") {
                AlertBanner(
                    icon = Icons.Rounded.Info,
                    title = if (wifiStatusState == SectionState.FAILED) "تعذرت قراءة بيانات الواي فاي" else "حالة الواي فاي غير معروفة",
                    message = snapshot.sectionErrors["wifi_status"]
                        ?: "لم تُقرأ بيانات الواي فاي من الراوتر، لذلك لا تمثّل القيم الظاهرة حالة الشبكة الفعلية.",
                    containerColor = ext.warningContainer,
                    contentColor = ext.onWarningContainer,
                )
            }
        } else if (snapshot != null && wifiRadioState != SectionState.LOADED) {
            item(key = "wifi_radio_state_banner", contentType = "banner") {
                AlertBanner(
                    icon = Icons.Rounded.Info,
                    title = "حالة تشغيل الراديو غير مؤكدة",
                    message = snapshot.sectionErrors["wifi_radio"]
                        ?: "تعذر تأكيد حالة تشغيل/إيقاف الراديو من الراوتر.",
                    containerColor = ext.warningContainer,
                    contentColor = ext.onWarningContainer,
                )
            }
        }

        // BAND OVERVIEW CHIPS
        if (wifi != null) {
            item(key = "band_summary", contentType = "band_summary") {
                val confirmed24 = wifiStatusState == SectionState.LOADED && wifiRadioState == SectionState.LOADED
                val confirmed5 = wifiStatusState == SectionState.LOADED && wifiRadioState == SectionState.LOADED
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusPill(
                        text = SectionStateLabels.formatWifiBandPillLabel(
                            bandLabel = "2.4 GHz",
                            enabled = wifiEnabled,
                            statusState = wifiStatusState,
                            radioState = wifiRadioState,
                        ),
                        containerColor = when {
                            !confirmed24 -> ext.warningContainer
                            wifiEnabled -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        contentColor = when {
                            !confirmed24 -> ext.onWarningContainer
                            wifiEnabled -> MaterialTheme.colorScheme.onTertiaryContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        dotColor = if (confirmed24 && wifiEnabled) MaterialTheme.colorScheme.tertiary else null,
                    )
                    if (show5gSection) {
                        StatusPill(
                            text = SectionStateLabels.formatWifiBandPillLabel(
                                bandLabel = "5 GHz",
                                enabled = enabled5g,
                                statusState = wifiStatusState,
                                radioState = wifiRadioState,
                            ),
                            containerColor = when {
                                !confirmed5 -> ext.warningContainer
                                enabled5g -> MaterialTheme.colorScheme.secondaryContainer
                                else -> MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            contentColor = when {
                                !confirmed5 -> ext.onWarningContainer
                                enabled5g -> MaterialTheme.colorScheme.onSecondaryContainer
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            dotColor = if (confirmed5 && enabled5g) MaterialTheme.colorScheme.secondary else null,
                        )
                    }
                }
            }
        }

        // 2.4 GHz CARD
        item(key = "wifi_24g", contentType = "wifi_card") {
            ElevatedSectionCard(
                title = "شبكة 2.4 GHz",
                icon = Icons.Rounded.Wifi,
                trailing = {
                    Switch(
                        checked = wifiEnabled,
                        onCheckedChange = { wifiEnabled = it },
                        enabled = writesEnabled && !isBusy,
                        modifier = Modifier
                            .semantics { contentDescription = "تشغيل شبكة واي فاي 2.4 GHz" }
                            .testTag("wifi_24g_switch"),
                    )
                },
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "القناة: ${wifi?.channel ?: "--"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                    wifi?.security?.takeIf { it.isNotBlank() && it != "--" }?.let { sec ->
                        StatusPill(
                            text = sec,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            monospace = true,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                val displayedSsid24 = if (hideSensitiveInfo) ZteH188aParser.maskSsid(ssid) else ssid
                LtrTextField(
                    value = displayedSsid24,
                    onValueChange = { if (!hideSensitiveInfo) ssid = it },
                    label = "اسم الشبكة (SSID)",
                    enabled = writesEnabled && !isBusy && !hideSensitiveInfo,
                    isError = !ssidValid,
                    supportingText = if (hideSensitiveInfo) {
                        "اسم الشبكة مموّه — اضغط أيقونة الإظهار بالأعلى لعرضه"
                    } else if (!ssidValid) {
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
                    enabled = writesEnabled && !isBusy,
                    isError = !passValid,
                    keyboardType = KeyboardType.Password,
                    autoCorrectEnabled = false,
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


                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )



                WifiShareActionsRow(
                    ssid = ssid,
                    newPassword = newPassword,
                    passValid = passValid,
                    copyTestTag = "copy_wifi_qr_button",
                    shareTestTag = "share_wifi_button",
                    context = context,
                    onCopiedMessage = onCopiedMessage,
                )
            }
        }

        // 5 GHz CARD
        if (show5gSection) {
            item(key = "wifi_5g", contentType = "wifi_card") {
                ElevatedSectionCard(
                    title = "شبكة 5 GHz (السرعة العالية)",
                    icon = Icons.Rounded.WifiTethering,
                    trailing = {
                        Switch(
                            checked = enabled5g,
                            onCheckedChange = { enabled5g = it },
                            enabled = writesEnabled && !isBusy,
                            modifier = Modifier
                                .semantics { contentDescription = "تشغيل شبكة واي فاي 5 GHz" }
                                .testTag("wifi_5g_switch"),
                        )
                    },
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "مناسبة للألعاب والبث القريب • القناة: ${wifi?.channel5g ?: "--"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                        wifi?.security5g?.takeIf { it.isNotBlank() && it != "--" }?.let { sec5 ->
                            StatusPill(
                                text = sec5,
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                monospace = true,
                                modifier = Modifier.align(Alignment.CenterVertically),
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    val displayedSsid5g = if (hideSensitiveInfo) ZteH188aParser.maskSsid(ssid5g) else ssid5g
                    LtrTextField(
                        value = displayedSsid5g,
                        onValueChange = { if (!hideSensitiveInfo) ssid5g = it },
                        label = "اسم شبكة 5 GHz",
                        enabled = writesEnabled && !isBusy && !hideSensitiveInfo,
                        isError = !ssid5gValid,
                        supportingText = if (hideSensitiveInfo) {
                            "اسم الشبكة مموّه — اضغط أيقونة الإظهار بالأعلى لعرضه"
                        } else if (!ssid5gValid) {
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
                        enabled = writesEnabled && !isBusy,
                        isError = !pass5gValid,
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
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
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                    WifiShareActionsRow(
                        ssid = ssid5g,
                        newPassword = password5g,
                        passValid = pass5gValid,
                        copyTestTag = "copy_wifi_5g_qr_button",
                        shareTestTag = "share_wifi_5g_button",
                        context = context,
                        onCopiedMessage = onCopiedMessage,
                    )
                }
            }
        } else if (snapshot != null && wifi?.viewName5g == null && wifiStatusState == SectionState.LOADED && !snapshot.sectionErrors.containsKey("wifi")) {
            item(key = "wifi_5g_unavailable", contentType = "banner") {
                AlertBanner(
                    icon = Icons.Rounded.Info,
                    title = "لا توجد بيانات لشبكة 5 GHz",
                    message = "لم يُرجع الراوتر بيانات شبكة 5 GHz في الاستجابة الحالية، أو تعذر تمييزها عن الشبكات الأخرى، لذلك عُرضت شبكة 2.4 GHz فقط.",
                    containerColor = ext.warningContainer,
                    contentColor = ext.onWarningContainer,
                )
            }
        }

        // READ-ONLY MAC FILTER / ACL (HAR-verified: wlan_macfilteraclpolicy_lua + wlanadvanced_aclrule_lua)
        if (snapshot != null && (snapshot.wifiAclPolicies.isNotEmpty() || snapshot.wifiAclRules.isNotEmpty())) {
            item(key = "wifi_acl", contentType = "section_card") {
                ElevatedSectionCard(
                    title = "فلترة الماك (ACL) — قراءة فقط",
                    icon = Icons.Rounded.Security,
                    trailing = if (snapshot.wifiAclRules.isNotEmpty()) {
                        {
                            StatusPill(
                                text = "${snapshot.wifiAclRules.size} قاعدة",
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else null,
                ) {
                    if (snapshot.wifiAclPolicies.isNotEmpty()) {
                        Text(
                            text = "سياسة كل شبكة:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            snapshot.wifiAclPolicies.forEach { slot ->
                                val isDisabled = slot.policy.equals("Disabled", ignoreCase = true) ||
                                    slot.policy.equals("None", ignoreCase = true)
                                val isDeny = slot.policy.contains("Deny", ignoreCase = true) ||
                                    slot.policy.contains("Discard", ignoreCase = true)
                                StatusPill(
                                    text = "${slot.alias}: ${slot.policy}",
                                    containerColor = when {
                                        isDeny -> MaterialTheme.colorScheme.errorContainer
                                        isDisabled -> MaterialTheme.colorScheme.surfaceContainerHigh
                                        else -> MaterialTheme.colorScheme.tertiaryContainer
                                    },
                                    contentColor = when {
                                        isDeny -> MaterialTheme.colorScheme.onErrorContainer
                                        isDisabled -> MaterialTheme.colorScheme.onSurfaceVariant
                                        else -> MaterialTheme.colorScheme.onTertiaryContainer
                                    },
                                    monospace = true,
                                )
                            }
                        }
                    }
                    if (snapshot.wifiAclRules.isNotEmpty()) {
                        if (snapshot.wifiAclPolicies.isNotEmpty()) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 10.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            snapshot.wifiAclRules.forEach { rule ->
                                val vendor = remember(rule.macAddress) { MacVendorLookup.lookup(rule.macAddress) }
                                val displayMac = if (hideSensitiveInfo) rule.macMasked else rule.macAddress
                                val apLabel = rule.iface.substringAfterLast('.').ifEmpty { rule.iface }
                                androidx.compose.material3.Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = rule.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                                    Text(
                                                        text = displayMac,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                        ),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.align(Alignment.CenterVertically),
                                                    )
                                                }
                                                vendor?.let { v ->
                                                    StatusPill(
                                                        text = v,
                                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                        contentColor = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.align(Alignment.CenterVertically),
                                                    )
                                                }
                                            }
                                        }
                                        StatusPill(
                                            text = apLabel,
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                            monospace = true,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "wifi_beta_note", contentType = "banner") {
            AlertBanner(
                icon = Icons.Rounded.Info,
                title = "نسخة البيتا للقراءة فقط",
                message = "حفظ إعدادات الواي فاي سيُفعّل في الإصدار المستقر بعد إثبات طريقة الحفظ من الراوتر والتحقق منها على جهازك.",
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }

        // SAVE ACTION
        item(key = "wifi_save", contentType = "save_action") {
            Button(
                onClick = {
                    onSaveWifi(
                        WifiUpdate(
                            ssid = ssid,
                            password = newPassword.takeIf { it.isNotEmpty() },
                            enabled = wifiEnabled,
                            ssid5g = ssid5g.takeIf { it.isNotBlank() },
                            password5g = password5g.takeIf { it.isNotEmpty() },
                            enabled5g = enabled5g,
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
                Text(
                    if (writesEnabled) "حفظ إعدادات الواي فاي" else "حفظ إعدادات الواي فاي (معطّل في البيتا)",
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun WifiShareActionsRow(
    ssid: String,
    newPassword: String,
    passValid: Boolean,
    copyTestTag: String,
    shareTestTag: String,
    context: android.content.Context,
    onCopiedMessage: (String) -> Unit,
) {
    val actionEnabled = ssid.isNotBlank() && ssid != RouterSnapshot.ABSENT_VALUE && passValid
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedButton(
            onClick = {
                val escapedSsid = ZteH188aParser.escapeWifiQrField(ssid.trim())
                val qrPayload = if (newPassword.isNotEmpty()) {
                    val escapedPass = ZteH188aParser.escapeWifiQrField(newPassword)
                    "WIFI:T:WPA;S:$escapedSsid;P:$escapedPass;;"
                } else {
                    "SSID: ${ssid.trim()}"
                }
                copySensitiveToClipboard(context, "Wi-Fi QR", qrPayload)
                onCopiedMessage(
                    if (newPassword.isNotEmpty()) "تم نسخ بيانات الواي فاي بصيغة QR (كمحتوى حساس)" else "تم نسخ اسم الشبكة",
                )
            },
            enabled = actionEnabled,
            modifier = Modifier
                .weight(1f)
                .testTag(copyTestTag),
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
            enabled = actionEnabled,
            modifier = Modifier
                .weight(1f)
                .testTag(shareTestTag),
        ) {
            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("مشاركة")
        }
    }
}
