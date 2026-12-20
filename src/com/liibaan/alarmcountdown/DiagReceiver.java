package com.liibaan.alarmcountdown;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/**
 * v2.9 diag channel 2. The SystemUI hook sends an explicit
 * broadcast here on load / inject / show-change (throttled in the
 * hook). This exists because on the S24 Ultra the Settings.Global
 * diag keys stayed null (module enabled + SystemUI scope ticked +
 * Restart SystemUI, still nothing): either SystemUI cannot write
 * Settings.Global there (SELinux), injection never ran, or the
 * module crashed on load. A broadcast needs no settings write
 * permission, so if this receiver records anything, the hook is
 * alive in SystemUI and the failure is downstream of load.
 * Exported because SystemUI is a different uid; worst case a
 * spoofed broadcast pollutes the diagnostic text only.
 */
public class DiagReceiver extends BroadcastReceiver {

    static final String PREFS = "diag_broadcast";
    static final String K_LAST = "last";
    static final String K_HISTORY = "history";
    static final String K_COUNT = "count";
    static final String K_LAST_MS = "last_ms";

    @Override
    public void onReceive(Context ctx, Intent intent) {
        try {
            if (intent == null
                    || !AlarmSettings.ACTION_DIAG.equals(intent.getAction())) {
                return;
            }
            String state = intent.getStringExtra(AlarmSettings.EXTRA_DIAG_STATE);
            String reason = intent.getStringExtra(AlarmSettings.EXTRA_DIAG_REASON);
            String global = intent.getStringExtra(AlarmSettings.EXTRA_DIAG_GLOBAL);
            if (state == null) state = "(no state extra)";
            if (state.length() > 4000) state = state.substring(0, 4000);
            long now = System.currentTimeMillis();
            String line = now + " reason=" + reason
                    + " settingsGlobal=" + global + " " + state;
            SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            int count = p.getInt(K_COUNT, 0) + 1;
            String history = p.getString(K_HISTORY, "");
            history = history == null || history.length() == 0
                    ? line : history + "\n" + line;
            // Keep the last ~12 entries / 16k chars.
            String[] lines = history.split("\n");
            if (lines.length > 12) {
                StringBuilder sb = new StringBuilder();
                for (int i = lines.length - 12; i < lines.length; i++) {
                    if (sb.length() > 0) sb.append('\n');
                    sb.append(lines[i]);
                }
                history = sb.toString();
            }
            if (history.length() > 16000) {
                history = history.substring(history.length() - 16000);
            }
            p.edit().putString(K_LAST, line)
                    .putString(K_HISTORY, history)
                    .putInt(K_COUNT, count)
                    .putLong(K_LAST_MS, now)
                    .apply();
        } catch (Throwable t) {
            // Diagnostic only; never crash for it.
        }
    }
}
