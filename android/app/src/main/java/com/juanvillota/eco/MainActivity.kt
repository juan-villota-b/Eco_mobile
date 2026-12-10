package com.juanvillota.eco

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.juanvillota.eco.platform.NotificationHelper
import com.juanvillota.eco.ui.EcoApp
import com.juanvillota.eco.ui.EcoViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model: EcoViewModel by viewModels()
    private var permissionJob: Job? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        model.onPermissionsChanged()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        setContent {
            val state by model.state.collectAsStateWithLifecycle()
            EcoApp(state = state, actions = model)
            BackHandler(enabled = state.advanced) {
                model.onCloseAdvanced()
            }
        }
        permissionJob = lifecycleScope.launch {
            model.permissionRequests.collect { permissions ->
                permissionLauncher.launch(permissions)
            }
        }
        openReminderFrom(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openReminderFrom(intent)
    }

    override fun onResume() {
        super.onResume()
        model.onResume()
    }

    override fun onPause() {
        model.onPause()
        super.onPause()
    }

    private fun openReminderFrom(intent: Intent?) {
        val id = intent?.getIntExtra(NotificationHelper.EXTRA_OPEN_REMINDER, -1) ?: -1
        if (id >= 0) {
            model.consumeOpenReminder(id)
            intent?.removeExtra(NotificationHelper.EXTRA_OPEN_REMINDER)
        }
    }
}
