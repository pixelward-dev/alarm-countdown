package com.liibaan.alarmcountdown;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import java.util.List;

/**
 * v3.3 own-alarm fire target (setAlarmClock PendingIntent).
 * Rings, then reschedules: repeat alarms roll to their next day,
 * one-shot alarms switch themselves off. Snooze is set from the
 * ringing screen and overrides the next trigger.
 */
public class AlarmReceiver extends BroadcastReceiver {

    @Override public void onReceive(Context ctx, Intent intent) {
        long id = intent == null ? -1L
                : intent.getLongExtra("alarm_id", -1L);
        List<AlarmStore.Alarm> list = AlarmStore.load(ctx);
        AlarmStore.Alarm fired = null;
        for (AlarmStore.Alarm a : list) {
            if (a.id == id) { fired = a; break; }
        }
        if (fired == null) return;
        // Consume any snooze override that just fired.
        fired.snoozeUntil = 0L;
        if (fired.daysMask == 0) fired.enabled = false;
        AlarmStore.save(ctx, list);
        AlarmStore.scheduleAll(ctx);
        RingingActivity.ring(ctx, "alarm", fired.id, fired.tone,
                fired.label, fired.vibrate, fired.snoozeMin);
    }
}
