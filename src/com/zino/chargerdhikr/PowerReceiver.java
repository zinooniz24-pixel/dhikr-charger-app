package com.zino.chargerdhikr;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Manifest-registered backup: fires even when the app process is dead.
 * Plays the dhikr directly (goAsync keeps the process alive for the clip)
 * and tries to revive the foreground service. Dedupe in DhikrPlayer
 * prevents double playback if the service receiver also fires.
 */
public class PowerReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (action == null) return;
        if (!DhikrPlayer.isEnabled(context)) return;

        final String event;
        if (Intent.ACTION_POWER_CONNECTED.equals(action)) {
            event = DhikrPlayer.EVENT_PLUG;
        } else if (Intent.ACTION_POWER_DISCONNECTED.equals(action)) {
            DhikrPlayer.prefs(context).edit()
                    .putBoolean("full_announced", false).commit();
            event = DhikrPlayer.EVENT_UNPLUG;
        } else {
            return;
        }

        // Best effort: bring the monitoring service back. May be blocked
        // by background-start restrictions on some Android versions; the
        // direct playback below still covers this event.
        try {
            DhikrService.start(context);
        } catch (Exception ignored) {
        }

        final PendingResult pending = goAsync();
        String played = DhikrPlayer.playEvent(context, event, false, () -> {
            try {
                pending.finish();
            } catch (Exception ignored) {
            }
        });
        if (played == null) {
            // Skipped (duplicate): done callback already fired inside
            // playEvent, which finished the pending result.
        }
    }
}
