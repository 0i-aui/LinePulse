package com.ahmedsameh.routerh188a

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.ahmedsameh.routerh188a.ui.RouterDashboard
import com.ahmedsameh.routerh188a.ui.RouterH188aTheme
import com.ahmedsameh.routerh188a.ui.RouterViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: RouterViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val uiState by viewModel.uiState.collectAsState()
            val isOnLocalNetwork by viewModel.isOnLocalNetwork.collectAsState()

            RouterH188aTheme(
                themeMode = uiState.connectionSettings.themeMode,
                amoledBlack = uiState.connectionSettings.amoledBlack,
            ) {
                RouterDashboard(
                    viewModel = viewModel,
                    uiState = uiState,
                    isOnLocalNetwork = isOnLocalNetwork,
                )
            }
        }
    }
}
