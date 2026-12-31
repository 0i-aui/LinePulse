package com.ahmedsameh.routerh188a.ui.tabs

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.ahmedsameh.routerh188a.BuildConfig
import com.ahmedsameh.routerh188a.data.NetworkValidators
import com.ahmedsameh.routerh188a.data.RouterConnectionSettings
import com.ahmedsameh.routerh188a.data.ThemeMode
import com.ahmedsameh.routerh188a.ui.LocalRouterColors
import com.ahmedsameh.routerh188a.ui.components.AlertBanner
import com.ahmedsameh.routerh188a.ui.components.ElevatedSectionCard
import com.ahmedsameh.routerh188a.ui.components.InfoRow
import com.ahmedsameh.routerh188a.ui.components.LtrTextField
import com.ahmedsameh.routerh188a.ui.components.StatusPill

private val GATEWAY_PRESETS = listOf("192.168.1.1", "10.0.0.1", "192.168.0.1")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsTab(
    connectionSettings: RouterConnectionSettings,
    listState: LazyListState,
    isBusy: Boolean,
    writesEnabled: Boolean = false,
    testResultMessage: String?,
    testResultIsSuccess: Boolean?,
    onMessage: (String) -> Unit,
    onSaveAndTest: (
        gatewayIp: String,
        username: String,
        newPassword: String?,
    ) -> Unit,
    onTestConnection: (
        gatewayIp: String,
        username: String,
        typedPassword: String?,
    ) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onSecurityOptionsChange: (requireLock: Boolean, enableFlagSecure: Boolean) -> Unit,
    canLogout: Boolean,
    onLogout: () -> Unit,
    onClearPassword: () -> Unit,
    onRebootClick: () -> Unit,
    onClearCertificatePin: () -> Unit = {},
    routerFirmware: String? = null,
    onCopyDiagnostics: () -> Unit = {},
) {
    val context = LocalContext.current
    val ext = LocalRouterColors.current

    var gatewayIp by remember(connectionSettings.gatewayIp) {
        mutableStateOf(connectionSettings.gatewayIp)
    }
    var username by remember(connectionSettings.username) {
        mutableStateOf(connectionSettings.username)
    }
    var passwordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showClearPinDialog by remember { mutableStateOf(false) }

    val gatewayValid = remember(gatewayIp) { RouterConnectionSettings.isPrivateGatewayIp(gatewayIp) }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // CONNECTION SETTINGS CARD
        item(key = "connection_settings", contentType = "section_card") {
            ElevatedSectionCard(
                title = "الاتصال براوتر H188A",
                icon = Icons.Rounded.Router,
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "الاتصال المباشر بالراوتر عبر LAN",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            Text(
                                text = "HTTPS فقط مع تثبيت شهادة الراوتر عند أول اتصال",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }

                Column {
                        Spacer(Modifier.height(12.dp))
                        LtrTextField(
                            value = gatewayIp,
                            onValueChange = { gatewayIp = it },
                            label = "عنوان الراوتر (Gateway IP)",
                            keyboardType = KeyboardType.Number,
                            isError = !gatewayValid,
                            supportingText = if (!gatewayValid) {
                                "أدخل عنوان شبكة محلية خاص (مثل 192.168.1.1 أو 10.0.0.1)"
                            } else {
                                null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gateway_ip_input"),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "عناوين شائعة للبوابة (يمكنك كتابة أي عنوان LAN خاص):",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GATEWAY_PRESETS.forEach { presetIp ->
                                FilterChip(
                                    selected = gatewayIp.trim() == presetIp,
                                    onClick = { gatewayIp = presetIp },
                                    label = { Text(presetIp) },
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        LtrTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = "اسم المستخدم (مثل vodafone)",
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("router_username_input"),
                        )
                        Spacer(Modifier.height(8.dp))
                        LtrTextField(
                            value = passwordInput,
                            onValueChange = { passwordInput = it },
                            label = if (connectionSettings.hasSavedPassword) {
                                "كلمة سر جديدة (اتركها فارغة للإبقاء)"
                            } else {
                                "كلمة سر الراوتر"
                            },
                            keyboardType = KeyboardType.Password,
                            autoCorrectEnabled = false,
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
                                .testTag("router_password_input"),
                        )
                }

                AnimatedVisibility(
                    visible = connectionSettings.hasSavedPassword,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "كلمة السر مشفّرة عبر Android Keystore",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = onClearPassword,
                                modifier = Modifier.testTag("clear_password_button"),
                            ) {
                                Text("مسح", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = testResultMessage != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    val isOk = testResultIsSuccess == true
                    AlertBanner(
                        icon = if (isOk) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        title = if (isOk) "نجح اختبار الاتصال" else "فشل اختبار الاتصال",
                        message = testResultMessage.orEmpty(),
                        containerColor = if (isOk) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        },
                        contentColor = if (isOk) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            onSaveAndTest(
                                gatewayIp.trim(),
                                username.trim(),
                                passwordInput.takeIf { it.isNotEmpty() },
                            )
                            passwordInput = ""
                        },
                        enabled = !isBusy && gatewayValid,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_connection_button"),
                    ) {
                        Text("حفظ واتصال", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            onTestConnection(
                                gatewayIp.trim(),
                                username.trim(),
                                passwordInput.takeIf { it.isNotEmpty() },
                            )
                        },
                        enabled = !isBusy && gatewayValid,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("test_connection_button"),
                    ) {
                        Text("اختبار")
                    }
                }
            }
        }

        // THEME SELECTOR
        item(key = "theme_settings", contentType = "section_card") {
            ElevatedSectionCard(
                title = "المظهر",
                icon = Icons.Rounded.Palette,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val selected = connectionSettings.themeMode == mode
                        val icon = when (mode) {
                            ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                            ThemeMode.LIGHT -> Icons.Rounded.LightMode
                            ThemeMode.DARK -> Icons.Rounded.DarkMode
                        }
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onThemeModeChange(mode) }
                                .testTag("theme_${mode.name.lowercase()}_card"),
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
                            Column(
                                modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = mode.label,
                                    tint = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(22.dp),
                                )
                                Text(
                                    text = mode.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // SECURITY OPTIONS
        item(key = "security_settings", contentType = "section_card") {
            ElevatedSectionCard(
                title = "الأمان والخصوصية",
                icon = Icons.Rounded.Fingerprint,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = connectionSettings.requireLockForSensitiveActions,
                            role = Role.Switch,
                            onValueChange = { checked ->
                                onSecurityOptionsChange(checked, connectionSettings.enableScreenProtection)
                            },
                        )
                        .testTag("require_lock_switch"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "قفل الإجراءات الحساسة",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "طلب البصمة أو رمز القفل قبل إعادة التشغيل أو تعديل الواي فاي أو DNS أو مسح كلمة السر",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = connectionSettings.requireLockForSensitiveActions,
                        onCheckedChange = null,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .toggleable(
                            value = connectionSettings.enableScreenProtection,
                            role = Role.Switch,
                            onValueChange = { checked ->
                                onSecurityOptionsChange(connectionSettings.requireLockForSensitiveActions, checked)
                            },
                        )
                        .testTag("screen_protection_switch"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "حماية الشاشة (FLAG_SECURE)",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "منع لقطات الشاشة وتسجيلها وإخفاء التطبيق في معاينة المهام",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = connectionSettings.enableScreenProtection,
                        onCheckedChange = null,
                    )
                }
            }
        }

        // SYSTEM ACTIONS (dead placeholder buttons removed)
        item(key = "system_actions", contentType = "section_card") {
            ElevatedSectionCard(
                title = "إجراءات النظام",
                icon = Icons.Rounded.PowerSettingsNew,
            ) {
                Button(
                    onClick = onRebootClick,
                    enabled = writesEnabled && !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_reboot_button"),
                ) {
                    Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (writesEnabled) "إعادة تشغيل الراوتر" else "إعادة تشغيل الراوتر (معطّلة في البيتا)",
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (canLogout) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onLogout,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_logout_button"),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("تسجيل الخروج ومسح الجلسة")
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { showClearPinDialog = true },
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("clear_cert_pin_button"),
                ) {
                    Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("إعادة تعيين تثبيت شهادة الراوتر")
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        val targetIp = gatewayIp.trim().takeIf { NetworkValidators.isPrivateLanIpv4(it) }
                            ?: RouterConnectionSettings.DEFAULT_GATEWAY_IP
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://$targetIp"))
                        runCatching {
                            context.startActivity(intent)
                        }.onFailure {
                            onMessage("لا يوجد متصفح متاح لفتح صفحة الراوتر.")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("open_router_browser_button"),
                ) {
                    Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("فتح صفحة الراوتر في المتصفح")
                }
            }
        }

        // ABOUT APP
        item(key = "about_app", contentType = "section_card") {
            ElevatedSectionCard(
                title = "حول التطبيق",
                icon = Icons.Rounded.Info,
            ) {
                val compatUnread = routerFirmware == null || routerFirmware == "--"
                val compatOk = routerFirmware?.contains("V2.1.1P9N3_VDF") == true
                InfoRow("الإصدار", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", ltrValue = true)
                InfoRow("الوضع", if (writesEnabled) "كتابة مفعّلة" else "قراءة فقط (Beta)")
                InfoRow("الجهاز المستهدف", "Vodafone ZTE ZXHN H188A", ltrValue = true)
                InfoRow("الفيرموير (من الراوتر)", routerFirmware ?: "--", ltrValue = true)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "حالة التوافق",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    StatusPill(
                        text = when {
                            compatUnread -> "لم يُقرأ بعد"
                            compatOk -> "متوافق (مع فحص الهاردوير)"
                            else -> "غير مدعوم"
                        },
                        containerColor = when {
                            compatUnread -> MaterialTheme.colorScheme.surfaceContainerHigh
                            compatOk -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> MaterialTheme.colorScheme.errorContainer
                        },
                        contentColor = when {
                            compatUnread -> MaterialTheme.colorScheme.onSurfaceVariant
                            compatOk -> MaterialTheme.colorScheme.onTertiaryContainer
                            else -> MaterialTheme.colorScheme.onErrorContainer
                        },
                        dotColor = when {
                            compatUnread -> null
                            compatOk -> ext.onlineDot
                            else -> MaterialTheme.colorScheme.error
                        },
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onCopyDiagnostics,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_copy_diagnostics_button"),
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("نسخ التشخيص")
                }
            }
        }
    }

    if (showClearPinDialog) {
        AlertDialog(
            onDismissRequest = { showClearPinDialog = false },
            title = { Text("إعادة تعيين تثبيت الشهادة؟", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "مسح الشهادة المثبّتة يوقف الحماية من تغيّر شهادة الراوتر في الاتصال القادم. " +
                        "استخدم هذا الخيار فقط إذا تم استبدال الراوتر أو إعادة ضبطه بالكامل.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearPinDialog = false
                        onClearCertificatePin()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_clear_cert_pin_button"),
                ) {
                    Text("مسح التثبيت")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearPinDialog = false }) {
                    Text("إلغاء")
                }
            },
        )
    }
}
