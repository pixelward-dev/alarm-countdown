package com.liibaan.alarmcountdown;

import android.app.Activity;
import android.app.AlarmManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Looper;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.graphics.Insets;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * v2.8 settings UI: compact WardhereAdBlock-style Material 3,
 * with proper system-bar / display-cutout window insets so the
 * hero title and icon sit fully below the camera hole and status
 * icons (targetSdk 35 forces edge-to-edge; v2.6 only had 12dp top
 * padding, so the status bar overlapped the hero).
 * v2.5 hero took the whole screen on device, so paddings, type
 * and card heights are tightened (hero + Style on one screen)
 * while keeping the dark-green identity, pill chips, switch rows,
 * 2x2 selectable option cards and segmented pill control.
 * Hand-rolled, no Material library in this build.
 * All v2.3/v2.4 settings/defaults/live-apply kept, plus a real
 * master Countdown ON/OFF toggle (Settings.Global, default on).
 */
public class MainActivity extends Activity {

    private TextView heroStatus;
    private TextView heroSub;
    // v3.4.0-test polished score-card hero (local test only).
    private TextView heroBig;
    private TextView heroCapsRight;
    private View heroProgressFill;
    private View heroProgressRest;
    private TextView statNextValue;
    private TextView statOverlayValue;
    private TextView statOverlayIcon;
    private TextView chipAlarm;
    private TextView masterSub;
    private TextView diag;
    private TextView previewView;
    private TextView posLabel;
    private TextView sizeLabel;
    private TextView saveStatus;
    // v3.3.9 graceful degradation: root/module are optional.
    // rootState: 0 unknown/checking, 1 available, 2 unavailable.
    private volatile int rootState = 0;
    private volatile boolean moduleActive = false;
    private TextView statusTitle;
    private TextView statusBody;
    private Button restartBtn;
    private TextView restartNote;
    private SeekBar posSeek;
    private SeekBar sizeSeek;
    private Switch masterSwitch;
    private Switch hidePinSwitch;
    private Switch showTimeSwitch;
    private final LinearLayout[] styleCards =
            new LinearLayout[AlarmSettings.STYLE_NAMES.length];
    private final TextView[] styleChecks =
            new TextView[AlarmSettings.STYLE_NAMES.length];
    private static final int[] SIZE_PRESETS = {140, 160, 190, 220};
    private static final String[] SIZE_PRESET_LABELS =
            {"Small", "Default", "Large", "XL"};
    private final TextView[] sizeSeg =
            new TextView[SIZE_PRESETS.length];
    private AlarmSettings settings = new AlarmSettings();
    private boolean updatingWidgets;
    private final Runnable saveRunnable = new Runnable() {
        @Override public void run() { writeSettingsViaSu(); }
    };
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, 1000L);
        }
    };

    // ------------------------------------------- WardhereAdBlock tokens
    private static final int C_BG = 0xFF040706;          // near-black green
    private static final int C_CARD = 0xFF0E1713;        // dark section card
    private static final int C_CARD_INNER = 0xFF131E18;  // unselected option
    private static final int C_OUTLINE = 0xFF2A3A32;     // thin subtle outline
    private static final int C_GREEN = 0xFF0B3D2A;       // selected / hero deep
    private static final int C_GREEN_MID = 0xFF0C4A30;
    private static final int C_PALE_YELLOW = 0xFFE8DC9E;
    private static final int C_CREAM = 0xFFF3EBCB; // v3.3.4 rounded numerals
    private static final int C_MINT = 0xFF9FD8B4;
    private static final int C_WHITE = 0xFFFFFFFF;
    private static final int C_GREY = 0xFFA7B3AB;
    private static final int C_BADGE = 0xFF2A2E22;       // olive icon badge
    private static final int C_SWITCH_ON = 0xFF1E7A4F;
    private static final int C_SWITCH_OFF = 0xFF2A3530;

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private android.graphics.drawable.GradientDrawable rounded(
            int color, float radiusDp) {
        android.graphics.drawable.GradientDrawable g =
                new android.graphics.drawable.GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private android.graphics.drawable.GradientDrawable roundedStroke(
            int color, float radiusDp, int strokeColor, float strokeDp) {
        android.graphics.drawable.GradientDrawable g = rounded(color, radiusDp);
        g.setStroke(Math.max(1, dp(strokeDp)), strokeColor);
        return g;
    }

    private android.graphics.drawable.GradientDrawable heroGradient() {
        android.graphics.drawable.GradientDrawable g =
                new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable
                                .Orientation.TL_BR,
                        new int[]{0xFF1A4A36, 0xFF0D3325, 0xFF061B12});
        g.setCornerRadius(dp(28));
        g.setStroke(Math.max(1, dp(1)), 0xFF2A5F47);
        return g;
    }

    private android.graphics.drawable.GradientDrawable gradient(
            int[] colors, float radiusDp, int strokeColor) {
        android.graphics.drawable.GradientDrawable g =
                new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable
                                .Orientation.TL_BR, colors);
        g.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0) {
            g.setStroke(Math.max(1, dp(1)), strokeColor);
        }
        return g;
    }

    private android.graphics.drawable.GradientDrawable cardGradient() {
        return gradient(new int[]{0xFF13211A, 0xFF0B1410},
                26, C_OUTLINE);
    }

    /** Small letter-spaced caps label, like the score-card header. */
    private TextView capsText(String s, int color) {
        TextView t = text(s, 11f, color, true);
        t.setLetterSpacing(0.14f);
        t.setSingleLine(true);
        return t;
    }

    /** Round status icon: check / alert in a tinted circle. */
    private TextView statusBadge(String glyph, int bg, int fg, int sizeDp) {
        TextView b = text(glyph, sizeDp * 0.52f, fg, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(rounded(bg, 100));
        b.setLayoutParams(new LinearLayout.LayoutParams(
                dp(sizeDp), dp(sizeDp)));
        return b;
    }

    /** Screenshot-style stat row: label left, big value right. */
    private LinearLayout statRow(String label, TextView value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(cardGradient());
        row.setPadding(dp(18), dp(13), dp(18), dp(13));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        row.setLayoutParams(lp);
        row.addView(text(label, 15f, 0xFFC9D4CC, false),
                new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        value.setGravity(Gravity.RIGHT);
        row.addView(value);
        return row;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(cardGradient());
        c.setPadding(dp(18), dp(16), dp(18), dp(18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        c.setLayoutParams(lp);
        return c;
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create(
                "sans-serif-medium", Typeface.BOLD));
        return t;
    }

    /** Olive rounded-square icon badge with a pale-yellow glyph. */
    private TextView badge(String glyph) {
        TextView b = text(glyph, 17f, C_PALE_YELLOW, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(gradient(new int[]{0xFF2E3B26, 0xFF1C2A1E}, 13, 0xFF3E5238));
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
        return b;
    }

    /** Section card header: icon badge + bold title + grey subtitle. */
    private LinearLayout sectionHeader(String glyph, String title,
                                       String subtitle) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(badge(glyph));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(dp(12), 0, 0, 0);
        texts.addView(text(title, 18f, C_WHITE, true));
        texts.addView(text(subtitle, 12.5f, C_GREY, false));
        row.addView(texts);
        return row;
    }

    private TextView chip(String s) {
        TextView c = text(s, 12f, C_WHITE, true);
        c.setSingleLine(true);
        c.setBackground(roundedStroke(0xFF1A5C40, 100, 0xFF3E7D5F, 1));
        c.setPadding(dp(10), dp(5), dp(10), dp(5));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(6);
        lp.topMargin = dp(4);
        c.setLayoutParams(lp);
        return c;
    }

    private Button pillButton(String label, int bg, int fg, boolean outline) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(14.5f);
        b.setTextColor(fg);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        b.setBackground(outline
                ? roundedStroke(bg, 100, C_OUTLINE, 1)
                : rounded(bg, 100));
        b.setStateListAnimator(null);
        b.setPadding(dp(12), dp(9), dp(12), dp(9));
        b.setMinHeight(dp(44));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        b.setLayoutParams(lp);
        return b;
    }

    private void styleSeek(SeekBar sb) {
        sb.setPadding(dp(4), dp(2), dp(4), dp(2));
        sb.setMinimumHeight(dp(32));
        try {
            sb.setProgressTintList(
                    android.content.res.ColorStateList.valueOf(0xFF3FA46A));
            sb.setThumbTintList(
                    android.content.res.ColorStateList.valueOf(C_PALE_YELLOW));
            sb.setProgressBackgroundTintList(
                    android.content.res.ColorStateList.valueOf(C_OUTLINE));
        } catch (Throwable t) { /* default styling */ }
    }

    private void styleSwitch(Switch sw) {
        try {
            int[][] states = {{android.R.attr.state_checked}, {}};
            sw.setThumbTintList(new android.content.res.ColorStateList(
                    states, new int[]{C_WHITE, 0xFF8A968E}));
            sw.setTrackTintList(new android.content.res.ColorStateList(
                    states, new int[]{C_SWITCH_ON, C_SWITCH_OFF}));
            sw.setShowText(false);
        } catch (Throwable t) { /* default styling */ }
    }

    /**
     * Outlined pill switch row (like the reference "Protection" row):
     * optional glyph, title + subtitle left, large switch right.
     * Returns the row; subtitle view is stashed via tag if needed.
     */
    private LinearLayout switchPill(String glyph, String title,
                                    String subtitle, Switch sw,
                                    boolean big, TextView[] subOut) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(roundedStroke(
                big ? 0xFF073B28 : C_CARD_INNER, 20,
                big ? 0xFF3E7D5F : C_OUTLINE, 1));
        row.setPadding(dp(14), dp(9), dp(14), dp(9));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        row.setLayoutParams(lp);
        if (glyph != null) {
            TextView g = text(glyph, 18f, C_MINT, false);
            g.setPadding(0, 0, dp(12), 0);
            row.addView(g);
        }
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(title, big ? 16f : 15f, C_WHITE, true));
        TextView sub = text(subtitle, 12.5f,
                big ? 0xFFC4D8CC : C_GREY, false);
        sub.setPadding(0, dp(1), dp(10), 0);
        texts.addView(sub);
        if (subOut != null) subOut[0] = sub;
        row.addView(texts, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        styleSwitch(sw);
        if (big) {
            sw.setScaleX(1.15f);
            sw.setScaleY(1.15f);
        }
        row.addView(sw);
        final Switch target = sw;
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                target.setChecked(!target.isChecked());
            }
        });
        return row;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        loadSettings();
        restoreTimerState(); // v3.2.1: survive process death
        try {
            // Edge-to-edge (enforced at targetSdk 35): draw behind the
            // system bars and push content clear of them ourselves via
            // WindowInsets on the ScrollView below.
            getWindow().setDecorFitsSystemWindows(false);
            getWindow().setStatusBarColor(android.graphics.Color.TRANSPARENT);
            getWindow().setNavigationBarColor(android.graphics.Color.TRANSPARENT);
            getWindow().setStatusBarContrastEnforced(false);
            getWindow().setNavigationBarContrastEnforced(false);
        } catch (Throwable t) { /* cosmetic only */ }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(C_BG);
        // Outer padding (incl. system-bar insets) lives on the
        // ScrollView so scrolled content stays clipped below the
        // status bar / camera hole instead of sliding under it.
        root.setPadding(0, 0, 0, 0);

        // ------------------------------------------------ hero card
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(heroGradient());
        hero.setPadding(dp(20), dp(18), dp(20), dp(18));
        hero.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout heroHead = new LinearLayout(this);
        heroHead.setOrientation(LinearLayout.HORIZONTAL);
        heroHead.setGravity(Gravity.CENTER_VERTICAL);
        android.widget.ImageView badgeImg = new android.widget.ImageView(this);
        try {
            int iconId = getResources().getIdentifier(
                    "ic_launcher", "mipmap", getPackageName());
            if (iconId != 0) badgeImg.setImageResource(iconId);
        } catch (Throwable t) { /* badge optional */ }
        badgeImg.setBackground(roundedStroke(0xFF1E5C42, 14, 0xFF3E7D5F, 1));
        badgeImg.setPadding(dp(4), dp(4), dp(4), dp(4));
        heroHead.addView(badgeImg,
                new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(12), 0, 0, 0);
        titles.addView(text("Alarm Countdown", 21f, C_WHITE, true));
        TextView caps = text("LOCK SCREEN \u00b7 NO BATTERY DRAIN \u00b7 YOU CONTROL IT",
                9f, C_MINT, true);
        caps.setLetterSpacing(0.04f);
        caps.setSingleLine(true);
        caps.setPadding(0, dp(2), 0, 0);
        titles.addView(caps);
        heroHead.addView(titles);
        hero.addView(heroHead);

        // v3.4.0-test score-card hero: caps header row, huge
        // rounded duration, gradient progress toward the alarm,
        // summary line, then stat rows (next alarm / overlay).
        LinearLayout capsRow = new LinearLayout(this);
        capsRow.setOrientation(LinearLayout.HORIZONTAL);
        capsRow.setGravity(Gravity.CENTER_VERTICAL);
        capsRow.setPadding(0, dp(18), 0, 0);
        capsRow.addView(capsText("TIME UNTIL ALARM", 0xFFB9C6BC),
                new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        heroCapsRight = capsText("ACTIVE", 0xFF4CC38A);
        heroCapsRight.setGravity(Gravity.RIGHT);
        capsRow.addView(heroCapsRight);
        hero.addView(capsRow);
        heroBig = numericText("--", 64f, C_CREAM);
        heroBig.setGravity(Gravity.CENTER);
        heroBig.setSingleLine(true);
        heroBig.setAutoSizeTextTypeUniformWithConfiguration(38, 64, 2, TypedValue.COMPLEX_UNIT_SP);
        heroBig.setPadding(0, dp(8), 0, dp(6));
        hero.addView(heroBig);
        heroStatus = text("", 13f, C_MINT, true);
        heroStatus.setGravity(Gravity.CENTER);
        hero.addView(heroStatus);
        // Gradient progress: fills as the alarm approaches
        // (fraction of the last 24h already passed).
        LinearLayout progress = new LinearLayout(this);
        progress.setOrientation(LinearLayout.HORIZONTAL);
        progress.setBackground(rounded(0xFF26332C, 100));
        LinearLayout.LayoutParams progLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(10));
        progLp.topMargin = dp(16);
        progress.setLayoutParams(progLp);
        heroProgressFill = new View(this);
        android.graphics.drawable.GradientDrawable fillGrad =
                new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable
                                .Orientation.LEFT_RIGHT,
                        new int[]{0xFFE85D4D, 0xFFE8B84B, 0xFF3FA46A});
        fillGrad.setCornerRadius(dp(100));
        heroProgressFill.setBackground(fillGrad);
        progress.addView(heroProgressFill, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 0.001f));
        heroProgressRest = new View(this);
        progress.addView(heroProgressRest, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.MATCH_PARENT, 0.999f));
        hero.addView(progress);
        heroSub = text("", 13.5f, 0xFFD8E6DC, false);
        heroSub.setMaxLines(2);
        heroSub.setPadding(0, dp(12), 0, 0);
        hero.addView(heroSub);
        statNextValue = numericText("--:--", 26f, C_CREAM);
        hero.addView(statRow("Next alarm", statNextValue));
        // Overlay stat row with status icon (updated with the
        // root/module state in updateStatusCard()).
        LinearLayout overlayRow = new LinearLayout(this);
        overlayRow.setOrientation(LinearLayout.HORIZONTAL);
        overlayRow.setGravity(Gravity.CENTER_VERTICAL);
        overlayRow.setBackground(cardGradient());
        overlayRow.setPadding(dp(18), dp(13), dp(18), dp(13));
        LinearLayout.LayoutParams orLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        orLp.topMargin = dp(10);
        overlayRow.setLayoutParams(orLp);
        statOverlayIcon = statusBadge("\u2713", 0xFF1E7A4F, C_WHITE, 34);
        overlayRow.addView(statOverlayIcon);
        LinearLayout overlayTexts = new LinearLayout(this);
        overlayTexts.setOrientation(LinearLayout.VERTICAL);
        overlayTexts.setPadding(dp(14), 0, 0, 0);
        overlayTexts.addView(text("Lock-screen overlay", 15f,
                0xFFC9D4CC, false));
        statOverlayValue = text("Checking\u2026", 17f, C_WHITE, true);
        overlayTexts.addView(statOverlayValue);
        overlayRow.addView(overlayTexts, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        hero.addView(overlayRow);

        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(0, dp(6), 0, 0);
        String model = Build.MODEL == null ? "Android" : Build.MODEL;
        if (model.length() > 18) model = model.substring(0, 18);
        chips.addView(chip(model));
        chips.addView(chip("SystemUI only"));
        chipAlarm = chip("No alarm");
        chips.addView(chipAlarm);
        hero.addView(chips);

        // Lock-screen preview inside the hero.
        LinearLayout previewBox = new LinearLayout(this);
        previewBox.setOrientation(LinearLayout.VERTICAL);
        previewBox.setBackground(gradient(new int[]{0xFF0A2A1E, 0xFF04150E}, 20, 0xFF245C44));
        previewBox.setPadding(dp(12), dp(9), dp(12), dp(11));
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        pbLp.topMargin = dp(14);
        previewBox.setLayoutParams(pbLp);
        TextView pvLabel = text("LOCK SCREEN PREVIEW", 10f, 0x99FFFFFF, true);
        pvLabel.setLetterSpacing(0.1f);
        pvLabel.setGravity(Gravity.CENTER);
        previewBox.addView(pvLabel);
        previewView = new TextView(this);
        previewView.setGravity(Gravity.CENTER);
        previewView.setTypeface(
                Typeface.create("sans-serif-medium", Typeface.NORMAL));
        previewView.setLetterSpacing(0.02f);
        previewView.setShadowLayer(6f, 0f, 1.5f, 0x66000000);
        previewView.setPadding(0, dp(5), 0, 0);
        previewBox.addView(previewView);
        hero.addView(previewBox);

        // Master switch row (real toggle, default on).
        masterSwitch = new Switch(this);
        TextView[] masterSubOut = new TextView[1];
        hero.addView(switchPill("\u21bb", "Countdown",
                "Active \u2014 tap to turn off",
                masterSwitch, true, masterSubOut));
        masterSub = masterSubOut[0];
        masterSwitch.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(
                            CompoundButton v, boolean checked) {
                        if (updatingWidgets) return;
                        settings.enabled = checked;
                        onSettingsChanged();
                    }
                });
        root.addView(hero);

        // v3.3.9 status card: plain root/module state. Everything
        // except the lock-screen overlay works without root.
        LinearLayout statusCard = card();
        statusCard.addView(sectionHeader("\u2713", "Status",
                "What works on this phone"));
        statusTitle = text("Checking\u2026", 16f, C_WHITE, true);
        statusTitle.setPadding(0, dp(10), 0, 0);
        statusCard.addView(statusTitle);
        statusBody = text("", 13f, C_GREY, false);
        statusBody.setPadding(0, dp(4), 0, 0);
        statusCard.addView(statusBody);
        root.addView(statusCard);

        // ------------------------------------------------ style card
        LinearLayout styleCard = card();
        styleCard.addView(sectionHeader("\u25d0", "Style",
                "Countdown colour on the lock screen"));
        String[] styleGlyphs = {"\u25cf", "\u25cf", "\u25cf", "\u25cf"};
        String[] styleDesc = {
                "Default \u00b7 clean\nMatches date line",
                "Clock match \u00b7 vivid\nGreen + yellow",
                "Calm \u00b7 cool\nSoft blue tones",
                "Warm \u00b7 bold\nOrange glow"
        };
        for (int r = 0; r < 2; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = dp(10);
            row.setLayoutParams(rowLp);
            for (int c = 0; c < 2; c++) {
                final int idx = r * 2 + c;
                LinearLayout opt = new LinearLayout(this);
                opt.setOrientation(LinearLayout.VERTICAL);
                opt.setPadding(dp(12), dp(10), dp(12), dp(12));
                LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (c > 0) olp.leftMargin = dp(10);
                opt.setLayoutParams(olp);
                LinearLayout top = new LinearLayout(this);
                top.setOrientation(LinearLayout.HORIZONTAL);
                top.setGravity(Gravity.CENTER_VERTICAL);
                int glyphColor = AlarmSettings.STYLE_DURATION[idx];
                TextView glyph = text(styleGlyphs[idx], 16f, glyphColor, true);
                top.addView(glyph, new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                TextView check = text("\u2713", 16f, C_PALE_YELLOW, true);
                top.addView(check);
                styleChecks[idx] = check;
                opt.addView(top);
                TextView name = text(AlarmSettings.STYLE_NAMES[idx],
                        15.5f, C_WHITE, true);
                name.setSingleLine(true);
                name.setPadding(0, dp(7), 0, 0);
                opt.addView(name);
                TextView desc = text(styleDesc[idx], 11.5f, C_GREY, false);
                desc.setMaxLines(2);
                desc.setPadding(0, dp(2), 0, 0);
                desc.setLineSpacing(0f, 1.05f);
                opt.addView(desc);
                opt.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        settings.style = idx;
                        onSettingsChanged();
                    }
                });
                styleCards[idx] = opt;
                row.addView(opt);
            }
            styleCard.addView(row);
        }
        root.addView(styleCard);

        // --------------------------------------- size & position card
        LinearLayout sizeCard = card();
        sizeCard.addView(sectionHeader("\u2195", "Size & position",
                "Text size presets, fine sliders below"));

        // Segmented pill control (HaGeZi-level style).
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackground(roundedStroke(C_CARD_INNER, 100, C_OUTLINE, 1));
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        segLp.topMargin = dp(14);
        seg.setLayoutParams(segLp);
        for (int i = 0; i < SIZE_PRESETS.length; i++) {
            final int preset = SIZE_PRESETS[i];
            TextView segBtn = text(SIZE_PRESET_LABELS[i], 13f, C_GREY, false);
            segBtn.setGravity(Gravity.CENTER);
            segBtn.setPadding(dp(4), dp(8), dp(4), dp(8));
            segBtn.setLayoutParams(new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            segBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    settings.sizeTenths = preset;
                    updatingWidgets = true;
                    sizeSeek.setProgress(
                            (preset - AlarmSettings.MIN_SIZE) / 5);
                    updatingWidgets = false;
                    onSettingsChanged();
                }
            });
            sizeSeg[i] = segBtn;
            seg.addView(segBtn);
        }
        sizeCard.addView(seg);
        TextView segNote = text("Default is the sweet spot. "
                + "XL can crowd the fingerprint area.",
                12f, C_GREY, false);
        segNote.setPadding(0, dp(8), 0, 0);
        sizeCard.addView(segNote);

        sizeLabel = text("", 14f, C_CREAM, false);
        NumFont.apply(sizeLabel);
        sizeLabel.setPadding(0, dp(12), 0, 0);
        sizeCard.addView(sizeLabel);
        sizeSeek = new SeekBar(this);
        sizeSeek.setMax((AlarmSettings.MAX_SIZE - AlarmSettings.MIN_SIZE) / 5);
        styleSeek(sizeSeek);
        sizeCard.addView(sizeSeek);
        sizeSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean user) {
                if (updatingWidgets) return;
                settings.sizeTenths = AlarmSettings.MIN_SIZE + p * 5;
                onSettingsChanged();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });

        posLabel = text("", 14f, C_CREAM, false);
        NumFont.apply(posLabel);
        posLabel.setPadding(0, dp(8), 0, 0);
        sizeCard.addView(posLabel);
        posSeek = new SeekBar(this);
        posSeek.setMax(AlarmSettings.MAX_POS - AlarmSettings.MIN_POS);
        styleSeek(posSeek);
        sizeCard.addView(posSeek);
        posSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean user) {
                if (updatingWidgets) return;
                settings.posTenths = AlarmSettings.MIN_POS + p;
                onSettingsChanged();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {}
            @Override public void onStopTrackingTouch(SeekBar sb) {}
        });
        root.addView(sizeCard);

        // ------------------------------------------------ behavior card
        LinearLayout behavior = card();
        behavior.addView(sectionHeader("\u2713", "Behavior",
                "PIN pad and alarm-time display"));
        hidePinSwitch = new Switch(this);
        behavior.addView(switchPill(null, "Hide on PIN pad",
                "Countdown disappears when the PIN pad opens",
                hidePinSwitch, false, null));
        hidePinSwitch.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(
                            CompoundButton v, boolean checked) {
                        if (updatingWidgets) return;
                        settings.hidePin = checked;
                        onSettingsChanged();
                    }
                });
        showTimeSwitch = new Switch(this);
        behavior.addView(switchPill(null, "Show alarm time too",
                "Alarm 08:30 \u00b7 in 7h 2m instead of Alarm in 7h 2m",
                showTimeSwitch, false, null));
        showTimeSwitch.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(
                            CompoundButton v, boolean checked) {
                        if (updatingWidgets) return;
                        settings.showTime = checked;
                        onSettingsChanged();
                    }
                });
        // v3.3.3: Sunrise glow moved here from removed Bedtime page.
        sunriseSwitch = new Switch(this);
        behavior.addView(switchPill("\u2600", "Sunrise glow",
                "Countdown turns warm orange in the last "
                        + "15 minutes before the alarm",
                sunriseSwitch, false, null));
        sunriseSwitch.setOnCheckedChangeListener(
                new CompoundButton.OnCheckedChangeListener() {
                    @Override public void onCheckedChanged(
                            CompoundButton v, boolean checked) {
                        if (updatingWidgets) return;
                        settings.sunrise = checked;
                        onSettingsChanged();
                    }
                });
        saveStatus = text("", 12.5f, C_MINT, false);
        saveStatus.setPadding(0, dp(12), 0, 0);
        behavior.addView(saveStatus);
        TextView applyNote = text("Settings always save on this phone. "
                + "With root + the LSPosed module active they also "
                + "apply live on the lock screen; without root the "
                + "overlay simply stays off and everything else "
                + "keeps working.",
                12f, C_GREY, false);
        applyNote.setPadding(0, dp(4), 0, 0);
        behavior.addView(applyNote);
        root.addView(behavior);

        // ------------------------------------------------ tools card
        LinearLayout tools = card();
        tools.addView(sectionHeader("\u2301", "Tools",
                "Restart, verify, reset"));
        restartBtn = pillButton("Restart SystemUI",
                C_PALE_YELLOW, 0xFF14301F, false);
        restartBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { restartSystemUi(); }
        });
        tools.addView(restartBtn);
        restartNote = text("", 12f, C_GREY, false);
        restartNote.setPadding(0, dp(4), 0, 0);
        tools.addView(restartNote);
        Button copyDiag = pillButton("Copy diagnostic log",
                C_GREEN, C_WHITE, true);
        copyDiag.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { copyDiagnosticLog(); }
        });
        tools.addView(copyDiag);
        Button reset = pillButton("Reset to defaults",
                C_CARD_INNER, C_WHITE, true);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                settings = new AlarmSettings();
                syncWidgets();
                onSettingsChanged();
                Toast.makeText(MainActivity.this,
                        "Defaults restored (v2.2 look)", Toast.LENGTH_SHORT).show();
            }
        });
        tools.addView(reset);
        root.addView(tools);

        // ------------------------------------------------ about card
        LinearLayout about = card();
        about.addView(sectionHeader("i", "About",
                "Setup and diagnostic log"));
        TextView note = text("NO ROOT? Everything still works: "
                + "alarms, timers, stopwatch, world clock and "
                + "widgets need no root and no LSPosed. Only the "
                + "lock-screen countdown overlay needs root + "
                + "LSPosed/Vector with this module enabled, scope: "
                + "SystemUI only.\n\n"
                + "WITH ROOT: grant su to Alarm Countdown in your "
                + "root manager so overlay settings can be shared "
                + "with SystemUI, then tap Restart SystemUI once "
                + "after installing/updating the module (screen "
                + "may blink black for a few seconds; temp root "
                + "and modules stay loaded).\n\n"
                + "SAMSUNG WIDGET (no root): long-press lock "
                + "screen > Widgets, or Good Lock > LockStar > "
                + "Add Widget > Alarm Countdown (Minimal / Mini / "
                + "Text / Pill / Green / Clock). Samsung's built-in "
                + "picker is a curated list and may not show "
                + "third-party apps; LockStar lists ordinary "
                + "widgets. Home-screen widget also works. It "
                + "refreshes about every 15 minutes and whenever "
                + "the alarm changes; tap opens this app.",
                12.5f, C_GREY, false);
        note.setPadding(0, dp(10), 0, 0);
        about.addView(note);
        diag = new TextView(this);
        diag.setTextSize(11f);
        diag.setTextColor(C_GREY);
        diag.setTypeface(Typeface.MONOSPACE);
        diag.setTextIsSelectable(true);
        diag.setBackground(roundedStroke(C_CARD_INNER, 16, C_OUTLINE, 1));
        diag.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams diagLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        diagLp.topMargin = dp(10);
        diag.setLayoutParams(diagLp);
        diag.setText("Diagnostic log will appear here. It states "
                + "plainly whether root and the LSPosed module are "
                + "active. Without root it still collects app-side "
                + "info; alarms, timers and widgets do not need it.");
        about.addView(diag);
        root.addView(about);

        // Countdown page = existing screen, plus Alarms / World /
        // Timers / Stopwatch menus, bottom navigation (v3.3.3:
        // Bedtime removed, 5 larger nav items).
        pages[0] = pageScroll(root);
        pages[1] = pageScroll(buildAlarmsPage());
        pages[2] = pageScroll(buildWorldPage());
        pages[3] = buildTimerPage(); // v3.3.8: no ScrollView, weighted fit
        pages[4] = buildStopwatchPage(); // v3.4.0-test3: fixed one-screen fit
        AlarmStore.scheduleAll(this); // v3.3 own alarms stay armed
        android.widget.FrameLayout content = new android.widget.FrameLayout(this);
        content.setBackgroundColor(C_BG);
        for (int i = 0; i < pages.length; i++) {
            content.addView(pages[i], new android.widget.FrameLayout.LayoutParams(
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                    android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
        }
        final LinearLayout nav = buildBottomNav();
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(C_BG);
        outer.addView(content, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        outer.addView(nav, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        final int statusBarH;
        int sbh = 0;
        try {
            int resId = getResources().getIdentifier(
                    "status_bar_height", "dimen", "android");
            if (resId != 0) sbh = getResources().getDimensionPixelSize(resId);
        } catch (Throwable th) { /* insets listener will correct it */ }
        statusBarH = sbh;
        for (int i = 0; i < pages.length; i++) {
            pages[i].setPadding(dp(12), statusBarH + dp(8), dp(12), dp(10));
        }
        outer.setOnApplyWindowInsetsListener(
                new View.OnApplyWindowInsetsListener() {
                    @Override public WindowInsets onApplyWindowInsets(
                            View v, WindowInsets insets) {
                        Insets bars = insets.getInsets(
                                WindowInsets.Type.systemBars()
                                        | WindowInsets.Type.displayCutout());
                        Insets cutout = insets.getInsets(
                                WindowInsets.Type.displayCutout());
                        int top = Math.max(bars.top,
                                Math.max(cutout.top, statusBarH)) + dp(8);
                        for (int i = 0; i < pages.length; i++) {
                            pages[i].setPadding(dp(12) + bars.left, top,
                                    dp(12) + bars.right, dp(10));
                        }
                        nav.setPadding(dp(4) + bars.left, 0,
                                dp(4) + bars.right, dp(6) + bars.bottom);
                        return insets;
                    }
                });
        setContentView(outer);
        outer.requestApplyInsets();
        selectPage(0);
        handler.post(fastTick);
        probeRootAndModule(); // v3.3.9, background, timeout-bounded
        syncWidgets();
        refresh();
    }

    // ============================================================ v3.2 menus
    private final View[] pages = new View[5];
    private final LinearLayout[] navItems = new LinearLayout[5];
    private final TextView[] navLabels = new TextView[5];
    private final android.widget.ImageView[] navIcons =
            new android.widget.ImageView[5];
    private final LinearLayout[] navPills = new LinearLayout[5];
    private int currentPage = 0;
    private TextView alarmsStatus;
    private LinearLayout alarmsList;
    private LinearLayout worldList;
    private TextView worldLocal;
    private TextView worldSub;
    private String timerInput = "";
    private int timerTone = 0;
    private TextView timerToneLabel;
    private android.media.MediaPlayer previewPlayer;
    private Switch sunriseSwitch;
    // timer
    // v3.3.7: tappable Hours/Minutes/Seconds segments. Tap a
    // segment, then the keypad writes into that segment only
    // (first digit replaces, second digit completes + advances).
    private final TextView[] timerSegNums = new TextView[3];
    private final TextView[] timerSegUnits = new TextView[3];
    private final View[] timerSegBars = new View[3];
    private final LinearLayout[] timerSegCols = new LinearLayout[3];
    private TextView timerHint;
    private int timerEditSeg = -1; // 0=Hours 1=Minutes 2=Seconds
    private final String[] timerSegInput = {"", "", ""};
    private boolean timerSegFresh = false;
    private int timerSegStyleSig = Integer.MIN_VALUE;
    private Button timerStartBtn;
    private android.widget.EditText timerCustom;
    private long timerTotalMs = 5L * 60000L;
    private long timerEndAtMs = 0L;
    private long timerRemainingMs = 5L * 60000L;
    private boolean timerRunning = false;
    private long timerGen = 0L; // v3.2.1 claim guard
    // stopwatch
    private TextView swDisplay;
    private LinearLayout swLaps;
    private TextView swEmpty;
    private Button swStartBtn;
    private Button swLapBtn;
    private Button swResetBtn;
    private long swBaseMs = 0L;
    private long swAccumMs = 0L;
    private boolean swRunning = false;
    private int swLapCount = 0;
    private long swLastLapMs = 0L;
    private final Runnable fastTick = new Runnable() {
        @Override public void run() {
            updateTimerUi();
            updateStopwatchUi();
            handler.postDelayed(this, 100L);
        }
    };

    private ScrollView pageScroll(LinearLayout content) {
        ScrollView s = new ScrollView(this);
        s.setBackgroundColor(C_BG);
        s.setFillViewport(true);
        s.setClipToPadding(true);
        s.setPadding(dp(12), dp(8), dp(12), dp(10));
        content.setLayoutParams(new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.MATCH_PARENT));
        s.addView(content);
        return s;
    }


    /** v3.4.0-test: caps eyebrow + clean title, score-card pages. */
    private LinearLayout pageRoot(String title, String subtitle) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        TextView eyebrow = capsText("ALARM COUNTDOWN", 0xFF7FA58C);
        eyebrow.setPadding(dp(2), dp(2), 0, dp(2));
        root.addView(eyebrow);
        TextView h = new TextView(this);
        h.setText(title);
        h.setTextSize(30f);
        h.setTextColor(C_WHITE);
        h.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        root.addView(h);
        if (subtitle != null) {
            TextView sub = text(subtitle, 12.5f, C_GREY, false);
            sub.setPadding(0, dp(2), 0, dp(10));
            root.addView(sub);
        }
        return root;
    }

    private TextView thinText(String s, float sp, int color) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setTypeface(Typeface.create("sans-serif-thin", Typeface.NORMAL));
        tv.setIncludeFontPadding(false);
        return tv;
    }

    /** v3.3.4: huge rounded cream numerals (Nunito, tabular). */
    private TextView numericText(String s, float sp, int color) {
        TextView tv = new TextView(this);
        tv.setText(s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        NumFont.apply(tv);
        // v3.4.0-test2: Nunito glyphs clipped at the bottom with
        // font padding off (Timers hero 00 15 00 cut in half).
        tv.setIncludeFontPadding(true);
        tv.setLineSpacing(dp(2), 1.0f);
        return tv;
    }

    private Button bigPill(String label, boolean primary,
                           View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(19f);
        b.setTextColor(primary ? 0xFF14301F : C_WHITE);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        b.setBackground(primary
                ? gradient(new int[]{0xFFBFE3C8, C_PALE_YELLOW}, 100, 0)
                : roundedStroke(C_CARD_INNER, 100, C_OUTLINE, 1));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(68));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        b.setLayoutParams(lp);
        b.setOnClickListener(l);
        return b;
    }

    /** v3.3.5 control pill with explicit height and NO inherited
     *  top margin (bigPill's margin caused Lap/Reset to stagger
     *  and overlap Start in a shared row). */
    private Button controlPill(String label, boolean primary, int heightDp,
                               View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(18f);
        b.setTextColor(primary ? 0xFF14301F : C_WHITE);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        b.setBackground(primary
                ? gradient(new int[]{0xFFBFE3C8, C_PALE_YELLOW}, 100, 0)
                : roundedStroke(C_CARD_INNER, 100, C_OUTLINE, 1));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(heightDp));
        b.setMinimumHeight(dp(heightDp));
        b.setPadding(dp(8), 0, dp(8), 0);
        b.setOnClickListener(l);
        return b;
    }

    /** Bounded Material ripple clipped to a rounded shape, so taps
     *  never paint the huge borderless halo seen in the nav. */
    private void boundedRipple(View v, int radiusDp) {
        try {
            android.graphics.drawable.GradientDrawable mask =
                    rounded(0xFFFFFFFF, radiusDp);
            android.graphics.drawable.RippleDrawable ripple =
                    new android.graphics.drawable.RippleDrawable(
                            android.content.res.ColorStateList.valueOf(
                                    0x33F3EBCB), null, mask);
            v.setForeground(ripple);
        } catch (Throwable th) { /* ripple cosmetic */ }
    }

    private View spacer(int minDp) {
        View v = new View(this);
        v.setMinimumHeight(dp(minDp));
        v.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        return v;
    }

    private interface TonePick { void pick(int idx); }

    /** Tone picker with tap-to-preview (original synthesized tones). */
    private void showTonePicker(int current, final TonePick cb) {
        final String[] items = new String[Tones.NAMES.length];
        for (int i = 0; i < items.length; i++) {
            items[i] = (i == current ? "\u2713  " : "     ") + Tones.NAMES[i];
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("Alarm tone (tap = preview)")
                .setItems(items, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(
                            android.content.DialogInterface d, int which) {
                        Tones.stop(previewPlayer);
                        previewPlayer = Tones.playLoop(MainActivity.this, which);
                        handler.postDelayed(new Runnable() {
                            @Override public void run() {
                                Tones.stop(previewPlayer);
                                previewPlayer = null;
                            }
                        }, 3500L);
                        cb.pick(which);
                    }
                })
                .setNegativeButton("Done", null)
                .show();
    }


    private Button actionButton(String label, boolean primary,
                                View.OnClickListener l) {
        Button b = pillButton(label, primary ? C_PALE_YELLOW : C_GREEN,
                primary ? 0xFF14301F : C_WHITE, !primary);
        b.setOnClickListener(l);
        return b;
    }


    private LinearLayout buildAlarmsPage() {
        LinearLayout root = pageRoot("Alarms",
                "Your alarms, ring from this app \u00b7 countdown follows the next one");
        LinearLayout alarmSummary = new LinearLayout(this);
        alarmSummary.setOrientation(LinearLayout.VERTICAL);
        alarmSummary.setBackground(heroGradient());
        alarmSummary.setPadding(dp(20), dp(16), dp(20), dp(16));
        alarmSummary.addView(capsText("NEXT ALARM", 0xFFB9C6BC));
        alarmsStatus = text("", 16f, C_CREAM, true);
        NumFont.apply(alarmsStatus);
        alarmsStatus.setPadding(0, dp(6), 0, 0);
        alarmSummary.addView(alarmsStatus);
        root.addView(alarmSummary);
        alarmsList = new LinearLayout(this);
        alarmsList.setOrientation(LinearLayout.VERTICAL);
        root.addView(alarmsList);
        root.addView(spacer(24));
        Button add = bigPill("+  Add alarm", true,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        AlarmStore.Alarm a = new AlarmStore.Alarm();
                        a.id = System.currentTimeMillis();
                        a.hour = 7; a.minute = 0;
                        editAlarm(a, true);
                    }
                });
        root.addView(add);
        rebuildAlarmsList();
        return root;
    }

    private void rebuildAlarmsList() {
        if (alarmsList == null) return;
        alarmsList.removeAllViews();
        java.util.List<AlarmStore.Alarm> list = AlarmStore.load(this);
        if (list.isEmpty()) {
            TextView empty = thinText("No alarms", 34f, C_GREY);
            empty.setGravity(Gravity.CENTER);
            empty.setBackground(cardGradient());
            empty.setPadding(0, dp(28), 0, dp(28));
            LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            eLp.topMargin = dp(12);
            empty.setLayoutParams(eLp);
            alarmsList.addView(empty);
        }
        for (final AlarmStore.Alarm a : list) {
            LinearLayout cardRow = new LinearLayout(this);
            cardRow.setOrientation(LinearLayout.HORIZONTAL);
            cardRow.setGravity(Gravity.CENTER_VERTICAL);
            cardRow.setBackground(a.enabled
                    ? gradient(new int[]{0xFF14402E, 0xFF0A2A1E},
                            26, 0xFF2A5F47)
                    : cardGradient());
            cardRow.setPadding(dp(18), dp(14), dp(18), dp(14));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(12);
            cardRow.setLayoutParams(lp);
            TextView alarmIcon = statusBadge(
                    a.enabled ? "\u2713" : "\u2013",
                    a.enabled ? 0xFF1E7A4F : 0xFF2A3530,
                    a.enabled ? C_WHITE : C_GREY, 36);
            LinearLayout.LayoutParams aiLp =
                    new LinearLayout.LayoutParams(dp(36), dp(36));
            aiLp.rightMargin = dp(14);
            cardRow.addView(alarmIcon, aiLp);
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            String meta = a.daysLabel()
                    + (a.label.length() > 0 ? " \u00b7 " + a.label : "")
                    + " \u00b7 " + Tones.NAMES[Tones.clampIdx(a.tone)];
            texts.addView(text(meta, 12.5f,
                    a.enabled ? C_PALE_YELLOW : C_GREY, false));
            texts.addView(numericText(a.timeLabel(), 46f,
                    a.enabled ? C_CREAM : C_GREY));
            if (a.snoozeUntil > System.currentTimeMillis()) {
                TextView snoozed = text("Snoozed until "
                        + new SimpleDateFormat("HH:mm", Locale.getDefault())
                                .format(new Date(a.snoozeUntil)),
                        12f, C_MINT, false);
                NumFont.apply(snoozed);
                texts.addView(snoozed);
            }
            cardRow.addView(texts, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            Switch sw = new Switch(this);
            styleSwitch(sw);
            sw.setScaleX(1.2f); sw.setScaleY(1.2f);
            sw.setChecked(a.enabled);
            sw.setOnCheckedChangeListener(
                    new CompoundButton.OnCheckedChangeListener() {
                        @Override public void onCheckedChanged(
                                CompoundButton v, boolean checked) {
                            java.util.List<AlarmStore.Alarm> l =
                                    AlarmStore.load(MainActivity.this);
                            for (AlarmStore.Alarm x : l) {
                                if (x.id == a.id) {
                                    x.enabled = checked;
                                    if (!checked) x.snoozeUntil = 0L;
                                }
                            }
                            AlarmStore.save(MainActivity.this, l);
                            AlarmStore.scheduleAll(MainActivity.this);
                            rebuildAlarmsList();
                            refresh();
                            if (checked) {
                                requestNotificationPermission();
                            }
                        }
                    });
            cardRow.addView(sw);
            cardRow.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    AlarmStore.Alarm fresh = AlarmStore.find(
                            MainActivity.this, a.id);
                    editAlarm(fresh == null ? a : fresh, false);
                }
            });
            alarmsList.addView(cardRow);
        }
    }

    private void applyNumFontRecursive(android.view.View v) {
        if (v instanceof TextView) NumFont.apply((TextView) v);
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                applyNumFontRecursive(g.getChildAt(i));
            }
        }
    }

    private void editAlarm(final AlarmStore.Alarm a, final boolean isNew) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(8));
        final android.widget.TimePicker tp = new android.widget.TimePicker(this);
        tp.setIs24HourView(true);
        tp.setHour(a.hour);
        tp.setMinute(a.minute);
        applyNumFontRecursive(tp);
        form.addView(tp);
        final android.widget.EditText label = new android.widget.EditText(this);
        label.setHint("Label, e.g. Work");
        label.setText(a.label);
        form.addView(label);
        // repeat day chips Mon..Sun
        final int[] mask = {a.daysMask};
        LinearLayout days = new LinearLayout(this);
        days.setOrientation(LinearLayout.HORIZONTAL);
        days.setPadding(0, dp(12), 0, 0);
        String[] dl = {"M", "T", "W", "T", "F", "S", "S"};
        final TextView[] dayChips = new TextView[7];
        for (int i = 0; i < 7; i++) {
            final int bit = 1 << i;
            TextView chipBtn = text(dl[i], 15f, C_WHITE, true);
            chipBtn.setGravity(Gravity.CENTER);
            chipBtn.setPadding(0, dp(10), 0, dp(10));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) clp.leftMargin = dp(6);
            chipBtn.setLayoutParams(clp);
            dayChips[i] = chipBtn;
            chipBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    mask[0] ^= bit;
                    paintDayChips(dayChips, mask[0]);
                }
            });
            days.addView(chipBtn);
        }
        paintDayChips(dayChips, mask[0]);
        form.addView(days);
        form.addView(text("Repeat days (none = once)", 11.5f, C_GREY, false));
        // tone
        final int[] tone = {a.tone};
        final Button toneBtn = new Button(this);
        toneBtn.setAllCaps(false);
        toneBtn.setText("Tone: " + Tones.NAMES[Tones.clampIdx(tone[0])]);
        toneBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showTonePicker(tone[0], new TonePick() {
                    @Override public void pick(int idx) {
                        tone[0] = idx;
                        toneBtn.setText("Tone: " + Tones.NAMES[idx]);
                    }
                });
            }
        });
        form.addView(toneBtn);
        // snooze chips
        final int[] snooze = {a.snoozeMin};
        LinearLayout snoozeRow = new LinearLayout(this);
        snoozeRow.setOrientation(LinearLayout.HORIZONTAL);
        snoozeRow.setPadding(0, dp(10), 0, 0);
        final int[] snoozeOpts = {5, 10, 15};
        final TextView[] snoozeChips = new TextView[3];
        for (int i = 0; i < 3; i++) {
            final int val = snoozeOpts[i];
            TextView chipBtn = text("Snooze " + val + "m", 13f, C_CREAM, true);
            NumFont.apply(chipBtn);
            chipBtn.setGravity(Gravity.CENTER);
            chipBtn.setPadding(0, dp(9), 0, dp(9));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) clp.leftMargin = dp(6);
            chipBtn.setLayoutParams(clp);
            snoozeChips[i] = chipBtn;
            chipBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    snooze[0] = val;
                    paintSnoozeChips(snoozeChips, snoozeOpts, snooze[0]);
                }
            });
            snoozeRow.addView(chipBtn);
        }
        paintSnoozeChips(snoozeChips, snoozeOpts, snooze[0]);
        form.addView(snoozeRow);
        // vibrate
        LinearLayout vibRow = new LinearLayout(this);
        vibRow.setOrientation(LinearLayout.HORIZONTAL);
        vibRow.setGravity(Gravity.CENTER_VERTICAL);
        vibRow.setPadding(0, dp(12), 0, 0);
        vibRow.addView(text("Vibrate", 15f, C_WHITE, false),
                new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        final Switch vib = new Switch(this);
        vib.setChecked(a.vibrate);
        vibRow.addView(vib);
        form.addView(vibRow);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        android.app.AlertDialog.Builder b =
                new android.app.AlertDialog.Builder(this)
                        .setTitle(isNew ? "New alarm" : "Edit alarm")
                        .setView(scroll)
                        .setPositiveButton("Save",
                                new android.content.DialogInterface.OnClickListener() {
                                    @Override public void onClick(
                                            android.content.DialogInterface d, int w) {
                                        a.hour = tp.getHour();
                                        a.minute = tp.getMinute();
                                        a.label = label.getText().toString().trim();
                                        a.daysMask = mask[0];
                                        a.tone = tone[0];
                                        a.snoozeMin = snooze[0];
                                        a.vibrate = vib.isChecked();
                                        a.enabled = true;
                                        a.snoozeUntil = 0L;
                                        java.util.List<AlarmStore.Alarm> l =
                                                AlarmStore.load(MainActivity.this);
                                        boolean replaced = false;
                                        for (int i = 0; i < l.size(); i++) {
                                            if (l.get(i).id == a.id) {
                                                l.set(i, a); replaced = true;
                                            }
                                        }
                                        if (!replaced) l.add(a);
                                        AlarmStore.save(MainActivity.this, l);
                                        AlarmStore.scheduleAll(MainActivity.this);
                                        rebuildAlarmsList();
                                        refresh();
                                        long trig = AlarmStore.nextTrigger(a,
                                                System.currentTimeMillis());
                                        Toast.makeText(MainActivity.this,
                                                trig > 0 ? "Alarm set \u00b7 rings in "
                                                        + durLabel(trig
                                                                - System.currentTimeMillis())
                                                        : "Alarm saved",
                                                Toast.LENGTH_LONG).show();
                                        // v3.3.1: ringing needs notification
                                        // permission (full-screen intent is
                                        // a notification) -- v3.3 only asked
                                        // on timer start, so a first own
                                        // alarm could fire silently with no
                                        // ringing screen. Ask here, in
                                        // context; one settings trip at a
                                        // time so dialogs don't stack.
                                        if (Build.VERSION.SDK_INT >= 33
                                                && checkSelfPermission(
                                                    "android.permission.POST_NOTIFICATIONS")
                                                    != android.content.pm.PackageManager
                                                            .PERMISSION_GRANTED) {
                                            Toast.makeText(MainActivity.this,
                                                    "Allow notifications so the alarm can ring full-screen",
                                                    Toast.LENGTH_LONG).show();
                                            requestNotificationPermission();
                                        } else if (!AlarmStore.canExact(MainActivity.this)) {
                                            Toast.makeText(MainActivity.this,
                                                    "Allow exact alarms for on-time ringing",
                                                    Toast.LENGTH_LONG).show();
                                            try {
                                                startActivity(new android.content.Intent(
                                                        android.provider.Settings
                                                                .ACTION_REQUEST_SCHEDULE_EXACT_ALARM));
                                            } catch (Throwable t) { }
                                        } else {
                                            checkFullScreenIntentPermission();
                                        }
                                    }
                                })
                        .setNegativeButton("Cancel", null);
        if (!isNew) {
            b.setNeutralButton("Delete",
                    new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(
                                android.content.DialogInterface d, int w) {
                            java.util.List<AlarmStore.Alarm> l =
                                    AlarmStore.load(MainActivity.this);
                            java.util.Iterator<AlarmStore.Alarm> it = l.iterator();
                            while (it.hasNext()) {
                                if (it.next().id == a.id) it.remove();
                            }
                            AlarmStore.save(MainActivity.this, l);
                            AlarmStore.scheduleAll(MainActivity.this);
                            rebuildAlarmsList();
                            refresh();
                        }
                    });
        }
        b.show();
    }

    private void paintDayChips(TextView[] chips, int mask) {
        for (int i = 0; i < chips.length; i++) {
            boolean on = (mask & (1 << i)) != 0;
            chips[i].setBackground(rounded(on ? C_GREEN_MID : C_CARD_INNER, 100));
            chips[i].setTextColor(on ? C_PALE_YELLOW : C_GREY);
        }
    }

    private void paintSnoozeChips(TextView[] chips, int[] opts, int sel) {
        for (int i = 0; i < chips.length; i++) {
            boolean on = opts[i] == sel;
            chips[i].setBackground(rounded(on ? C_GREEN_MID : C_CARD_INNER, 100));
            chips[i].setTextColor(on ? C_PALE_YELLOW : C_GREY);
        }
    }

    private String durLabel(long ms) {
        long mins = (ms + 59999L) / 60000L;
        long h = mins / 60, m = mins % 60;
        return h >= 24 ? (h / 24) + "d " + (h % 24) + "h"
                : h > 0 ? h + "h " + m + "m" : m + "m";
    }

    // ------------------------------------------------------ world clock
    private static final String[][] CITIES = {
            {"Stockholm", "Europe/Stockholm"},
            {"Mogadishu", "Africa/Mogadishu"},
            {"London", "Europe/London"},
            {"Mecca", "Asia/Riyadh"},
            {"Dubai", "Asia/Dubai"},
            {"Istanbul", "Europe/Istanbul"},
            {"New York", "America/New_York"},
            {"Los Angeles", "America/Los_Angeles"},
            {"Toronto", "America/Toronto"},
            {"Nairobi", "Africa/Nairobi"},
            {"Cairo", "Africa/Cairo"},
            {"Karachi", "Asia/Karachi"},
            {"Dhaka", "Asia/Dhaka"},
            {"Tokyo", "Asia/Tokyo"},
            {"Sydney", "Australia/Sydney"},
            {"Reykjavik", "Atlantic/Reykjavik"},
    };

    private LinearLayout buildWorldPage() {
        LinearLayout root = pageRoot("World Clock", null);
        LinearLayout worldHero = new LinearLayout(this);
        worldHero.setOrientation(LinearLayout.VERTICAL);
        worldHero.setBackground(heroGradient());
        worldHero.setPadding(dp(20), dp(16), dp(20), dp(18));
        LinearLayout wCaps = new LinearLayout(this);
        wCaps.setOrientation(LinearLayout.HORIZONTAL);
        wCaps.addView(capsText("LOCAL TIME", 0xFFB9C6BC),
                new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView wLive = capsText("LIVE", 0xFF4CC38A);
        wLive.setGravity(Gravity.RIGHT);
        wCaps.addView(wLive);
        worldHero.addView(wCaps);
        worldLocal = numericText("--:--", 64f, C_CREAM);
        worldLocal.setGravity(Gravity.CENTER);
        worldLocal.setSingleLine(true);
        worldLocal.setAutoSizeTextTypeUniformWithConfiguration(40, 64, 2, TypedValue.COMPLEX_UNIT_SP);
        worldLocal.setPadding(0, dp(6), 0, dp(6));
        worldHero.addView(worldLocal);
        worldSub = text("", 13.5f, 0xFFD8E6DC, false);
        worldSub.setGravity(Gravity.CENTER);
        worldSub.setPadding(0, dp(4), 0, 0);
        worldHero.addView(worldSub);
        root.addView(worldHero);
        worldList = new LinearLayout(this);
        worldList.setOrientation(LinearLayout.VERTICAL);
        root.addView(worldList);
        root.addView(spacer(24));
        root.addView(bigPill("+  Add city", true,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { addCityDialog(); }
                }));
        rebuildWorldList();
        return root;
    }

    private java.util.List<String> savedCities() {
        String s = getSharedPreferences("world", MODE_PRIVATE)
                .getString("cities", "Europe/Stockholm,Africa/Mogadishu");
        java.util.List<String> out = new java.util.ArrayList<String>();
        if (s != null && s.length() > 0) {
            for (String z : s.split(",")) if (z.length() > 0) out.add(z);
        }
        return out;
    }

    private void saveCities(java.util.List<String> cities) {
        StringBuilder sb = new StringBuilder();
        for (String z : cities) {
            if (sb.length() > 0) sb.append(',');
            sb.append(z);
        }
        getSharedPreferences("world", MODE_PRIVATE).edit()
                .putString("cities", sb.toString()).apply();
    }

    private void addCityDialog() {
        final String[] names = new String[CITIES.length];
        for (int i = 0; i < CITIES.length; i++) names[i] = CITIES[i][0];
        new android.app.AlertDialog.Builder(this)
                .setTitle("Add city")
                .setItems(names, new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(
                            android.content.DialogInterface d, int which) {
                        java.util.List<String> cities = savedCities();
                        if (!cities.contains(CITIES[which][1])) {
                            cities.add(CITIES[which][1]);
                            saveCities(cities);
                            rebuildWorldList();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void rebuildWorldList() {
        if (worldList == null) return;
        worldList.removeAllViews();
        java.util.List<String> cities = savedCities();
        if (cities.isEmpty()) {
            TextView empty = thinText("No locations", 34f, C_GREY);
            empty.setGravity(Gravity.CENTER);
            empty.setBackground(cardGradient());
            empty.setPadding(0, dp(24), 0, dp(24));
            LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            eLp.topMargin = dp(12);
            empty.setLayoutParams(eLp);
            worldList.addView(empty);
        }
        for (final String zone : cities) {
            String name = zone;
            for (String[] c : CITIES) if (c[1].equals(zone)) name = c[0];
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(cardGradient());
            row.setPadding(dp(18), dp(12), dp(18), dp(12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(10);
            row.setLayoutParams(lp);
            TextView cityIcon = statusBadge("\u25ce",
                    0xFF1E3A2C, C_MINT, 36);
            LinearLayout.LayoutParams ciLp =
                    new LinearLayout.LayoutParams(dp(36), dp(36));
            ciLp.rightMargin = dp(14);
            row.addView(cityIcon, ciLp);
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.addView(text(name, 17f, C_WHITE, true));
            TextView dayLine = text("", 12f, C_GREY, false);
            dayLine.setTag("day:" + zone);
            texts.addView(dayLine);
            row.addView(texts, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView time = numericText("--:--", 38f, C_CREAM);
            time.setTag("time:" + zone);
            row.addView(time);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    java.util.List<String> c = savedCities();
                    c.remove(zone);
                    saveCities(c);
                    rebuildWorldList();
                }
            });
            worldList.addView(row);
        }
        updateWorldClock();
    }

    private void updateWorldClock() {
        if (worldLocal == null) return;
        try {
            Date now = new Date();
            worldLocal.setText(new SimpleDateFormat("HH:mm", Locale.getDefault())
                    .format(now));
            String date = new SimpleDateFormat("EEE, MMM d", Locale.getDefault())
                    .format(now);
            String alarm = "";
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            AlarmManager.AlarmClockInfo i = am == null ? null
                    : am.getNextAlarmClock();
            if (i != null) {
                alarm = "   \u23f0 " + new SimpleDateFormat("EEE HH:mm",
                        Locale.getDefault()).format(new Date(i.getTriggerTime()));
            }
            worldSub.setText(date + alarm);
            if (worldList != null) {
                for (int k = 0; k < worldList.getChildCount(); k++) {
                    android.view.View row = worldList.getChildAt(k);
                    if (!(row instanceof LinearLayout)) continue;
                    LinearLayout lr = (LinearLayout) row;
                    for (int j = 0; j < lr.getChildCount(); j++) {
                        android.view.View child = lr.getChildAt(j);
                        Object tag = child.getTag();
                        if (tag instanceof String
                                && ((String) tag).startsWith("time:")) {
                            String zone = ((String) tag).substring(5);
                            SimpleDateFormat f = new SimpleDateFormat(
                                    "HH:mm", Locale.getDefault());
                            f.setTimeZone(java.util.TimeZone.getTimeZone(zone));
                            ((TextView) child).setText(f.format(now));
                        }
                        if (child instanceof LinearLayout) {
                            LinearLayout texts = (LinearLayout) child;
                            for (int q = 0; q < texts.getChildCount(); q++) {
                                android.view.View tv = texts.getChildAt(q);
                                Object tg = tv.getTag();
                                if (tg instanceof String
                                        && ((String) tg).startsWith("day:")) {
                                    String zone = ((String) tg).substring(4);
                                    SimpleDateFormat f = new SimpleDateFormat(
                                            "EEE, MMM d", Locale.getDefault());
                                    f.setTimeZone(java.util.TimeZone
                                            .getTimeZone(zone));
                                    ((TextView) tv).setText(f.format(now));
                                }
                            }
                        }
                    }
                }
            }
        } catch (Throwable t) { /* world clock cosmetic */ }
    }


    private void fireAlarmIntent(android.content.Intent i, String failMsg) {
        try {
            startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(this, failMsg, Toast.LENGTH_SHORT).show();
        }
    }


    private LinearLayout buildTimerPage() {
        LinearLayout root = pageRoot("Timers", null);
        root.setBackgroundColor(C_BG);
        // v3.3.8: NO ScrollView on this page. Root is exactly the
        // viewport (FrameLayout MATCH_PARENT minus nav/insets);
        // segment row + keypad are weighted (0dp + weight) so
        // they shrink/grow to fill whatever height remains.
        // Fixed rows total ~330dp, weighted rows absorb the rest,
        // so Reset is always visible, never below a fold, at any
        // display/font size.
        // Tappable HH / MM / SS segments, each a column of
        // number + unit label + underline bar.
        LinearLayout segRow = new LinearLayout(this);
        segRow.setOrientation(LinearLayout.HORIZONTAL);
        segRow.setGravity(Gravity.CENTER_VERTICAL);
        final String[] unitNames = {"Hours", "Minutes", "Seconds"};
        for (int i = 0; i < 3; i++) {
            final int seg = i;
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER);
            col.setPadding(dp(4), dp(2), dp(4), dp(2));
            col.setContentDescription("Edit " + unitNames[i]);
            TextView num = numericText("00", 52f, C_CREAM);
            num.setGravity(Gravity.CENTER);
            num.setSingleLine(true);
            num.setAutoSizeTextTypeUniformWithConfiguration(
                    34, 52, 2, TypedValue.COMPLEX_UNIT_SP);
            num.setPadding(0, dp(4), 0, dp(2));
            col.addView(num);
            TextView unit = text(unitNames[i], 13.5f, C_GREY, false);
            unit.setGravity(Gravity.CENTER);
            unit.setPadding(0, 0, 0, dp(5));
            unit.setIncludeFontPadding(true);
            col.addView(unit);
            View bar = new View(this);
            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                    dp(56), dp(3));
            bar.setLayoutParams(barLp);
            bar.setBackground(rounded(C_OUTLINE, 100));
            col.addView(bar);
            boundedRipple(col, 24);
            col.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    selectTimerSegment(seg);
                }
            });
            LinearLayout.LayoutParams colLp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) colLp.leftMargin = dp(8);
            col.setLayoutParams(colLp);
            segRow.addView(col);
            timerSegCols[i] = col;
            timerSegNums[i] = num;
            timerSegUnits[i] = unit;
            timerSegBars[i] = bar;
        }
        LinearLayout timerHero = new LinearLayout(this);
        timerHero.setOrientation(LinearLayout.VERTICAL);
        timerHero.setBackground(heroGradient());
        timerHero.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout tCaps = new LinearLayout(this);
        tCaps.setOrientation(LinearLayout.HORIZONTAL);
        tCaps.setPadding(dp(6), 0, dp(6), 0);
        tCaps.addView(capsText("TIMER", 0xFFB9C6BC),
                new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView tCapsR = capsText("TAP TO TYPE", 0xFF4CC38A);
        tCapsR.setGravity(Gravity.RIGHT);
        tCaps.addView(tCapsR);
        timerHero.addView(tCaps);
        timerHero.addView(segRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        timerHint = text("Tap Hours, Minutes or Seconds, then type",
                12.5f, C_MINT, false);
        timerHint.setGravity(Gravity.CENTER);
        timerHint.setPadding(0, dp(2), 0, dp(2));
        timerHero.addView(timerHint);
        root.addView(timerHero, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 2.1f));
        LinearLayout presets = new LinearLayout(this);
        presets.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams presetsLp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
        presetsLp.topMargin = dp(12);
        presets.setLayoutParams(presetsLp);
        final int[] mins = {1, 5, 10, 15};
        for (int i = 0; i < mins.length; i++) {
            final int m = mins[i];
            TextView chipBtn = numericText(m + "m", 19f, C_CREAM);
            chipBtn.setGravity(Gravity.CENTER);
            chipBtn.setBackground(gradient(new int[]{0xFF16241C, 0xFF0D1712}, 100, C_OUTLINE));
            boundedRipple(chipBtn, 100);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, dp(48), 1f);
            if (i > 0) lp.leftMargin = dp(10);
            chipBtn.setLayoutParams(lp);
            chipBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    clearTimerSegmentEdit();
                    timerInput = "";
                    setTimerMinutes(m);
                }
            });
            presets.addView(chipBtn);
        }
        root.addView(presets);
        timerStartBtn = controlPill("Start", true, 62,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { toggleTimer(); }
                });
        timerStartBtn.setTextSize(20f);
        LinearLayout.LayoutParams timerStartLp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(62));
        timerStartLp.topMargin = dp(10);
        timerStartBtn.setLayoutParams(timerStartLp);
        root.addView(timerStartBtn);
        // tone row
        timerTone = TimerReceiver.prefs(this).getInt(TimerReceiver.K_TONE, 0);
        timerToneLabel = text("Tone: " + Tones.NAMES[Tones.clampIdx(timerTone)]
                + "  \u203a", 15f, C_MINT, false);
        timerToneLabel.setGravity(Gravity.CENTER);
        timerToneLabel.setPadding(0, dp(8), 0, dp(2));
        timerToneLabel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showTonePicker(timerTone, new TonePick() {
                    @Override public void pick(int idx) {
                        timerTone = idx;
                        TimerReceiver.prefs(MainActivity.this).edit()
                                .putInt(TimerReceiver.K_TONE, idx).apply();
                        timerToneLabel.setText("Tone: " + Tones.NAMES[idx]
                                + "  \u203a");
                    }
                });
            }
        });
        root.addView(timerToneLabel);
        // keypad: weighted container, 4 equal rows fill remaining
        // height exactly. No ripple foreground on keys: the
        // bounded ripple painted a huge grey pill on backspace.
        LinearLayout keypad = new LinearLayout(this);
        keypad.setOrientation(LinearLayout.VERTICAL);
        String[][] keys = {{"1","2","3"},{"4","5","6"},{"7","8","9"},
                {"00","0","\u232b"}};
        for (String[] rowKeys : keys) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (final String k : rowKeys) {
                TextView key = numericText(k, 32f, C_CREAM);
                key.setGravity(Gravity.CENTER);
                key.setBackground(cardGradient());
                key.setForeground(null);
                LinearLayout.LayoutParams keyLp =
                        new LinearLayout.LayoutParams(0,
                                LinearLayout.LayoutParams.MATCH_PARENT, 1f);
                keyLp.setMargins(dp(4), dp(4), dp(4), dp(4));
                key.setLayoutParams(keyLp);
                key.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { timerKey(k); }
                });
                row.addView(key);
            }
            keypad.addView(row, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        }
        root.addView(keypad, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 2.8f));
        Button reset = controlPill("Reset", false, 56,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        timerRunning = false;
                        clearTimerSegmentEdit();
                        timerInput = "";
                        if (timerTotalMs <= 0) timerTotalMs = 5L * 60000L;
                        timerRemainingMs = timerTotalMs;
                        TimerReceiver.cancel(MainActivity.this);
                        persistTimerState();
                        updateTimerUi();
                    }
                });
        reset.setTextSize(19f);
        LinearLayout.LayoutParams timerResetLp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        timerResetLp.topMargin = dp(8);
        reset.setLayoutParams(timerResetLp);
        root.addView(reset);
        return root;
    }

    /** v3.3.7: tap Hours/Minutes/Seconds to edit that segment. */
    private void selectTimerSegment(int seg) {
        if (timerRunning) return;
        if (timerEditSeg < 0) {
            // Seed segments from what is on screen now (typed
            // input, paused remainder, or the set total), so
            // editing one segment keeps the other two.
            long secs;
            if (timerInput.length() > 0) {
                secs = timerInputSeconds();
            } else if (timerRemainingMs > 0
                    && timerRemainingMs < timerTotalMs) {
                secs = (timerRemainingMs + 999L) / 1000L;
            } else {
                secs = timerTotalMs / 1000L;
            }
            timerSegInput[0] = String.format(Locale.US, "%02d",
                    Math.min(99L, secs / 3600));
            timerSegInput[1] = String.format(Locale.US, "%02d",
                    (secs % 3600) / 60);
            timerSegInput[2] = String.format(Locale.US, "%02d",
                    secs % 60);
        }
        timerEditSeg = seg;
        timerSegFresh = true; // first digit replaces the segment
        updateTimerUi();
    }

    private void clearTimerSegmentEdit() {
        timerEditSeg = -1;
        timerSegFresh = false;
        timerSegInput[0] = timerSegInput[1] = timerSegInput[2] = "";
    }

    private long timerSegmentSeconds() {
        long h = segVal(0), m = segVal(1), sec = segVal(2);
        return h * 3600 + m * 60 + sec;
    }

    private long segVal(int i) {
        try {
            return timerSegInput[i].length() == 0 ? 0L
                    : Long.parseLong(timerSegInput[i]);
        } catch (Throwable t) { return 0L; }
    }

    private void syncTimerFromSegments() {
        // Keep timerInput canonical (HHMMSS) so Start/persist
        // logic is unchanged; minutes/seconds may be up to 99
        // while typing and normalize into the total on Start.
        timerInput = String.format(Locale.US, "%02d%02d%02d",
                segVal(0), segVal(1), segVal(2));
        timerTotalMs = timerSegmentSeconds() * 1000L;
        timerRemainingMs = timerTotalMs;
    }

    private void timerKey(String k) {
        if (timerRunning) return;
        if (timerEditSeg >= 0) {
            // Segment edit: keypad writes into the tapped
            // Hours/Minutes/Seconds segment only.
            if ("\u232b".equals(k)) {
                // Delete right-to-left across the whole HH MM SS:
                // fresh/empty segment steps left first, then the
                // last digit of that segment goes. E.g. 02 30 00
                // (Seconds selected) -> 02 3_ -> 02 __ -> 0_ ...
                if (timerSegFresh && timerEditSeg > 0) {
                    timerEditSeg--;
                }
                timerSegFresh = false;
                while (timerEditSeg >= 0
                        && timerSegInput[timerEditSeg].length() == 0) {
                    timerEditSeg--;
                }
                if (timerEditSeg < 0) {
                    timerEditSeg = 0;
                } else {
                    String cur = timerSegInput[timerEditSeg];
                    timerSegInput[timerEditSeg] =
                            cur.substring(0, cur.length() - 1);
                    if (timerSegInput[timerEditSeg].length() == 0
                            && timerEditSeg > 0) {
                        // Segment cleared: selection steps left so
                        // the next backspace continues right-to-left.
                        timerEditSeg--;
                    }
                }
            } else {
                for (int i = 0; i < k.length(); i++) {
                    String digit = k.substring(i, i + 1);
                    String cur = timerSegInput[timerEditSeg];
                    if (timerSegFresh || cur.length() >= 2) {
                        timerSegInput[timerEditSeg] = digit;
                    } else {
                        timerSegInput[timerEditSeg] = cur + digit;
                    }
                    timerSegFresh = false;
                    // Two digits complete the segment: advance
                    // Hours -> Minutes -> Seconds, ready to type.
                    if (timerSegInput[timerEditSeg].length() >= 2
                            && timerEditSeg < 2) {
                        timerEditSeg++;
                        timerSegFresh = true;
                        break;
                    }
                }
            }
            syncTimerFromSegments();
            updateTimerUi();
            return;
        }
        if ("\u232b".equals(k)) {
            if (timerInput.length() > 0) {
                timerInput = timerInput.substring(0, timerInput.length() - 1);
            }
        } else {
            String next = timerInput + k;
            // strip leading zeros, cap 6 digits (HHMMSS)
            next = next.replaceFirst("^0+(?!$)", "");
            if (next.length() <= 6) timerInput = next;
        }
        long secs = timerInputSeconds();
        if (secs > 0) {
            timerTotalMs = secs * 1000L;
            timerRemainingMs = timerTotalMs;
        }
        updateTimerUi();
    }

    private long timerInputSeconds() {
        if (timerInput.length() == 0) return 0L;
        String s = "000000" + timerInput;
        s = s.substring(s.length() - 6);
        long h = Long.parseLong(s.substring(0, 2));
        long m = Long.parseLong(s.substring(2, 4));
        long sec = Long.parseLong(s.substring(4, 6));
        return h * 3600 + m * 60 + sec;
    }


    private void setTimerMinutes(int m) {
        timerRunning = false;
        timerTotalMs = m * 60000L;
        timerRemainingMs = timerTotalMs;
        TimerReceiver.cancel(this);
        persistTimerState();
        updateTimerUi();
    }

    private void toggleTimer() {
        if (timerRunning) {
            timerRemainingMs = Math.max(0L,
                    timerEndAtMs - System.currentTimeMillis());
            timerRunning = false;
            TimerReceiver.cancel(this);
            persistTimerState();
        } else {
            if (timerEditSeg >= 0 && timerSegmentSeconds() <= 0) {
                Toast.makeText(this, "Set a time first",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            long inputSecs = timerInputSeconds();
            if (inputSecs > 0 && timerRemainingMs == timerTotalMs) {
                timerTotalMs = inputSecs * 1000L;
                timerRemainingMs = timerTotalMs;
            }
            if (timerRemainingMs <= 0) timerRemainingMs = timerTotalMs;
            if (timerRemainingMs <= 0) {
                Toast.makeText(this, "Set a time first",
                        Toast.LENGTH_SHORT).show();
                return;
            }
            clearTimerSegmentEdit();
            timerInput = "";
            timerEndAtMs = System.currentTimeMillis() + timerRemainingMs;
            timerRunning = true;
            timerGen++;
            // Persist BEFORE scheduling so the receiver's claim
            // guard always sees this run, even if we die at once.
            // setExactAndAllowWhileIdle only -- never setAlarmClock,
            // which would hijack the lockscreen countdown.
            persistTimerState();
            boolean exact = TimerReceiver.schedule(
                    this, timerGen, timerEndAtMs);
            TimerReceiver.showOngoing(this, timerEndAtMs);
            if (!exact) {
                Toast.makeText(this, "Exact alarms not allowed \u2014 "
                        + "timer may finish late if the app is killed",
                        Toast.LENGTH_LONG).show();
            }
            requestNotificationPermission();
        }
        updateTimerUi();
    }

    // v3.2.1: timer state persistence (process-death survival)
    private void persistTimerState() {
        TimerReceiver.saveState(this, timerTotalMs, timerRemainingMs,
                timerEndAtMs, timerRunning, timerGen);
    }

    private void restoreTimerState() {
        try {
            android.content.SharedPreferences sp =
                    TimerReceiver.prefs(this);
            if (!sp.contains(TimerReceiver.K_TOTAL)) return;
            timerTotalMs = sp.getLong(TimerReceiver.K_TOTAL, timerTotalMs);
            timerRemainingMs = sp.getLong(
                    TimerReceiver.K_REMAINING, timerRemainingMs);
            timerEndAtMs = sp.getLong(TimerReceiver.K_END_AT, 0L);
            timerRunning = sp.getBoolean(TimerReceiver.K_RUNNING, false);
            timerGen = sp.getLong(TimerReceiver.K_GEN, 0L);
            if (timerTotalMs <= 0) timerTotalMs = 5L * 60000L;
            // A still-running timer keeps its exact alarm (held by
            // the system, not the process). If its end already
            // passed without firing, the first fastTick claims +
            // fires it; the claim guard stops the receiver from
            // firing it a second time.
        } catch (Throwable t) { /* defaults stand */ }
    }

    /** Adopt a finish the receiver claimed while we were away. */
    private void syncTimerFromPrefs() {
        try {
            if (!timerRunning) return;
            android.content.SharedPreferences sp =
                    TimerReceiver.prefs(this);
            if (!sp.getBoolean(TimerReceiver.K_RUNNING, false)
                    && sp.getLong(TimerReceiver.K_GEN, -1L) == timerGen
                    && sp.getLong(TimerReceiver.K_END_AT, -1L)
                            == timerEndAtMs) {
                timerRunning = false;
                timerRemainingMs = 0L;
                updateTimerUi();
            }
        } catch (Throwable t) { /* in-memory state stands */ }
    }

    private void requestNotificationPermission() {
        try {
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(
                        new String[]{"android.permission.POST_NOTIFICATIONS"}, 7);
            }
        } catch (Throwable t) { /* notification optional */ }
    }

    /** v3.3.1: if full-screen intent access is off (Android 14+
     *  special access), the ringing screen silently demotes to a
     *  heads-up banner. Sideloaded builds are usually granted by
     *  default, so this only fires when it is actually off. */
    private void checkFullScreenIntentPermission() {
        try {
            if (Build.VERSION.SDK_INT < 34) return;
            android.app.NotificationManager nm =
                    (android.app.NotificationManager)
                            getSystemService(NOTIFICATION_SERVICE);
            if (nm == null || nm.canUseFullScreenIntent()) return;
            Toast.makeText(this,
                    "Allow full-screen alarms so it rings over the lock screen",
                    Toast.LENGTH_LONG).show();
            android.content.Intent i = new android.content.Intent(
                    android.provider.Settings
                            .ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT);
            i.setData(android.net.Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Throwable t) { /* ringing still tries direct start */ }
    }

    @Override public void onRequestPermissionsResult(int requestCode,
            String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions,
                grantResults);
        try {
            // v3.3.1: timer ongoing notification was posted before
            // the permission dialog answered, so it was suppressed.
            // Re-post it now that notifications are allowed, or the
            // status-bar / lock-screen timer countdown never shows
            // on the first run.
            if (requestCode == 7 && grantResults.length > 0
                    && grantResults[0] == android.content.pm
                            .PackageManager.PERMISSION_GRANTED
                    && timerRunning) {
                TimerReceiver.showOngoing(this, timerEndAtMs);
            }
        } catch (Throwable t) { /* best effort */ }
    }

    private String fmtMs(long ms, boolean tenths) {
        long totalSec = ms / 1000L;
        long h = totalSec / 3600, m = (totalSec % 3600) / 60, s = totalSec % 60;
        String base = h > 0
                ? String.format(Locale.US, "%d:%02d:%02d", h, m, s)
                : String.format(Locale.US, "%02d:%02d", m, s);
        return tenths ? base + "." + ((ms % 1000L) / 100L) : base;
    }


    private void updateTimerUi() {
        if (timerSegNums[0] == null) return;
        long remain = timerRunning
                ? timerEndAtMs - System.currentTimeMillis()
                : timerRemainingMs;
        if (timerRunning && remain <= 0) {
            timerRunning = false;
            timerRemainingMs = 0L;
            remain = 0L;
            if (TimerReceiver.claimFinish(this, timerGen, timerEndAtMs)) {
                timerFinished();
            }
        }
        boolean editing = timerEditSeg >= 0 && !timerRunning;
        boolean active = timerRunning || (timerRemainingMs > 0
                && timerRemainingMs < timerTotalMs);
        long showSecs;
        int numColor;
        if (active) {
            showSecs = (Math.max(0L, remain) + 999L) / 1000L;
            numColor = C_CREAM;
        } else if (editing || timerInput.length() > 0) {
            showSecs = timerInputSeconds();
            numColor = C_CREAM;
        } else {
            showSecs = timerTotalMs / 1000L;
            // v3.4.0-test3: idle timer numerals match every
            // other hero (cream Nunito), never grey.
            numColor = C_CREAM;
        }
        if (editing) {
            // Raw segment digits while typing (e.g. 90 minutes
            // stays "90" until Start normalizes the total).
            for (int i = 0; i < 3; i++) {
                String v = timerSegInput[i];
                timerSegNums[i].setText(v.length() == 0 ? "00"
                        : v.length() == 1 ? "0" + v : v);
            }
        } else {
            timerSegNums[0].setText(String.format(Locale.US, "%02d",
                    showSecs / 3600));
            timerSegNums[1].setText(String.format(Locale.US, "%02d",
                    (showSecs % 3600) / 60));
            timerSegNums[2].setText(String.format(Locale.US, "%02d",
                    showSecs % 60));
        }
        // Restyle segments only when selection/state changes
        // (this runs on the 100ms fast tick while visible).
        int sig = (editing ? timerEditSeg + 1 : 0) * 4
                + (numColor == C_CREAM ? 2 : 0)
                + (timerRunning ? 1 : 0);
        if (sig != timerSegStyleSig) {
            timerSegStyleSig = sig;
            final String[] unitNames = {"Hours", "Minutes", "Seconds"};
            for (int i = 0; i < 3; i++) {
                boolean sel = editing && i == timerEditSeg;
                timerSegNums[i].setTextColor(C_CREAM);
                timerSegUnits[i].setTextColor(sel ? C_PALE_YELLOW
                        : C_GREY);
                timerSegBars[i].setBackground(rounded(
                        sel ? C_PALE_YELLOW : C_OUTLINE, 100));
                timerSegCols[i].setBackground(sel
                        ? gradient(new int[]{0xFF1E5C40, 0xFF0E3A28},
                                24, 0xFF4CC38A)
                        : rounded(0x00000000, 24));
                boundedRipple(timerSegCols[i], 24);
            }
            if (timerHint != null) {
                timerHint.setText(editing
                        ? "Typing " + unitNames[timerEditSeg]
                                + " \u2014 tap another part to change it"
                        : timerRunning ? "Timer running"
                        : "Tap Hours, Minutes or Seconds, then type");
            }
        }
        timerStartBtn.setText(timerRunning ? "Pause"
                : (timerRemainingMs > 0 && timerRemainingMs < timerTotalMs
                        ? "Resume" : "Start"));
        timerStartBtn.setAlpha(editing && timerSegmentSeconds() <= 0
                ? 0.45f : 1f);
    }


    private void timerFinished() {
        // Same vibrate + alarm ringtone + notification the
        // exact-alarm receiver uses after process death.
        TimerReceiver.fireFinish(this);
        Toast.makeText(this, "Timer finished", Toast.LENGTH_LONG).show();
    }


    private LinearLayout buildStopwatchPage() {
        LinearLayout root = pageRoot("Stopwatch", null);
        root.setBackgroundColor(C_BG);
        // v3.4.0-test3: NO full-page ScrollView (controls fell
        // below the fold over a huge empty area). Hero +
        // Lap|Start|Reset + LAPS header are fixed rows; only
        // the laps list below scrolls, in the weighted space
        // that remains, so controls are always visible.
        // Huge numbers in the upper third, controls in one equal-
        // height row below (Lap | Start/Pause | Reset), laps as
        // cards underneath. No stacked pills, no overlap.
        LinearLayout swHero = new LinearLayout(this);
        swHero.setOrientation(LinearLayout.VERTICAL);
        swHero.setBackground(heroGradient());
        swHero.setPadding(dp(20), dp(16), dp(20), dp(18));
        LinearLayout sCaps = new LinearLayout(this);
        sCaps.setOrientation(LinearLayout.HORIZONTAL);
        sCaps.addView(capsText("ELAPSED", 0xFFB9C6BC),
                new LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView sCapsR = capsText("STOPWATCH", 0xFF4CC38A);
        sCapsR.setGravity(Gravity.RIGHT);
        sCaps.addView(sCapsR);
        swHero.addView(sCaps);
        swDisplay = numericText("00:00.00", 64f, C_CREAM);
        swDisplay.setGravity(Gravity.CENTER);
        swDisplay.setSingleLine(true);
        swDisplay.setAutoSizeTextTypeUniformWithConfiguration(38, 64, 2, TypedValue.COMPLEX_UNIT_SP);
        swDisplay.setPadding(0, dp(8), 0, dp(6));
        swHero.addView(swDisplay);
        TextView swSub = text("Tap Lap while running to mark a split",
                12.5f, 0xFFC9D4CC, false);
        swSub.setGravity(Gravity.CENTER);
        swHero.addView(swSub);
        root.addView(swHero);
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        swLapBtn = controlPill("Lap", false, 64,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { lapStopwatch(); }
                });
        controls.addView(swLapBtn, new LinearLayout.LayoutParams(
                0, dp(64), 1f));
        swStartBtn = controlPill("Start", true, 72,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { toggleStopwatch(); }
                });
        LinearLayout.LayoutParams startLp = new LinearLayout.LayoutParams(
                0, dp(72), 1.35f);
        startLp.leftMargin = dp(10);
        startLp.rightMargin = dp(10);
        controls.addView(swStartBtn, startLp);
        swResetBtn = controlPill("Reset", false, 64,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        swRunning = false;
                        swAccumMs = 0L;
                        swLapCount = 0;
                        swLastLapMs = 0L;
                        if (swLaps != null) swLaps.removeAllViews();
                        if (swEmpty != null) swEmpty.setVisibility(View.VISIBLE);
                        updateStopwatchUi();
                    }
                });
        controls.addView(swResetBtn, new LinearLayout.LayoutParams(
                0, dp(64), 1f));
        LinearLayout.LayoutParams controlsLp =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(72));
        controlsLp.topMargin = dp(16);
        root.addView(controls, controlsLp);
        TextView lapsHead = capsText("LAPS", 0xFF7FA58C);
        lapsHead.setPadding(dp(4), dp(18), 0, dp(2));
        root.addView(lapsHead);
        swEmpty = text("No laps yet \u2014 laps will appear here as cards.",
                13.5f, C_GREY, false);
        swEmpty.setGravity(Gravity.CENTER);
        swEmpty.setBackground(cardGradient());
        swEmpty.setPadding(dp(20), dp(22), dp(20), dp(22));
        swLaps = new LinearLayout(this);
        swLaps.setOrientation(LinearLayout.VERTICAL);
        LinearLayout lapsContent = new LinearLayout(this);
        lapsContent.setOrientation(LinearLayout.VERTICAL);
        lapsContent.addView(swEmpty);
        lapsContent.addView(swLaps);
        ScrollView lapsScroll = new ScrollView(this);
        lapsScroll.setFillViewport(true);
        lapsScroll.setClipToPadding(true);
        lapsScroll.addView(lapsContent, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT,
                ScrollView.LayoutParams.WRAP_CONTENT));
        root.addView(lapsScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }


    private long stopwatchElapsedMs() {
        return swAccumMs + (swRunning
                ? android.os.SystemClock.elapsedRealtime() - swBaseMs : 0L);
    }

    private void toggleStopwatch() {
        if (swRunning) {
            swAccumMs = stopwatchElapsedMs();
            swRunning = false;
        } else {
            swBaseMs = android.os.SystemClock.elapsedRealtime();
            swRunning = true;
        }
        updateStopwatchUi();
    }

    private void lapStopwatch() {
        long elapsed = stopwatchElapsedMs();
        if (elapsed <= 0 || swLaps == null) return;
        swLapCount++;
        long lap = elapsed - swLastLapMs;
        swLastLapMs = elapsed;
        if (swEmpty != null) swEmpty.setVisibility(View.GONE);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(cardGradient());
        card.setPadding(dp(18), dp(14), dp(18), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        card.setLayoutParams(lp);
        TextView lapBadge = statusBadge(String.valueOf(swLapCount),
                0xFF1E7A4F, C_WHITE, 34);
        LinearLayout.LayoutParams lbLp =
                new LinearLayout.LayoutParams(dp(34), dp(34));
        lbLp.rightMargin = dp(14);
        card.addView(lapBadge, lbLp);
        card.addView(text("Lap " + swLapCount, 15f, C_WHITE, true),
                new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView lapTime = numericText(fmtMs(lap, true), 22f, C_CREAM);
        card.addView(lapTime);
        TextView total = numericText("  " + fmtMs(elapsed, true), 14f, C_CREAM);
        card.addView(total);
        swLaps.addView(card, 0);
    }

    private void updateStopwatchUi() {
        if (swDisplay == null) return;
        long e = stopwatchElapsedMs();
        swDisplay.setText(fmtMs(e, false) + "."
                + String.format(Locale.US, "%02d", (e % 1000L) / 10L));
        swStartBtn.setText(swRunning ? "Pause"
                : (swAccumMs > 0 ? "Resume" : "Start"));
        if (swLapBtn != null) {
            swLapBtn.setEnabled(swRunning);
            swLapBtn.setAlpha(swRunning ? 1f : 0.45f);
        }
        if (swResetBtn != null) {
            boolean canReset = swRunning || swAccumMs > 0 || swLapCount > 0;
            swResetBtn.setEnabled(canReset);
            swResetBtn.setAlpha(canReset ? 1f : 0.45f);
        }
    }


    private void selectPage(int idx) {
        currentPage = idx;
        for (int i = 0; i < pages.length; i++) {
            if (pages[i] != null) {
                pages[i].setVisibility(i == idx ? View.VISIBLE : View.GONE);
            }
            boolean sel = i == idx;
            if (navPills[i] != null) {
                // Material 3 active indicator: pill behind icon only.
                navPills[i].setBackground(sel
                        ? gradient(new int[]{0xFF1E5C40, 0xFF0E3A28},
                                100, 0xFF2A5F47) : null);
            }
            if (navLabels[i] != null) {
                navLabels[i].setTextColor(sel ? C_PALE_YELLOW : C_GREY);
                navLabels[i].setTypeface(sel
                        ? Typeface.create("sans-serif-medium", Typeface.BOLD)
                        : Typeface.create("sans-serif-medium",
                                Typeface.NORMAL));
            }
            if (navIcons[i] != null) {
                navIcons[i].setColorFilter(sel ? C_PALE_YELLOW : C_GREY);
            }
        }
        refresh();
    }


    private LinearLayout buildBottomNav() {
        // v3.3.3 Material 3 navigation bar: 5 equal, larger items,
        // vector line icons (no emoji), active pill behind icon
        // only, subtle top divider + elevation.
        String[] icons = {"ic_nav_countdown", "ic_nav_alarms",
                "ic_nav_world", "ic_nav_timers", "ic_nav_stopwatch"};
        String[] labels = {"Countdown", "Alarms", "World", "Timers",
                "Stopwatch"};
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.VERTICAL);
        nav.setBackgroundColor(0xFF0A120E);
        nav.setElevation(dp(12));
        nav.setPadding(dp(4), 0, dp(4), dp(6));
        View divider = new View(this);
        divider.setBackgroundColor(C_OUTLINE);
        nav.addView(divider, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(88));
        row.setPadding(0, dp(6), 0, dp(2));
        nav.addView(row, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(2), dp(4), dp(2), dp(4));
            item.setContentDescription(labels[i]);
            // v3.3.5: bounded ripple only. The borderless ripple
            // painted a huge unclipped halo circle in screenshots.
            // Active-indicator pill: fixed 64x36dp, icon centered in it.
            LinearLayout pill = new LinearLayout(this);
            pill.setOrientation(LinearLayout.HORIZONTAL);
            pill.setGravity(Gravity.CENTER);
            android.widget.ImageView icon =
                    new android.widget.ImageView(this);
            int iconId = getResources().getIdentifier(
                    icons[i], "drawable", getPackageName());
            if (iconId != 0) icon.setImageResource(iconId);
            icon.setColorFilter(C_GREY);
            icon.setScaleType(
                    android.widget.ImageView.ScaleType.CENTER_INSIDE);
            pill.addView(icon, new LinearLayout.LayoutParams(
                    dp(30), dp(30)));
            boundedRipple(pill, 100);
            pill.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { selectPage(idx); }
            });
            item.addView(pill, new LinearLayout.LayoutParams(
                    dp(64), dp(36)));
            TextView l = text(labels[i], 12.5f, C_GREY, false);
            l.setGravity(Gravity.CENTER);
            l.setSingleLine(true);
            l.setLetterSpacing(-0.02f);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            llp.topMargin = dp(4);
            item.addView(l, llp);
            boundedRipple(item, 28);
            item.setLayoutParams(new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            item.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { selectPage(idx); }
            });
            navItems[i] = item;
            navPills[i] = pill;
            navIcons[i] = icon;
            navLabels[i] = l;
            row.addView(item);
        }
        return nav;
    }


    // ------------------------------------------------ v3.3.9 status
    private static boolean suBinaryExists() {
        String[] paths = {"/system/bin/su", "/system/xbin/su",
                "/sbin/su", "/data/adb/ksu/bin/su",
                "/data/adb/magisk/su", "/debug_ramdisk/su"};
        for (String path : paths) {
            try { if (new java.io.File(path).exists()) return true; }
            catch (Throwable t) { }
        }
        return false;
    }

    /** Module active = hook reported in recently (broadcast or
     *  Settings.Global diag state with a fresh updated= stamp). */
    private boolean detectModuleActive() {
        long now = System.currentTimeMillis();
        long day = 24L * 3600L * 1000L;
        try {
            long last = getSharedPreferences(DiagReceiver.PREFS,
                    Context.MODE_PRIVATE)
                    .getLong(DiagReceiver.K_LAST_MS, 0L);
            if (last > 0 && now - last < day) return true;
        } catch (Throwable t) { }
        try {
            String state = android.provider.Settings.Global.getString(
                    getContentResolver(), AlarmSettings.K_DIAG_STATE);
            if (state != null) {
                int i = state.lastIndexOf("updated=");
                if (i >= 0) {
                    long upd = Long.parseLong(
                            state.substring(i + 8).trim());
                    if (upd > 0 && now - upd < day) return true;
                }
            }
        } catch (Throwable t) { }
        return false;
    }

    private void probeRootAndModule() {
        moduleActive = detectModuleActive();
        if (moduleActive) rootState = 1; // LSPosed implies root
        updateStatusCard();
        if (rootState == 1) return;
        if (!suBinaryExists()) {
            rootState = 2;
            updateStatusCard();
            return;
        }
        new Thread(new Runnable() {
            @Override public void run() {
                int[] ex = new int[1];
                String out = runSu("id", 4, ex);
                rootState = (ex[0] == 0 && out.contains("uid=0"))
                        ? 1 : 2;
                handler.post(new Runnable() {
                    @Override public void run() { updateStatusCard(); }
                });
            }
        }).start();
    }

    private void updateStatusCard() {
        try {
            if (statusTitle == null) return;
            String title, body;
            if (moduleActive) {
                title = "Lockscreen overlay active \u2713";
                body = "Root + LSPosed module are working. "
                        + "Countdown, alarms, timers, stopwatch, "
                        + "world clock and widgets all available.";
            } else if (rootState == 1) {
                title = "Root found \u2014 module not active yet";
                body = "For the lock-screen overlay: enable this "
                        + "module in LSPosed/Vector, scope SystemUI "
                        + "only, then tap Restart SystemUI below. "
                        + "Alarms, timers and widgets already work.";
            } else if (rootState == 2) {
                title = "No root \u2014 normal clock mode \u2713";
                body = "Countdown shows in the app and in "
                        + "widgets; lock-screen overlay is off. "
                        + "Alarms, timers, stopwatch and world "
                        + "clock all work without root. Only the "
                        + "overlay needs root + LSPosed (scope "
                        + "SystemUI). Nothing is broken.";
            } else {
                title = "Checking root / module\u2026";
                body = "Alarms, timers and widgets work either way.";
            }
            statusTitle.setText(title);
            statusBody.setText(body);
            if (statOverlayValue != null) {
                statOverlayValue.setText(moduleActive ? "Active"
                        : rootState == 1 ? "Module off"
                        : rootState == 2 ? "Off \u00b7 no root"
                        : "Checking\u2026");
            }
            if (statOverlayIcon != null) {
                boolean ok = moduleActive || rootState == 2;
                statOverlayIcon.setText(ok ? "\u2713" : "!");
                statOverlayIcon.setBackground(rounded(
                        moduleActive ? 0xFF1E7A4F
                                : rootState == 2 ? 0xFF2A4A3A
                                : 0xFF8A5A2A, 100));
            }
            if (restartBtn != null) {
                boolean can = rootState == 1;
                restartBtn.setEnabled(can);
                restartBtn.setAlpha(can ? 1f : 0.4f);
                restartBtn.setText(rootState == 2
                        ? "Restart SystemUI (needs root)"
                        : rootState == 0
                                ? "Restart SystemUI (checking\u2026)"
                                : "Restart SystemUI");
            }
            if (restartNote != null) {
                restartNote.setText(rootState == 2
                        ? "Disabled: no root on this phone. Not "
                                + "needed for alarms, timers or widgets."
                        : rootState == 1
                                ? "Reloads the lock screen so the "
                                        + "overlay picks up module updates."
                                : "");
            }
        } catch (Throwable t) { /* status is cosmetic */ }
    }

    // ---------------------------------------------------------- settings
    private void loadSettings() {
        try {
            android.content.SharedPreferences sp =
                    getSharedPreferences("settings", MODE_PRIVATE);
            if (sp.contains(AlarmSettings.K_POS)) {
                settings.posTenths = sp.getInt(AlarmSettings.K_POS,
                        AlarmSettings.DEF_POS);
                settings.sizeTenths = sp.getInt(AlarmSettings.K_SIZE,
                        AlarmSettings.DEF_SIZE);
                settings.style = sp.getInt(AlarmSettings.K_STYLE,
                        AlarmSettings.DEF_STYLE);
                settings.hidePin = sp.getBoolean(AlarmSettings.K_HIDE_PIN,
                        AlarmSettings.DEF_HIDE_PIN);
                settings.showTime = sp.getBoolean(AlarmSettings.K_SHOW_TIME,
                        AlarmSettings.DEF_SHOW_TIME);
                settings.enabled = sp.getBoolean(AlarmSettings.K_ENABLED,
                        AlarmSettings.DEF_ENABLED);
                settings.sunrise = sp.getBoolean(AlarmSettings.K_SUNRISE,
                        AlarmSettings.DEF_SUNRISE);
            } else {
                // Fresh install: recover whatever SystemUI last read.
                settings = AlarmSettings.readGlobal(this, settings);
            }
        } catch (Throwable t) {
            settings = new AlarmSettings();
        }
        settings.clampAll();
    }

    private void syncWidgets() {
        updatingWidgets = true;
        try {
            posSeek.setProgress(settings.posTenths - AlarmSettings.MIN_POS);
            sizeSeek.setProgress(
                    (settings.sizeTenths - AlarmSettings.MIN_SIZE) / 5);
            masterSwitch.setChecked(settings.enabled);
            hidePinSwitch.setChecked(settings.hidePin);
            showTimeSwitch.setChecked(settings.showTime);
            if (sunriseSwitch != null) sunriseSwitch.setChecked(settings.sunrise);
        } finally {
            updatingWidgets = false;
        }
        updateLabels();
    }

    private void updateLabels() {
        heroStatus.setText(settings.enabled
                ? "Countdown ON" : "Countdown OFF");
        heroStatus.setTextColor(settings.enabled
                ? C_MINT : 0xFFE88A7D);
        if (heroCapsRight != null) {
            heroCapsRight.setText(settings.enabled ? "ACTIVE" : "OFF");
            heroCapsRight.setTextColor(settings.enabled
                    ? 0xFF4CC38A : 0xFFE88A7D);
        }
        if (heroBig != null) {
            heroBig.setAlpha(settings.enabled ? 1f : 0.45f);
        }
        masterSub.setText(settings.enabled
                ? "Active \u2014 tap to turn off"
                : "Off \u2014 tap to turn on");
        posLabel.setText("Vertical position: "
                + (settings.posTenths / 10.0) + "% of screen height"
                + (settings.posTenths == AlarmSettings.DEF_POS
                        ? " (default)" : ""));
        sizeLabel.setText("Text size: " + (settings.sizeTenths / 10.0) + "sp"
                + (settings.sizeTenths == AlarmSettings.DEF_SIZE
                        ? " (default)" : ""));
        for (int i = 0; i < styleCards.length; i++) {
            boolean sel = settings.style == i;
            styleCards[i].setBackground(sel
                    ? roundedStroke(C_GREEN, 18, C_PALE_YELLOW, 2)
                    : roundedStroke(C_CARD_INNER, 18, C_OUTLINE, 1));
            styleChecks[i].setVisibility(sel ? View.VISIBLE : View.INVISIBLE);
        }
        for (int i = 0; i < sizeSeg.length; i++) {
            boolean sel = settings.sizeTenths == SIZE_PRESETS[i];
            sizeSeg[i].setBackground(sel
                    ? rounded(C_PALE_YELLOW, 100) : null);
            sizeSeg[i].setTextColor(sel ? 0xFF14301F : C_GREY);
            sizeSeg[i].setTypeface(Typeface.create(
                    "sans-serif-medium",
                    sel ? Typeface.BOLD : Typeface.NORMAL));
        }
        if (previewView != null) {
            previewView.setAlpha(settings.enabled ? 1f : 0.35f);
        }
    }

    private void onSettingsChanged() {
        settings.clampAll();
        updateLabels();
        refresh();
        try {
            getSharedPreferences("settings", MODE_PRIVATE).edit()
                    .putInt(AlarmSettings.K_POS, settings.posTenths)
                    .putInt(AlarmSettings.K_SIZE, settings.sizeTenths)
                    .putInt(AlarmSettings.K_STYLE, settings.style)
                    .putBoolean(AlarmSettings.K_HIDE_PIN, settings.hidePin)
                    .putBoolean(AlarmSettings.K_SHOW_TIME, settings.showTime)
                    .putBoolean(AlarmSettings.K_ENABLED, settings.enabled)
                    .putBoolean(AlarmSettings.K_SUNRISE, settings.sunrise)
                    .apply();
        } catch (Throwable t) { /* local copy only */ }
        saveStatus.setText("Saving\u2026");
        handler.removeCallbacks(saveRunnable);
        handler.postDelayed(saveRunnable, 500L);
    }

    private void writeSettingsViaSu() {
        // Local SharedPreferences copy is already saved in
        // onSettingsChanged() -- that always works, root or not.
        if (rootState == 2) {
            saveStatus.setText("Saved on this phone \u2713 "
                    + "Overlay settings apply if the LSPosed "
                    + "module becomes active.");
            return;
        }
        final String cmd = settings.suWriteCommand();
        new Thread(new Runnable() {
            @Override public void run() {
                int[] ex = new int[1];
                runSu(cmd, 4, ex); // hard timeout, never hangs
                final boolean ok = ex[0] == 0;
                if (ok) rootState = 1;
                else if (rootState == 0) rootState = 2;
                handler.post(new Runnable() {
                    @Override public void run() {
                        saveStatus.setText(ok
                                ? "Saved \u2713 Applies live on lock screen."
                                : "Saved on this phone \u2713 "
                                        + "Overlay not updated (no root "
                                        + "grant) \u2014 alarms/timers "
                                        + "unaffected.");
                        updateStatusCard();
                    }
                });
            }
        }).start();
    }

    @Override protected void onResume() {
        super.onResume();
        syncTimerFromPrefs(); // v3.2.1
        moduleActive = detectModuleActive();
        if (moduleActive) rootState = 1;
        updateStatusCard();
        handler.post(tick);
        CountdownWidget.refreshAll(this); // v2.9 widget stays fresh
    }

    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    private void refresh() {
        String sub = "No alarm set \u2014 countdown stays hidden";
        String chipText = "No alarm";
        String preview = "(hidden on lock screen)";
        String big = "--";
        String nextStat = "--:--";
        float progressFrac = 0f;
        try {
            AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
            AlarmManager.AlarmClockInfo i = am == null ? null : am.getNextAlarmClock();
            if (i != null) {
                long diff = i.getTriggerTime() - System.currentTimeMillis();
                String when = new SimpleDateFormat("EEE HH:mm", Locale.getDefault())
                        .format(new Date(i.getTriggerTime()));
                String hhmm = new SimpleDateFormat("HH:mm", Locale.getDefault())
                        .format(new Date(i.getTriggerTime()));
                chipText = "Alarm " + hhmm;
                nextStat = hhmm;
                if (diff > 0) {
                    long mins = (diff + 59999L) / 60000L;
                    long h = mins / 60, m = mins % 60;
                    String dur = h >= 24 ? (h / 24) + "d " + (h % 24) + "h"
                            : h > 0 ? h + "h " + m + "m" : m + "m";
                    preview = settings.showTime
                            ? "Alarm " + hhmm + " \u00b7 in " + dur
                            : "Alarm in " + dur;
                    sub = "Next alarm " + when + " \u2014 in " + dur
                            + ", no background drain";
                    big = dur;
                    // Fill as the alarm approaches: share of the
                    // last 24 hours already passed.
                    progressFrac = (float) Math.max(0.02,
                            Math.min(1.0,
                                    1.0 - diff / 86400000.0));
                } else {
                    sub = "Next alarm " + when;
                }
            }
        } catch (Throwable t) { android.util.Log.e("AlarmCountdown", "refresh failed", t); }
        if (!settings.enabled) {
            sub = "Countdown is off \u2014 lock screen stays clean";
        }
        heroSub.setText(sub);
        chipAlarm.setText(chipText);
        if (heroBig != null) heroBig.setText(big);
        if (statNextValue != null) statNextValue.setText(nextStat);
        if (heroProgressFill != null && heroProgressRest != null) {
            float f = Math.max(0.001f, Math.min(0.999f, progressFrac));
            heroProgressFill.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                            LinearLayout.LayoutParams.MATCH_PARENT, f));
            heroProgressRest.setLayoutParams(
                    new LinearLayout.LayoutParams(0,
                            LinearLayout.LayoutParams.MATCH_PARENT, 1f - f));
        }
        if (alarmsStatus != null) alarmsStatus.setText(sub);
        updateWorldClock();
        if (previewView != null) {
            previewView.setTextSize(TypedValue.COMPLEX_UNIT_SP,
                    settings.sizeTenths / 10f);
            previewView.setText(styledPreview(preview));
            previewView.setAlpha(settings.enabled ? 1f : 0.35f);
        }
    }

    private CharSequence styledPreview(String plain) {
        try {
            int inIdx = plain.indexOf(" in ");
            if (inIdx < 0) return plain;
            int prefixLen = inIdx + 4;
            int style = AlarmSettings.clamp(settings.style, 0,
                    AlarmSettings.STYLE_NAMES.length - 1);
            SpannableString ss = new SpannableString(plain);
            ss.setSpan(new ForegroundColorSpan(
                    AlarmSettings.STYLE_PREFIX[style]), 0, prefixLen,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ss.setSpan(new ForegroundColorSpan(
                    AlarmSettings.STYLE_DURATION[style]), prefixLen,
                    plain.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ss.setSpan(new android.text.style.TypefaceSpan(
                            NumFont.get(this)), prefixLen,
                    plain.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ss.setSpan(new RelativeSizeSpan(1.06f), prefixLen,
                    plain.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return ss;
        } catch (Throwable t) {
            return plain;
        }
    }

    // v2.2: priority = scene/bouncer/query/broadcast/inject/show-change
    // only. Plain updateAll lines (text/minute changes) and
    // NOT FOUND go to the tail; they flooded v1.8's priority section.
    private static boolean isPriorityLine(String line) {
        return line.contains("SCENE CALL") || line.contains("BOUNCER")
                || line.contains("QUERY")
                || line.contains("SHOWCHANGE") || line.contains("broadcast")
                || line.contains("INJECTED")
                || line.contains("hooked scene") || line.contains("hooked bouncer")
                || line.contains("onModuleLoaded")
                || line.contains("SELF-HEAL") || line.contains("SETTINGS")
                || line.contains("CANDIDATES")
                || line.contains("PARENTCHAIN")
                || line.contains("overlay bounds")
                || line.contains("host created")
                || line.contains("class found")
                || line.contains("NOT FOUND")
                || line.contains("onPackage")
                || line.contains("receiver registered")
                || line.contains("installHooks");
    }

    /** Normalized message for de-duplication: volatile transition
     *  progress / diff values stripped. */
    private static String normalizeMsg(String msg) {
        return msg.replaceAll("value=[0-9.]+", "value=*")
                  .replaceAll("diffMs=[0-9]+", "diffMs=*");
    }

    /** Message part after "I/AlarmCountdown(pid): " for de-duplication. */
    private static String messageOf(String line) {
        int i = line.indexOf("AlarmCountdown");
        if (i < 0) return line;
        int colon = line.indexOf(": ", i);
        return colon < 0 ? line.substring(i) : line.substring(colon + 2);
    }

    /** Run one su command, merged stdout+stderr, hard timeout so a
     *  streaming logcat variant can never hang the diagnostic. */
    private static String runSu(String cmd, int timeoutSec, int[] exitOut) {
        StringBuilder sb = new StringBuilder();
        try {
            ProcessBuilder pb = new ProcessBuilder("su", "-c", cmd);
            pb.redirectErrorStream(true);
            final Process proc = pb.start();
            final BufferedReader r = new BufferedReader(
                    new InputStreamReader(proc.getInputStream()));
            Thread reader = new Thread(new Runnable() {
                @Override public void run() {
                    try {
                        String line;
                        while ((line = r.readLine()) != null) {
                            synchronized (sb) {
                                if (sb.length() < 400000) {
                                    sb.append(line).append('\n');
                                }
                            }
                        }
                    } catch (Throwable t) { /* stream closed */ }
                }
            });
            reader.setDaemon(true);
            reader.start();
            boolean done = proc.waitFor(timeoutSec, TimeUnit.SECONDS);
            if (!done) {
                proc.destroy();
                exitOut[0] = -99;
                synchronized (sb) {
                    sb.append("\n[timeout after ").append(timeoutSec)
                      .append("s, killed]\n");
                }
            } else {
                exitOut[0] = proc.exitValue();
            }
            reader.join(1500L);
        } catch (Throwable t) {
            exitOut[0] = -1;
            sb.append("[runSu failed: ").append(t).append("]\n");
        }
        synchronized (sb) { return sb.toString(); }
    }

    private void copyDiagnosticLog() {
        diag.setText("Collecting diagnostic\u2026");
        new Thread(new Runnable() {
            @Override public void run() {
                StringBuilder header = new StringBuilder();
                header.append("Alarm Countdown v3.4.0 diagnostic ")
                   .append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
                           .format(new Date()))
                   .append("\nDevice: ").append(Build.MANUFACTURER)
                   .append(" ").append(Build.MODEL)
                   .append(" (").append(Build.DEVICE).append(")")
                   .append(" Android ").append(Build.VERSION.RELEASE)
                   .append(" sdk=").append(Build.VERSION.SDK_INT)
                   .append(" fingerprint=").append(Build.FINGERPRINT)
                   .append("\nNext alarm (app): ");
                try {
                    AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
                    AlarmManager.AlarmClockInfo i = am == null ? null : am.getNextAlarmClock();
                    header.append(i == null ? "null" : String.valueOf(i.getTriggerTime()));
                } catch (Throwable t) {
                    header.append("error ").append(t);
                }
                header.append("\nRoot: ").append(rootState == 1
                                ? "available (su grant works)"
                                : rootState == 2
                                        ? "not available / not granted "
                                                + "(normal clock mode, "
                                                + "nothing broken)"
                                        : "unknown (probe pending)")
                        .append("\nLSPosed module: ").append(moduleActive
                                ? "active in SystemUI (reported recently)"
                                : "not detected (overlay off; enable in "
                                        + "LSPosed/Vector, scope SystemUI)")
                        .append("\nSettings (app): ")
                        .append(settings.describe()).append("\n");

                // v2.8: hook diagnostic state from Settings.Global.
                // Works even when logcat syntax differs (Samsung
                // wrapper rejects -d: "unexpected argument '-d'").
                StringBuilder diagState = new StringBuilder();
                diagState.append("--- HOOK STATE (Settings.Global, no logcat needed) ---\n");
                try {
                    android.content.ContentResolver cr = getContentResolver();
                    String state = android.provider.Settings.Global.getString(
                            cr, AlarmSettings.K_DIAG_STATE);
                    String target = android.provider.Settings.Global.getString(
                            cr, AlarmSettings.K_DIAG_TARGET);
                    String scene = android.provider.Settings.Global.getString(
                            cr, AlarmSettings.K_DIAG_SCENE);
                    String cand = android.provider.Settings.Global.getString(
                            cr, AlarmSettings.K_DIAG_CANDIDATES);
                    int show = android.provider.Settings.Global.getInt(
                            cr, AlarmSettings.K_DIAG_SHOW, -1);
                    diagState.append("state: ").append(state).append('\n')
                            .append("target: ").append(target).append('\n')
                            .append("show: ").append(show).append('\n')
                            .append("scene: ").append(scene).append('\n')
                            .append("candidates:\n").append(cand).append('\n');
                    if (state == null) {
                        diagState.append("(null = hook has not written yet: "
                                + "module not loaded in SystemUI, scope not "
                                + "SystemUI, or SystemUI not restarted since "
                                + "install)\n");
                    }
                } catch (Throwable t) {
                    diagState.append("read failed: ").append(t).append('\n');
                }

                // v2.9 diag channel 2: broadcasts recorded by
                // DiagReceiver. Present = hook alive in SystemUI.
                diagState.append("--- HOOK STATE (broadcast channel 2) ---\n");
                try {
                    android.content.SharedPreferences dp =
                            getSharedPreferences(DiagReceiver.PREFS,
                                    Context.MODE_PRIVATE);
                    int dcount = dp.getInt(DiagReceiver.K_COUNT, 0);
                    diagState.append("broadcasts received: ").append(dcount)
                            .append(" last_ms=")
                            .append(dp.getLong(DiagReceiver.K_LAST_MS, 0))
                            .append("\nlast: ")
                            .append(dp.getString(DiagReceiver.K_LAST, null))
                            .append("\nhistory:\n")
                            .append(dp.getString(DiagReceiver.K_HISTORY, null))
                            .append('\n');
                    if (dcount == 0) {
                        diagState.append("(none = hook never reached "
                                + "writeDiagState, or broadcast blocked; "
                                + "check Vector/lspd logs below)\n");
                    }
                } catch (Throwable t) {
                    diagState.append("broadcast diag read failed: ")
                            .append(t).append('\n');
                }

                // v2.9 su scavenging: Vector/LSPosed own logs,
                // module list, real-logcat alternatives. On the
                // S24 `logcat` itself is the KernelSU CLI, so try
                // toybox/busybox applets explicitly.
                StringBuilder scavenge = new StringBuilder();
                scavenge.append("--- su scavenging (lspd logs / modules) ---\n");
                String[] scavengeCmds = rootState == 2
                        ? new String[0] : new String[]{
                    "ls -la /data/adb/lspd/log/ 2>&1; ls -la /data/misc/lspd/ 2>&1; ls /data/adb/modules/ 2>&1",
                    "for f in /data/adb/lspd/log/* /data/misc/lspd/*; do [ -f \"$f\" ] && echo ==$f && grep -iE 'alarmcountdown|systemui' \"$f\" | tail -n 60; done",
                    "ls -la /data/adb/modules/zygisk_vector* /data/adb/modules/*vector* /data/adb/modules/*lsposed* 2>&1 | head -n 40; cat /data/adb/lspd/config/modules_config.xml 2>/dev/null | grep -i -A2 -B2 alarmcountdown",
                    "which toybox busybox logcat; ls -l /system/bin/logcat /system/bin/toybox 2>&1; id; getenforce",
                };
                for (String cmd : scavengeCmds) {
                    int[] ex = new int[1];
                    String o = runSu(cmd, 12, ex);
                    scavenge.append("$ ").append(cmd)
                            .append(" -> exit ").append(ex[0]).append('\n');
                    if (o.length() > 12000) o = o.substring(0, 12000) + "...[capped]\n";
                    scavenge.append(o);
                    if (!o.endsWith("\n")) scavenge.append('\n');
                }
                diagState.append(scavenge);

                // v2.8 logcat fallback chain: Samsung's logcat wrapper
                // rejects standard -d syntax, so try variants in order
                // and stop at the first that returns our lines.
                String[] logcatCmds = rootState == 2
                        ? new String[0] : new String[]{
                        "toybox logcat -d -v time -t 6000 -s AlarmCountdown",
                        "/system/bin/toybox logcat -d -v time -t 6000 -s AlarmCountdown",
                        "busybox logcat -d -v time -t 6000 -s AlarmCountdown",
                        "logcat -d -v time -t 6000 -s AlarmCountdown",
                        "/system/bin/logcat -d -v time -t 6000 -s AlarmCountdown",
                        "logcat -t 1000 -s AlarmCountdown",
                        "/system/bin/logcat -t 1000 -s AlarmCountdown",
                        "logcat -d -s AlarmCountdown",
                };
                java.util.List<String> priority = new java.util.ArrayList<String>();
                java.util.List<String> other = new java.util.ArrayList<String>();
                StringBuilder attempts = new StringBuilder();
                attempts.append("--- logcat attempts ---\n");
                String raw = null;
                String usedCmd = null;
                int exit = -1;
                for (String cmd : logcatCmds) {
                    int[] ex = new int[1];
                    String outText = runSu(cmd, 10, ex);
                    int lines = 0;
                    for (String l : outText.split("\n")) {
                        if (l.contains("AlarmCountdown")) lines++;
                    }
                    attempts.append("$ ").append(cmd)
                            .append(" -> exit ").append(ex[0])
                            .append(", AlarmCountdown lines=").append(lines)
                            .append('\n');
                    if (lines == 0) {
                        String[] ls = outText.split("\n");
                        for (int i = 0; i < Math.min(3, ls.length); i++) {
                            if (ls[i].trim().length() > 0) {
                                attempts.append("    ").append(ls[i]).append('\n');
                            }
                        }
                    }
                    if (lines > 0) {
                        raw = outText;
                        usedCmd = cmd;
                        exit = ex[0];
                        break;
                    }
                }
                if (raw == null && rootState == 2) {
                    attempts.append("(skipped: no root -- logcat/su "
                            + "sections need root; app-side state "
                            + "above is complete for normal mode)\n");
                } else if (raw == null) {
                    int[] ex = new int[1];
                    String help = runSu("logcat --help", 6, ex);
                    attempts.append("$ logcat --help -> exit ").append(ex[0])
                            .append('\n');
                    String[] ls = help.split("\n");
                    for (int i = 0; i < Math.min(25, ls.length); i++) {
                        attempts.append("    ").append(ls[i]).append('\n');
                    }
                    // Last resort: su read of diag keys.
                    int[] ex2 = new int[1];
                    String suState = runSu(
                            "settings get global " + AlarmSettings.K_DIAG_STATE
                            + "; settings get global " + AlarmSettings.K_DIAG_TARGET
                            + "; settings get global " + AlarmSettings.K_DIAG_CANDIDATES,
                            6, ex2);
                    attempts.append("--- su settings get global diag ---\n")
                            .append(suState).append('\n');
                } else {
                    attempts.append("used: ").append(usedCmd).append('\n');
                    java.util.Set<String> seenPriority =
                            new java.util.HashSet<String>();
                    for (String line : raw.split("\n")) {
                        if (!line.contains("AlarmCountdown")) continue;
                        if (isPriorityLine(line)) {
                            String msg = normalizeMsg(messageOf(line));
                            if (seenPriority.add(msg)) {
                                priority.add(line.length() > 340
                                        ? line.substring(0, 340)
                                                + "...[line capped]"
                                        : line);
                            }
                        } else {
                            other.add(line);
                        }
                    }
                }

                // Recent SystemUI/Vector errors, same fallback idea.
                StringBuilder errors = new StringBuilder();
                String[] errCmds = rootState == 2
                        ? new String[0] : new String[]{
                        "toybox logcat -d -v time -t 400 | grep -iE 'systemui|vector|alarmcountdown' "
                                + "| grep -iE 'error|exception|failed|fatal| E ' | tail -n 40",
                        "logcat -d -v time -t 400 | grep -iE 'systemui|vector|alarmcountdown' "
                                + "| grep -iE 'error|exception|failed|fatal| E ' | tail -n 40",
                        "/system/bin/logcat -d -v time -t 400 | grep -iE 'systemui|vector|alarmcountdown' "
                                + "| grep -iE 'error|exception|failed|fatal| E ' | tail -n 40",
                };
                for (String cmd : errCmds) {
                    int[] ex = new int[1];
                    String outText = runSu(cmd, 10, ex);
                    if (outText.trim().length() > 0
                            && !outText.contains("unexpected argument")) {
                        errors.append(outText);
                        break;
                    }
                }
                if (errors.length() == 0) {
                    errors.append("(unavailable via logcat on this device; "
                            + "HOOK STATE above is the primary source)\n");
                }

                StringBuilder out = new StringBuilder(header);
                out.append(diagState);
                out.append(attempts);
                out.append("--- PRIORITY: CANDIDATES / SCENE CALL / BOUNCER / QUERY / "
                        + "SHOWCHANGE / broadcast / INJECTED (")
                   .append(priority.size()).append(" lines) ---\n");
                int priorityBudget = 60000;
                for (String line : priority) {
                    if (priorityBudget <= 0) {
                        out.append("...[priority truncated]\n");
                        break;
                    }
                    out.append(line).append('\n');
                    priorityBudget -= line.length() + 1;
                }
                out.append("--- OTHER logcat AlarmCountdown (tail, lines capped) ---\n");
                int from = Math.max(0, other.size() - 150);
                int otherBudget = 20000;
                for (int i = from; i < other.size() && otherBudget > 0; i++) {
                    String line = other.get(i);
                    if (line.length() > 260) {
                        line = line.substring(0, 260) + "...[line capped]";
                    }
                    out.append(line).append('\n');
                    otherBudget -= line.length() + 1;
                }
                out.append("--- recent SystemUI/Vector errors ---\n")
                   .append(errors);
                out.append("[exit ").append(exit).append("]\n");

                String text = out.toString();
                if (text.length() > 120000) {
                    text = text.substring(0, 120000)
                            + "\n...[truncated tail; hook state + priority complete]...\n";
                }
                final String finalText = text;
                handler.post(new Runnable() {
                    @Override public void run() {
                        diag.setText(finalText);
                        try {
                            ClipboardManager cm = (ClipboardManager)
                                    getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cm != null) {
                                cm.setPrimaryClip(ClipData.newPlainText(
                                        "AlarmCountdown diagnostic", finalText));
                                Toast.makeText(MainActivity.this,
                                        "Diagnostic log copied \u2014 paste it in chat",
                                        Toast.LENGTH_LONG).show();
                            }
                        } catch (Throwable t) {
                            Toast.makeText(MainActivity.this,
                                    "Shown below; copy failed: " + t.getMessage(),
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }).start();
    }

    private void restartSystemUi() {
        if (rootState != 1) {
            Toast.makeText(this, rootState == 2
                    ? "Needs root -- alarms, timers and widgets "
                            + "work without it"
                    : "Still checking root, try again in a moment",
                    Toast.LENGTH_LONG).show();
            return;
        }
        Toast.makeText(this, "Restarting SystemUI\u2026",
                Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override public void run() {
                int[] ex = new int[1];
                runSu("killall com.android.systemui", 5, ex);
                final String msg = ex[0] == 0
                        ? "SystemUI restarting"
                        : "Restart failed -- check the root grant; "
                                + "nothing else is affected";
                handler.post(new Runnable() {
                    @Override public void run() {
                        Toast.makeText(MainActivity.this, msg,
                                Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }
}
