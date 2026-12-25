package com.ahmedsameh.routerh188a

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import com.ahmedsameh.routerh188a.data.MockRouterClient
import com.ahmedsameh.routerh188a.ui.RouterDashboard
import com.ahmedsameh.routerh188a.ui.RouterH188aTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // Created once per composition tree, not on every recomposition,
            // so LaunchedEffect(client) in the dashboard does not re-run.
            val client = remember { MockRouterClient() }
            RouterH188aTheme {
                RouterDashboard(client = client)
            }
        }
    }
}
