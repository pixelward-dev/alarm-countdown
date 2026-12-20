package com.liibaan.alarmcountdown;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * v2.9 Samsung lockscreen widget path (user asked: "Can we use
 * samsung own widgets so we choose it from there").
 *
 * Standard AppWidgetProvider, widgetCategory home_screen|keyguard
 * (res/xml/widget_info.xml) plus Samsung's documented
 * com.samsung.android.appwidget.provider meta-data
 * (res/xml/samsung_widget_info.xml, display="sub_screen" is the
 * only value Samsung documents, for Flip Flex Window; on a slab
 * phone like the S24 Ultra the keyguard category is what the
 * OneUI lockscreen widget picker keys on, if it lists third-party
 * widgets at all -- Samsung's own support page says only apps
 * that support lock screen widgets appear in the picker).
 * Add via long-press lockscreen > Widgets / + Widgets, or
 * Good Lock LockStar. Tap opens the app.
 *
 * v2.9 widget is the preferred Samsung path: zero root, zero
 * LSPosed. Updates: inexact AlarmManager repeat every ~15 min
 * (scheduled on widget enable/update, cancelled on disable --
 * inexact + elapsed-realtime, no wakeup storm, no exact-alarm
 * permission), next-alarm change broadcast, widget
 * updatePeriodMillis (30 min floor) as backstop, and explicit
 * refresh from MainActivity. SCREEN_ON/TIME_TICK cannot be
 * received by manifest receivers, so no screen-on hook; the
 * 15-min inexact tick is the battery-friendly substitute and
 * the alarm time shown is always exact.
 */
public class CountdownWidget extends AppWidgetProvider {

    static final String ACTION_REFRESH =
            "com.liibaan.alarmcountdown.WIDGET_REFRESH";

    private static final long REFRESH_MS = 15L * 60L * 1000L;

    @Override
    public void onEnabled(Context ctx) {
        scheduleRefresh(ctx);
    }

    @Override
    public void onDisabled(Context ctx) {
        cancelRefresh(ctx);
    }

    @Override
    public void onUpdate(Context ctx, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) updateOne(ctx, mgr, id);
        scheduleRefresh(ctx);
    }

    private static PendingIntent refreshIntent(Context ctx) {
        Intent i = new Intent(ctx, CountdownWidget.class);
        i.setAction(ACTION_REFRESH);
        return PendingIntent.getBroadcast(ctx, 0, i,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
    }

    /** ~15-min inexact refresh; ELAPSED_REALTIME (no wakeup). */
    private static void scheduleRefresh(Context ctx) {
        try {
            AlarmManager am = (AlarmManager)
                    ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME,
                    SystemClock.elapsedRealtime() + REFRESH_MS,
                    REFRESH_MS, refreshIntent(ctx));
        } catch (Throwable t) { /* updatePeriodMillis backstop */ }
    }

    private static void cancelRefresh(Context ctx) {
        try {
            AlarmManager am = (AlarmManager)
                    ctx.getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.cancel(refreshIntent(ctx));
        } catch (Throwable t) { /* nothing scheduled */ }
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        super.onReceive(ctx, intent);
        try {
            String a = intent == null ? null : intent.getAction();
            if (AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED.equals(a)
                    || ACTION_REFRESH.equals(a)
                    || Intent.ACTION_TIME_CHANGED.equals(a)
                    || Intent.ACTION_TIMEZONE_CHANGED.equals(a)) {
                refreshAll(ctx);
            }
        } catch (Throwable t) { /* widget must never crash the host */ }
    }

    static void refreshAll(Context ctx) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
            Class<?>[] providers = {CountdownWidget.class,
                    CountdownWidgetLock2x1.class,
                    CountdownWidgetLock1x1.class,
                    CountdownWidgetText.class,
                    CountdownWidgetPill.class,
                    CountdownWidgetClock.class};
            for (Class<?> c : providers) {
                int[] ids = mgr.getAppWidgetIds(
                        new ComponentName(ctx, c));
                for (int id : ids) updateOne(ctx, mgr, id);
            }
        } catch (Throwable t) { /* no widget placed yet */ }
    }

    private static void updateOne(Context ctx, AppWidgetManager mgr, int id) {
        try {
            String pkg = ctx.getPackageName();
            // v3.0: layout by provider -- Samsung lock slots are
            // 2x1 / 1x1 only; home widget keeps the full layout.
            String provider = "";
            try {
                provider = mgr.getAppWidgetInfo(id).provider
                        .getClassName();
            } catch (Throwable t) { /* default layout */ }
            String layoutName = provider.endsWith("Lock2x1")
                    ? "widget_lock_2x1"
                    : provider.endsWith("Lock1x1")
                    ? "widget_lock_1x1"
                    : provider.endsWith("WidgetText")
                    ? "widget_text"
                    : provider.endsWith("WidgetPill")
                    ? "widget_pill"
                    : provider.endsWith("WidgetClock")
                    ? "widget_clock" : "widget_countdown";
            boolean compact = !"widget_countdown".equals(layoutName);
            int layoutId = ctx.getResources().getIdentifier(
                    layoutName, "layout", pkg);
            if (layoutId == 0) return;
            RemoteViews rv = new RemoteViews(pkg, layoutId);

            String main = "No alarm";
            String sub = compact ? "Alarm --:--"
                    : "Set an alarm to see the countdown";
            try {
                AlarmManager am = (AlarmManager)
                        ctx.getSystemService(Context.ALARM_SERVICE);
                AlarmManager.AlarmClockInfo info =
                        am == null ? null : am.getNextAlarmClock();
                if (info != null) {
                    long trigger = info.getTriggerTime();
                    long diffMin = Math.max(0L,
                            (trigger - System.currentTimeMillis()) / 60000L);
                    long h = diffMin / 60L;
                    long m = diffMin % 60L;
                    String dur = h > 0 ? h + "h " + m + "m" : m + "m";
                    String when = new SimpleDateFormat("EEE HH:mm",
                            Locale.getDefault()).format(new Date(trigger));
                    String hhmm = new SimpleDateFormat("HH:mm",
                            Locale.getDefault()).format(new Date(trigger));
                    if ("widget_text".equals(layoutName)) {
                        main = "Alarm in " + dur;
                        sub = "";
                    } else if (layoutName.endsWith("2x1")
                            || "widget_pill".equals(layoutName)
                            || "widget_clock".equals(layoutName)) {
                        main = dur;
                        sub = "Alarm " + hhmm;
                    } else if (compact) {
                        main = dur;
                        sub = hhmm;
                    } else {
                        main = "Alarm in " + dur;
                        sub = "Next alarm " + when;
                    }
                }
            } catch (Throwable t) {
                sub = "Alarm read failed";
            }

            int mainId = ctx.getResources().getIdentifier(
                    "widget_main", "id", pkg);
            int subId = ctx.getResources().getIdentifier(
                    "widget_sub", "id", pkg);
            int rootId = ctx.getResources().getIdentifier(
                    "widget_root", "id", pkg);
            if (mainId != 0) rv.setTextViewText(mainId, main);
            if (subId != 0) rv.setTextViewText(subId, sub);

            Intent open = new Intent(ctx, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(ctx, id, open,
                    PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE);
            if (rootId != 0) rv.setOnClickPendingIntent(rootId, pi);

            mgr.updateAppWidget(id, rv);
        } catch (Throwable t) { /* fail-silent */ }
    }
}

