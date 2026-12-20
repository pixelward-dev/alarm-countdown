# Alarm Countdown (Pixel)
Modern libxposed API 101 module for Vector LSPosed. v2.7 (versionCode 18).
Entry: META-INF/xposed/java_init.list -> com.liibaan.alarmcountdown.Hook extends XposedModule.
module.prop min/target 101, staticScope=false, scope.list = com.android.systemui only.
libxposed api jar in libs/ is compileOnly, not dexed into APK.
Build: bash build.sh -> ~/workspace/your_files/AlarmCountdown-Pixel.apk
Behavior: lockscreen-only "Alarm in Xh Ym" under clock, hidden in AOD/doze
and after unlock; alarm-change/TIME_TICK/SCREEN_ON/USER_PRESENT broadcasts
+ minute handler while interactive, plus 100ms bouncer query loop (v2.2 parses getTransitionState)
only while interactive+locked+not unlocked. Settings activity with
Restart SystemUI su button. Hooks fail-silent.
Logging: logcat tag AlarmCountdown AND libxposed log(). Vector Logs screen
does not show libxposed log() output (Vector 2.2), so check logcat:
  adb logcat -s AlarmCountdown
v1.0 legacy de.robv entry failed: VectorLegacyBridge "Failed to load class".
v1.1 loaded but no text/no visible logs. Causes fixed in v1.2:
 1) log() invisible in Vector Logs -> added logcat logging everywhere
    (constructor, onModuleLoaded, onPackageLoaded, onPackageReady,
    per-class found/missing, per-hook, inject, layout bounds, updates).
 2) Superclass walk for onAttachedToWindow resolved to
    View.onAttachedToWindow (global hook); first attaching SystemUI view
    consumed the global duplicate guard, lockscreen never injected.
    v1.2 hooks only exact-class declared ctors/methods, verifies instance
    class, de-dupes per container, injects into KeyguardClockSwitch below
    status area/clock (overlay fallback for blueprint/root/shade hosts).

v1.4 (versionCode 5): v1.3 diagnostic proved legacy keyguard hierarchy is
GONE on Pixel Android 17 (NotificationShadeWindowView legacy_window_root
GONE under SceneWindowRootView scene_window_root VISIBLE/shown). Overlay
now injected as single topmost child of SceneWindowRootView at 36% screen
height, centered; legacy classes are discovery-only (walk parents to scene
root). Strict visibility: interactive && keyguard && alarm && !unlocked
(USER_PRESENT sets unlocked until SCREEN_OFF). Bounds check + self-heal
explicit measure if zero-size. Not device-tested yet.

v1.5 (versionCode 6): polish only. v1.4 worked on device ("Alarm in 7h 26m"
visible) but at 36% height it overlapped the big clock digits inside a dark
box. Overlay moved to 66.5% of screen height (centered just under the
date/alarm line, above fingerprint), background removed (transparent),
white 16sp text with subtle shadow, minimal padding. All v1.4 behavior
kept: SceneWindowRootView overlay, strict visibility (hide on unlock/AOD),
no polling, diagnostic + Restart SystemUI buttons.
Design: two-tone spannable (soft-white "Alarm in " + bold full-white
duration, slightly larger), sans-serif-medium 16sp matching lockscreen
date text, 0.02 letter spacing, soft shadow, transparent background.
No emoji (date line already has alarm icon), no pill/box.

v1.6 (versionCode 7): v1.5 worked on device (clean text under date) but
sat a little over the fingerprint and stayed visible over the PIN pad.
Overlay top margin 66.5% -> 65.2% of screen height. Bouncer/PIN hide,
multi-signal, no polling: (1) hooks on declared show/hide methods of
KeyguardSecurityContainer + controller (startAppear/DisappearAnimation,
setAlpha(float), showPrimarySecurityScreen, onResume/onPause) and any
setBouncerShowing(boolean) on KeyguardStateControllerImpl / panel
controller / CentralSurfacesImpl if present; (2) view observation of
cached security/bouncer container + legacy window root
(alpha/visibility/isShown) evaluated on scene-root pre-draw, layout and
attach events and in updateAll. Effective bouncer = hook OR view state;
transitions logged as "BOUNCER ...". Cleared on SCREEN_OFF/unlock.
Legacy window root shown also hides (covers legacy shade/QS window).
Design/scene overlay/strict visibility/buttons unchanged.

v1.7 (versionCode 8): v1.6 lockscreen position good, PIN still showed
countdown. Diagnostic proved legacy signals dead for Compose PIN:
showPrimarySecurityScreen fired at init only, security alpha 0.0,
legacyRoot GONE, view=false throughout. Removed
showPrimarySecurityScreen from show signals. Added scene-framework
detection: hooks SceneInteractor / SceneContainerRepository /
SceneContainerViewModel changeScene/onSceneChanged/snapToScene/
showOverlay/hideOverlay/replaceOverlay/hideAllOverlays (args parsed
for Bouncer vs Lockscreen/Gone/Shade/...; Android 17 bouncer is
Scenes.Bouncer scene or Overlays.Bouncer overlay), plus
StatusBarKeyguardViewManager.showPrimaryBouncer/hideBouncer and
PrimaryBouncerInteractor/BouncerInteractor show/hide backups.
bouncerScene state kept across SCREEN_OFF (wake may return to PIN),
cleared on USER_PRESENT/unlock and non-bouncer scene changes.
Scene-root hierarchy dump (depth 3, deduped by child-set signature)
on SCREEN_ON (forced), child add/remove, and pre-draw changes.
Log proof: "SCENE CALL ...showOverlay(...Bouncer...)" +
"BOUNCER scene-state -> true" + updateAll bouncer=(... scene=true).

v1.8 (versionCode 9): v1.7 PIN still showed countdown; pasted diagnostic
contained only hide signals (hideOverlay(bouncer) at unlock,
PrimaryBouncerInteractor.hide, hideBouncer) -- PIN-open lines either lost
to the 60k cap/hierarchy spam or the show path uses an unhooked method.
Diagnostic: SCENE CALL/BOUNCER/updateAll/broadcast/INJECTED (+ hooked
lists) first, chronological, consecutive duplicates removed; other lines
tail-only (250, each capped 260 chars); total cap 120k, priority budget
90k; logcat -t 6000. Module log spam deduped: bouncer-views line,
getNextAlarmClock trigger line, updateAll identical signature,
SCENE CALL identical within 2s, no scene-state unchanged lines, hooked
method lists logged once per class.
Detection broadened: ALL SceneInteractor declared scene/overlay/
transition methods (incl. setCurrentScene used by
BouncerInteractor.showOrUnlockDevice; getters/Flow accessors skipped),
KeyguardTransitionRepositoryImpl/Interactor + TransitionInteractor
startTransition/startTransitionTo/emitTransition parsed for
to=PRIMARY_BOUNCER vs to=LOCKSCREEN/GONE (from=/to= aware),
PrimaryBouncer/Bouncer ViewModels, AlternateBouncer/DeviceEntry
interactors, KeyguardBouncerRepository.setPrimaryShow,
KeyguardStateController.notifyPrimaryBouncerShowing(boolean),
PrimaryBouncerCallbackInteractor.dispatchVisibilityChanged(int) /
dispatchStartingToShow/Hide, setPrimaryShowingSoon(true-only).
isBouncerShowing getter only sets true (legacy repo may stay false in
scene mode while PIN is up). Progress transition steps not logged.
Test: install, Restart SystemUI, lock, wake, swipe PIN (wait 2s), back,
unlock, immediately Copy diagnostic log and paste.

v1.9 (versionCode 10): v1.8 hooks fired (SceneInteractor,
PrimaryBouncerInteractor, StatusBarKeyguardViewManager,
KeyguardTransitionRepositoryImpl.emitTransition OFF->LOCKSCREEN) but
the priority log truncated before the PIN test: 728 lines, mostly
already-injected updateAll duplicates (dedupe failed because
lastScene changed each transition step), plus NOT FOUND spam from
onPackageLoaded's wrong classloader. Logging now state-change only:
updateAll logs only when show/bouncer/unlocked/text changes
(SHOWCHANGE when show flips); SCENE CALL only first per
method+normalized args (value= stripped, RUNNING steps unlogged);
bounds/parentchain only on show change; NOT FOUND deferred to
onPackageReady and once per class, suppressed if later found.
Diagnostic priority = SCENE CALL/BOUNCER/SHOWCHANGE/broadcast/
INJECTED, deduped exact+normalized, lines capped; plain updateAll
and NOT FOUND go to tail.
showBouncerOrKeyguard(hideBouncerWhenShowing, isFalsingReset) is
log-only: AOSP decides internally via needsFullscreenBouncer() &&
!dozing, so (true,false)/(false,false) prove nothing. PIN hide
relies on emitTransition/startTransition to=PRIMARY_BOUNCER
(to=LOCKSCREEN restores, to=GONE unlock hides), showOverlay(bouncer),
PrimaryBouncerInteractor.show.
Test: install, Restart SystemUI, lock, wake, swipe PIN (wait 2s),
back, unlock, immediately Copy diagnostic log and paste.

v2.0 (versionCode 11): v1.9 diagnostic decisive -- PIN open produced NO
showOverlay/changeScene/emitTransition-to-PRIMARY_BOUNCER call at all
(SCREEN_ON -> DOZING->LOCKSCREEN, passiveAuthMaySucceedBeforeFullyShowing
Bouncer, then hideOverlay(bouncer) + USER_PRESENT at unlock).
PrimaryBouncerInteractor declares only hide/isFullyShowing (no show);
bouncer Compose container already VISIBLE/shown on lockscreen. New
approach: capture `this` instances in scene/bouncer hooks
(PrimaryBouncerInteractor, StatusBarKeyguardViewManager, SceneInteractor,
SceneContainerRepository, AlternateBouncerInteractor) and on scene-root
pre-draw (only while overlay would show: lastBaseShow cached by
updateAll, not unlocked) reflectively query isFullyShowing() /
primaryBouncerIsOrWillBeShowing() / isBouncerShowing() /
isVisibleState() (StateFlow unwrapped via getValue). Any true hides
overlay in that same pre-draw; all false restores. bouncerQuery included
in bouncerShowing(), cleared on USER_PRESENT, kept across SCREEN_OFF.
Query invocations suppress onSceneCall feedback (getter hooks would set
bouncerScene=true with no false-clear). QUERY snapshot lines (boolean
probes + SceneContainerRepository/SceneInteractor state getters
getTransitionState/getCurrentScene/... log-only) logged on change only
and included in diagnostic priority. Existing scene/transition hooks
kept as backup. No timers/polling; fail-silent, captured instance class
logged once per class.
Test: install, Restart SystemUI, lock, wake, swipe PIN (wait 2s), back,
unlock, immediately Copy diagnostic log and paste. Proof: QUERY predraw
... primary.isFullyShowing=true (or statusbar...=true) ->
bouncerQuery=true, BOUNCER query-state -> true, SHOWCHANGE show=false;
back to clock all false -> query-state -> false, show=true.

v2.2 (versionCode 13): v2.0 diagnostic -- instances captured
(PrimaryBouncerInteractor, StatusBarKeyguardViewManager, SceneInteractor
LegacySceneInteractorImpl, AlternateBouncerInteractor) but ZERO
"QUERY predraw" lines: the scene-root pre-draw listener never fired or
was gated off, query never ran, PIN still showed countdown. Fix query
execution: Handler loop every 100ms (pre-draw kept as extra trigger),
active only while interactive+locked+not unlocked+screen on; started on
SCREEN_ON and updateAll base-show, stopped on USER_PRESENT/USER_UNLOCKED,
SCREEN_OFF, or not-interactive (screenOff flag blocks restart from the
racy SCREEN_OFF updateAll). Each tick queries captured instances
isFullyShowing/primaryBouncerIsOrWillBeShowing/isBouncerShowing/
isVisibleState and evaluates cached bouncer views; hide/show on change.
First QUERY snapshot after each relevant instance capture and each loop
start is force-logged (capture also runs one immediate query; snapshot
no longer gated on lastBaseShow/overlay), loop start/stop logged, and a
tick-numbered snapshot is force-logged every 5s so PIN-time probe values
are proven even if nothing changes. Snapshot includes scene getters
getTransitionState/currentScene/overlays (log-only) for the case all
boolean probes stay false during PIN. Last PIN-hide attempt before
plan B (move countdown up / disable big clock).
Test: install over v2.0, Vector enabled scope SystemUI only, Restart
SystemUI, lock, wake, swipe PIN (wait 2s), back, unlock, immediately
Copy diagnostic log and paste. Proof: "QUERY loop start via ...",
"QUERY loop primary.isFullyShowing=... statusbar...=... sceneRepo... ->
bouncerQuery=...", on PIN a changed snapshot with =true + "BOUNCER
query-state -> true" + SHOWCHANGE show=false; back to clock all-false +
query-state -> false + show=true; "QUERY loop stop via USER_PRESENT".

v2.2 (versionCode 13): v2.1 decisive -- boolean probes ALL false during
PIN (isFullyShowing/primaryBouncerIsOrWillBeShowing/isBouncerShowing/
isVisibleState), but SceneInteractor.getTransitionState() changes:
lockscreen Idle(currentScene=lockscreen, currentOverlays={}) ->
ShowOrHideOverlay(overlay=bouncer, fromOrToScene=lockscreen,
isShowing=true) -> Idle(currentScene=lockscreen,
currentOverlays={OverlayKey(debugName=bouncer)}) while PIN up,
DelegatingShowOrHideOverlay(overlay=bouncer, isShowing=false) on back.
Query loop (100ms, lockscreen-only) now parses getTransitionState()
(reflective fields overlay/isShowing/currentOverlays/currentScene/
fromOrToScene if accessible, else toString): bouncer up if
overlay=bouncer+isShowing=true or Idle currentOverlays contains
bouncer; down if overlay=bouncer+isShowing=false (wins over a
still-listed overlay, so back restores) or Idle with empty/no-bouncer
currentOverlays; unrecognised state keeps previous bouncerQuery.
Scene TRUE hides even with all boolean probes false; scene FALSE
restores when no boolean probe is true. Parsed
"sceneBouncer=... via=..." is FIRST in the QUERY snapshot, uncapped,
so the diagnostic line cap cannot truncate the proof away.
Position/design/buttons/loop unchanged.
Test: install over v2.1, Vector enabled scope SystemUI only, Restart
SystemUI, lock, wake, swipe PIN (wait 2s), back, unlock, immediately
Copy diagnostic log and paste. Proof: lockscreen "QUERY loop
sceneBouncer=false via=sceneInteractor.getTransitionState Idle
currentOverlays no bouncer ... -> bouncerQuery=false"; PIN
"sceneBouncer=true via=... overlay=bouncer+isShowing=true" (then
"Idle currentOverlays contains bouncer") + "BOUNCER query-state ->
true" + SHOWCHANGE show=false; back "sceneBouncer=false via=...
overlay=bouncer+isShowing=false" + query-state -> false + show=true.

v2.3 (versionCode 14): in-app settings (user chose settings before
deciding paid): vertical position slider 30-85% (default 65.2),
text size 12-28sp (default 16), color presets White (default
two-tone) / Green-Yellow clock-match / Soft blue / Warm orange,
hide-on-PIN toggle (default on), show-alarm-time toggle
("Alarm 08:30 \u00b7 in 7h 2m", default off), reset-to-defaults,
live preview. Transport: bundled libxposed 101 jar has
getRemotePreferences for hooked process but no writer-side service
API, so app writes Settings.Global keys alarmcountdown_* via its
KernelSU su grant (debounced, all keys one command) + local
SharedPreferences copy; Hook re-reads throttled (400ms) in
updateAll + 100ms query loop, applies position/size/style live on
lock screen, logs SETTINGS active/changed. Defaults exactly v2.2,
so unreadable settings = no regression. No Restart SystemUI
needed for settings (stated in app UI). Not device-tested yet.

v2.4 (versionCode 15): app icon + Material 3 redesign (user asked
"App icon, and design material 3 like the adblock app"). Adaptive icon
(mipmap-anydpi-v26 ic_launcher/ic_launcher_round): vector background
(deep indigo + tonal glows), foreground alarm clock in a yellow
countdown ring with green end-dot, monochrome themed-icon layer.
Settings activity hand-rolled M3 (no Material library in build):
dynamic system colors (system_accent/neutral, dark/light follows
system), icon badge + large title header, primary-container hero card
(next alarm + dark lock-screen preview), 24dp tonal cards
(Appearance sliders + filter-chip color styles, Behavior M3 switch
rows, Actions filled/tonal pill buttons, About + monospace diagnostic
box). All v2.3 settings/defaults/live-apply and hook/PIN-hide
unchanged.

v2.5 (versionCode 16): WardhereAdBlock-style Material 3 redesign
(user shared that screenshot -- designed with ChatGPT -- and asked
for that exact style). Always-dark green-tinted theme: near-black
green background, ~32dp rounded cards with thin outlines, deep-green
gradient hero (icon badge, "Alarm Countdown" + mint caps subtitle
"LOCK SCREEN / NO BATTERY DRAIN / YOU CONTROL IT", huge
"Countdown ON/OFF", next-alarm subtitle, pill chips Pixel 9 Pro /
SystemUI only / Alarm HH:mm, lock-screen preview, big outlined
switch pill "Countdown / Active -- tap to turn off"), section cards
with olive icon badge + bold title + grey subtitle, color styles as
2x2 selectable option cards (selected = deep green fill + pale-yellow
border + check top-right), text-size segmented pill (Small/Default/
Large/XL presets 14/16/19/22sp, selected = pale-yellow pill dark
text) + fine size/position sliders, Behavior switch pills, Tools
(pale-yellow Restart SystemUI, green Copy diagnostic, outlined
Reset), About + diagnostic box. New real master toggle: Settings
alarmcountdown_enabled (default on) via Settings.Global + su like
other settings; Hook lastBaseShow respects it, query loop keeps
running while locked so re-enabling applies live. Icon background
recoloured deep green to match hero. All v2.3/v2.4 settings,
defaults (65.2%, 16sp, White, hide-on-PIN on, show-time off),
live-apply and PIN-hide unchanged.
Test: install over v2.4, Vector enabled scope SystemUI only, open
app (Wardhere look, Countdown ON hero), tap style card + size
segment, toggle master off/on, lock/wake (look + master respected,
no restart), swipe PIN (hides), back, unlock, Copy diagnostic log.
Proof: SETTINGS changed ... enabled=true/false in priority log.

v2.7 (versionCode 18): compact Wardhere UI. v2.5 hero took the
whole screen on device (user screenshot: "Need more compact"), so
hero/section/style-card paddings, type sizes, badge sizes, chips,
preview and switch rows are tightened (status 44->34sp, title
25->22sp, section title 21->18sp, cards 32->24dp radius) aiming
for hero + Style on one screen at Wardhere density. Identity,
settings, defaults, live-apply, master toggle, PIN-hide and icon
unchanged.

v2.7 (versionCode 18): window-insets fix. User screenshot of v2.6:
hero/title sat too high, status-bar time overlapped the app icon
("needs to be under camera whole"). Cause: targetSdk 35 enforces
edge-to-edge but content only had 12dp top padding. Fix:
setDecorFitsSystemWindows(false), transparent system bars, and
WindowInsets (systemBars | displayCutout) applied as ScrollView
padding (top = inset + 12dp, bottom = inset + 24dp, sides =
inset + 12dp) with clipToPadding so scrolled cards stay below the
status icons/camera hole; status_bar_height fallback for first
frame. Compact v2.6 layout, settings, PIN-hide and icon unchanged.

v2.8 (versionCode 19): Samsung Galaxy S24 Ultra / OneUI support.
User tested v2.5 on S24: hero collided with camera hole/status bar
(that build predated the v2.7 insets fix), countdown absent on
lockscreen, diagnostic had zero module lines because Samsung's
logcat wrapper rejects standard syntax ("unexpected argument '-d'
... Usage: logcat <COMMAND>") -- zero lines was a logcat failure,
not proof the module did not load. Fixes: (1) insets top =
max(systemBars, displayCutout, status_bar_height dimen) + 16dp,
device chip now shows Build.MODEL instead of hard-coded Pixel 9 Pro;
(2) OneUI injection: discovery targets broadened (shade window both
packages, NotificationPanelView both packages, PanelView,
StatusBarWindowView, stack scroll layout, KeyguardStatusView,
KeyguardBottomAreaView); chooseRoot keeps Pixel SceneWindowRootView
first priority, else scores ancestors (shown/attached/visible/
full-screen/known names; GONE, alpha~0, scroll layout, PIN security
container penalised) and injects into best root; overlay moves if a
scene root appears later, never leaves scene/shown root for a worse
one; query loop re-ensures roots ~2s while base-show but overlay
missing/not shown; generic Margin/LinearLayout params + X/Y centring
for non-Frame/Relative OneUI roots; bouncer view matching broadened
(class suffix / id contains) with on-screen rect requirement;
hierarchy listener only on Pixel scene root so OneUI panel listener
is not clobbered. (3) Diagnostic without logcat: hook writes
Settings.Global alarmcountdown_diag_{state,target,show,scene,
candidates} (throttled, on inject/show-change/SCREEN_ON); app header
now includes manufacturer/model/device/Android/sdk/fingerprint and
prints HOOK STATE first; logcat fallback chain (logcat -d,
/system/bin/logcat -d, logcat -t 1000, /system/bin/logcat -t 1000,
logcat -d -s) with per-attempt exit/line counts, logcat --help
capture + su settings-get fallback if all fail, hard timeouts.
CANDIDATES ancestor chains (class/id/vis/alpha/shown/attached/bounds,
deduped) logged + stored for next iteration if still invisible.
Not device-tested yet. S24 test: install v2.8, Vector enabled scope
SystemUI only, grant su, Restart SystemUI, lock, wake (countdown?),
swipe PIN wait 2s (hides?), back, unlock, Copy diagnostic log.
Proof lines: HOOK STATE target=...NotificationShadeWindowView or
NotificationPanelView shown=true, CANDIDATES chain, INJECTED,
SHOWCHANGE show=true; if state=null module not loaded/scope wrong.

v2.9 (versionCode 20): Samsung widget is the preferred Samsung
path (user: no LSPosed/root needed there); LSPosed overlay stays
the Pixel path. CountdownWidget AppWidgetProvider,
widgetCategory home_screen|keyguard + initialKeyguardLayout +
Samsung com.samsung.android.appwidget.provider meta
(display="sub_screen", only value Samsung documents, Flex
Window). Wardhere green RemoteViews "Alarm in Xh Ym" + next
alarm, tap opens app. Refresh: ~15min inexact ELAPSED_REALTIME
repeat (onEnabled/onUpdate, cancelled onDisabled), next-alarm
change, updatePeriodMillis 30min backstop, MainActivity resume.
SCREEN_ON/TIME_TICK not manifest-receivable. Add: long-press
lockscreen > Widgets, else Good Lock LockStar / home widget.
Diag channel 2: hook explicit-broadcasts diag to DiagReceiver
(prefs history) on load/inject/show-change, logging
Settings.Global putString result + broadcast result; context
obtained early via ActivityThread.currentApplication (was only
set on injection, so load-but-no-inject wrote nothing).
Diagnostic su scavenging: /data/adb/lspd/log + /data/misc/lspd
grep, /data/adb/modules list, toybox/busybox logcat first
(S24 logcat = KernelSU CLI).

v3.0 (versionCode 21): Samsung lockscreen picker research verdict.
Native OneUI picker = "Brief widgets" (ex-FaceWidget), curated
Samsung-supported list; Samsung support: "apps supported may vary
over time, added/removed/updated". No public third-party
registration/meta-data exists for it. com.samsung.android.
appwidget.provider + display="sub_screen" is Flip Flex Window
(cover screen) only, documented by Samsung Developer. Standard
widgetCategory="keyguard" alone does not list (v2.9 proof on
S24: picker showed only Battery/Calendar/Camera/Clock/Device
care/Gallery/Interpreter/Reminder/Weather). BUT lock slots are
only 1x1 (~68x68dp) and 2x1 (~154x68dp); v2.9 widget was
180x80dp target 3x2, too big to list regardless (Crypto AOD dev,
One UI 8.5 testing: 3x1/4x1 registered but never appeared).
v3.0 best-effort: dedicated keyguard-only providers
CountdownWidgetLock2x1 (min 110x40, target 2x1) and
CountdownWidgetLock1x1 (min 40x40, target 1x1), transparent
single-tone layouts (OneUI draws pill bg, monochrome), preview
layout+image, Samsung meta kept. Home widget unchanged.
Supported third-party route = Good Lock LockStar (Samsung's own
module): lists ordinary home widgets (KWGT etc.), Add Widget >
Alarm Countdown > Save; not_keyguard would opt out, we do not.
If v3.0 still absent from native picker, that confirms
whitelist-only; use LockStar. Pixel LSPosed path unchanged.

v3.1 (versionCode 22): Samsung-minimal widget redesign + alternatives.
LockStar showed the widget but user wanted Samsung/minimal design and
more alternatives. Six pickable providers, all update together
(refreshAll covers all): "Alarm Countdown · Minimal" (transparent
2x1, white outline alarm icon + bold "7h 2m" + grey "Alarm 08:30"),
"· Mini" (transparent 1x1, icon/duration/time stacked), "· Text"
(single transparent line "Alarm in 7h 2m", 3x1), "· Pill" (dark
translucent pill #59000000, icon+countdown, 2x1), "· Green"
(Wardhere green home 3x2, kept), "· Clock" (transparent green/yellow
clock-match text, 2x1). New white outline vector ic_widget_alarm
replaces emoji. Lock layouts have no background (OneUI/LockStar draws
the pill); Minimal/Mini category widened to home_screen|keyguard so
LockStar/home pickers list them. Preview layouts = widget layouts.
Updates/Pixel LSPosed/settings unchanged. Placed widgets keep old
layout until removed and re-added in LockStar.
