package ru.holodos.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import ru.holodos.app.notifications.ExpiryNotifications
import ru.holodos.app.ui.HolodOSApp
import ru.holodos.app.ui.HolodViewModel
import ru.holodos.app.ui.HolodViewModelFactory
import ru.holodos.app.ui.theme.HolodOSTheme

class MainActivity : ComponentActivity() {
    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) showDemoNotification()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HolodOSTheme {
                val app = application as HolodOSApplication
                val viewModel: HolodViewModel = viewModel(factory = HolodViewModelFactory(app.repository))
                ru.holodos.app.ui.AccountRoot(app, viewModel, ::requestDemoNotification)
            }
        }
    }

    private fun requestDemoNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            showDemoNotification()
        }
    }

    private fun showDemoNotification() {
        lifecycleScope.launch {
            if (!ExpiryNotifications.showCurrent(this@MainActivity))
                android.widget.Toast.makeText(this@MainActivity, "Нет срочных продуктов или уведомления отключены", android.widget.Toast.LENGTH_LONG).show()
        }
    }
}

