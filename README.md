# Alarm Countdown

A Google Clock alternative with one extra idea: always see how long is left until your next alarm — "Alarm in 7h 26m".

Current version: v3.4.0

## Features

- **Countdown** — time until your next alarm, with position, size, color and behavior settings
- **Alarms** — create your own alarms that ring on the lock screen, with repeat, label, snooze and 10 original alarm tones
- **World** — world clock
- **Timers** — tap Hours / Minutes / Seconds and type; the running timer shows on the lock screen and in the status bar, and rings even if the app is closed
- **Stopwatch** — laps in a clean one-screen layout
- Material 3 design with rounded numbers throughout

## Ways to use it

**No root needed.** Without root or LSPosed it works as a normal clock app: alarms, timers, stopwatch, world clock, in-app countdown and widgets all work. Only the lock-screen overlay is off.

**Pixel + LSPosed (Vector):** enable the module with SystemUI scope only. The countdown appears under the lock-screen date line and hides on the PIN pad, on AOD and after unlock.

**Samsung:** add the countdown widget to the lock screen with Good Lock LockStar, or use it as a home-screen widget. Six minimal widget styles included. No root needed.

Tested on Pixel 9 Pro (Android 17) and Galaxy S24 Ultra.

## Install

Download the APK from the latest release and install it. Allow notifications and exact alarms when asked, so alarms and timers can ring on time.

## Build

`bash build.sh`
