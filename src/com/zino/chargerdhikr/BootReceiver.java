package com.zino.chargerdhikr;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Restarts monitoring after reboot / app update if it was enabled. */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (action == null) return;
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            return;
        }
        if (!DhikrPlayer.isEnabled(context)) return;
        try {
            DhikrService.start(context);
        } catch (Exception ignored) {
            // If the system blocks the start here, the manifest power
            // receiver still plays dhikr on plug/unplug, and opening the
            // app once restarts the service.
        }
    }
}
