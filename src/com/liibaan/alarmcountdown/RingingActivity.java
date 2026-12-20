package com.liibaan.alarmcountdown;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * v3.3 ringing screen for own alarms and timer finish.
 * Full-screen over the lock screen, looping tone at alarm
 * volume + vibration until Dismiss / Snooze (alarms) or Stop
 * (timer). Auto-silences after 10 minutes so a forgotten alarm
 * cannot drain the battery all morning.
 */
public class RingingActivity extends Activity {

    static final String EXTRA_KIND = "kind";       // alarm | timer
    static final String EXTRA_ALARM_ID = "alarm_id";
    static final String EXTRA_TONE = "tone";
    static final String EXTRA_LABEL = "label";
    static final String EXTRA_VIBRATE = "vibrate";
    static final String EXTRA_SNOOZE_MIN = "snooze_min";
    private static final int NOTIF_ID = 43;
    private static final String CHANNEL_ID = "ringing";

    private MediaPlayer player;
    private Vibrator vibrator;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean finished;

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
            getWindow().addFlags(
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } catch (Throwable t) { /* still rings */ }

        final String kind = getIntent().getStringExtra(EXTRA_KIND);
        final boolean isTimer = "timer".equals(kind);
        final long alarmId = getIntent().getLongExtra(EXTRA_ALARM_ID, -1L);
        int tone = getIntent().getIntExtra(EXTRA_TONE, 0);
        String label = getIntent().getStringExtra(EXTRA_LABEL);
        boolean vibrate = getIntent().getBooleanExtra(EXTRA_VIBRATE, true);
        final int snoozeMin = Math.max(1,
                getIntent().getIntExtra(EXTRA_SNOOZE_MIN, 10));

        player = Tones.playLoop(this, tone);
        if (vibrate) {
            try {
                vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
                if (vibrator != null) {
                    vibrator.vibrate(VibrationEffect.createWaveform(
                            new long[]{0, 600, 400, 600, 800}, 0));
                }
            } catch (Throwable t) { /* optional */ }
        }
        handler.postDelayed(new Runnable() {
            @Override public void run() { dismiss(); }
        }, 10L * 60000L);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(0xFF04120C);
        root.setPadding(dp(28), dp(28), dp(28), dp(28));

        TextView time = new TextView(this);
        time.setText(new SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(new Date()));
        time.setTextSize(96f);
        time.setTextColor(0xFFF3EBCB);
        NumFont.apply(time);
        time.setGravity(Gravity.CENTER);
        root.addView(time);

        TextView sub = new TextView(this);
        sub.setText(isTimer ? "Timer finished"
                : (label != null && label.length() > 0 ? label : "Alarm"));
        sub.setTextSize(22f);
        sub.setTextColor(0xFF9FD8B4);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(6), 0, dp(40));
        root.addView(sub);

        if (!isTimer) {
            Button snooze = bigButton("Snooze " + snoozeMin + " min",
                    0xFF0C4A30, 0xFFFFFFFF);
            snooze.setOnClickListener(new android.view.View.OnClickListener() {
                @Override public void onClick(android.view.View v) {
                    snoozeAlarm(alarmId, snoozeMin);
                    dismiss();
                }
            });
            root.addView(snooze);
        }
        Button stop = bigButton(isTimer ? "Stop" : "Dismiss",
                0xFFE8DC9E, 0xFF14301F);
        stop.setOnClickListener(new android.view.View.OnClickListener() {
            @Override public void onClick(android.view.View v) { dismiss(); }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(16);
        stop.setLayoutParams(lp);
        root.addView(stop);
        setContentView(root);
    }

    private Button bigButton(String label, int bg, int fg) {
        Button btn = new Button(this);
        btn.setText(label);
        btn.setAllCaps(false);
        btn.setTextSize(20f);
        btn.setTextColor(fg);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        android.graphics.drawable.GradientDrawable g =
                new android.graphics.drawable.GradientDrawable();
        g.setColor(bg);
        g.setCornerRadius(dp(100));
        btn.setBackground(g);
        btn.setStateListAnimator(null);
        btn.setMinHeight(dp(72));
        btn.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        return btn;
    }

    private void snoozeAlarm(long alarmId, int snoozeMin) {
        try {
            List<AlarmStore.Alarm> list = AlarmStore.load(this);
            for (AlarmStore.Alarm a : list) {
                if (a.id == alarmId) {
                    a.enabled = true;
                    a.snoozeUntil = System.currentTimeMillis()
                            + snoozeMin * 60000L;
                }
            }
            AlarmStore.save(this, list);
            AlarmStore.scheduleAll(this);
        } catch (Throwable t) { /* snooze best effort */ }
    }

    private void dismiss() {
        if (finished) return;
        finished = true;
        stopRinging();
        finish();
    }

    private void stopRinging() {
        Tones.stop(player);
        player = null;
        try { if (vibrator != null) vibrator.cancel(); }
        catch (Throwable t) { }
        try {
            NotificationManager nm = (NotificationManager)
                    getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(NOTIF_ID);
        } catch (Throwable t) { }
    }

    @Override protected void onDestroy() {
        stopRinging();
        super.onDestroy();
    }

    /**
     * Start ringing: try the activity directly, and always post a
     * full-screen-intent notification as the lock-screen fallback
     * (background activity starts are restricted on modern Android;
     * the FSI notification is the sanctioned alarm path).
     */
    static void ring(Context ctx, String kind, long alarmId, int tone,
                     String label, boolean vibrate, int snoozeMin) {
        Intent i = new Intent(ctx, RingingActivity.class);
        i.putExtra(EXTRA_KIND, kind);
        i.putExtra(EXTRA_ALARM_ID, alarmId);
        i.putExtra(EXTRA_TONE, tone);
        i.putExtra(EXTRA_LABEL, label);
        i.putExtra(EXTRA_VIBRATE, vibrate);
        i.putExtra(EXTRA_SNOOZE_MIN, snoozeMin);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        try {
            NotificationManager nm = (NotificationManager)
                    ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ID, "Alarms",
                        NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("Ringing alarms and timers");
                ch.setSound(null, null);
                ch.enableVibration(false);
                ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
                nm.createNotificationChannel(ch);
                PendingIntent fsi = PendingIntent.getActivity(ctx, 4301, i,
                        PendingIntent.FLAG_UPDATE_CURRENT
                                | PendingIntent.FLAG_IMMUTABLE);
                Notification n = new Notification.Builder(ctx, CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                        .setContentTitle("timer".equals(kind)
                                ? "Timer finished"
                                : (label != null && label.length() > 0
                                        ? label : "Alarm"))
                        .setCategory(Notification.CATEGORY_ALARM)
                        .setVisibility(Notification.VISIBILITY_PUBLIC)
                        .setFullScreenIntent(fsi, true)
                        .setContentIntent(fsi)
                        .setOngoing(true)
                        .build();
                nm.notify(NOTIF_ID, n);
            }
        } catch (Throwable t) { /* activity attempt below */ }
        try { ctx.startActivity(i); } catch (Throwable t) { /* FSI path */ }
    }
}
