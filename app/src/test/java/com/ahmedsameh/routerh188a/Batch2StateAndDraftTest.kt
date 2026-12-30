package com.ahmedsameh.routerh188a

import com.ahmedsameh.routerh188a.data.ZteRouterSession
import com.ahmedsameh.routerh188a.ui.AutoRefreshGateInput
import com.ahmedsameh.routerh188a.ui.RouterUiState
import com.ahmedsameh.routerh188a.ui.reduceRefreshFailure
import com.ahmedsameh.routerh188a.ui.resolveDraftPassword
import com.ahmedsameh.routerh188a.ui.shouldAutoRefresh
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Batch2StateAndDraftTest {

    @Test
    fun reloginBudgetExhaustedAuthException_doesNotLatchAutoRefresh() {
        val budgetEx = ZteRouterSession.RouterAuthException(
            message = "انتهت الجلسة أثناء التحديث.",
            shouldLatch = false,
        )
        val reduced = reduceRefreshFailure(RouterUiState(), budgetEx, "192.168.1.1")
        assertFalse(reduced.authFailureLatched)
        assertFalse(reduced.isLoading)
        assertTrue(reduced.loadError.orEmpty().contains("انتهت الجلسة"))
    }

    @Test
    fun wrongPasswordOrLockoutAuthException_stillLatchesAutoRefresh() {
        val wrongPass = ZteRouterSession.RouterAuthException(
            message = "كلمة السر غير صحيحة.",
            shouldLatch = true,
        )
        assertTrue(reduceRefreshFailure(RouterUiState(), wrongPass, "192.168.1.1").authFailureLatched)

        val lockout = ZteRouterSession.RouterAuthException(
            message = "الراوتر مقفل مؤقتًا.",
            isLockout = true,
            lockingTimeSeconds = 30,
        )
        assertTrue(reduceRefreshFailure(RouterUiState(), lockout, "192.168.1.1").authFailureLatched)
    }

    @Test
    fun c07_shouldAutoRefresh_stopsAfterManualLogout() {
        val base = AutoRefreshGateInput(
            onboardingCompleted = true,
            isBusy = false,
            isLoading = false,
            hasActiveClient = true,
            isOnLocalNetwork = true,
            isAuthFailureLatched = false,
            isManualLogoutLatched = false,
        )
        assertTrue(shouldAutoRefresh(base))
        assertFalse(shouldAutoRefresh(base.copy(isManualLogoutLatched = true)))
    }

    @Test
    fun c13_resolveDraftPassword_requiresTypingPasswordForDifferentHost() {
        var loaderCalls = 0
        val err = runCatching {
            resolveDraftPassword(
                savedGatewayIp = "192.168.1.1",
                draftGatewayIp = "192.168.1.254",
                typedPassword = "",
                savedPasswordLoader = {
                    loaderCalls++
                    "saved-secret"
                },
            )
        }
        assertTrue(err.isFailure)
        assertTrue(err.exceptionOrNull() is IllegalArgumentException)
        assertEquals(0, loaderCalls)
    }

    @Test
    fun c13_resolveDraftPassword_allowsSavedPasswordForSameHostAndTypedForAnyHost() {
        var loaderCalls = 0
        val sameHost = resolveDraftPassword(
            savedGatewayIp = "192.168.1.1",
            draftGatewayIp = " 192.168.1.1 ",
            typedPassword = null,
            savedPasswordLoader = {
                loaderCalls++
                "saved-secret"
            },
        )
        assertEquals("saved-secret", sameHost)
        assertEquals(1, loaderCalls)

        val typedOtherHost = resolveDraftPassword(
            savedGatewayIp = "192.168.1.1",
            draftGatewayIp = "10.0.0.1",
            typedPassword = "typed-new-host-password",
            savedPasswordLoader = {
                loaderCalls++
                "saved-secret"
            },
        )
        assertEquals("typed-new-host-password", typedOtherHost)
        assertEquals(1, loaderCalls)
    }
}
