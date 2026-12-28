package com.ahmedsameh.routerh188a.ui.tabs

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsTab(
    connectionSettings: RouterConnectionSettings,
    listState: LazyListState,
    isBusy: Boolean,
    testResultMessage: String?,
    testResultIsSuccess: Boolean?,
    onMessage: (String) -> Unit,
    onSaveAndTest: (
        gatewayIp: String,
        username: String,
        newPassword: String?,
        useDemoMode: Boolean,
    ) -> Unit,
    onTestConnection: (
        gatewayIp: String,
        username: String,
        typedPassword: String?,
        useDemoMode: Boolean,
    ) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onSecurityOptionsChange: (requireLock: Boolean, enableFlagSecure: Boolean) -> Unit,
    canLogout: Boolean,
    onLogout: () -> Unit,
    onClearPassword: () -> Unit,
    onRebootClick: () -> Unit,
) {
    val context = LocalContext.current
    val ext = LocalRouterColors.current

    var useDemoMode by remember(connectionSettings.useDemoMode) {
        mutableStateOf(connectionSettings.useDemoMode)
    }
    var gatewayIp by remember(connectionSettings.gatewayIp) {
        mutableStateOf(connectionSettings.gatewayIp)
    }
    var username by remember(connectionSettings.username) {
        mutableStateOf(connectionSettings.username)
    }
    var passwordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val gatewayIsPrivate = RouterConnectionSettings.isPrivateGatewayIp(gatewayIp)
    val gatewayValid = RouterConnectionSettings.isSupportedGatewayIp(gatewayIp)
    val gatewayPresets = RouterConnectionSettings.SUPPORTED_GATEWAY_IPS

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // CONNECTION SETTINGS CARD
        item(key = "connection_settings") {
            ElevatedSectionCard(
                title = "الاتصال براوتر H188A",
                icon = Icons.Rounded.Router,
            ) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (useDemoMode) ext.warningContainer else MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "وضع المعاينة التجريبي (Demo)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (useDemoMode) ext.onWarningContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            Text(
                                text = if (useDemoMode) {
                                    "يعرض بيانات تجريبية آمنة بدون راوتر"
                                } else {
                                    "الاتصال المباشر بالراوتر عبر LAN"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (useDemoMode) {
                                    ext.onWarningContainer.copy(alpha = 0.85f)
                                } else {
                                    MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                },
                            )
                        }
                        Switch(
                            checked = useDemoMode,
                            onCheckedChange = { useDemoMode = it },
                            modifier = Modifier.testTag("demo_mode_switch"),
                        )
                    }
                }

                AnimatedVisibility(visible = !useDemoMode) {
                    Column {
                        Spacer(Modifier.height(12.dp))
                        LtrTextField(
                            value = gatewayIp,
                            onValueChange = { gatewayIp = it },
                            label = "عنوان الراوتر (Gateway IP)",
                            keyboardType = KeyboardType.Number,
                            isError = !gatewayValid,
                            supportingText = when {
                                !gatewayIsPrivate -> "أدخل عنوان شبكة محلية خاص (مثل 192.168.1.1 أو 10.0.0.1)"
                                !gatewayValid -> "عنوان LAN خاص لكنه غير مدرج في network_security_config.xml (أندرويد لا يدعم CIDR في HTTP)"
                                else -> null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gateway_ip_input"),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "لأسباب أمنية، يسمح أندرويد بـ HTTP المحلي للعناوين المدرجة صراحةً فقط (network_security_config.xml):",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            gatewayPresets.forEach { presetIp ->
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
                }

                if (connectionSettings.hasSavedPassword) {
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth(),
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

                if (testResultMessage != null) {
                    Spacer(Modifier.height(10.dp))
                    val isOk = testResultIsSuccess == true
                    AlertBanner(
                        icon = if (isOk) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        title = if (isOk) "نجح اختبار الاتصال" else "فشل اختبار الاتصال",
                        message = testResultMessage,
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
                                useDemoMode,
                            )
                            passwordInput = ""
                        },
                        enabled = !isBusy && (useDemoMode || gatewayValid),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_connection_button"),
                    ) {
                        Text(
                            if (useDemoMode) "حفظ وضع المعاينة" else "حفظ واتصال",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            onTestConnection(
                                gatewayIp.trim(),
                                username.trim(),
                                passwordInput.takeIf { it.isNotEmpty() },
                                useDemoMode,
                            )
                        },
                        enabled = !isBusy && (useDemoMode || gatewayValid),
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
        item(key = "theme_settings") {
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
        item(key = "security_settings") {
            ElevatedSectionCard(
                title = "الأمان والخصوصية",
                icon = Icons.Rounded.Fingerprint,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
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
                        onCheckedChange = { checked ->
                            onSecurityOptionsChange(checked, connectionSettings.enableScreenProtection)
                        },
                        modifier = Modifier.testTag("require_lock_switch"),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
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
                        onCheckedChange = { checked ->
                            onSecurityOptionsChange(connectionSettings.requireLockForSensitiveActions, checked)
                        },
                        modifier = Modifier.testTag("screen_protection_switch"),
                    )
                }
            }
        }

        // SYSTEM ACTIONS (dead placeholder buttons removed)
        item(key = "system_actions") {
            ElevatedSectionCard(
                title = "إجراءات النظام",
                icon = Icons.Rounded.PowerSettingsNew,
            ) {
                Button(
                    onClick = onRebootClick,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_reboot_button"),
                ) {
                    Icon(Icons.Rounded.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("إعادة تشغيل الراوتر", fontWeight = FontWeight.Bold)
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
                    onClick = {
                        val targetIp = gatewayIp.trim().takeIf { NetworkValidators.isValidIpv4(it) }
                            ?: RouterConnectionSettings.DEFAULT_GATEWAY_IP
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("http://$targetIp"))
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
        item(key = "about_app") {
            ElevatedSectionCard(
                title = "حول التطبيق",
                icon = Icons.Rounded.Info,
            ) {
                InfoRow("الإصدار", BuildConfig.VERSION_NAME, ltrValue = true)
                InfoRow("الجهاز المستهدف", "Vodafone ZTE ZXHN H188A", ltrValue = true)
                InfoRow("الفيرموير", "H188A V2.1.1P9N3_VDF", ltrValue = true)
            }
        }
    }
}
