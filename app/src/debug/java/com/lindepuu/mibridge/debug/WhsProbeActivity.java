package com.lindepuu.mibridge.debug;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.TextView;

import androidx.health.services.client.HealthServices;
import androidx.health.services.client.PassiveMonitoringClient;
import androidx.health.services.client.data.PassiveListenerConfig;
import androidx.health.services.client.data.UserActivityState;

public final class WhsProbeActivity extends Activity {
    private TextView output;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        output = new TextView(this);
        output.setPadding(20, 32, 20, 20);
        setContentView(output);
        output.setText("WHS probe: checking...");
        String command = getIntent().getStringExtra("command");
        try {
            PassiveMonitoringClient client = HealthServices.getClient(getApplicationContext())
                    .getPassiveMonitoringClient();
            if ("stop".equals(command)) {
                var future = client.clearPassiveListenerServiceAsync();
                future.addListener(() -> {
                    try {
                        future.get();
                        report("Unregistered");
                    } catch (Exception e) { report("Unregister failed: " + e); }
                }, getMainExecutor());
                return;
            }
            var future = client.getCapabilitiesAsync();
            future.addListener(() -> {
                try {
                    var caps = future.get();
                    boolean asleep = caps.getSupportedUserActivityStates()
                            .contains(UserActivityState.USER_ACTIVITY_ASLEEP);
                    report("Capabilities: states=" + caps.getSupportedUserActivityStates()
                            + " ASLEEP_SUPPORTED=" + asleep);
                    if (!"start".equals(command)) return;
                    if (!asleep) {
                        report("Not registered: ASLEEP unsupported");
                        return;
                    }
                    if (checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION)
                            != PackageManager.PERMISSION_GRANTED) {
                        report("Not registered: ACTIVITY_RECOGNITION permission missing");
                        return;
                    }
                    var config = PassiveListenerConfig.builder()
                            .setShouldUserActivityInfoBeRequested(true)
                            .build();
                    var registration = client.setPassiveListenerServiceAsync(
                            WhsProbeService.class, config);
                    registration.addListener(() -> {
                        try {
                            registration.get();
                            report("Registered activity-only passive listener");
                        } catch (Exception e) { report("Registration failed: " + e); }
                    }, getMainExecutor());
                } catch (Exception e) { report("Capability query/start failed: " + e); }
            }, getMainExecutor());
        } catch (Exception e) { report("Probe failed: " + e); }
    }

    private void report(String event) {
        WhsProbeService.record(this, event);
        output.setText(event);
    }
}
