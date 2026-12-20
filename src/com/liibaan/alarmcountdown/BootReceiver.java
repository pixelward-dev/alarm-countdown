package com.liibaan.alarmcountdown;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/**
 * v3.3: alarms do not survive reboot / clock changes in
 * AlarmManager, so reschedule everything on boot, time-set and
 * timezone change. A still-running timer is re-armed too (or
 * fired immediately if its end passed while powered off).
 */
public class BootReceiver extends BroadcastReceiver {

    @Override public void onReceive(Context ctx, Intent intent) {
        AlarmStore.scheduleAll(ctx);
        try {
            SharedPreferences sp = TimerReceiver.prefs(ctx);
            if (sp.getBoolean(TimerReceiver.K_RUNNING, false)) {
                long end = sp.getLong(TimerReceiver.K_END_AT, 0L);
                long gen = sp.getLong(TimerReceiver.K_GEN, 0L);
                if (end > System.currentTimeMillis()) {
                    TimerReceiver.schedule(ctx, gen, end);
                    TimerReceiver.showOngoing(ctx, end);
                } else if (TimerReceiver.claimFinish(ctx, gen, end)) {
                    TimerReceiver.fireFinish(ctx);
                }
            }
        } catch (Throwable t) { /* alarms already rescheduled */ }
    }
}
