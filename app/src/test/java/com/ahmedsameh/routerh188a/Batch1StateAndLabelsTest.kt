package com.ahmedsameh.routerh188a

import com.ahmedsameh.routerh188a.data.SectionState
import com.ahmedsameh.routerh188a.data.ZteH188aClient
import com.ahmedsameh.routerh188a.data.ZteRouterSession
import com.ahmedsameh.routerh188a.ui.AutoRefreshGateInput
import com.ahmedsameh.routerh188a.ui.RouterUiState
import com.ahmedsameh.routerh188a.ui.SectionStateLabels
import com.ahmedsameh.routerh188a.ui.reduceRefreshFailure
import com.ahmedsameh.routerh188a.ui.shouldAutoRefresh
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Batch1StateAndLabelsTest {

    @Test
    fun c02_shouldAutoRefresh_stopsWhenAuthFailureLatched() {
        val base = AutoRefreshGateInput(
            onboardingCompleted = true,
            isBusy = false,
            isLoading = false,
            hasActiveClient = true,
            isOnLocalNetwork = true,
            isAuthFailureLatched = false,
        )
        assertTrue(shouldAutoRefresh(base))
        assertFalse(shouldAutoRefresh(base.copy(isAuthFailureLatched = true)))
    }

    @Test
    fun c02_and_c04_reduceRefreshFailure_handlesAuthLatchAndTimeoutCancellation() {
        val loading = RouterUiState(isLoading = true)

        val authEx = ZteRouterSession.RouterAuthException("اسم المستخدم أو كلمة سر الراوتر غير صحيحة.")
        val afterAuth = reduceRefreshFailure(loading, authEx, "192.168.1.1")
        assertFalse(afterAuth.isLoading)
        assertTrue(afterAuth.authFailureLatched)
        assertTrue(afterAuth.loadError.orEmpty().contains("غير صحيحة"))

        val timeoutEx: TimeoutCancellationException = runBlocking {
            try {
                withTimeout(1L) { kotlinx.coroutines.delay(50L) }
                error("Expected TimeoutCancellationException")
            } catch (e: TimeoutCancellationException) {
                e
            }
        }
        val afterTimeout = reduceRefreshFailure(loading, timeoutEx, "192.168.1.1")
        assertFalse(afterTimeout.isLoading)
        assertEquals(ZteH188aClient.formatSnapshotTimeoutMessage(), afterTimeout.loadError)
    }

    @Test
    fun c06_sectionStateLabels_neverShowFailedOrUnknownAsRealValues() {
        assertEquals("5", SectionStateLabels.formatDevicesCountLabel(SectionState.LOADED, 5))
        assertEquals(SectionStateLabels.FAILED_TEXT, SectionStateLabels.formatDevicesCountLabel(SectionState.FAILED, 0))
        assertEquals(SectionStateLabels.UNKNOWN_TEXT, SectionStateLabels.formatDevicesCountLabel(SectionState.UNKNOWN, 0))

        assertEquals(
            "الأجهزة المتصلة (${SectionStateLabels.FAILED_TEXT})",
            SectionStateLabels.formatDevicesHeaderTitle(SectionState.FAILED, 0),
        )
        assertEquals(
            "الأجهزة المتصلة (${SectionStateLabels.UNKNOWN_TEXT})",
            SectionStateLabels.formatDevicesHeaderTitle(SectionState.UNKNOWN, 0),
        )

        assertEquals(
            "2.4 GHz: ${SectionStateLabels.FAILED_TEXT}",
            SectionStateLabels.formatWifiBandPillLabel("2.4 GHz", enabled = false, statusState = SectionState.FAILED, radioState = SectionState.FAILED),
        )
        assertEquals(
            "2.4 GHz: ${SectionStateLabels.UNKNOWN_TEXT}",
            SectionStateLabels.formatWifiBandPillLabel("2.4 GHz", enabled = false, statusState = SectionState.UNKNOWN, radioState = SectionState.UNKNOWN),
        )
        assertEquals(
            "2.4 GHz: الحالة غير مؤكدة",
            SectionStateLabels.formatWifiBandPillLabel("2.4 GHz", enabled = false, statusState = SectionState.LOADED, radioState = SectionState.FAILED),
        )
        assertEquals(
            "2.4 GHz معطّل",
            SectionStateLabels.formatWifiBandPillLabel("2.4 GHz", enabled = false, statusState = SectionState.LOADED, radioState = SectionState.LOADED),
        )

        val banner = SectionStateLabels.formatPartialBannerMessage(
            failedKeys = listOf("devices"),
            unknownKeys = listOf("dns"),
            timeoutMessage = "انتهت مهلة قراءة بيانات الراوتر (90 ثانية).",
        )
        assertTrue(banner.contains("الأجهزة"))
        assertTrue(banner.contains("DNS"))
        assertTrue(banner.contains("وليست قيماً فعلية"))
        assertFalse(banner.contains("حقيقية"))
    }
}
