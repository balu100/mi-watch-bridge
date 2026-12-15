package com.lindepuu.mibridge.presentation

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.lindepuu.mibridge.R
import com.lindepuu.mibridge.sleep.SleepDndController
import com.lindepuu.mibridge.sleep.AutoSleepDnd
import com.lindepuu.mibridge.manager.BridgeManager

@Composable
fun DndTestControls(automaticEnabled: Boolean) {
    if (Build.VERSION.SDK_INT < 35) return
    val context = LocalContext.current
    var message by remember { mutableStateOf(
        if (SleepDndController.hasAccess(context)) "DND access granted"
        else "DND access not granted"
    ) }
    val settings = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        message = if (SleepDndController.hasAccess(context)) "DND access granted"
        else "DND access not granted"
    }

    fun request(enabled: Boolean) {
        message = try {
            check(!BridgeManager.isAutoDndEnabled(context)) { "Disable automatic DND first" }
            if (AutoSleepDnd.hasPendingOwnership(context)) {
                check(!enabled) { "Previous automatic DND cleanup pending; test OFF first" }
                check(AutoSleepDnd.release(context, "manual cleanup")) { "App DND cleanup failed" }
            } else {
                SleepDndController.setEnabled(context, enabled)
            }
            // Android may apply the rule asynchronously. Do not claim success
            // from a synchronous read of the effective filter.
            if (enabled) "DND ON requested" else "App DND OFF requested"
        } catch (e: Exception) {
            e.message ?: "DND request failed"
        }
    }

    Text(
        text = stringResource(R.string.dnd_test_title),
        style = MaterialTheme.typography.titleSmall,
        textAlign = TextAlign.Center
    )
    Text(
        text = stringResource(R.string.dnd_test_desc),
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center
    )
    Button(
        onClick = {
            try {
                settings.launch(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            } catch (e: Exception) {
                message = "DND settings unavailable; grant access via ADB"
            }
        },
        modifier = Modifier.fillMaxWidth()
    ) { Text(stringResource(R.string.dnd_grant_access)) }
    Button(onClick = { request(true) }, enabled = !automaticEnabled, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.dnd_test_on))
    }
    Button(onClick = { request(false) }, enabled = !automaticEnabled, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.dnd_test_off))
    }
    Button(
        onClick = {
            message = try {
                val access = if (SleepDndController.hasAccess(context)) "Granted" else "Denied"
                "Access: $access • App rule: ${SleepDndController.ownRuleState(context)} • Global DND: ${SleepDndController.effectiveMode(context)}"
            } catch (e: Exception) {
                e.message ?: "DND status unavailable"
            }
        },
        modifier = Modifier.fillMaxWidth()
    ) { Text("Check DND status") }
    Text(text = message, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
}
