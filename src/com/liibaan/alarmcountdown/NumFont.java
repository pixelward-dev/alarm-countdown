package com.liibaan.alarmcountdown;

import android.content.Context;
import android.graphics.Typeface;
import android.widget.TextView;

/**
 * v3.3.4 rounded numeral face: Nunito (weight 560 instance),
 * SIL Open Font License 1.1 -- see assets/Nunito-OFL.txt.
 * Nunito digits are tabular by design (equal advance width),
 * so timers/stopwatch do not jitter as digits change.
 * Loaded from res/font so no R class is needed in this build.
 */
final class NumFont {
    private static Typeface cached;
    private static boolean tried;

    private NumFont() { }

    static Typeface get(Context ctx) {
        if (!tried) {
            tried = true;
            try {
                int id = ctx.getResources().getIdentifier(
                        "nunito_rounded", "font", ctx.getPackageName());
                if (id != 0) cached = ctx.getResources().getFont(id);
            } catch (Throwable t) {
                cached = null;
            }
            if (cached == null) {
                cached = Typeface.create("sans-serif-medium",
                        Typeface.NORMAL);
            }
        }
        return cached;
    }

    static void apply(TextView tv) {
        try {
            tv.setTypeface(get(tv.getContext()));
            tv.setFontFeatureSettings("tnum");
        } catch (Throwable t) { /* keep default face */ }
    }
}
