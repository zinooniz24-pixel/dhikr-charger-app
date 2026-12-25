package com.zino.chargerdhikr;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.BatteryManager;
import android.os.Build;
import android.os.IBinder;

/**
 * Foreground service (mediaPlayback) that keeps monitoring the charger
 * while the app UI is closed. Persistent Arabic notification.
 */
public class DhikrService extends Service {

    public static final String ACTION_STOP = "com.zino.chargerdhikr.ACTION_STOP";
    private static final String CHANNEL_ID = "dhikr_monitoring";
    private static final int NOTIF_ID = 1001;

    private BroadcastReceiver receiver;
    private int lastShownPercent = -1;

    public static void start(Context ctx) {
        Intent i = new Intent(ctx, DhikrService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ctx.startForegroundService(i);
        } else {
            ctx.startService(i);
        }
    }

    public static void stop(Context ctx) {
        ctx.stopService(new Intent(ctx, DhikrService.class));
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        startInForeground(-1, false);

        receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if (action == null) return;
                if (Intent.ACTION_POWER_CONNECTED.equals(action)) {
                    DhikrPlayer.playEvent(context, DhikrPlayer.EVENT_PLUG, false, null);
                } else if (Intent.ACTION_POWER_DISCONNECTED.equals(action)) {
                    // New charge session next time: allow full announcement again.
                    DhikrPlayer.prefs(context).edit()
                            .putBoolean("full_announced", false).commit();
                    DhikrPlayer.playEvent(context, DhikrPlayer.EVENT_UNPLUG, false, null);
                } else if (Intent.ACTION_BATTERY_CHANGED.equals(action)) {
                    handleBattery(context, intent);
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_POWER_CONNECTED);
        filter.addAction(Intent.ACTION_POWER_DISCONNECTED);
        filter.addAction(Intent.ACTION_BATTERY_CHANGED);
        registerReceiver(receiver, filter);
    }

    private void handleBattery(Context context, Intent intent) {
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        if (level < 0 || scale <= 0) return;
        int percent = Math.round(level * 100f / scale);
        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL;
        boolean pluggedIn = plugged != 0;

        if (percent != lastShownPercent) {
            lastShownPercent = percent;
            NotificationManager nm =
                    (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTIF_ID, buildNotification(percent, pluggedIn));
        }

        SharedPreferences p = DhikrPlayer.prefs(context);
        if (!pluggedIn || percent < 100) {
            if (!pluggedIn && p.getBoolean("full_announced", false)) {
                p.edit().putBoolean("full_announced", false).commit();
            }
            return;
        }
        // Plugged in at 100%: announce once per charge session.
        if ((status == BatteryManager.BATTERY_STATUS_FULL || charging)
                && !p.getBoolean("full_announced", false)) {
            p.edit().putBoolean("full_announced", true).commit();
            DhikrPlayer.playEvent(context, DhikrPlayer.EVENT_FULL, false, null);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            DhikrPlayer.setEnabled(this, false);
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        startInForeground(lastShownPercent, false);
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (receiver != null) {
            try {
                unregisterReceiver(receiver);
            } catch (Exception ignored) {
            }
            receiver = null;
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "مراقبة الشاحن", NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("إشعار ثابت يبقي ذكر الشاحن يعمل في الخلفية");
        channel.setShowBadge(false);
        nm.createNotificationChannel(channel);
    }

    private void startInForeground(int percent, boolean pluggedIn) {
        Notification n = buildNotification(percent, pluggedIn);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    private Notification buildNotification(int percent, boolean pluggedIn) {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPi = PendingIntent.getActivity(
                this, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stopIntent = new Intent(this, DhikrService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(
                this, 1, stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String text = percent >= 0
                ? "المراقبة مفعّلة • البطارية " + percent + "%"
                : "المراقبة مفعّلة • ذكر عند وصل الشاحن وفصله واكتمال الشحن";

        return new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle("ذكر الشاحن")
                .setContentText(text)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentIntent(openPi)
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .addAction(new Notification.Action.Builder(null, "إيقاف", stopPi).build())
                .build();
    }
}
