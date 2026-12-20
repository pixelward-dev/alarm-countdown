package com.liibaan.alarmcountdown;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;

/**
 * v3.3: ten original synthesized alarm tones (Apple-style feel,
 * no Apple audio or assets). Generated offline, bundled res/raw.
 */
final class Tones {
    static final String[] NAMES = {
            "Radar Pulse", "Apex Rise", "Beacon", "Chimes", "Circuit",
            "Constellation", "Cosmic", "Crystals", "Hillside", "Night Owl"
    };
    static final String[] RES = {
            "tone_radar_pulse", "tone_apex_rise", "tone_beacon",
            "tone_chimes", "tone_circuit", "tone_constellation",
            "tone_cosmic", "tone_crystals", "tone_hillside",
            "tone_night_owl"
    };

    static int clampIdx(int i) {
        return i < 0 ? 0 : (i >= NAMES.length ? NAMES.length - 1 : i);
    }

    static Uri uri(Context ctx, int idx) {
        int id = ctx.getResources().getIdentifier(
                RES[clampIdx(idx)], "raw", ctx.getPackageName());
        if (id == 0) return null;
        return Uri.parse("android.resource://" + ctx.getPackageName()
                + "/" + id);
    }

    /** Looping alarm-volume player; caller owns stop/release. */
    static MediaPlayer playLoop(Context ctx, int idx) {
        try {
            Uri u = uri(ctx, idx);
            if (u == null) return null;
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            mp.setDataSource(ctx, u);
            mp.setLooping(true);
            mp.prepare();
            mp.start();
            return mp;
        } catch (Throwable t) {
            return null;
        }
    }

    static void stop(MediaPlayer mp) {
        if (mp == null) return;
        try { mp.stop(); } catch (Throwable t) { }
        try { mp.release(); } catch (Throwable t) { }
    }
}
