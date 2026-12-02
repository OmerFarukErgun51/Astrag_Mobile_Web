package com.astrag.mobile.web

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.core.content.ContextCompat
import com.astrag.mobile.web.notifications.AstragNotificationHelper
import com.astrag.mobile.web.data.PushDeviceManager
import com.astrag.mobile.web.domain.PhoneNotificationRoute
import com.astrag.mobile.web.domain.PhoneNotificationRouter

class MainActivity : ComponentActivity() {

    private val requestNotificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        PushDeviceManager.refresh(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        AstragNotificationHelper.createNotificationChannel(this)
        requestNotificationPermissionIfNeeded()
        handlePushIntent(intent)

        setContent {
            App()
        }
    }

    override fun onResume() {
        super.onResume()
        PushDeviceManager.refresh(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePushIntent(intent)
    }

    private fun handlePushIntent(intent: Intent?) {
        if (intent?.getBooleanExtra("astragPush", false) != true) return
        val recipient = intent.getStringExtra("recipientEmail").orEmpty()
        if (recipient.isBlank() || recipient != PushDeviceManager.activeEmail(this)) return
        PhoneNotificationRouter.open(PhoneNotificationRoute(
            intent.getStringExtra("eventId").orEmpty(), recipient,
            intent.getStringExtra("workspaceId").orEmpty(), intent.getStringExtra("category").orEmpty(),
            intent.getStringExtra("kind").orEmpty(), intent.getStringExtra("referenceId").orEmpty()
        ))
        intent.removeExtra("astragPush")
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
