package com.liibaan.alarmcountdown;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * v3.3 own alarms (no Google Clock dependency for ringing).
 *
 * Scheduling uses AlarmManager.setAlarmClock(): exact, doze-proof,
 * and it becomes the system next-alarm-clock, so the existing
 * lockscreen countdown / widgets automatically count down to our
 * alarm when it is the next one. A Google Clock alarm that is
 * earlier still wins the countdown, exactly as before.
 */
final class AlarmStore {

    static final String PREFS = "own_alarms";
    private static final String K_LIST = "alarms_json";

    static final class Alarm {
        long id;
        int hour = 7, minute = 0;
        String label = "";
        /** Bit 0=Mon .. 6=Sun; 0 = one-shot. */
        int daysMask = 0;
        int tone = 0;
        int snoozeMin = 10;
        boolean vibrate = true;
        boolean enabled = true;
        /** Snooze override trigger, 0 = none. */
        long snoozeUntil = 0L;

        JSONObject toJson() throws Exception {
            JSONObject o = new JSONObject();
            o.put("id", id); o.put("h", hour); o.put("m", minute);
            o.put("label", label); o.put("days", daysMask);
            o.put("tone", tone); o.put("snooze", snoozeMin);
            o.put("vib", vibrate); o.put("on", enabled);
            o.put("snoozeUntil", snoozeUntil);
            return o;
        }

        static Alarm fromJson(JSONObject o) {
            Alarm a = new Alarm();
            a.id = o.optLong("id", System.currentTimeMillis());
            a.hour = o.optInt("h", 7); a.minute = o.optInt("m", 0);
            a.label = o.optString("label", "");
            a.daysMask = o.optInt("days", 0);
            a.tone = Tones.clampIdx(o.optInt("tone", 0));
            a.snoozeMin = o.optInt("snooze", 10);
            a.vibrate = o.optBoolean("vib", true);
            a.enabled = o.optBoolean("on", true);
            a.snoozeUntil = o.optLong("snoozeUntil", 0L);
            return a;
        }

        String daysLabel() {
            if (daysMask == 0) return "Once";
            if (daysMask == 0x7F) return "Every day";
            if (daysMask == 0x1F) return "Mon\u2013Fri";
            if (daysMask == 0x60) return "Weekend";
            String[] d = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 7; i++) {
                if ((daysMask & (1 << i)) != 0) {
                    if (sb.length() > 0) sb.append(' ');
                    sb.append(d[i]);
                }
            }
            return sb.toString();
        }

        String timeLabel() {
            return String.format(java.util.Locale.US, "%02d:%02d", hour, minute);
        }
    }

    static List<Alarm> load(Context ctx) {
        List<Alarm> out = new ArrayList<Alarm>();
        try {
            String s = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getString(K_LIST, "[]");
            JSONArray arr = new JSONArray(s);
            for (int i = 0; i < arr.length(); i++) {
                out.add(Alarm.fromJson(arr.getJSONObject(i)));
            }
        } catch (Throwable t) { /* empty list */ }
        java.util.Collections.sort(out, new java.util.Comparator<Alarm>() {
            @Override public int compare(Alarm a, Alarm b) {
                int c = a.hour - b.hour;
                return c != 0 ? c : a.minute - b.minute;
            }
        });
        return out;
    }

    static void save(Context ctx, List<Alarm> list) {
        try {
            JSONArray arr = new JSONArray();
            for (Alarm a : list) arr.put(a.toJson());
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(K_LIST, arr.toString()).commit();
        } catch (Throwable t) { /* best effort */ }
    }

    static Alarm find(Context ctx, long id) {
        for (Alarm a : load(ctx)) if (a.id == id) return a;
        return null;
    }

    /** Next trigger strictly after {@code afterMs}, or -1. */
    static long nextTrigger(Alarm a, long afterMs) {
        if (a.snoozeUntil > afterMs) return a.snoozeUntil;
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(afterMs);
        for (int add = 0; add < 8; add++) {
            Calendar c = (Calendar) cal.clone();
            c.add(Calendar.DAY_OF_YEAR, add);
            c.set(Calendar.HOUR_OF_DAY, a.hour);
            c.set(Calendar.MINUTE, a.minute);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            if (c.getTimeInMillis() <= afterMs) continue;
            if (a.daysMask == 0) return c.getTimeInMillis();
            int dow = c.get(Calendar.DAY_OF_WEEK); // 1=Sun..7=Sat
            int bit = (dow == Calendar.SUNDAY) ? 6 : dow - 2; // Mon=0
            if ((a.daysMask & (1 << bit)) != 0) return c.getTimeInMillis();
        }
        return -1L;
    }

    private static PendingIntent fireIntent(Context ctx, Alarm a,
                                            boolean snoozeFire) {
        Intent i = new Intent(ctx, AlarmReceiver.class);
        i.setAction("com.liibaan.alarmcountdown.ALARM_FIRE");
        i.putExtra("alarm_id", a.id);
        i.putExtra("snooze_fire", snoozeFire);
        int rc = 7000 + (int) (a.id & 0x3FFF);
        return PendingIntent.getBroadcast(ctx, rc, i,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
    }

    /** (Re)schedule every enabled alarm; cancel disabled ones. */
    static void scheduleAll(Context ctx) {
        try {
            AlarmManager am = (AlarmManager)
                    ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent show = new Intent(ctx, MainActivity.class);
            show.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent showPi = PendingIntent.getActivity(ctx, 7001,
                    show, PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE);
            long now = System.currentTimeMillis();
            for (Alarm a : load(ctx)) {
                PendingIntent pi = fireIntent(ctx, a, false);
                am.cancel(pi);
                if (!a.enabled) continue;
                long trig = nextTrigger(a, now);
                if (trig <= 0) continue;
                boolean snooze = a.snoozeUntil > now && trig == a.snoozeUntil;
                pi = fireIntent(ctx, a, snooze);
                try {
                    am.setAlarmClock(
                            new AlarmManager.AlarmClockInfo(trig, showPi), pi);
                } catch (Throwable t) {
                    // Exact-alarm access denied: inexact fallback so
                    // it still rings, possibly a few minutes late.
                    try {
                        am.setAndAllowWhileIdle(
                                AlarmManager.RTC_WAKEUP, trig, pi);
                    } catch (Throwable t2) { /* give up silently */ }
                }
            }
        } catch (Throwable t) { /* fail-silent */ }
    }

    static boolean canExact(Context ctx) {
        try {
            AlarmManager am = (AlarmManager)
                    ctx.getSystemService(Context.ALARM_SERVICE);
            return am != null && am.canScheduleExactAlarms();
        } catch (Throwable t) {
            return false;
        }
    }
}
