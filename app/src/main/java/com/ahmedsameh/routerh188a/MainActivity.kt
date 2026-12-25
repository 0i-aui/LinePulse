package com.ahmedsameh.routerh188a

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.ahmedsameh.routerh188a.data.MockRouterClient
import com.ahmedsameh.routerh188a.ui.RouterDashboard
import com.ahmedsameh.routerh188a.ui.RouterH188aTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            RouterH188aTheme {
                RouterDashboard(client = MockRouterClient())
            }
        }
    }
}
