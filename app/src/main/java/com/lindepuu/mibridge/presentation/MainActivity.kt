package com.lindepuu.mibridge.presentation

import android.os.Bundle
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.lindepuu.mibridge.manager.BridgeManager
import com.lindepuu.mibridge.manager.ComplicationBridgeManager
import com.lindepuu.mibridge.service.ComplicationBridgeService
import com.lindepuu.mibridge.service.KeepAliveService
import com.lindepuu.mibridge.sleep.AutoSleepDnd

class MainActivity : ComponentActivity() {
    private var uiActive by mutableStateOf(false)
    private var receiverRegistered = false
    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // Status invalidation only: never actuate DND from a UI broadcast.
            BridgeManager.notifyStatusChanged()
        }
    }

    override fun onStart() {
        super.onStart()
        val bridge = ComplicationBridgeManager.getSnapshot(this)
        if (bridge.enabled && !bridge.bound) ComplicationBridgeService.start(this, "app_open")
    }

    override fun onResume() {
        super.onResume()
        AutoSleepDnd.retryPending(this, "app resume", forceCleanup = true)
        if (!receiverRegistered) {
            try {
                ContextCompat.registerReceiver(
                    this, statusReceiver, IntentFilter().apply {
                        addAction(ComplicationBridgeManager.ACTION_STATUS_CHANGED)
                        addAction(NotificationManager.ACTION_NOTIFICATION_POLICY_ACCESS_GRANTED_CHANGED)
                        addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
                        addAction(NotificationManager.ACTION_AUTOMATIC_ZEN_RULE_STATUS_CHANGED)
                    }, ContextCompat.RECEIVER_NOT_EXPORTED
                )
                receiverRegistered = true
            } catch (_: RuntimeException) {
                // App resume and normal monitor callbacks still update status.
            }
        }
        uiActive = true
        BridgeManager.notifyStatusChanged()
    }

    override fun onPause() {
        uiActive = false
        if (receiverRegistered) {
            unregisterReceiver(statusReceiver)
            receiverRegistered = false
        }
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // One-time setup: opening the app once after install starts the
        // keep-alive. Everything after this is automatic (boot, rebinds).
        if (!BridgeManager.KeepAliveServiceRunningHolder.running) {
            AutoSleepDnd.recoverSession(this, "app open recovery")
        }
        if (BridgeManager.shouldRunService(this)) {
            KeepAliveService.start(this, "app_open")
        }

        setContent {
            val statusVersion by BridgeManager.statusVersion.collectAsState()
            MiBridgeScreen(statusVersion = statusVersion, uiActive = uiActive)
        }
    }
}
