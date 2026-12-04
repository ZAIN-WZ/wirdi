package com.wirdi.daily;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;

/** شاشة منبه كاملة تظهر في أوقات التذكير، مع صوت منبه واهتزاز. */
public class AlarmActivity extends Activity {

    private MediaPlayer player;
    private Vibrator vibrator;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable autoStop = this::finishAlarm;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        int hour = getIntent().getIntExtra("hour", 6);
        int minute = getIntent().getIntExtra("minute", 0);
        buildUi(hour, minute);
        // إزالة إشعار المنبه ليختفي الشريط العلوي فور ظهور الشاشة
        try {
            ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE))
                    .cancel(Notifier.ID_ALARM);
        } catch (Exception ignored) {}
        startSound();
        handler.postDelayed(autoStop, 120_000L);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        int hour = intent.getIntExtra("hour", 6);
        int minute = intent.getIntExtra("minute", 0);
        buildUi(hour, minute);
        try {
            ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE))
                    .cancel(Notifier.ID_ALARM);
        } catch (Exception ignored) {}
    }

    private void buildUi(int hour, int minute) {
        int pad = dp(24);

        FrameLayout root = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF0E5A38, 0xFF083A25});
        root.setBackground(bg);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        col.setGravity(Gravity.CENTER);
        col.setPadding(pad, dp(28), pad, dp(24));

        TextView brand = text("وردي", 14, 0x99FFFFFF, true);
        brand.setGravity(Gravity.CENTER);
        col.addView(brand);

        TextView clock = text(timeLabel(hour, minute), 54, Color.WHITE, true);
        clock.setGravity(Gravity.CENTER);
        clock.setTextDirection(View.TEXT_DIRECTION_LTR);
        clock.setPadding(0, dp(18), 0, 0);
        col.addView(clock);

        TextView title = text("حان وقت وردك", 24, 0xFFFFD166, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(10), 0, 0);
        col.addView(title);

        int total = Store.total(this);
        int done = Store.doneToday(this);
        String progress = total == 0
                ? "لم تُضف أورادًا بعد — أضف وردك الأول"
                : (done >= total ? "أتممت أوراد اليوم ✓"
                : "أنجزت " + done + " من " + total + " أوراد");
        TextView sub = text(progress, 15, 0xE6FFFFFF, false);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(10), 0, 0);
        col.addView(sub);

        Store.Wird quran = Store.quranToday(this);
        if (quran != null) {
            TextView q = text(quran.todayRangeText(), 13, 0xBFFFFFFF, false);
            q.setGravity(Gravity.CENTER);
            q.setPadding(0, dp(8), 0, 0);
            q.setLineSpacing(dp(2), 1f);
            col.addView(q);
        }

        Store.Quote quote = Store.quoteOfDay();
        TextView qt = text(quote.text, 13, 0xCCFFFFFF, false);
        qt.setGravity(Gravity.CENTER);
        qt.setLineSpacing(dp(3), 1f);
        qt.setPadding(0, dp(26), 0, 0);
        col.addView(qt);

        TextView qr = text(quote.ref, 11.5f, 0xFFFFD166, true);
        qr.setGravity(Gravity.CENTER);
        qr.setPadding(0, dp(6), 0, 0);
        col.addView(qr);

        TextView open = new TextView(this);
        open.setText("فتح وردي");
        open.setTextSize(16);
        open.setTypeface(Typeface.DEFAULT_BOLD);
        open.setTextColor(0xFF0E5A38);
        open.setGravity(Gravity.CENTER);
        GradientDrawable ob = new GradientDrawable();
        ob.setColor(Color.WHITE);
        ob.setCornerRadius(dp(16));
        open.setBackground(ob);
        open.setOnClickListener(v -> {
            finishAlarm();
            Intent i = new Intent(this, MainActivity.class);
            i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(i);
        });
        col.addView(open, lpm(FrameLayout.LayoutParams.MATCH_PARENT, dp(54), 0, dp(34), 0, 0));

        TextView snooze = new TextView(this);
        snooze.setText("تأجيل ١٠ دقائق");
        snooze.setTextSize(13.5f);
        snooze.setTypeface(Typeface.DEFAULT_BOLD);
        snooze.setTextColor(0xFFFFFFFF);
        snooze.setGravity(Gravity.CENTER);
        GradientDrawable sb = new GradientDrawable();
        sb.setColor(0x22FFFFFF);
        sb.setCornerRadius(dp(14));
        sb.setStroke(dp(1), 0x55FFFFFF);
        snooze.setBackground(sb);
        snooze.setOnClickListener(v -> {
            Notifier.snooze(this, 10, hour, minute);
            finishAlarm();
        });
        col.addView(snooze, lpm(FrameLayout.LayoutParams.MATCH_PARENT, dp(46), 0, dp(10), 0, 0));

        TextView stop = text("إيقاف المنبه", 12.5f, 0x99FFFFFF, false);
        stop.setGravity(Gravity.CENTER);
        stop.setPadding(0, dp(18), 0, 0);
        stop.setOnClickListener(v -> finishAlarm());
        col.addView(stop);

        root.addView(col, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);
    }

    private void startSound() {
        try {
            Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (uri == null) uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            if (uri != null) {
                player = new MediaPlayer();
                player.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build());
                player.setDataSource(this, uri);
                player.setLooping(true);
                player.prepare();
                player.start();
            }
        } catch (Exception ignored) {}

        try {
            vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (vibrator != null && vibrator.hasVibrator()) {
                long[] pattern = {0, 700, 400, 700, 400, 900};
                if (Build.VERSION.SDK_INT >= 26) {
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0));
                } else {
                    vibrator.vibrate(pattern, 0);
                }
            }
        } catch (Exception ignored) {}
    }

    private void finishAlarm() {
        handler.removeCallbacks(autoStop);
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) {}
            try { player.release(); } catch (Exception ignored) {}
            player = null;
        }
        if (vibrator != null) {
            try { vibrator.cancel(); } catch (Exception ignored) {}
        }
        try { ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE))
                .cancel(Notifier.ID_ALARM); } catch (Exception ignored) {}
        finish();
    }

    @Override
    public void onBackPressed() {
        finishAlarm();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(autoStop);
        if (player != null) {
            try { player.stop(); } catch (Exception ignored) {}
            try { player.release(); } catch (Exception ignored) {}
            player = null;
        }
        if (vibrator != null) {
            try { vibrator.cancel(); } catch (Exception ignored) {}
        }
        super.onDestroy();
    }

    private TextView text(CharSequence s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        t.setIncludeFontPadding(false);
        return t;
    }

    private LinearLayout.LayoutParams lpm(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(l), dp(t), dp(r), dp(b));
        return p;
    }

    private int dp(float v) {
        return Math.round(getResources().getDisplayMetrics().density * v);
    }

    private String timeLabel(int hour, int minute) {
        int h = hour % 12;
        if (h == 0) h = 12;
        String mm = minute < 10 ? "0" + minute : String.valueOf(minute);
        return h + ":" + mm + (hour < 12 ? " ص" : " م");
    }
}
