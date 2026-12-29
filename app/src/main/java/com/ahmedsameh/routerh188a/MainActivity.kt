package com.ahmedsameh.routerh188a

import android.app.KeyguardManager
import android.content.Intent
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ahmedsameh.routerh188a.ui.RouterDashboard
import com.ahmedsameh.routerh188a.ui.RouterH188aTheme
import com.ahmedsameh.routerh188a.ui.RouterViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: RouterViewModel by viewModels()
    private var pendingSensitiveAction: (() -> Unit)? = null

    private val confirmCredentialLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val action = pendingSensitiveAction
        pendingSensitiveAction = null
        if (result.resultCode == RESULT_OK) {
            action?.invoke()
        } else {
            viewModel.postMessage("تم إلغاء الإجراء — التحقق الأمني مطلوب.")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> viewModel.onAppForeground()
                    Lifecycle.Event.ON_STOP -> viewModel.onAppBackground(isChangingConfigurations)
                    else -> Unit
                }
            },
        )

        setContent {
            val uiState by viewModel.uiState.collectAsState()
            val isOnLocalNetwork by viewModel.isOnLocalNetwork.collectAsState()

            LaunchedEffect(uiState.connectionSettings.enableScreenProtection) {
                if (uiState.connectionSettings.enableScreenProtection) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            RouterH188aTheme(themeMode = uiState.connectionSettings.themeMode) {
                RouterDashboard(
                    viewModel = viewModel,
                    uiState = uiState,
                    isOnLocalNetwork = isOnLocalNetwork,
                    onRequestSensitiveAuth = ::runWithOptionalDeviceLock,
                )
            }
        }
    }

    /**
     * Platform biometric / device-credential gate for sensitive actions (zero extra libraries).
     * Never silently bypasses when the user enabled the lock but the device has no PIN/biometric.
     */
    private fun runWithOptionalDeviceLock(actionLabel: String, action: () -> Unit) {
        if (!viewModel.uiState.value.connectionSettings.requireLockForSensitiveActions) {
            action()
            return
        }
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (keyguard == null || !keyguard.isDeviceSecure) {
            viewModel.postMessage("يرجى تفعيل قفل الشاشة (PIN/بصمة) في إعدادات الهاتف لاستخدام قفل الإجراءات الحساسة.")
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val prompt = BiometricPrompt.Builder(this)
                .setTitle("تأكيد الهوية")
                .setSubtitle(actionLabel)
                .setAllowedAuthenticators(
                    android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL,
                )
                .build()
            prompt.authenticate(
                CancellationSignal(),
                mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        action()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        viewModel.postMessage("تم إلغاء الإجراء: ${errString ?: "فشل التحقق"}")
                    }
                },
            )
        } else {
            @Suppress("DEPRECATION")
            val intent: Intent? = keyguard.createConfirmDeviceCredentialIntent("تأكيد الهوية", actionLabel)
            if (intent == null) {
                viewModel.postMessage("تعذر فتح شاشة تأكيد الهوية على هذا الجهاز.")
                return
            }
            pendingSensitiveAction = action
            confirmCredentialLauncher.launch(intent)
        }
    }
}
