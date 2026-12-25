package com.ahmedsameh.routerh188a

import com.ahmedsameh.routerh188a.data.MockRouterClient
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MockRouterClientTest {

    @Test
    fun snapshot_isMockAndMatchesTargetFirmware() = runTest {
        val snapshot = MockRouterClient().snapshot()

        assertTrue(snapshot.isMockData)
        assertEquals("ZTE ZXHN H188A", snapshot.status.model)
        assertEquals("H188A V2.1.1P9N3_VDF", snapshot.status.firmware)
    }
}
