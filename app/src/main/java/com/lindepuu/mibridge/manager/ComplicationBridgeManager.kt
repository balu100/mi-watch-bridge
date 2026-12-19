package com.lindepuu.mibridge.manager

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.util.Log
import com.lindepuu.mibridge.service.ComplicationBridgeService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileNotFoundException
import java.util.Properties

/**
 * Small coordinator: user toggle and multi-process-safe status snapshot.
 *
 * User config (`bridge_config.properties`) and live service status
 * (`bridge_status.properties`) live in separately committed files under
 * device-protected storage so the UI process and the `:keepalive` process never
 * overwrite each other's state—including during Direct Boot (`LOCKED_BOOT_COMPLETED`).
 */
object ComplicationBridgeManager {

    private const val TAG = "MiBridge"

    const val WATCHFACE_PACKAGE = "com.xiaomi.miwear.watchface"
    const val TRANSMIT_SERVICE_CLASS = "com.xiaomi.miwear.transmit.TransmitRXService"
    const val TRANSMIT_ACTION = "com.xiaomi.miwear.transmit.receive.service"
    const val TRANSMIT_URI = "miwear://transmit/miwear/watchface/cpc"

    const val FOREGROUND_PROMOTION_ERROR = "Foreground service start failed"
    const val ACTION_STATUS_CHANGED = "com.lindepuu.mibridge.sleepdnd.action.COMPLICATION_BRIDGE_STATUS_CHANGED"
    private const val KEEPALIVE_PROCESS_SUFFIX = ":keepalive"

    private const val LEGACY_PREFS_NAME = "mi_bridge_prefs"
    private const val LEGACY_STATE_FILE_NAME = "bridge_state.properties"
    private const val CONFIG_FILE_NAME = "bridge_config.properties"
    private const val STATUS_FILE_NAME = "bridge_status.properties"

    private const val KEY_ENABLED = "bridge_enabled"
    private const val KEY_SERVICE_RUNNING = "service_running"
    private const val KEY_SERVICE_PID = "service_pid"
    private const val KEY_BOUND = "bound"
    private const val KEY_BINDING = "binding_in_flight"
    private const val KEY_LAST_EVENT_MS = "last_event_ms"
    private const val KEY_LAST_ERROR = "last_error"

    private val fileLock = Any()

    private val _statusVersion = MutableStateFlow(0L)
    val statusVersion: StateFlow<Long> = _statusVersion.asStateFlow()

    fun notifyStatusChanged() {
        _statusVersion.value += 1L
    }

    fun broadcastStatusChanged(context: Context) {
        notifyStatusChanged()
        val intent = Intent(ACTION_STATUS_CHANGED).setPackage(context.packageName)
        context.applicationContext.sendBroadcast(intent)
    }

    // ---------------------------------------------------------------- storage

    private fun storageFile(context: Context, name: String): File {
        val storageContext = context.applicationContext.createDeviceProtectedStorageContext()
        return File(storageContext.filesDir, name)
    }

    private fun readAtomicProperties(file: File): Properties? {
        return try {
            BridgePropertySnapshot.read(file)
        } catch (_: FileNotFoundException) {
            null
        } catch (e: Exception) {
            Log.w(TAG, "Failed reading ${file.name}: ${e.message}")
            null
        }
    }

    private fun writeAtomicProperties(file: File, props: Properties): Boolean = try {
        BridgePropertySnapshot.write(file) { props.store(it, null) }
        true
    } catch (e: Exception) {
        Log.w(TAG, "Failed writing ${file.name}: ${e.message}")
        false
    }

    private fun loadConfigProperties(context: Context): Properties = synchronized(fileLock) {
        readAtomicProperties(storageFile(context, CONFIG_FILE_NAME))?.let { return@synchronized it }

        // Read the old value until the UI writes the new config; the remote process does not migrate it.
        val props = Properties()
        val legacyState = readAtomicProperties(storageFile(context, LEGACY_STATE_FILE_NAME))
        val legacyEnabled = legacyState?.getProperty(KEY_ENABLED)
        if (legacyEnabled != null) {
            props.setProperty(KEY_ENABLED, legacyEnabled)
            return@synchronized props
        }
        try {
            val storageContext = context.applicationContext.createDeviceProtectedStorageContext()
            val legacy = storageContext.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
            if (legacy.contains(KEY_ENABLED)) {
                props.setProperty(KEY_ENABLED, legacy.getBoolean(KEY_ENABLED, true).toString())
            }
        } catch (_: Throwable) {
        }
        props
    }

    private fun loadStatusProperties(context: Context): Properties = synchronized(fileLock) {
        readAtomicProperties(storageFile(context, STATUS_FILE_NAME)) ?: Properties()
    }

    private fun updateStatusProperties(context: Context, mutate: (Properties) -> Unit) = synchronized(fileLock) {
        val props = loadStatusProperties(context)
        mutate(props)
        writeAtomicProperties(storageFile(context, STATUS_FILE_NAME), props)
    }

    fun recordServiceState(
        context: Context,
        running: Boolean,
        connected: Boolean,
        binding: Boolean,
        error: String?
    ) {
        updateStatusProperties(context) { props ->
            props.setProperty(KEY_SERVICE_RUNNING, running.toString())
            props.setProperty(KEY_SERVICE_PID, Process.myPid().toString())
            props.setProperty(KEY_BOUND, connected.toString())
            props.setProperty(KEY_BINDING, binding.toString())
            props.setProperty(KEY_LAST_EVENT_MS, System.currentTimeMillis().toString())
            if (error != null) {
                props.setProperty(KEY_LAST_ERROR, error)
            } else {
                props.remove(KEY_LAST_ERROR)
            }
        }
        broadcastStatusChanged(context)
    }

    // ---------------------------------------------------------------- toggle

    fun isBridgeEnabled(context: Context): Boolean =
        loadConfigProperties(context).getProperty(KEY_ENABLED)?.toBooleanStrictOrNull() ?: true

    fun setBridgeEnabled(context: Context, enabled: Boolean) {
        synchronized(fileLock) {
            val config = loadConfigProperties(context)
            config.setProperty(KEY_ENABLED, enabled.toString())
            val saved = writeAtomicProperties(storageFile(context, CONFIG_FILE_NAME), config)
            if (!saved) {
                // A failed enable must not restart Bridge on an old setting. Honor a
                // requested stop immediately; without persistence it may resume after boot.
                if (!enabled) ComplicationBridgeService.stop(context)
                notifyStatusChanged()
                return
            }
        }
        // The remote service is the single status-file writer; the UI masks stale status when disabled.
        if (enabled) {
            ComplicationBridgeService.start(context, "toggle_on")
        } else {
            ComplicationBridgeService.stop(context)
        }
        notifyStatusChanged()
    }

    // ---------------------------------------------------------------- status

    fun isPackageInstalled(context: Context, packageName: String): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(packageName, 0)
        }
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    } catch (_: Throwable) {
        false
    }

    private fun isKeepAliveProcessRunning(context: Context, expectedPid: Int): Boolean = try {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val target = "${context.packageName}$KEEPALIVE_PROCESS_SUFFIX"
        am?.runningAppProcesses?.any { it.processName == target && it.pid == expectedPid } == true
    } catch (_: Throwable) {
        false
    }

    data class BridgeSnapshot(
        val watchfaceInstalled: Boolean,
        val serviceRunning: Boolean,
        val foregroundPromotionFailed: Boolean,
        val bound: Boolean,
        val bindingInFlight: Boolean,
        val enabled: Boolean,
        val lastEventAtMs: Long,
        val lastError: String?
    )

    fun getSnapshot(context: Context): BridgeSnapshot {
        val enabled = isBridgeEnabled(context)
        val status = loadStatusProperties(context)
        val persistedRunning = status.getProperty(KEY_SERVICE_RUNNING)?.toBooleanStrictOrNull() ?: false
        val pid = status.getProperty(KEY_SERVICE_PID)?.toIntOrNull()
        // A newly started process must not inherit the previous process's successful promotion.
        val running = enabled && persistedRunning && pid != null && isKeepAliveProcessRunning(context, pid)
        val persistedBound = status.getProperty(KEY_BOUND)?.toBooleanStrictOrNull() ?: false
        val persistedBinding = status.getProperty(KEY_BINDING)?.toBooleanStrictOrNull() ?: false
        val lastError = if (enabled) status.getProperty(KEY_LAST_ERROR) else null
        return BridgeSnapshot(
            watchfaceInstalled = isPackageInstalled(context, WATCHFACE_PACKAGE),
            serviceRunning = running,
            foregroundPromotionFailed = lastError == FOREGROUND_PROMOTION_ERROR,
            bound = running && persistedBound,
            bindingInFlight = running && persistedBinding,
            enabled = enabled,
            lastEventAtMs = status.getProperty(KEY_LAST_EVENT_MS)?.toLongOrNull() ?: 0L,
            lastError = lastError
        )
    }
}
