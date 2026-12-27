package com.ahmedsameh.routerh188a.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.ahmedsameh.routerh188a.data.ConnectedDevice
import com.ahmedsameh.routerh188a.data.NetworkValidators
import com.ahmedsameh.routerh188a.data.QuotaConfig
import com.ahmedsameh.routerh188a.ui.components.LtrTextField
import java.util.Locale

@Composable
fun RenameDeviceDialog(
    device: ConnectedDevice,
    aliasInput: String,
    onAliasChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
        title = { Text("تسمية الجهاز") },
        text = {
            Column {
                Text(
                    text = "اسم مخصص للجهاز (${device.macMasked}) يُحفظ محليًا على هاتفك:",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = aliasInput,
                    onValueChange = { if (it.length <= 40) onAliasChange(it) },
                    label = { Text("الاسم المخصص") },
                    supportingText = { Text("اتركه فارغًا للاستعادة • ${aliasInput.length}/40") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rename_device_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("rename_device_save_button"),
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        },
    )
}

@Composable
fun BlockDeviceDialog(
    device: ConnectedDevice,
    displayName: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Rounded.Block,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = { Text("حظر الجهاز؟") },
        text = {
            Text("سيتم منع الجهاز \"$displayName\" (${device.macMasked}) من الاتصال بالواي فاي حتى تفك حظره.")
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("confirm_block_button"),
            ) {
                Text("حظر")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        },
    )
}

@Composable
fun ManualBlockMacDialog(
    macInput: String,
    onMacChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val macValid = NetworkValidators.isValidMac(macInput)
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Rounded.Block,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = { Text("حظر جهاز يدويًا (MAC)") },
        text = {
            Column {
                Text(
                    text = "أدخل عنوان MAC الخاص بالجهاز المراد حظره:",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(10.dp))
                LtrTextField(
                    value = macInput,
                    onValueChange = onMacChange,
                    label = "AA:BB:CC:DD:EE:FF",
                    isError = macInput.isNotBlank() && !macValid,
                    supportingText = if (macInput.isNotBlank() && !macValid) {
                        "صيغة غير صالحة. مثال: AA:BB:CC:DD:EE:FF"
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_mac_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = macValid,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("confirm_manual_block_button"),
            ) {
                Text("حظر")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        },
    )
}

@Composable
fun ReconnectWanDialog(
    isMockData: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Sync, contentDescription = null) },
        title = { Text("إعادة ربط الإنترنت (تغيير IP)؟") },
        text = {
            Text(
                if (isMockData) {
                    "أنت في وضع المعاينة التجريبي. سيتم محاكاة تغيير عنوان WAN IP فقط."
                } else {
                    "سيتم فصل جلسة الإنترنت (PPPoE) وإعادة الاتصال خلال ~10 ثوانٍ للحصول على IP جديد دون إعادة تشغيل الراوتر بالكامل."
                },
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.testTag("confirm_reconnect_button"),
            ) {
                Text("إعادة الربط")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        },
    )
}

@Composable
fun RebootRouterDialog(
    isMockData: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                Icons.Rounded.PowerSettingsNew,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = { Text("إعادة تشغيل الراوتر؟") },
        text = {
            Text(
                if (isMockData) {
                    "أنت في وضع المعاينة التجريبي. سيتم محاكاة إعادة التشغيل فقط."
                } else {
                    "سيتم فصل الإنترنت والواي فاي لمدة دقيقة إلى دقيقتين حتى يعيد الراوتر التشغيل."
                },
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("confirm_reboot_button"),
            ) {
                Text("إعادة التشغيل")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuotaEditorDialog(
    initialQuota: QuotaConfig,
    onConfirm: (QuotaConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    var totalGb by remember(initialQuota) { mutableIntStateOf(initialQuota.totalGb) }
    var remainingText by remember(initialQuota) {
        mutableStateOf(String.format(Locale.US, "%.1f", initialQuota.remainingGb))
    }
    var daysText by remember(initialQuota) {
        mutableStateOf(initialQuota.daysLeftInCycle.toString())
    }

    val remainingVal = remainingText.toDoubleOrNull()?.takeIf { it >= 0.0 && it <= totalGb.toDouble() }
    val daysVal = daysText.toIntOrNull()?.takeIf { it in 0..31 }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.DataUsage, contentDescription = null) },
        title = { Text("تحديث حاسبة الباقة") },
        text = {
            Column {
                Text(
                    text = "اختر حجم باقة Vodafone Home DSL (GB):",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    QuotaConfig.VODAFONE_PLANS_GB.forEach { plan ->
                        FilterChip(
                            selected = totalGb == plan,
                            onClick = {
                                totalGb = plan
                                val cur = remainingText.toDoubleOrNull() ?: plan.toDouble()
                                if (cur > plan) {
                                    remainingText = plan.toString()
                                }
                            },
                            label = { Text("${plan}GB") },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                LtrTextField(
                    value = remainingText,
                    onValueChange = { remainingText = it },
                    label = "المتبقي (GB)",
                    keyboardType = KeyboardType.Decimal,
                    isError = remainingVal == null,
                    supportingText = if (remainingVal == null) "أدخل رقمًا بين 0 و $totalGb" else null,
                    modifier = Modifier.fillMaxWidth().testTag("quota_remaining_input"),
                )
                Spacer(Modifier.height(8.dp))
                LtrTextField(
                    value = daysText,
                    onValueChange = { daysText = it },
                    label = "الأيام المتبقية للتجديد",
                    keyboardType = KeyboardType.Number,
                    isError = daysVal == null,
                    supportingText = if (daysVal == null) "أدخل رقمًا بين 0 و 31" else null,
                    modifier = Modifier.fillMaxWidth().testTag("quota_days_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val rem = remainingVal ?: return@Button
                    val days = daysVal ?: return@Button
                    onConfirm(
                        QuotaConfig(
                            totalGb = totalGb,
                            remainingGb = rem,
                            daysLeftInCycle = days,
                        ),
                    )
                },
                enabled = remainingVal != null && daysVal != null,
                modifier = Modifier.testTag("quota_save_button"),
            ) {
                Text("حفظ")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        },
    )
}
