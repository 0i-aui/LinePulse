package com.ahmedsameh.routerh188a.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ahmedsameh.routerh188a.data.RouterClient
import com.ahmedsameh.routerh188a.data.RouterSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * First-version dashboard shell for the ZTE ZXHN H188A.
 *
 * Everything shown here is mock/preview data until the real router client
 * lands behind [RouterClient]: Wi-Fi settings, connected devices, DSL line
 * info, DNS, daily usage, reboot, and a router-settings placeholder.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouterDashboard(client: RouterClient) {
    var snapshot by remember { mutableStateOf<RouterSnapshot?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(client, refreshKey) {
        isLoading = true
        loadError = null
        try {
            snapshot = client.snapshot()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            snapshot = null
            loadError = e.message ?: "تعذر تحميل بيانات الراوتر."
        } finally {
            isLoading = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("الراوتر H188A") },
            )
        },
    ) { padding: PaddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Text(
                    text = "Vodafone ZTE ZXHN H188A — scaffold preview",
                    style = MaterialTheme.typography.titleMedium,
                )
                if (snapshot?.isMockData == true) {
                    Text(
                        text = "بيانات تجريبية للمعاينة فقط، ليست متصلة براوتر حقيقي.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            loadError?.let { error ->
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "تعذر تحميل بيانات الراوتر: $error",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Button(
                                onClick = { refreshKey++ },
                                enabled = !isLoading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp),
                            ) {
                                Text("إعادة المحاولة")
                            }
                        }
                    }
                }
            }

            notice?.let { text ->
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = text,
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            item {
                SectionCard("حالة الراوتر") {
                    val data = snapshot
                    if (data == null) {
                        Text(if (isLoading) "جارٍ التحميل…" else "لا توجد بيانات لعرضها حاليًا.")
                    } else {
                        LabelValue("الموديل", data.status.model)
                        LabelValue("الفيرموير", data.status.firmware)
                        LabelValue("الاتصال", data.status.connectionState)
                        LabelValue("وقت التشغيل", data.status.uptime)
                    }
                }
            }

            item {
                SectionCard("إعدادات الواي فاي") {
                    val data = snapshot
                    if (data == null) {
                        Text("جارٍ التحميل…")
                    } else {
                        LabelValue("SSID", data.wifi.ssid)
                        LabelValue("النطاق", data.wifi.band)
                        LabelValue("حد الأجهزة", data.wifi.maxDevices.toString())
                        LabelValue("قوة الإشارة", "${data.wifi.signalPercent}%")
                        LabelValue(
                            "حد السرعة",
                            data.wifi.speedLimitMbps?.let { "$it Mbps" } ?: "غير مضبوط (mock)"
                        )
                    }
                }
            }

            item {
                SectionCard("الأجهزة المتصلة") {
                    val data = snapshot
                    if (data == null || data.devices.isEmpty()) {
                        Text("لا أجهزة معروضة في المعاينة.")
                    } else {
                        data.devices.forEach { device ->
                            LabelValue(device.name, "${device.connectionType} • ${device.ipMasked}")
                            Text(
                                text = device.macMasked,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                SectionCard("معلومات خط DSL") {
                    val data = snapshot
                    if (data == null) {
                        Text("جارٍ التحميل…")
                    } else {
                        LabelValue("حالة الخط", data.dsl.lineStatus)
                        LabelValue("التنزيل", "${data.dsl.downstreamMbps} Mbps")
                        LabelValue("الرفع", "${data.dsl.upstreamMbps} Mbps")
                        LabelValue("التوهين", "${data.dsl.attenuationDb} dB")
                        LabelValue("هامش الضوضاء", "${data.dsl.noiseMarginDb} dB")
                    }
                }
            }

            item {
                SectionCard("DNS والاستهلاك") {
                    val data = snapshot
                    if (data == null) {
                        Text("جارٍ التحميل…")
                    } else {
                        LabelValue("DNS أساسي", data.primaryDns)
                        LabelValue("DNS احتياطي", data.secondaryDns)
                        LabelValue("استهلاك اليوم", "${data.usageTodayMb} MB")
                    }
                }
            }

            item {
                SectionCard("إجراءات") {
                    Button(
                        onClick = {
                            scope.launch {
                                client.reboot().onSuccess {
                                    notice = "طلب إعادة التشغيل: هذه معاينة تجريبية، لم يُرسَل شيء للراوتر."
                                }.onFailure {
                                    notice = "تعذر تنفيذ إعادة التشغيل في المعاينة."
                                }
                            }
                        },
                        enabled = snapshot != null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("إعادة تشغيل الراوتر (قريبًا — mock)")
                    }
                    // Phase 2 only, and only with Ahmed's explicit confirmation.
                    OutlinedButton(
                        onClick = { },
                        enabled = false,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("ضبط المصنع (مرحلة تانية)")
                    }
                    OutlinedButton(
                        onClick = { },
                        enabled = false,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("إعداد ISP (مرحلة تانية)")
                    }
                    Text(
                        text = "ضبط المصنع وإعداد ISP بعد النسخة الأولى، وبتأكيد صريح قبل أي تنفيذ.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                SectionCard("إعدادات الراوتر") {
                    Text("صفحة إعدادات placeholder — تُربط بعميل الراوتر الحقيقي لاحقًا من غير تخزين بيانات دخول في الكود أو GitHub.")
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            content()
        }
    }
}

@Composable
private fun LabelValue(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
