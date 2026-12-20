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
    private TextView chipAlarm;
    private TextView masterSub;
    private TextView diag;
    private TextView previewView;
    private TextView posLabel;
    private TextView sizeLabel;
    private TextView saveStatus;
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
    private static final int C_BG = 0xFF050807;          // near-black green
    private static final int C_CARD = 0xFF0D1512;        // dark section card
    private static final int C_CARD_INNER = 0xFF121A16;  // unselected option
    private static final int C_OUTLINE = 0xFF26332C;     // thin subtle outline
    private static final int C_GREEN = 0xFF0B3D2A;       // selected / hero deep
    private static final int C_GREEN_MID = 0xFF0C4A30;
    private static final int C_PALE_YELLOW = 0xFFE8DC9E;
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
                        new int[]{C_GREEN_MID, C_GREEN, 0xFF04241A});
        g.setCornerRadius(dp(24));
        g.setStroke(Math.max(1, dp(1)), 0xFF1E5C42);
        return g;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(roundedStroke(C_CARD, 24, C_OUTLINE, 1));
        c.setPadding(dp(16), dp(14), dp(16), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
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
        b.setBackground(rounded(C_BADGE, 13));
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
        hero.setPadding(dp(16), dp(16), dp(16), dp(16));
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
        titles.addView(text("Alarm Countdown", 22f, C_WHITE, true));
        TextView caps = text("LOCK SCREEN \u00b7 NO BATTERY DRAIN \u00b7 YOU CONTROL IT",
                9f, C_MINT, true);
        caps.setLetterSpacing(0.04f);
        caps.setSingleLine(true);
        caps.setPadding(0, dp(2), 0, 0);
        titles.addView(caps);
        heroHead.addView(titles);
        hero.addView(heroHead);

        heroStatus = text("", 34f, C_WHITE, true);
        heroStatus.setPadding(0, dp(12), 0, 0);
        hero.addView(heroStatus);
        heroSub = text("", 13.5f, 0xFFD8E6DC, false);
        heroSub.setMaxLines(2);
        heroSub.setPadding(0, dp(2), 0, 0);
        hero.addView(heroSub);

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
        previewBox.setBackground(roundedStroke(0xFF052218, 16, 0xFF1E5C42, 1));
        previewBox.setPadding(dp(12), dp(9), dp(12), dp(11));
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        pbLp.topMargin = dp(12);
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

        sizeLabel = text("", 14f, C_WHITE, false);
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

        posLabel = text("", 14f, C_WHITE, false);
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
        saveStatus = text("", 12.5f, C_MINT, false);
        saveStatus.setPadding(0, dp(12), 0, 0);
        behavior.addView(saveStatus);
        TextView applyNote = text("Changes apply live on the lock "
                + "screen (next lock at the latest) \u2014 no Restart "
                + "SystemUI needed. Saving uses the su grant.",
                12f, C_GREY, false);
        applyNote.setPadding(0, dp(4), 0, 0);
        behavior.addView(applyNote);
        root.addView(behavior);

        // ------------------------------------------------ tools card
        LinearLayout tools = card();
        tools.addView(sectionHeader("\u2301", "Tools",
                "Restart, verify, reset"));
        Button restart = pillButton("Restart SystemUI",
                C_PALE_YELLOW, 0xFF14301F, false);
        restart.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { restartSystemUi(); }
        });
        tools.addView(restart);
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
        TextView note = text("Grant su to Alarm Countdown in KernelSU "
                + "first (needed to save settings + Restart SystemUI). "
                + "Enable the module in Vector, scope: SystemUI only. "
                + "Restarting SystemUI reloads the lock screen without "
                + "a full reboot; screen may blink black for a few "
                + "seconds, temp root and modules stay loaded.\n\n"
                + "SAMSUNG WIDGET (no root, no LSPosed needed): "
                + "Samsung's built-in lock-screen picker (Brief "
                + "widgets) is a curated Samsung-supported list "
                + "-- third-party apps may not appear there at "
                + "all, no setting unlocks them. v3.1 adds widget alternatives (Minimal / Mini / Text / Pill / Green / Clock -- pick in LockStar, remove and re-add to refresh a placed widget) and the "
                + "correct small 2x1 and 1x1 lock-screen sizes, "
                + "so check: long-press lock screen > Widgets. "
                + "If still not listed, the supported route is "
                + "Good Lock > LockStar > tap lock-screen "
                + "preview > Add Widget > Alarm Countdown > "
                + "Save (LockStar lists ordinary app widgets, "
                + "like KWGT). Home-screen widget also works "
                + "(long-press home screen > Widgets). "
                + "It refreshes itself about every "
                + "15 minutes and whenever the alarm changes; "
                + "tap opens this app. The LSPosed overlay is "
                + "the Pixel path; on Samsung the widget is "
                + "the way.",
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
        diag.setText("Diagnostic log will appear here. Test sequence: "
                + "install v3.1, Vector scope SystemUI only, tap "
                + "Restart SystemUI, check the title sits fully below "
                + "the camera hole, lock, wake (countdown on lock "
                + "screen), swipe to PIN (countdown hides), back to "
                + "clock, unlock, then Copy diagnostic log and paste "
                + "it in chat.");
        about.addView(diag);
        root.addView(about);

        final ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(C_BG);
        scroll.setFillViewport(true);
        // Clip scrolled content at the padded bounds so cards never
        // slide under the status icons / camera hole while scrolling.
        scroll.setClipToPadding(true);
        // Fallback padding (status-bar height + 12dp) until the real
        // insets arrive, so the first frame is already clear.
        final int statusBarH;
        int sbh = 0;
        try {
            int resId = getResources().getIdentifier(
                    "status_bar_height", "dimen", "android");
            if (resId != 0) {
                sbh = getResources().getDimensionPixelSize(resId);
            }
        } catch (Throwable t) { /* insets listener will correct it */ }
        statusBarH = sbh;
        scroll.setPadding(dp(12), statusBarH + dp(16), dp(12), dp(24));
        scroll.setOnApplyWindowInsetsListener(
                new View.OnApplyWindowInsetsListener() {
                    @Override public WindowInsets onApplyWindowInsets(
                            View v, WindowInsets insets) {
                        Insets bars = insets.getInsets(
                                WindowInsets.Type.systemBars()
                                        | WindowInsets.Type.displayCutout());
                        Insets cutout = insets.getInsets(
                                WindowInsets.Type.displayCutout());
                        // v2.8 Samsung: taller status bar / centre
                        // camera hole. Never trust a single source:
                        // top = max(system bars, cutout, status_bar
                        // dimen) + 16dp, so the hero/title always sit
                        // fully below the camera hole and status icons.
                        int top = Math.max(bars.top,
                                Math.max(cutout.top, statusBarH)) + dp(16);
                        v.setPadding(dp(12) + bars.left,
                                top,
                                dp(12) + bars.right,
                                bars.bottom + dp(24));
                        return insets;
                    }
                });
        scroll.addView(root);
        setContentView(scroll);
        scroll.requestApplyInsets();
        syncWidgets();
        refresh();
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
        } finally {
            updatingWidgets = false;
        }
        updateLabels();
    }

    private void updateLabels() {
        heroStatus.setText(settings.enabled
                ? "Countdown ON" : "Countdown OFF");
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
                    .apply();
        } catch (Throwable t) { /* local copy only */ }
        saveStatus.setText("Saving\u2026");
        handler.removeCallbacks(saveRunnable);
        handler.postDelayed(saveRunnable, 500L);
    }

    private void writeSettingsViaSu() {
        final String cmd = settings.suWriteCommand();
        new Thread(new Runnable() {
            @Override public void run() {
                String result;
                try {
                    Process p = Runtime.getRuntime().exec(
                            new String[]{"su", "-c", cmd});
                    int code = p.waitFor();
                    result = code == 0
                            ? "Saved \u2713 Applies live on lock screen."
                            : "Save failed (code " + code
                                    + ") \u2014 grant su in KernelSU";
                } catch (Throwable t) {
                    result = "Save failed: " + t.getMessage()
                            + " \u2014 grant su in KernelSU";
                }
                final String msg = result;
                handler.post(new Runnable() {
                    @Override public void run() { saveStatus.setText(msg); }
                });
            }
        }).start();
    }

    @Override protected void onResume() {
        super.onResume();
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
            ss.setSpan(new StyleSpan(Typeface.BOLD), prefixLen,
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
        diag.setText("Collecting log via su\u2026");
        new Thread(new Runnable() {
            @Override public void run() {
                StringBuilder header = new StringBuilder();
                header.append("Alarm Countdown v2.9 diagnostic ")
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
                header.append("\nSettings (app): ").append(settings.describe())
                        .append("\nTest: install v3.1, Vector scope SystemUI, "
                        + "Restart SystemUI, lock, wake, swipe PIN (wait 2s), "
                        + "back, unlock, copy immediately.\n");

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
                String[] scavengeCmds = {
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
                String[] logcatCmds = {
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
                if (raw == null) {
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
                String[] errCmds = {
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
        Toast.makeText(this, "Restarting SystemUI\u2026", Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override public void run() {
                String result;
                try {
                    Process p = Runtime.getRuntime().exec(
                            new String[]{"su", "-c", "killall com.android.systemui"});
                    StringBuilder err = new StringBuilder();
                    BufferedReader r = new BufferedReader(
                            new InputStreamReader(p.getErrorStream()));
                    String line;
                    while ((line = r.readLine()) != null) err.append(line).append('\n');
                    int code = p.waitFor();
                    result = code == 0 ? "SystemUI restarting"
                            : "Failed (code " + code + ") " + err.toString().trim()
                              + " \u2014 grant su in KernelSU";
                } catch (Throwable t) {
                    result = "Failed: " + t.getMessage() + " \u2014 grant su in KernelSU";
                }
                final String msg = result;
                handler.post(new Runnable() {
                    @Override public void run() {
                        Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }
}
