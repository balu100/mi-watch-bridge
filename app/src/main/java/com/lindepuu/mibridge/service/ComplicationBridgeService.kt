package com.lindepuu.mibridge.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import com.lindepuu.mibridge.R
import com.lindepuu.mibridge.manager.ComplicationBridgeManager
import com.lindepuu.mibridge.presentation.MainActivity
import com.lindepuu.mibridge.receiver.PostBudgetCleanupReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Foreground service in `:keepalive` holding a binder connection to Xiaomi's
 * `TransmitRXService` (`com.xiaomi.miwear.watchface`) so Android's cached-app
 * freezer cannot freeze it. `onNullBinding` is intentionally held because the
 * registered `ServiceConnection` still pins the provider in ActivityManager.
 */
class ComplicationBridgeService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** True between bindService() success and onServiceConnected() / onNullBinding(). */
    private var bindingInFlight = false

    private var connected = false

    private val reconnectBackoff = BridgeReconnectBackoff()

    private var destroyed = false
    private var promotionError: String? = null

    private var connection: ServiceConnection? = null
    private var timeoutJob: Job? = null
    private var rebindJob: Job? = null
    private var screenReceiverRegistered = false
    private val cleanupDeadline by lazy { PostBudgetCleanupReceiver.deadline(this) }
    private val screenOnReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!destroyed && intent.action == Intent.ACTION_SCREEN_ON) {
                PostBudgetCleanupReceiver.forwardIfDue(this@ComplicationBridgeService, cleanupDeadline)
            }
        }
    }

    private fun newConnection(): ServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (destroyed || connection !== this || !ComplicationBridgeManager.isBridgeEnabled(this@ComplicationBridgeService)) return
            Log.i(TAG, "Xiaomi TransmitRXService connected: $name")
            timeoutJob?.cancel()
            rebindJob?.cancel()
            connected = true
            bindingInFlight = false
            reconnectBackoff.connected(SystemClock.elapsedRealtime())
            recordState(connected = true, binding = false, error = null)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            // Drop this generation and rebind after backoff if the provider exited.
            if (destroyed || connection !== this) return
            Log.w(TAG, "Xiaomi TransmitRXService disconnected: $name")
            retryBinding("Disconnected; rebinding")
        }

        override fun onBindingDied(name: ComponentName?) {
            if (destroyed || connection !== this) return
            Log.w(TAG, "Binding died (provider process killed): $name")
            retryBinding("Binding died; rebinding")
        }

        override fun onNullBinding(name: ComponentName?) {
            // TransmitRXService returned null from onBind(). The connection is
            // still registered in ActivityManager (and still pins the provider
            // out of the freezer) as long as we do NOT unbind - so hold it.
            if (destroyed || connection !== this || !ComplicationBridgeManager.isBridgeEnabled(this@ComplicationBridgeService)) return
            Log.i(TAG, "Null binding from $name (connection held in ActivityManager)")
            timeoutJob?.cancel()
            rebindJob?.cancel()
            connected = true
            bindingInFlight = false
            reconnectBackoff.connected(SystemClock.elapsedRealtime())
            recordState(connected = true, binding = false, error = null)
        }
    }

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "ComplicationBridgeService created")
        promotionError = try {
            startAsForeground()
            null
        } catch (e: RuntimeException) {
            Log.e(TAG, "Bridge foreground promotion failed", e)
            ComplicationBridgeManager.FOREGROUND_PROMOTION_ERROR
        }
        recordState(connected = false, binding = false, error = null)
        if (promotionError != null) {
            // Publish failure first; do not bind or register wake callbacks.
            stopSelf()
            return
        }
        try {
            // SCREEN_ON is a protected system action. No alarm or periodic work.
            registerReceiver(screenOnReceiver, IntentFilter(Intent.ACTION_SCREEN_ON))
            screenReceiverRegistered = true
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not register screen-on cleanup signal", e)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (promotionError != null) {
            stopSelfResult(startId)
            return START_NOT_STICKY
        }
        val source = intent?.getStringExtra(EXTRA_SOURCE) ?: "unknown"
        Log.i(TAG, "onStartCommand (source=$source)")

        if (ComplicationBridgeManager.isBridgeEnabled(this)) {
            if (!connected && (
                    source == "app_open" ||
                    source == "toggle_on" ||
                    source == Intent.ACTION_BOOT_COMPLETED ||
                    source == Intent.ACTION_MY_PACKAGE_REPLACED
                )
            ) {
                scheduleRebind(0, freshUri = true)
            } else {
                scheduleRebind(0)
            }
        } else {
            Log.i(TAG, "Bridge disabled by user; stopping self")
            stopSelf()
            return START_NOT_STICKY
        }
        // If the system kills us, we want to be restarted - the binding dies
        // with us, so this service must come back.
        return START_STICKY
    }

    override fun onDestroy() {
        Log.w(TAG, "ComplicationBridgeService destroyed - dropping Xiaomi binding")
        destroyed = true
        if (screenReceiverRegistered) {
            runCatching { unregisterReceiver(screenOnReceiver) }
            screenReceiverRegistered = false
        }
        rebindJob?.cancel()
        dropConnection()
        recordState(running = false, connected = false, binding = false, error = null)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ---------------------------------------------------------------- foreground

    private fun startAsForeground() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.complication_notif_channel_name),
                    NotificationManager.IMPORTANCE_MIN   // not shown on the watch face
                ).apply {
                    description = getString(R.string.complication_notif_channel_desc)
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                }
            )
        }

        val contentIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(getString(R.string.complication_notif_running_title))
            .setContentText(getString(R.string.complication_notif_running_text))
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setContentIntent(contentIntent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    // ---------------------------------------------------------------- binding

    private fun scheduleRebind(delayMs: Long, freshUri: Boolean = false) {
        // App-open/boot callbacks must not bypass an already scheduled backoff.
        if (destroyed || connected || bindingInFlight || rebindJob?.isActive == true) return
        rebindJob = serviceScope.launch(start = CoroutineStart.LAZY) {
            if (delayMs > 0) delay(delayMs.milliseconds)
            rebindJob = null
            if (destroyed) return@launch
            bindXiaomi(freshUri)
        }
        rebindJob?.start()
    }

    private fun retryBinding(error: String) {
        dropConnection()
        val delayMs = reconnectBackoff.failed(SystemClock.elapsedRealtime())
        recordState(connected = false, binding = false, error = error)
        scheduleRebind(delayMs, freshUri = true)
    }

    private fun bindXiaomi(freshUri: Boolean = false) {
        if (!ComplicationBridgeManager.isBridgeEnabled(this)) return

        if (!isXiaomiWatchfaceInstalled()) {
            Log.w(TAG, "Xiaomi watchface package not installed; will retry later")
            recordState(connected = false, binding = false, error = "Xiaomi watchface not installed")
            scheduleRebind(RETRY_WHEN_MISSING_MS)
            return
        }

        if (bindingInFlight || connected) return

        // Use a fresh query token on manual rebinds / timeout retries so
        // ActivityManager never reuses a stale IntentBindRecord (hasBound=false).
        val uriString = if (freshUri || reconnectBackoff.hasFailures) {
            "${ComplicationBridgeManager.TRANSMIT_URI}?t=${System.currentTimeMillis()}"
        } else {
            ComplicationBridgeManager.TRANSMIT_URI
        }

        val intent = Intent(ComplicationBridgeManager.TRANSMIT_ACTION).apply {
            data = uriString.toUri()
            component = ComponentName(
                ComplicationBridgeManager.WATCHFACE_PACKAGE,
                ComplicationBridgeManager.TRANSMIT_SERVICE_CLASS
            )
        }

        dropConnection()   // clear any stale connection object first
        bindingInFlight = true
        val conn = newConnection()
        connection = conn
        val ok = try {
            // Keep the watch-face service important under memory pressure.
            bindService(intent, conn, BIND_AUTO_CREATE or BIND_IMPORTANT)
        } catch (e: RuntimeException) {
            Log.e(TAG, "bindService threw", e)
            retryBinding("${e.javaClass.simpleName}: ${e.message}")
            return
        }
        if (!ok) {
            Log.e(TAG, "bindService returned false (provider missing or not visible)")
            retryBinding("bindService returned false")
        } else {
            Log.i(TAG, "bindService accepted; waiting for callback")
            recordState(connected = false, binding = true, error = null)
            scheduleConnectionTimeout(conn)
        }
    }

    /** If neither onServiceConnected nor onNullBinding arrives within 60s after
     *  bindService(), assume the request stalled and retry with backoff + fresh URI. */
    private fun scheduleConnectionTimeout(conn: ServiceConnection) {
        timeoutJob?.cancel()
        timeoutJob = serviceScope.launch {
            delay(60.seconds)
            if (destroyed || connection !== conn) return@launch
            if (bindingInFlight && !connected) {
                Log.w(TAG, "Connection timeout; rebinding with backoff")
                retryBinding("Connection timeout; retrying")
            }
        }
    }

    private fun dropConnection() {
        timeoutJob?.cancel()
        timeoutJob = null
        connection?.let {
            try {
                unbindService(it)
            } catch (_: IllegalArgumentException) {
                // was not bound - fine
            }
        }
        connection = null
        connected = false
        bindingInFlight = false
    }

    // ---------------------------------------------------------------- helpers

    private fun isXiaomiWatchfaceInstalled(): Boolean =
        ComplicationBridgeManager.isPackageInstalled(this, ComplicationBridgeManager.WATCHFACE_PACKAGE)

    private fun recordState(
        connected: Boolean,
        binding: Boolean,
        error: String?,
        running: Boolean = !destroyed
    ) {
        ComplicationBridgeManager.recordServiceState(
            context = this,
            running = running && promotionError == null,
            connected = connected,
            binding = binding,
            error = promotionError ?: error
        )
    }

    companion object {
        private const val TAG = "MiBridge"
        const val EXTRA_SOURCE = "extra_source"
        const val CHANNEL_ID = "mi_complication_bridge_keepalive"
        const val NOTIFICATION_ID = 1002
        const val RETRY_WHEN_MISSING_MS = 15 * 60_000L

        fun start(context: Context, source: String) {
            val intent = Intent(context, ComplicationBridgeService::class.java)
                .putExtra(EXTRA_SOURCE, source)
            try {
                context.startForegroundService(intent)
            } catch (t: Throwable) {
                Log.w(TAG, "startForegroundService failed (source=$source): ${t.message}")
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, ComplicationBridgeService::class.java))
        }
    }
}
