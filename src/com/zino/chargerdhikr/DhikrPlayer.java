package com.zino.chargerdhikr;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.PowerManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Plays rotating dhikr clips (pre-recorded male voice, bundled in res/raw).
 * Rotation: shuffled bag per event type, no immediate repeat, persisted.
 * Dedupe: same event within 4 seconds is ignored (service + manifest
 * receiver can both fire for one physical plug/unplug).
 */
public final class DhikrPlayer {

    public static final String EVENT_PLUG = "plug";
    public static final String EVENT_UNPLUG = "unplug";
    public static final String EVENT_FULL = "full";

    private static final String PREFS = "dhikr_prefs";
    private static final long DEDUPE_MS = 4000L;

    private static final int[] PLUG_RES = {
            R.raw.plug_1, R.raw.plug_2, R.raw.plug_3, R.raw.plug_4,
            R.raw.plug_5, R.raw.plug_6, R.raw.plug_7
    };
    private static final String[] PLUG_TEXT = {
            "بسم الله، توكلنا على الله",
            "بسم الله الرحمن الرحيم",
            "توكلت على الله",
            "حسبي الله ونعم الوكيل",
            "لا حول ولا قوة إلا بالله",
            "سبحان الله وبحمده",
            "اللهم إني أسألك خير هذا اليوم"
    };
    private static final int[] UNPLUG_RES = {
            R.raw.unplug_1, R.raw.unplug_2, R.raw.unplug_3, R.raw.unplug_4,
            R.raw.unplug_5, R.raw.unplug_6, R.raw.unplug_7
    };
    private static final String[] UNPLUG_TEXT = {
            "الحمد لله",
            "الحمد لله على كل حال",
            "أستغفر الله العظيم",
            "سبحان الله",
            "الله أكبر",
            "لا إله إلا الله",
            "اللهم صل وسلم على نبينا محمد"
    };
    private static final int[] FULL_RES = {
            R.raw.full_1, R.raw.full_2, R.raw.full_3, R.raw.full_4
    };
    private static final String[] FULL_TEXT = {
            "الحمد لله، اكتمل الشحن",
            "الحمد لله الذي بنعمته تتم الصالحات",
            "تم الشحن، والحمد لله",
            "بارك الله فيك، اكتمل الشحن"
    };

    public interface DoneCallback {
        void onDone();
    }

    private static final Object LOCK = new Object();
    private static MediaPlayer currentPlayer;
    private static AudioFocusRequest focusRequest;

    private DhikrPlayer() {
    }

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isEnabled(Context ctx) {
        return prefs(ctx).getBoolean("enabled", false);
    }

    public static void setEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean("enabled", enabled).commit();
    }

    private static int[] resFor(String event) {
        if (EVENT_UNPLUG.equals(event)) return UNPLUG_RES;
        if (EVENT_FULL.equals(event)) return FULL_RES;
        return PLUG_RES;
    }

    private static String[] textFor(String event) {
        if (EVENT_UNPLUG.equals(event)) return UNPLUG_TEXT;
        if (EVENT_FULL.equals(event)) return FULL_TEXT;
        return PLUG_TEXT;
    }

    /** Pick next index from the persisted shuffled bag. Caller holds LOCK. */
    private static int nextIndex(Context ctx, String event, int poolSize) {
        SharedPreferences p = prefs(ctx);
        String orderStr = p.getString("order_" + event, "");
        int index = p.getInt("index_" + event, 0);
        int last = p.getInt("last_" + event, -1);

        List<Integer> order = new ArrayList<>();
        if (orderStr != null && !orderStr.isEmpty()) {
            for (String s : orderStr.split(",")) {
                try {
                    int v = Integer.parseInt(s.trim());
                    if (v >= 0 && v < poolSize && !order.contains(v)) order.add(v);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (order.size() != poolSize || index >= order.size()) {
            order.clear();
            for (int i = 0; i < poolSize; i++) order.add(i);
            Collections.shuffle(order);
            // No immediate repeat across reshuffle.
            if (poolSize > 1 && order.get(0) == last) {
                Collections.swap(order, 0, 1);
            }
            index = 0;
        }
        int chosen = order.get(index);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < order.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(order.get(i));
        }
        p.edit()
                .putString("order_" + event, sb.toString())
                .putInt("index_" + event, index + 1)
                .putInt("last_" + event, chosen)
                .commit();
        return chosen;
    }

    /**
     * Handle a charger event. Returns the dhikr text played, or null if
     * skipped (disabled, or duplicate within the dedupe window).
     *
     * @param force true for test buttons (bypasses enabled + dedupe)
     * @param done  called when playback finishes/fails (may be null)
     */
    public static String playEvent(Context ctx, String event, boolean force, DoneCallback done) {
        Context app = ctx.getApplicationContext();
        final int resId;
        final String text;
        synchronized (LOCK) {
            SharedPreferences p = prefs(app);
            long now = System.currentTimeMillis();
            if (!force) {
                if (!p.getBoolean("enabled", false)) {
                    if (done != null) done.onDone();
                    return null;
                }
                long lastTime = p.getLong("event_time_" + event, 0L);
                if (now - lastTime < DEDUPE_MS) {
                    if (done != null) done.onDone();
                    return null;
                }
            }
            p.edit().putLong("event_time_" + event, now).commit();
            int idx = nextIndex(app, event, resFor(event).length);
            resId = resFor(event)[idx];
            text = textFor(event)[idx];
            p.edit()
                    .putString("last_dhikr_text", text)
                    .putString("last_dhikr_event", event)
                    .putLong("last_dhikr_time", now)
                    .commit();
        }
        playClip(app, resId, done);
        return text;
    }

    private static void playClip(Context app, int resId, DoneCallback done) {
        synchronized (LOCK) {
            stopCurrentLocked(app);
        }
        final AudioManager am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build();
        if (am != null) {
            focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(focusChange -> { })
                    .build();
            am.requestAudioFocus(focusRequest);
        }

        MediaPlayer mp = new MediaPlayer();
        mp.setAudioAttributes(attrs);
        mp.setWakeMode(app, PowerManager.PARTIAL_WAKE_LOCK);
        try {
            android.content.res.AssetFileDescriptor afd =
                    app.getResources().openRawResourceFd(resId);
            if (afd == null) throw new IllegalStateException("clip missing");
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
        } catch (Exception e) {
            releasePlayer(app, mp, done);
            return;
        }
        synchronized (LOCK) {
            currentPlayer = mp;
        }
        mp.setOnCompletionListener(player -> releasePlayer(app, player, done));
        mp.setOnErrorListener((player, what, extra) -> {
            releasePlayer(app, player, done);
            return true;
        });
        try {
            mp.prepare();
            mp.start();
        } catch (Exception e) {
            releasePlayer(app, mp, done);
        }
    }

    private static void stopCurrentLocked(Context app) {
        if (currentPlayer != null) {
            try {
                currentPlayer.stop();
            } catch (Exception ignored) {
            }
            try {
                currentPlayer.release();
            } catch (Exception ignored) {
            }
            currentPlayer = null;
        }
    }

    private static void releasePlayer(Context app, MediaPlayer mp, DoneCallback done) {
        synchronized (LOCK) {
            if (currentPlayer == mp) currentPlayer = null;
        }
        try {
            mp.release();
        } catch (Exception ignored) {
        }
        AudioManager am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
        if (am != null && focusRequest != null) {
            am.abandonAudioFocusRequest(focusRequest);
            focusRequest = null;
        }
        if (done != null) done.onDone();
    }

    public static String lastDhikrText(Context ctx) {
        return prefs(ctx).getString("last_dhikr_text", "");
    }
}
