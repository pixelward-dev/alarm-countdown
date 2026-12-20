package com.liibaan.alarmcountdown;

import android.content.Context;
import android.provider.Settings;

/**
 * v2.3 shared settings. Defaults exactly match the v2.2 working
 * look/position/PIN-hide, so unreadable settings = no regression.
 *
 * Transport app -> SystemUI: the bundled libxposed API 101 jar has
 * XposedModule.getRemotePreferences() for the hooked process but no
 * writer-side service API for the module app, so settings go through
 * Settings.Global instead: the app writes with its existing KernelSU
 * su grant (`settings put global ...`), SystemUI reads them live
 * (throttled) in updateAll + the 100ms lockscreen query loop.
 * Changes therefore apply live on the lock screen / next lock,
 * no Restart SystemUI needed.
 */
final class AlarmSettings {

    // Settings.Global keys (ints only, tenths where fractional).
    static final String K_POS = "alarmcountdown_pos_tenths";   // 652 = 65.2%
    static final String K_SIZE = "alarmcountdown_size_tenths"; // 160 = 16.0sp
    static final String K_STYLE = "alarmcountdown_style";      // preset index
    static final String K_HIDE_PIN = "alarmcountdown_hide_pin";
    static final String K_SHOW_TIME = "alarmcountdown_show_time";
    static final String K_ENABLED = "alarmcountdown_enabled"; // v2.5 master
    static final String K_SUNRISE = "alarmcountdown_sunrise"; // v3.2 bedtime
    // v2.8 diagnostic state written by the SystemUI hook, read by the
    // app without logcat (Samsung logcat wrapper rejects -d syntax).
    static final String K_DIAG_STATE = "alarmcountdown_diag_state";
    static final String K_DIAG_TARGET = "alarmcountdown_diag_target";
    static final String K_DIAG_SHOW = "alarmcountdown_diag_show";
    static final String K_DIAG_SCENE = "alarmcountdown_diag_scene";
    static final String K_DIAG_CANDIDATES = "alarmcountdown_diag_candidates";
    // v2.9 diag channel 2: explicit broadcast SystemUI -> app.
    // Needs no Settings.Global write permission, so it separates
    // "hook never loaded" from "hook loaded but Global write /
    // injection failed" (S24: Global diag stayed null).
    static final String ACTION_DIAG = "com.liibaan.alarmcountdown.DIAG";
    static final String EXTRA_DIAG_STATE = "diag_state";
    static final String EXTRA_DIAG_REASON = "diag_reason";
    static final String EXTRA_DIAG_GLOBAL = "diag_global_result";

    static final int DEF_POS = 652;
    static final int DEF_SIZE = 160;
    static final int DEF_STYLE = 0;
    static final boolean DEF_HIDE_PIN = true;
    static final boolean DEF_SHOW_TIME = false;
    static final boolean DEF_ENABLED = true;
    static final boolean DEF_SUNRISE = false;

    static final int MIN_POS = 300, MAX_POS = 850;   // 30.0% .. 85.0%
    static final int MIN_SIZE = 120, MAX_SIZE = 280; // 12.0sp .. 28.0sp

    static final String[] STYLE_NAMES = {
            "White", "Green/Yellow", "Soft blue", "Warm orange"
    };
    /** Softer prefix color per preset (v2.2 white = 0xD9FFFFFF). */
    static final int[] STYLE_PREFIX = {
            0xD9FFFFFF, 0xE6A8E063, 0xE6A8C8EC, 0xE6FFC08A
    };
    /** Bold duration color per preset (v2.2 white = Color.WHITE). */
    static final int[] STYLE_DURATION = {
            0xFFFFFFFF, 0xFFFFE14D, 0xFFD6E9FF, 0xFFFF9E45
    };

    int posTenths = DEF_POS;
    int sizeTenths = DEF_SIZE;
    int style = DEF_STYLE;
    boolean hidePin = DEF_HIDE_PIN;
    boolean showTime = DEF_SHOW_TIME;
    boolean enabled = DEF_ENABLED;
    boolean sunrise = DEF_SUNRISE;

    static int clamp(int v, int lo, int hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    void clampAll() {
        posTenths = clamp(posTenths, MIN_POS, MAX_POS);
        sizeTenths = clamp(sizeTenths, MIN_SIZE, MAX_SIZE);
        style = clamp(style, 0, STYLE_NAMES.length - 1);
    }

    boolean sameAs(AlarmSettings o) {
        return o != null && posTenths == o.posTenths
                && sizeTenths == o.sizeTenths && style == o.style
                && hidePin == o.hidePin && showTime == o.showTime
                && enabled == o.enabled && sunrise == o.sunrise;
    }

    AlarmSettings copy() {
        AlarmSettings s = new AlarmSettings();
        s.posTenths = posTenths;
        s.sizeTenths = sizeTenths;
        s.style = style;
        s.hidePin = hidePin;
        s.showTime = showTime;
        s.enabled = enabled;
        s.sunrise = sunrise;
        return s;
    }

    String describe() {
        return "pos=" + (posTenths / 10.0) + "% size=" + (sizeTenths / 10.0)
                + "sp style=" + STYLE_NAMES[clamp(style, 0, STYLE_NAMES.length - 1)]
                + " hidePin=" + hidePin + " showTime=" + showTime
                + " enabled=" + enabled + " sunrise=" + sunrise;
    }

    /** Read from Settings.Global; any failure keeps current/defaults. */
    static AlarmSettings readGlobal(Context ctx, AlarmSettings base) {
        AlarmSettings s = base == null ? new AlarmSettings() : base.copy();
        if (ctx == null) return s;
        try {
            android.content.ContentResolver cr = ctx.getContentResolver();
            s.posTenths = Settings.Global.getInt(cr, K_POS, s.posTenths);
            s.sizeTenths = Settings.Global.getInt(cr, K_SIZE, s.sizeTenths);
            s.style = Settings.Global.getInt(cr, K_STYLE, s.style);
            s.hidePin = Settings.Global.getInt(cr, K_HIDE_PIN,
                    s.hidePin ? 1 : 0) != 0;
            s.showTime = Settings.Global.getInt(cr, K_SHOW_TIME,
                    s.showTime ? 1 : 0) != 0;
            s.enabled = Settings.Global.getInt(cr, K_ENABLED,
                    s.enabled ? 1 : 0) != 0;
            s.sunrise = Settings.Global.getInt(cr, K_SUNRISE,
                    s.sunrise ? 1 : 0) != 0;
        } catch (Throwable t) {
            // Unreadable: keep base/defaults (v2.2 behavior).
        }
        s.clampAll();
        return s;
    }

    /** su command writing all keys in one go (app side). */
    String suWriteCommand() {
        return "settings put global " + K_POS + " " + posTenths
                + "; settings put global " + K_SIZE + " " + sizeTenths
                + "; settings put global " + K_STYLE + " " + style
                + "; settings put global " + K_HIDE_PIN + " " + (hidePin ? 1 : 0)
                + "; settings put global " + K_SHOW_TIME + " " + (showTime ? 1 : 0)
                + "; settings put global " + K_ENABLED + " " + (enabled ? 1 : 0)
                + "; settings put global " + K_SUNRISE + " " + (sunrise ? 1 : 0);
    }
}
