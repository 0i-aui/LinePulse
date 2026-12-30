package com.ahmedsameh.routerh188a.ui

import com.ahmedsameh.routerh188a.data.SectionState

/**
 * Pure Arabic display helpers for per-section read states (C-06).
 * Kept framework-free so they can be unit-tested on the JVM without Compose.
 */
internal object SectionStateLabels {

    const val FAILED_TEXT = "تعذرت القراءة"
    const val UNKNOWN_TEXT = "غير معروف"

    fun sectionDisplayName(key: String): String = when (key) {
        "status" -> "حالة الجهاز"
        "wan", "wanConfig" -> "بيانات WAN"
        "dsl" -> "خط DSL"
        "wifi", "wifi_status" -> "حالة الواي فاي"
        "wifi_radio" -> "راديو الواي فاي"
        "devices" -> "الأجهزة"
        "dns" -> "DNS"
        "mac_filter" -> "قائمة الحظر"
        "timeout" -> "مهلة القراءة"
        else -> key
    }

    fun formatValueOrState(state: SectionState, loadedValue: String): String = when (state) {
        SectionState.LOADED -> loadedValue
        SectionState.FAILED -> FAILED_TEXT
        SectionState.UNKNOWN -> UNKNOWN_TEXT
    }

    fun formatDevicesCountLabel(state: SectionState, count: Int): String = when (state) {
        SectionState.LOADED -> count.toString()
        SectionState.FAILED -> FAILED_TEXT
        SectionState.UNKNOWN -> UNKNOWN_TEXT
    }

    fun formatDevicesHeaderTitle(state: SectionState, count: Int): String = when (state) {
        SectionState.LOADED -> "الأجهزة المتصلة ($count)"
        SectionState.FAILED -> "الأجهزة المتصلة ($FAILED_TEXT)"
        SectionState.UNKNOWN -> "الأجهزة المتصلة ($UNKNOWN_TEXT)"
    }

    fun formatWifiBandPillLabel(
        bandLabel: String,
        enabled: Boolean,
        statusState: SectionState,
        radioState: SectionState,
    ): String = when {
        statusState == SectionState.FAILED -> "$bandLabel: $FAILED_TEXT"
        statusState == SectionState.UNKNOWN -> "$bandLabel: $UNKNOWN_TEXT"
        radioState != SectionState.LOADED -> "$bandLabel: الحالة غير مؤكدة"
        enabled -> "$bandLabel مفعّل"
        else -> "$bandLabel معطّل"
    }

    fun formatPartialBannerMessage(
        failedKeys: Collection<String>,
        unknownKeys: Collection<String>,
        timeoutMessage: String? = null,
    ): String = buildString {
        if (!timeoutMessage.isNullOrBlank()) {
            append(timeoutMessage)
            append(' ')
        }
        if (failedKeys.isNotEmpty()) {
            val labels = failedKeys.joinToString("، ") { sectionDisplayName(it) }
            append("تعذرت قراءة: $labels. ")
        }
        if (unknownKeys.isNotEmpty()) {
            val labels = unknownKeys.joinToString("، ") { sectionDisplayName(it) }
            append("لم تُقرأ: $labels. ")
        }
        append("الأقسام غير المقروءة تظهر كـ«$UNKNOWN_TEXT» أو «$FAILED_TEXT» وليست قيماً فعلية.")
    }
}
