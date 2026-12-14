package com.lindepuu.mibridge.debug;

import android.content.Context;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.health.services.client.PassiveListenerService;
import androidx.health.services.client.data.UserActivityInfo;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

public final class WhsProbeService extends PassiveListenerService {
    @Override public void onUserActivityInfoReceived(@NonNull UserActivityInfo info) {
        record(this, "state=" + info.getUserActivityState().getName()
                + " id=" + info.getUserActivityState().getId()
                + " stateChangeTime=" + info.getStateChangeTime());
    }

    @Override public void onPermissionLost() {
        record(this, "Permission lost; Health Services unregisters listener");
    }

    static synchronized void record(Context context, String event) {
        Log.i("WHSSleepProbe", event);
        try {
            File dir = context.createDeviceProtectedStorageContext().getNoBackupFilesDir();
            File log = new File(dir, "whs-sleep-events.log");
            byte[] line = (Instant.now() + " " + event + "\n").getBytes(StandardCharsets.UTF_8);
            if (log.length() + line.length > 16384) {
                File old = new File(dir, "whs-sleep-events.previous.log");
                if (old.exists() && !old.delete()) return;
                if (!log.renameTo(old)) return;
            }
            try (FileOutputStream stream = new FileOutputStream(log, true)) {
                stream.write(line);
            }
        } catch (Exception e) { Log.w("WHSSleepProbe", "Log write failed", e); }
    }
}
