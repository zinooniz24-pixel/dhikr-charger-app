package com.zino.chargerdhikr;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private static final int GOLD = 0xFFD4AF37;
    private static final int CREAM = 0xFFF5E7C1;
    private static final int CARD_BG = 0xCC0B3D2A;

    private TextView batteryText;
    private TextView statusText;
    private TextView lastDhikrText;
    private Switch enableSwitch;
    private BroadcastReceiver batteryReceiver;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.addView(new IslamicBackgroundView(this),
                new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));

        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = dp(20);
        col.setPadding(pad, dp(28), pad, dp(28));
        scroll.addView(col);
        root.addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        // Edge-to-edge is enforced at targetSdk 35+: keep content clear of
        // the status/navigation bars while the background draws behind them.
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom, left, right;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                android.graphics.Insets bars =
                        insets.getInsets(WindowInsets.Type.systemBars());
                top = bars.top; bottom = bars.bottom;
                left = bars.left; right = bars.right;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft();
                right = insets.getSystemWindowInsetRight();
            }
            col.setPadding(pad + left, dp(28) + top, pad + right, dp(28) + bottom);
            return insets;
        });
        setContentView(root);

        // Title
        TextView title = text("ذكر الشاحن", 34, GOLD, true);
        title.setGravity(Gravity.CENTER);
        col.addView(title);
        TextView subtitle = text("ذكرٌ مختلف بصوت رجل عند وصل الشاحن وفصله واكتمال الشحن",
                15, CREAM, false);
        subtitle.setGravity(Gravity.CENTER);
        col.addView(subtitle, margins(0, 6, 0, 18));

        // Battery card
        LinearLayout batteryCard = card();
        batteryText = text("البطارية: --%", 30, Color.WHITE, true);
        batteryText.setGravity(Gravity.CENTER);
        batteryCard.addView(batteryText);
        statusText = text("", 16, CREAM, false);
        statusText.setGravity(Gravity.CENTER);
        batteryCard.addView(statusText, margins(0, 4, 0, 0));
        col.addView(batteryCard, margins(0, 0, 0, 14));

        // Enable card
        LinearLayout enableCard = card();
        enableSwitch = new Switch(this);
        enableSwitch.setText("تفعيل المراقبة في الخلفية");
        enableSwitch.setTextSize(18);
        enableSwitch.setTextColor(Color.WHITE);
        enableSwitch.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        enableSwitch.setChecked(DhikrPlayer.isEnabled(this));
        enableSwitch.setOnCheckedChangeListener((button, checked) -> {
            DhikrPlayer.setEnabled(this, checked);
            if (checked) {
                requestNotificationPermission();
                try {
                    DhikrService.start(this);
                    toast("تم التفعيل: سيعمل الذكر حتى والتطبيق مغلق");
                } catch (Exception e) {
                    toast("تعذّر بدء الخدمة، حاول مرة أخرى");
                }
            } else {
                DhikrService.stop(this);
                toast("تم إيقاف المراقبة");
            }
            refreshLastDhikr();
        });
        enableCard.addView(enableSwitch);
        TextView enableHint = text(
                "عند التفعيل يظهر إشعار ثابت، ويبقى التطبيق يراقب الشاحن حتى لو أغلقت هذه الصفحة أو قفلت الهاتف.",
                14, CREAM, false);
        enableCard.addView(enableHint, margins(0, 8, 0, 0));
        col.addView(enableCard, margins(0, 0, 0, 14));

        // Last dhikr
        LinearLayout lastCard = card();
        TextView lastLabel = text("آخر ذكر تم تشغيله:", 14, GOLD, true);
        lastCard.addView(lastLabel);
        lastDhikrText = text("—", 20, Color.WHITE, true);
        lastDhikrText.setGravity(Gravity.CENTER);
        lastCard.addView(lastDhikrText, margins(0, 6, 0, 0));
        col.addView(lastCard, margins(0, 0, 0, 14));

        // Test buttons
        TextView testLabel = text("جرّب الأذكار (كل ضغطة ذكر مختلف):", 16, GOLD, true);
        col.addView(testLabel, margins(0, 4, 0, 8));
        col.addView(testButton("تجربة: وصل الشاحن", DhikrPlayer.EVENT_PLUG), margins(0, 0, 0, 8));
        col.addView(testButton("تجربة: فصل الشاحن", DhikrPlayer.EVENT_UNPLUG), margins(0, 0, 0, 8));
        col.addView(testButton("تجربة: اكتمال الشحن", DhikrPlayer.EVENT_FULL), margins(0, 0, 0, 18));

        // Permissions card
        LinearLayout permCard = card();
        TextView permTitle = text("الأذونات المهمة حتى لا يتوقف التطبيق", 17, GOLD, true);
        permCard.addView(permTitle);
        TextView permBody = text(
                "١) الإشعارات: اسمح بها حتى يبقى إشعار المراقبة ظاهراً.\n"
                        + "٢) البطارية: اضغط الزر أسفله واسمح للتطبيق بالعمل دون قيود (تجاهل تحسين البطارية).\n"
                        + "٣) التشغيل التلقائي (ريلمي / ColorOS): من إعدادات الهاتف ← التطبيقات ← ذكر الشاحن ← فعّل «التشغيل التلقائي» واسمح بالعمل في الخلفية.\n"
                        + "ملاحظة: إذا أوقفت التطبيق بالقوة من الإعدادات (Force stop) فلن يعمل حتى تفتحه من جديد، وهذا من نظام أندرويد نفسه.",
                14, CREAM, false);
        permBody.setLineSpacing(0, 1.25f);
        permCard.addView(permBody, margins(0, 8, 0, 12));

        Button batteryBtn = actionButton("السماح بالعمل دون قيود البطارية");
        batteryBtn.setOnClickListener(v -> openBatteryExemption());
        permCard.addView(batteryBtn, margins(0, 0, 0, 8));

        Button autostartBtn = actionButton("فتح إعدادات التشغيل التلقائي / التطبيق");
        autostartBtn.setOnClickListener(v -> openAutostartSettings());
        permCard.addView(autostartBtn);
        col.addView(permCard);

        // If monitoring was on, make sure the service is running.
        if (DhikrPlayer.isEnabled(this)) {
            try {
                DhikrService.start(this);
            } catch (Exception ignored) {
            }
        }
        refreshBatteryFromSticky();
        refreshLastDhikr();
    }

    @Override
    protected void onResume() {
        super.onResume();
        batteryReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                updateBattery(intent);
            }
        };
        registerReceiver(batteryReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        refreshLastDhikr();
        if (enableSwitch != null) {
            enableSwitch.setChecked(DhikrPlayer.isEnabled(this));
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (batteryReceiver != null) {
            try {
                unregisterReceiver(batteryReceiver);
            } catch (Exception ignored) {
            }
            batteryReceiver = null;
        }
    }

    private void refreshBatteryFromSticky() {
        Intent sticky = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (sticky != null) updateBattery(sticky);
    }

    private void updateBattery(Intent intent) {
        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        int plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        if (level < 0 || scale <= 0) return;
        int percent = Math.round(level * 100f / scale);
        batteryText.setText("البطارية: " + percent + "%");
        String state;
        if (status == BatteryManager.BATTERY_STATUS_FULL) {
            state = "اكتمل الشحن والحمد لله";
        } else if (plugged != 0) {
            state = "الشاحن موصول • جارٍ الشحن";
        } else {
            state = "الشاحن غير موصول";
        }
        statusText.setText(state);
    }

    private void refreshLastDhikr() {
        String last = DhikrPlayer.lastDhikrText(this);
        lastDhikrText.setText(last == null || last.isEmpty() ? "—" : "«" + last + "»");
    }

    private Button testButton(String label, String event) {
        Button b = actionButton(label);
        b.setOnClickListener(v -> {
            String played = DhikrPlayer.playEvent(this, event, true, null);
            if (played != null) {
                lastDhikrText.setText("«" + played + "»");
            }
        });
        return b;
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 42);
        }
    }

    private void openBatteryExemption() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null && pm.isIgnoringBatteryOptimizations(getPackageName())) {
            toast("التطبيق مسموح له أصلاً بالعمل دون قيود البطارية");
            return;
        }
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
            i.setData(Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Exception ignored) {
                toast("افتح إعدادات البطارية يدوياً واسمح للتطبيق");
            }
        }
    }

    private void openAutostartSettings() {
        // ColorOS / realme autostart screens, then generic app details.
        String[][] candidates = {
                {"com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"},
                {"com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"},
                {"com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"},
                {"com.coloros.safecenter", "com.coloros.safecenter.startup.StartupAppListActivity"},
        };
        for (String[] c : candidates) {
            try {
                Intent i = new Intent();
                i.setComponent(new ComponentName(c[0], c[1]));
                startActivity(i);
                return;
            } catch (Exception ignored) {
            }
        }
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            i.setData(Uri.parse("package:" + getPackageName()));
            startActivity(i);
            toast("فعّل «التشغيل التلقائي» من هنا إن وجدته");
        } catch (Exception ignored) {
            toast("افتح إعدادات التطبيقات يدوياً");
        }
    }

    // --- small UI helpers ---

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD_BG);
        bg.setCornerRadius(dp(16));
        bg.setStroke(dp(1), GOLD);
        card.setBackground(bg);
        int p = dp(16);
        card.setPadding(p, p, p, p);
        return card;
    }

    private Button actionButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(16);
        b.setTextColor(0xFF07231A);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setAllCaps(false);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(GOLD);
        bg.setCornerRadius(dp(12));
        b.setBackground(bg);
        b.setPadding(dp(12), dp(12), dp(12), dp(12));
        return b;
    }

    private LinearLayout.LayoutParams margins(int l, int t, int r, int b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(l), dp(t), dp(r), dp(b));
        return lp;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
