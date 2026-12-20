# Alarm Countdown

**See time until your alarm, without unlocking.** Wake the phone and the
lock screen shows `Alarm in 7h 26m` — no unlock, no opening the Clock app,
no mental math at 2am.

## Honest disclosure: built with AI

This project was built by **Liibaan** together with **Hana**, his AI
assistant (Muse by Meta). Liibaan directed the work, chose the design,
and tested every build on his own phones; Hana wrote the code with him,
overnight, build by build, from his screenshots and diagnostic logs.
That is stated plainly here and in the XDA post — no pretending otherwise.

## Features

### Pixel — LSPosed / Vector module
- `Alarm in Xh Ym` under the lockscreen date line, no box, clear of the
  fingerprint area
- Hides on the PIN pad, after unlock, and in AOD/doze
- No polling while the screen is off — broadcasts + a minute tick only
  while the lockscreen is awake, so no battery drain
- Modern libxposed API 101 module, scope `com.android.systemui` only
- Settings: vertical position, text size, color styles
  (White / Green-Yellow / Soft blue / Warm orange), hide-on-PIN toggle,
  show alarm time, master on/off, reset to defaults — applied live
- In-app **Restart SystemUI** and **Copy diagnostic log** buttons,
  no terminal needed

### Samsung — lockscreen widget, no root
- Six minimal Samsung-style widget alternatives: **Minimal, Mini, Text,
  Pill, Green, Clock**
- Added via Good Lock **LockStar** (Samsung's native lockscreen widget
  picker is whitelist-only, so Alarm Countdown does not appear there —
  LockStar lists it). Home-screen widget works too.
- No root, no LSPosed needed for the widget path; updates on alarm
  change and roughly every 15 minutes

### App
- Compact Material 3 design, adaptive alarm-clock-in-ring icon
  (themed-icon ready), live lockscreen preview in settings

## Install

### Pixel (LSPosed)
1. Install the APK from Releases.
2. Enable **Alarm Countdown** in Vector/LSPosed, scope **SystemUI only**.
3. Open the app, grant su if asked, tap **Restart SystemUI**.
4. Lock the phone, wake it without unlocking — countdown is under the
   date line. Swipe to PIN: it disappears.

### Samsung (widget)
1. Install the APK.
2. Good Lock → **LockStar** → tap the lock-screen preview →
   **Add Widget** → Alarm Countdown → pick a style (Minimal/Mini/Text/
   Pill/Green/Clock) → position → Save.
3. Lock and wake to check. Home-screen widget: long-press home →
   Widgets → Alarm Countdown.

## Tested devices

| Device | Path | Result |
|---|---|---|
| Pixel 9 Pro, Android 17, Vector, temp root (bootloader locked) | LSPosed overlay | Working, incl. PIN hide |
| Galaxy S24 Ultra (SM-S928U1), Android 17 | LockStar widget | Working (Mini style) |

Other devices are untested. If it doesn't work on yours, the in-app
**Copy diagnostic log** output in an issue helps far more than
"doesn't work".

## Screenshots

<!-- Add screenshots here: Pixel lockscreen + PIN hide, S24 LockStar widget, settings app -->
_Placeholders — screenshots to be added in `screenshots/`._

## Build

Requirements: JDK 17, Android SDK build-tools (aapt2, d8, zipalign,
apksigner) and an `android.jar` (API 35 used for releases).

```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_BUILD_TOOLS=/path/to/android-sdk/build-tools/<version>
export ANDROID_JAR=/path/to/android-sdk/platforms/android-35/android.jar
bash build.sh        # produces build/AlarmCountdown.apk (debug-signed)
```

`libs/libxposed-api-101.jar` is compile-only; the framework provides
those classes at runtime and they are not dexed into the APK.
A debug keystore is generated locally on first build and is
git-ignored — never commit a real signing key.

## License

MIT — see [LICENSE](LICENSE).
