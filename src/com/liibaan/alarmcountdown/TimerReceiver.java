package com.liibaan.alarmcountdown;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;

/**
 * v3.2.1: timer finish that survives app process death.
 *
 * The running timer is persisted in SharedPreferences and scheduled
 * with AlarmManager.setExactAndAllowWhileIdle(RTC_WAKEUP) to this
 * receiver, so Android wakes/restarts the app process at the end
 * time even if it was killed in the background.
 *
 * CRITICAL: never use setAlarmClock() here. The lockscreen
 * countdown (Hook + widgets) reads AlarmManager.getNextAlarmClock(),
 * which only reflects setAlarmClock() alarms; a timer must never
 * hijack that. setExactAndAllowWhileIdle does not affect it.
 *
 * Double-fire guard: both the in-app handler tick (MainActivity)
 * and this receiver call claimFinish() first. The claim flips the
 * persisted state running -> finished (commit(), generation +
 * end-time must match); only the caller that wins the claim plays
 * sound/vibration/notification. In a live process both run on the
 * main thread, so they are serialised; if the process was dead,
 * only the receiver runs.
 */
public class TimerReceiver extends BroadcastReceiver {

    static final String PREFS = "timer_state";
    static final String K_TOTAL = "total_ms";
    static final String K_REMAINING = "remaining_ms";
    static final String K_END_AT = "end_at_ms";
    static final String K_RUNNING = "running";
    static final String K_GEN = "generation";
    static final String K_TONE = "tone"; // v3.3 timer tone index
    /** Settings.Global key the LSPosed hook reads for the
     *  lockscreen "Timer MM:SS" second line (0 = no timer). */
    static final String K_GLOBAL_TIMER_END = "alarmcountdown_timer_end";

    private static final String ACTION_FINISH =
            "com.liibaan.alarmcountdown.TIMER_FINISH";
    private static final String EXTRA_GEN = "gen";
    private static final String EXTRA_END_AT = "end_at";
    private static final int REQUEST_CODE = 4201;
    private static final int NOTIFICATION_ID = 42;
    // New channel id (v3.2 used "timer"): channel sound/vibration
    // settings are locked in at first creation, so a fresh id is
    // the only way to guarantee no extra channel sound on top of
    // the manual alarm ringtone + vibration below.
    private static final String CHANNEL_ID = "timer_finish";
    private static final String ONGOING_CHANNEL_ID = "timer_ongoing";
    private static final int ONGOING_ID = 44;
    static final String ACTION_CANCEL =
            "com.liibaan.alarmcountdown.TIMER_CANCEL";
    // How long the receiver keeps the process alive so the alarm
    // ringtone is not cut off when onReceive() returns.
    private static final long RING_HOLD_MS = 10000L;

    // ---------------------------------------------------------- state

    static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static void saveState(Context ctx, long totalMs, long remainingMs,
                          long endAtMs, boolean running, long gen) {
        try {
            prefs(ctx).edit()
                    .putLong(K_TOTAL, totalMs)
                    .putLong(K_REMAINING, remainingMs)
                    .putLong(K_END_AT, endAtMs)
                    .putBoolean(K_RUNNING, running)
                    .putLong(K_GEN, gen)
                    .commit();
        } catch (Throwable t) { /* state is best-effort */ }
    }

    /**
     * Atomically (main-thread serialised) claim the finish for one
     * specific timer run. Returns true only for the first caller;
     * every later/stale caller gets false and must stay silent.
     */
    static boolean claimFinish(Context ctx, long gen, long endAtMs) {
        try {
            SharedPreferences sp = prefs(ctx);
            if (!sp.getBoolean(K_RUNNING, false)) return false;
            if (sp.getLong(K_GEN, -1L) != gen) return false;
            if (sp.getLong(K_END_AT, -1L) != endAtMs) return false;
            return sp.edit()
                    .putBoolean(K_RUNNING, false)
                    .putLong(K_REMAINING, 0L)
                    .commit();
        } catch (Throwable t) {
            return false;
        }
    }

    // ------------------------------------------------------- schedule

    private static PendingIntent finishIntent(Context ctx, long gen,
                                              long endAtMs) {
        Intent i = new Intent(ctx, TimerReceiver.class);
        i.setAction(ACTION_FINISH);
        i.putExtra(EXTRA_GEN, gen);
        i.putExtra(EXTRA_END_AT, endAtMs);
        return PendingIntent.getBroadcast(ctx, REQUEST_CODE, i,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
    }

    /**
     * Schedule the exact wakeup. Returns true if an exact alarm was
     * set, false if it fell back to inexact (exact-alarm access
     * denied) or failed outright.
     */
    static boolean schedule(Context ctx, long gen, long endAtMs) {
        try {
            AlarmManager am = (AlarmManager)
                    ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return false;
            PendingIntent pi = finishIntent(ctx, gen, endAtMs);
            boolean exact = Build.VERSION.SDK_INT < 31
                    || am.canScheduleExactAlarms();
            if (exact) {
                try {
                    am.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP, endAtMs, pi);
                    return true;
                } catch (SecurityException se) {
                    // USE_EXACT_ALARM not honoured on this build;
                    // fall through to the inexact fallback.
                }
            }
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAtMs, pi);
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    static void cancel(Context ctx) {
        try {
            AlarmManager am = (AlarmManager)
                    ctx.getSystemService(Context.ALARM_SERVICE);
            if (am != null) {
                // Extras are ignored for PendingIntent identity;
                // same component/action/request code cancels it.
                am.cancel(finishIntent(ctx, -1L, -1L));
            }
        } catch (Throwable t) { /* nothing scheduled */ }
        cancelOngoing(ctx);
        writeGlobalTimerEnd(ctx, 0L);
    }

    // ---------------------------------------------------------- fire

    @Override public void onReceive(Context ctx, Intent intent) {
        if (intent != null && ACTION_CANCEL.equals(intent.getAction())) {
            // Ongoing-notification Cancel button.
            try {
                prefs(ctx).edit().putBoolean(K_RUNNING, false)
                        .putLong(K_REMAINING, 0L).commit();
            } catch (Throwable t) { }
            cancel(ctx);
            return;
        }
        long gen = intent == null ? -1L
                : intent.getLongExtra(EXTRA_GEN, -1L);
        long endAt = intent == null ? -1L
                : intent.getLongExtra(EXTRA_END_AT, -1L);
        if (!claimFinish(ctx, gen, endAt)) return; // stale / handler won
        final Ringtone ringtone = fireFinish(ctx);
        if (ringtone == null) return;
        // Keep the (possibly freshly restarted) process alive while
        // the ringtone plays; otherwise Android may kill it as soon
        // as onReceive() returns and cut the sound off.
        final PendingResult pending = goAsync();
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    Thread.sleep(RING_HOLD_MS);
                } catch (Throwable t) { /* stop below anyway */ }
                try { ringtone.stop(); } catch (Throwable t) { }
                try { pending.finish(); } catch (Throwable t) { }
            }
        }).start();
    }

    /**
     * v3.3: ring via RingingActivity (looping chosen tone +
     * vibration + full-screen lock-screen UI), shared by receiver
     * and MainActivity. Caller must have won claimFinish() first.
     * Returns null (activity owns playback now).
     */
    static Ringtone fireFinish(Context ctx) {
        cancelOngoing(ctx);
        writeGlobalTimerEnd(ctx, 0L);
        int tone = 0;
        try { tone = prefs(ctx).getInt(K_TONE, 0); } catch (Throwable t) { }
        RingingActivity.ring(ctx, "timer", -1L, tone, "Timer", true, 0);
        return null;
    }

    // ------------------------------------- v3.3 ongoing countdown

    /** Ongoing notification: status-bar icon + live countdown
     *  chronometer, visible on the lock screen, with Cancel. */
    static void showOngoing(Context ctx, long endAtMs) {
        try {
            NotificationManager nm = (NotificationManager)
                    ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            NotificationChannel ch = new NotificationChannel(
                    ONGOING_CHANNEL_ID, "Timer countdown",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Running timer countdown");
            ch.setSound(null, null);
            ch.enableVibration(false);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
            Intent open = new Intent(ctx, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent openPi = PendingIntent.getActivity(ctx, 4401,
                    open, PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE);
            Intent cancel = new Intent(ctx, TimerReceiver.class);
            cancel.setAction(ACTION_CANCEL);
            PendingIntent cancelPi = PendingIntent.getBroadcast(ctx, 4402,
                    cancel, PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(ctx, ONGOING_CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle("Timer")
                    .setWhen(endAtMs)
                    .setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .setShowWhen(true)
                    .setOngoing(true)
                    .setCategory(Notification.CATEGORY_STOPWATCH)
                    .setVisibility(Notification.VISIBILITY_PUBLIC)
                    .setContentIntent(openPi)
                    .addAction(new Notification.Action.Builder(
                            null, "Cancel", cancelPi).build())
                    .build();
            nm.notify(ONGOING_ID, n);
        } catch (Throwable t) { /* countdown notification optional */ }
        writeGlobalTimerEnd(ctx, endAtMs);
    }

    static void cancelOngoing(Context ctx) {
        try {
            NotificationManager nm = (NotificationManager)
                    ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(ONGOING_ID);
        } catch (Throwable t) { }
    }

    /** Publish timer end for the hook's lockscreen second line.
     *  Direct Settings.Global write needs WRITE_SECURE_SETTINGS;
     *  fall back to the existing KernelSU su grant. No su (e.g.
     *  Samsung widget-only use) = notification still shows. */
    static void writeGlobalTimerEnd(final Context ctx, final long endAtMs) {
        try {
            if (android.provider.Settings.Global.putLong(
                    ctx.getContentResolver(), K_GLOBAL_TIMER_END, endAtMs)) {
                return;
            }
        } catch (Throwable t) { /* su fallback below */ }
        // Optional lockscreen second line only. No su binary =
        // normal phone: skip entirely, notification still shows.
        try {
            if (!new java.io.File("/system/bin/su").exists()
                    && !new java.io.File("/system/xbin/su").exists()
                    && !new java.io.File("/data/adb/ksu/bin/su").exists()
                    && !new java.io.File("/data/adb/magisk/su").exists()) {
                return;
            }
        } catch (Throwable t) { return; }
        new Thread(new Runnable() {
            @Override public void run() {
                Process p = null;
                try {
                    p = Runtime.getRuntime().exec(new String[]{
                            "su", "-c", "settings put global "
                            + K_GLOBAL_TIMER_END + " " + endAtMs});
                    if (!p.waitFor(3, java.util.concurrent.TimeUnit.SECONDS)) {
                        p.destroy(); // never hang on a root prompt
                    }
                } catch (Throwable t) { /* no su: notification only */ }
            }
        }).start();
    }
}
