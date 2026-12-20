package com.liibaan.alarmcountdown;

import android.app.AlarmManager;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.AttributeSet;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

import io.github.libxposed.api.XposedInterface;
import io.github.libxposed.api.XposedModule;

/**
 * AlarmCountdown v2.2: "Alarm in Xh Ym" on the lock screen.
 *
 * v1.3 diagnostic log (Pixel 9 Pro, Android 17, Vector 2.2) proved the
 * module, hooks, alarm reading and text all worked, but every injected
 * TextView had bounds [0,0-0,0] shown=false. Parent chain was:
 *   KeyguardRootView (VISIBLE, shown=false, only our TextView inside)
 *     -> NotificationShadeWindowView legacy_window_root (GONE)
 *       -> SceneWindowRootView scene_window_root (VISIBLE, shown=true)
 * So the legacy keyguard hierarchy is dead/GONE on this build; the real
 * lock screen clock is Compose/scene-based under SceneWindowRootView.
 *
 * v1.4 therefore injects exactly ONE overlay TextView directly into
 * SceneWindowRootView as its topmost child. v1.4 worked on device at
 * 36% height but overlapped the big clock digits with a dark box;
 * v1.5 polish moved it under the date/alarm line, removed the
 * background box, white 16sp text with a subtle shadow. v1.6 nudges
 * it up to ~65.2% (clear of the fingerprint) and hides it while the
 * PIN/bouncer is up (it sat over the PIN pad). v1.6 legacy bouncer
 * signals never fired for the real PIN: showPrimarySecurityScreen
 * fired once at SystemUI init (false positive), security container
 * alpha stayed 0.0, legacy root stayed GONE, view=false throughout,
 * yet PIN showed the countdown. The Android 17 PIN is the scene
 * framework bouncer (Scenes.Bouncer scene / Overlays.Bouncer overlay,
 * Compose under SceneWindowRootView). v1.7 therefore hooks
 * SceneInteractor/SceneContainerRepository scene+overlay changes
 * (changeScene/onSceneChanged/snapToScene/showOverlay/hideOverlay/
 * replaceOverlay, args parsed for "Bouncer" vs Lockscreen/Gone/...)
 * plus StatusBarKeyguardViewManager.showPrimaryBouncer/hideBouncer
 * and PrimaryBouncerInteractor.show/hide as backup. Legacy signals
 * kept except showPrimarySecurityScreen (init false positive).
 * Scene-root child hierarchy is dumped (deduped by signature) on
 * SCREEN_ON and whenever the child set changes. v1.7 PIN still showed
 * the countdown and the pasted diagnostic contained only hide signals
 * (hideOverlay(bouncer) at unlock, PrimaryBouncerInteractor.hide,
 * hideBouncer) -- either the 60k diagnostic cap/hierarchy spam dropped
 * the PIN-open lines, or the show path uses a method v1.7 did not
 * hook. v1.9 therefore (a) prioritizes SCENE CALL/BOUNCER/updateAll/
 * broadcast/INJECTED lines first in the copied diagnostic, caps
 * hierarchy dumps, raises the cap, and dedupes repeated module logs;
 * (b) broadens show detection: ALL SceneInteractor declared
 * scene/overlay/transition methods (incl. setCurrentScene, which
 * BouncerInteractor.showOrUnlockDevice uses), KeyguardTransition
 * Repository/Interactor startTransition/emitTransition parsed for
 * to=PRIMARY_BOUNCER, TransitionInteractor.startTransitionTo,
 * PrimaryBouncer/Bouncer ViewModels, DeviceEntry/bouncer interactors,
 * KeyguardBouncerRepository.setPrimaryShow,
 * KeyguardStateController.notifyPrimaryBouncerShowing(boolean) and
 * PrimaryBouncerCallbackInteractor.dispatchVisibilityChanged(int).
 * Hooked method lists are logged once per class.
 * v1.9: v1.8 hooks fired but the priority log truncated before the
 * PIN test (728 lines, mostly already-injected updateAll duplicates;
 * dedupe failed because lastScene changed every transition step).
 * Logging is now state-change only: updateAll logs only when
 * show/bouncer/unlocked/text changes (SHOWCHANGE when show flips),
 * SCENE CALL logs only first per method+normalized args (transition
 * value= stripped, RUNNING steps not logged), bounds/parentchain
 * only on show change, NOT FOUND deferred to onPackageReady (the
 * onPackageLoaded classloader is wrong) and logged once per class.
 * showBouncerOrKeyguard(hideBouncerWhenShowing, isFalsingReset) is
 * log-only: AOSP decides internally via needsFullscreenBouncer(),
 * so neither (true,false) nor (false,false) proves PIN is up; rely
 * on emitTransition to=PRIMARY_BOUNCER / showOverlay(bouncer) /
 * PrimaryBouncerInteractor.show instead.
 * v2.0: v1.9 diagnostic was decisive -- PIN open produced NO
 * showOverlay/changeScene/emitTransition-to-PRIMARY_BOUNCER call at
 * all (SCREEN_ON -> DOZING->LOCKSCREEN, passiveAuthMaySucceed...,
 * then hideOverlay(bouncer) + USER_PRESENT at unlock).
 * PrimaryBouncerInteractor declares only hide/isFullyShowing (no
 * show); the bouncer Compose container is already VISIBLE/shown in
 * the hierarchy on the lockscreen. So v2.0 captures `this` instances
 * in the scene/bouncer hooks (PrimaryBouncerInteractor,
 * StatusBarKeyguardViewManager, SceneInteractor,
 * SceneContainerRepository, ...) and, on scene-root pre-draw while
 * the overlay would show, reflectively queries
 * isFullyShowing()/primaryBouncerIsOrWillBeShowing()/
 * isBouncerShowing(). Any true hides the overlay in that same
 * pre-draw; all false restores it. Scene state getters
 * (getTransitionState etc., Flow unwrapped via getValue) are logged
 * in QUERY snapshot lines on change only, so PIN vs lockscreen
 * values are visible even if the boolean queries stay false.
 * Query invocations suppress onSceneCall (the getter hooks would
 * otherwise set bouncerScene=true with no false-clear path).
 * Existing scene/transition hooks kept as backup.
 * v2.1: v2.0 diagnostic showed instances captured but ZERO
 * "QUERY predraw" lines -- the scene-root pre-draw listener never
 * fired (or was gated off), so the query never ran and PIN still
 * showed the countdown. The query now runs on a Handler loop every
 * 100ms, active only while interactive + keyguard + not unlocked +
 * screen on (started on SCREEN_ON / updateAll show-state, stopped
 * on USER_PRESENT / SCREEN_OFF / not-interactive). Pre-draw kept as
 * an extra trigger. First QUERY snapshot after each relevant
 * instance capture and each loop start is force-logged, and loop
 * start/stop are logged, so the diagnostic proves execution. If
 * all boolean probes stay false during PIN, the snapshot's scene
 * getters (getTransitionState/currentScene/overlays) show what
 * state SystemUI actually reports.
 * v2.2: v2.1 decisive -- boolean probes ALL false during PIN, but
 * SceneInteractor.getTransitionState() changes: lockscreen
 * Idle(currentScene=lockscreen, currentOverlays={}) ->
 * ShowOrHideOverlay(overlay=bouncer, fromOrToScene=lockscreen,
 * isShowing=true) -> Idle(currentScene=lockscreen,
 * currentOverlays={OverlayKey(debugName=bouncer)}) while PIN up,
 * DelegatingShowOrHideOverlay(overlay=bouncer, isShowing=false)
 * on back. Query loop now parses that state (reflective fields
 * if accessible, else toString): bouncer up if overlay=bouncer
 * with isShowing=true, or Idle currentOverlays contains bouncer;
 * down if isShowing=false or Idle with empty/no-bouncer overlays.
 * Parsed sceneBouncer result is first in the QUERY snapshot so
 * the diagnostic line cap cannot truncate it away.
 * Legacy classes are hooked
 * only as discovery paths: from any of them we walk up the parent chain
 * to find the scene root. No legacy injection (unless the scene class
 * does not exist at all on some older build), so no duplicates.
 *
 * Visibility is strict: interactive (not AOD/doze) && keyguard showing
 * && alarm exists && not unlocked. USER_PRESENT sets an explicit
 * unlocked flag (v1.3 log showed keyguardShowing still true at
 * USER_PRESENT, which would have left an overlay over the home screen);
 * SCREEN_OFF clears it. No polling except the v2.1 bouncer query
 * loop (100ms, only while interactive+locked+not unlocked):
 * alarm-change / TIME_TICK / SCREEN_ON/OFF / USER_PRESENT
 * broadcasts plus a minute-boundary handler only while interactive.
 * v2.8 Samsung/OneUI: SceneWindowRootView may be absent or unused;
 * root selection keeps Pixel scene root first priority, else picks
 * the best shown/full-screen SystemUI ancestor (shade window /
 * notification panel / keyguard root), moves the overlay if a
 * better (scene/shown) root appears, logs CANDIDATES chains, and
 * writes diagnostic state to Settings.Global so the app can read
 * it without logcat (Samsung logcat wrapper rejects -d).
 */
public class Hook extends XposedModule {

    private static final String TAG = "AlarmCountdown";
    private static final String VIEW_TAG = "alarm_countdown_tv";
    private static final String SCENE_ROOT =
            "com.android.systemui.scene.ui.view.SceneWindowRootView";
    /** Fraction of screen height for overlay top margin: just under the
     *  date/alarm line (~64%), clear of the fingerprint (~72%). */
    private static final float TOP_FRACTION = 0.652f;

    /** v2.3 user settings; defaults = exact v2.2 behavior. Read
     *  live from Settings.Global (app writes via su), throttled. */
    private static volatile AlarmSettings settings = new AlarmSettings();
    private static volatile long lastSettingsReadMs;
    private static volatile boolean settingsLogged;

    /** Re-read settings (max ~2.5x/s). Returns true if changed. */
    private static boolean refreshSettings() {
        long now = System.currentTimeMillis();
        if (now - lastSettingsReadMs < 400L) return false;
        lastSettingsReadMs = now;
        if (appContext == null) return false;
        AlarmSettings fresh = AlarmSettings.readGlobal(appContext, settings);
        if (fresh.sameAs(settings)) {
            if (!settingsLogged) {
                settingsLogged = true;
                xlog("AlarmCountdown SETTINGS active " + fresh.describe());
            }
            return false;
        }
        settings = fresh;
        settingsLogged = true;
        xlog("AlarmCountdown SETTINGS changed " + fresh.describe());
        return true;
    }

    private static Hook self;
    private static final Set<ClassLoader> INSTALLED_CLS =
            Collections.newSetFromMap(new IdentityHashMap<ClassLoader, Boolean>());
    private static final Set<View> HOSTS =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    private static final Set<View> LISTENING =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    private static boolean sceneClassFound;
    /** Classes not found via onPackageLoaded's (wrong) classloader;
     *  only reported if still missing at onPackageReady. */
    private static final Set<String> PENDING_NOT_FOUND = new HashSet<String>();
    private static final Set<String> NOT_FOUND_LOGGED = new HashSet<String>();
    private static final Set<String> FOUND_CLASSES = new HashSet<String>();
    private static final Set<String> HOOKED_LIST_LOGGED = new HashSet<String>();
    private static final Set<String> HOST_LOG_ONCE = new HashSet<String>();

    private static void logNotFound(String kind, String name, boolean authoritative) {
        synchronized (PENDING_NOT_FOUND) {
            if (FOUND_CLASSES.contains(name)) return;
            if (!authoritative) { PENDING_NOT_FOUND.add(name); return; }
            PENDING_NOT_FOUND.remove(name);
            if (!NOT_FOUND_LOGGED.add(name)) return;
        }
        xlog("AlarmCountdown " + kind + " class NOT FOUND " + name);
    }

    private static void markFound(String name) {
        synchronized (PENDING_NOT_FOUND) {
            FOUND_CLASSES.add(name);
            PENDING_NOT_FOUND.remove(name);
        }
    }

    private static boolean logOnce(Set<String> set, String key) {
        synchronized (set) { return set.add(key); }
    }

    /** Discovery hosts. Pixel: inject into scene root. Samsung/OneUI
     *  (v2.8): scene root may be absent/unused, so also discover the
     *  shade window / notification panel / keyguard roots and pick
     *  the best shown full-screen ancestor (see chooseRoot). */
    private static final String[] TARGETS = {
            SCENE_ROOT,
            "com.android.systemui.shade.NotificationShadeWindowView",
            "com.android.systemui.statusbar.phone.NotificationShadeWindowView",
            "com.android.systemui.keyguard.ui.view.KeyguardRootView",
            "com.android.systemui.shade.NotificationPanelView",
            "com.android.systemui.statusbar.phone.NotificationPanelView",
            "com.android.systemui.statusbar.phone.PanelView",
            "com.android.systemui.statusbar.phone.StatusBarWindowView",
            "com.android.systemui.shade.NotificationStackScrollLayout",
            "com.android.systemui.statusbar.notification.stack.NotificationStackScrollLayout",
            "com.android.systemui.keyguard.KeyguardStatusView",
            "com.android.keyguard.KeyguardStatusView",
            "com.android.systemui.statusbar.phone.KeyguardBottomAreaView",
            "com.android.keyguard.KeyguardClockSwitch",
            "com.android.keyguard.KeyguardSecurityContainer",
    };

    /**
     * Classes whose declared bouncer show/hide methods we hook by name
     * (whichever exist on this build; missing ones are logged, harmless).
     * The PIN pad is the legacy KeyguardSecurityContainer (alpha 0.0 at
     * rest in the v1.3 log) hosted by the scene bouncer overlay, driven
     * by its controller's appear/disappear/setAlpha.
     */
    private static final String[] BOUNCER_HOOK_CLASSES = {
            "com.android.keyguard.KeyguardSecurityContainer",
            "com.android.keyguard.KeyguardSecurityContainerController",
            "com.android.systemui.keyguard.ui.viewmodel.KeyguardSecurityContainerViewModel",
            "com.android.systemui.statusbar.policy.KeyguardStateControllerImpl",
            "com.android.systemui.shade.NotificationPanelViewController",
            "com.android.systemui.statusbar.phone.CentralSurfacesImpl",
            "com.android.systemui.bouncer.domain.interactor.PrimaryBouncerCallbackInteractor",
            "com.android.systemui.keyguard.domain.interactor.PrimaryBouncerCallbackInteractor",
            "com.android.systemui.keyguard.data.repository.KeyguardBouncerRepositoryImpl",
            "com.android.systemui.bouncer.data.repository.KeyguardBouncerRepositoryImpl",
            "com.android.systemui.bouncer.data.repo.BouncerRepository",
            "com.android.systemui.bouncer.data.repository.BouncerRepository",
    };

    /** Method names that mean "bouncer/PIN is coming up". */
    // NOTE: showPrimarySecurityScreen deliberately NOT here: v1.6 log
    // proved it fires at SystemUI init/injection, not when PIN opens.
    private static final String[] BOUNCER_SHOW_METHODS = {
            "startAppearAnimation", "showBouncer", "onResume",
            "showPrimaryBouncer", "forceShow", "showOrUnlockDevice",
            "dispatchStartingToShow",
    };
    /** Method names that mean "bouncer/PIN is going away". */
    private static final String[] BOUNCER_HIDE_METHODS = {
            "startDisappearAnimation", "hideBouncer", "onPause",
            "hidePrimaryBouncer", "dismissBouncer", "dispatchStartingToHide",
    };

    /**
     * Scene-framework classes (Android 17 flexiglass). Bouncer is a
     * scene (Scenes.Bouncer) in older flexiglass and an overlay
     * (Overlays.Bouncer) in newer; both go through SceneInteractor /
     * SceneContainerRepository. StatusBarKeyguardViewManager and
     * PrimaryBouncerInteractor are backup show/hide signals.
     */
    private static final String[] SCENE_HOOK_CLASSES = {
            "com.android.systemui.scene.domain.interactor.SceneInteractor",
            "com.android.systemui.scene.data.repository.SceneContainerRepository",
            "com.android.systemui.scene.ui.viewmodel.SceneContainerViewModel",
            "com.android.systemui.statusbar.phone.StatusBarKeyguardViewManager",
            "com.android.systemui.bouncer.domain.interactor.PrimaryBouncerInteractor",
            "com.android.systemui.keyguard.domain.interactor.PrimaryBouncerInteractor",
            "com.android.systemui.bouncer.domain.interactor.BouncerInteractor",
            "com.android.systemui.bouncer.domain.interactor.AlternateBouncerInteractor",
            "com.android.systemui.keyguard.domain.interactor.AlternateBouncerInteractor",
            "com.android.systemui.keyguard.data.repository.KeyguardTransitionRepositoryImpl",
            "com.android.systemui.keyguard.data.repository.KeyguardTransitionRepository",
            "com.android.systemui.keyguard.domain.interactor.KeyguardTransitionInteractor",
            "com.android.systemui.keyguard.domain.interactor.TransitionInteractor",
            "com.android.systemui.bouncer.ui.viewmodel.PrimaryBouncerViewModel",
            "com.android.systemui.keyguard.ui.viewmodel.PrimaryBouncerViewModel",
            "com.android.systemui.bouncer.ui.viewmodel.BouncerViewModel",
            "com.android.systemui.keyguard.ui.viewmodel.BouncerViewModel",
            "com.android.systemui.deviceentry.domain.interactor.DeviceEntryInteractor",
            "com.android.systemui.deviceentry.domain.interactor.DeviceEntryBouncerInteractor",
            "com.android.systemui.bouncer.domain.interactor.DeviceEntryInteractor",
    };
    private static final String[] SCENE_METHODS = {
            "changeScene", "onSceneChanged", "snapToScene", "setCurrentScene",
            "setScene", "transitionTo", "onSceneTransition",
            "showOverlay", "hideOverlay", "replaceOverlay", "hideAllOverlays",
            "showPrimaryBouncer", "showBouncer", "hideBouncer",
            "hidePrimaryBouncer", "dismissBouncer", "forceShow",
            "showOrUnlockDevice", "show", "hide",
            "startTransition", "updateTransition", "onTransition",
            "startTransitionTo", "sendTransitionStep", "emitTransition",
            "setShowing", "setIsShowing", "setVisible",
            "setBouncerShowing", "notifyPrimaryBouncerShowing",
            "setPrimaryBouncerShowing", "setPrimaryShow",
            "dispatchVisibilityChanged", "dispatchStartingToShow",
            "dispatchStartingToHide",
    };

    private static WeakReference<TextView> overlayRef;
    private static WeakReference<ViewGroup> sceneRootRef;
    private static BroadcastReceiver receiver;
    private static Context appContext;
    /** Explicit unlock state: true after USER_PRESENT until SCREEN_OFF. */
    private static volatile boolean unlocked;
    /** Bouncer/PIN up, per method hooks. Cleared on SCREEN_OFF/unlock. */
    private static volatile boolean bouncerHook;
    /** Bouncer/PIN (or legacy shade window) up, per view observation. */
    private static volatile boolean bouncerView;
    /** Bouncer/PIN up, per scene-framework scene/overlay state. */
    private static volatile boolean bouncerScene;
    private static volatile String lastSceneEvent = "none";
    /** Bouncer/PIN up, per pre-draw reflective query of captured
     *  PrimaryBouncerInteractor/StatusBarKeyguardViewManager instances. */
    private static volatile boolean bouncerQuery;
    /** Overlay would show ignoring bouncer state (text+interactive+
     *  keyguard+!unlocked), cached by updateAll for the pre-draw gate. */
    private static volatile boolean lastBaseShow;
    /** True while we reflectively invoke query getters, so their hooks
     *  do not feed back into onSceneCall state. */
    private static volatile boolean queryingBouncer;
    /** Captured `this` instances from scene/bouncer hooks, by class. */
    private static final Map<String, WeakReference<Object>> CAPTURED =
            new HashMap<String, WeakReference<Object>>();
    private static final Set<String> CAPTURE_LOG_ONCE = new HashSet<String>();
    private static final Map<String, Method> QUERY_METHODS =
            new HashMap<String, Method>();
    private static final Set<String> QUERY_METHOD_MISSING =
            new HashSet<String>();
    private static String lastQuerySnapshot;
    /** Force-log next QUERY snapshot (after capture / loop start). */
    private static volatile boolean forceNextQueryLog;
    /** True between SCREEN_OFF and SCREEN_ON; blocks loop restart
     *  from the racy SCREEN_OFF updateAll (interactive still true). */
    private static volatile boolean screenOff;
    private static volatile boolean queryLoopRunning;
    private static int queryTick;
    private static final Object QUERY_LOOP_LOCK = new Object();
    private static String lastSceneChildrenSignature;
    /** Cached bouncer-related views found in the scene tree. */
    private static WeakReference<View> securityContainerRef;
    private static WeakReference<View> bouncerContainerRef;
    private static WeakReference<View> legacyRootRef;
    private static WeakReference<View> panelRef;
    private static String lastBouncerViewsLog;
    private static final Set<View> BOUNCER_LISTENING =
            Collections.newSetFromMap(new WeakHashMap<View, Boolean>());
    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static final Runnable MINUTE = new Runnable() {
        @Override public void run() {
            updateAll("minute");
            scheduleMinute();
        }
    };

    /**
     * v2.1 query loop: pre-draw never fired in v2.0, so query the
     * captured bouncer instances every 100ms while the lock screen
     * is awake. Started on SCREEN_ON / updateAll (interactive +
     * keyguard + not unlocked + screen on), stopped on
     * USER_PRESENT / SCREEN_OFF / not-interactive. Reflective
     * boolean getters 10x/s only while locked+awake; negligible.
     */
    private static final Runnable QUERY_LOOP = new Runnable() {
        @Override public void run() {
            if (!queryLoopRunning) return;
            if (unlocked || screenOff || !isInteractive()) {
                stopQueryLoop(unlocked ? "unlocked"
                        : screenOff ? "screen-off" : "not-interactive");
                return;
            }
            // Force a snapshot every 5s (tick-numbered so the
            // diagnostic dedupe keeps it): proves probe/getter
            // values during PIN even if nothing ever changes.
            if (refreshSettings()) updateAll("settings");
            queryTick++;
            if (timerActive && queryTick % 10 == 0) updateAll("timer");
            if (queryTick % 50 == 0) {
                forceNextQueryLog = true;
                queryBouncerState("loop#" + queryTick);
            } else {
                queryBouncerState("loop");
            }
            evaluateBouncerViews("loop");
            // v2.8 Samsung: panel/root may only become shown after
            // wake; if we should show but overlay is missing/not
            // shown, re-run root selection over known hosts (~2s).
            if (queryTick % 20 == 0 && lastBaseShow && !bouncerShowing()) {
                TextView tv = overlay();
                if (tv == null || tv.getParent() == null || !tv.isShown()) {
                    java.util.List<View> hosts;
                    synchronized (HOSTS) {
                        hosts = new ArrayList<View>(HOSTS);
                    }
                    for (View h : hosts) {
                        try { ensureOverlay(h, "loop-reensure"); }
                        catch (Throwable t) { /* fail-silent */ }
                    }
                    writeDiagState("loop-reensure");
                }
            }
            if (queryLoopRunning && !unlocked && !screenOff) {
                HANDLER.postDelayed(this, 100L);
            }
        }
    };

    private static void startQueryLoop(String source) {
        if (unlocked || screenOff) return;
        synchronized (QUERY_LOOP_LOCK) {
            if (queryLoopRunning) return;
            queryLoopRunning = true;
        }
        forceNextQueryLog = true;
        queryTick = 0;
        xlog("AlarmCountdown QUERY loop start via " + source);
        HANDLER.removeCallbacks(QUERY_LOOP);
        HANDLER.post(QUERY_LOOP);
    }

    private static void stopQueryLoop(String source) {
        synchronized (QUERY_LOOP_LOCK) {
            if (!queryLoopRunning) return;
            queryLoopRunning = false;
        }
        HANDLER.removeCallbacks(QUERY_LOOP);
        xlog("AlarmCountdown QUERY loop stop via " + source);
    }

    public Hook() {
        Log.i(TAG, "AlarmCountdown v2.9 constructor");
    }

    // ---------------------------------------------------------------- log
    private static void xlog(String msg) {
        Log.i(TAG, msg);
        try {
            if (self != null) self.log(Log.INFO, TAG, msg);
        } catch (Throwable t) { Log.e(TAG, "log() bridge failed", t); }
    }

    private static void xlog(String msg, Throwable t) {
        Log.e(TAG, msg, t);
        try {
            if (self != null) self.log(Log.ERROR, TAG, msg, t);
        } catch (Throwable t2) { Log.e(TAG, "log() bridge failed", t2); }
    }

    // ------------------------------------------------------------ lifecycle
    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        self = this;
        try {
            xlog("AlarmCountdown v2.9 onModuleLoaded process="
                    + param.getProcessName()
                    + " systemServer=" + param.isSystemServer()
                    + " framework=" + getFrameworkName() + " " + getFrameworkVersion()
                    + " api=" + getApiVersion());
        } catch (Throwable t) {
            xlog("AlarmCountdown onModuleLoaded log failed", t);
        }
        // v2.9: prove load even if no host view ever appears.
        obtainContextEarly("onModuleLoaded");
        writeDiagState("load:onModuleLoaded");
    }

    /** v2.9: appContext used to be set only in ensureReceiver
     *  (called from ensureOverlay), so a hook that loaded but
     *  never injected wrote no diag at all -- indistinguishable
     *  from never loading (S24 v2.8: state null). Grab the
     *  Application reflectively as early as possible. */
    private static void obtainContextEarly(String from) {
        if (appContext != null) return;
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Object app = at.getMethod("currentApplication").invoke(null);
            if (app instanceof Context) {
                appContext = ((Context) app).getApplicationContext();
                xlog("AlarmCountdown context obtained via " + from
                        + " pkg=" + appContext.getPackageName());
            } else {
                xlog("AlarmCountdown context null via " + from);
            }
        } catch (Throwable t) {
            xlog("AlarmCountdown context obtain failed via " + from, t);
        }
    }

    @Override
    public void onPackageLoaded(PackageLoadedParam param) {
        self = this;
        xlog("AlarmCountdown onPackageLoaded package=" + param.getPackageName()
                + " first=" + param.isFirstPackage());
        if ("com.android.systemui".equals(param.getPackageName())) {
            installHooks(param.getDefaultClassLoader(), "onPackageLoaded", false);
        }
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        self = this;
        xlog("AlarmCountdown onPackageReady package=" + param.getPackageName()
                + " first=" + param.isFirstPackage());
        if ("com.android.systemui".equals(param.getPackageName())) {
            obtainContextEarly("onPackageReady");
            writeDiagState("load:onPackageReady");
            installHooks(param.getClassLoader(), "onPackageReady", true);
            writeDiagState("load:hooks-installed");
        }
    }

    // ------------------------------------------- v2.8 diagnostic state
    private static volatile String lastCandidates = "none yet";
    private static volatile String diagTarget = "none";
    private static String lastDiagWritten;
    private static long lastDiagWriteMs;

    /** Write hook state to Settings.Global (SystemUI can write Global)
     *  so the app diagnostic works even when logcat syntax differs
     *  (Samsung wrapper: "unexpected argument -d"). Throttled, and
     *  only when the state string actually changes. Fail-silent. */
    private static void writeDiagState(String reason) {
        try {
            if (appContext == null) return;
            TextView tv = overlay();
            String state = "v=2.9 reason=" + reason
                    + " device=" + Build.MANUFACTURER + " " + Build.MODEL
                    + " android=" + Build.VERSION.RELEASE
                    + " sdk=" + Build.VERSION.SDK_INT
                    + " sceneClassFound=" + sceneClassFound
                    + " target=" + diagTarget
                    + " baseShow=" + lastBaseShow
                    + " bouncer=" + bouncerShowing()
                    + " (hook=" + bouncerHook + " view=" + bouncerView
                    + " scene=" + bouncerScene + " query=" + bouncerQuery + ")"
                    + " unlocked=" + unlocked + " screenOff=" + screenOff
                    + " lastScene=" + lastSceneEvent
                    + " overlay=" + (tv == null ? "null"
                            : "parent=" + (tv.getParent() == null ? "none"
                                    : tv.getParent().getClass().getName())
                              + " vis=" + visName(tv.getVisibility())
                              + " shown=" + tv.isShown()
                              + " bounds=[" + tv.getLeft() + "," + tv.getTop()
                              + "-" + tv.getRight() + "," + tv.getBottom() + "]"
                              + " text=" + tv.getText())
                    + " settings=" + settings.describe()
                    + " updated=" + System.currentTimeMillis();
            long now = System.currentTimeMillis();
            if (state.equals(lastDiagWritten)) return;
            // updated= makes every string unique; throttle writes.
            if (now - lastDiagWriteMs < 1000L
                    && !"inject".equals(reason)
                    && !"no-root".equals(reason)
                    && !reason.startsWith("load:")) return;
            lastDiagWritten = state;
            lastDiagWriteMs = now;
            // Channel 1: Settings.Global. Record each result --
            // putString returns false / throws SecurityException
            // when SELinux denies SystemUI the write (S24 suspect).
            String globalResult;
            try {
                android.content.ContentResolver cr =
                        appContext.getContentResolver();
                boolean ok = Settings.Global.putString(cr,
                        AlarmSettings.K_DIAG_STATE, state);
                Settings.Global.putString(cr, AlarmSettings.K_DIAG_TARGET,
                        diagTarget);
                Settings.Global.putInt(cr, AlarmSettings.K_DIAG_SHOW,
                        lastBaseShow && !bouncerShowing() ? 1 : 0);
                Settings.Global.putString(cr, AlarmSettings.K_DIAG_SCENE,
                        String.valueOf(lastSceneEvent));
                Settings.Global.putString(cr,
                        AlarmSettings.K_DIAG_CANDIDATES, lastCandidates);
                globalResult = ok ? "ok" : "putString=false";
            } catch (Throwable t) {
                globalResult = "FAILED " + t;
            }
            // Channel 2 (v2.9): explicit broadcast to the app.
            // No settings-write permission needed.
            String broadcastResult;
            try {
                Intent i = new Intent(AlarmSettings.ACTION_DIAG);
                i.setClassName("com.liibaan.alarmcountdown",
                        "com.liibaan.alarmcountdown.DiagReceiver");
                i.putExtra(AlarmSettings.EXTRA_DIAG_STATE, state);
                i.putExtra(AlarmSettings.EXTRA_DIAG_REASON, reason);
                i.putExtra(AlarmSettings.EXTRA_DIAG_GLOBAL, globalResult);
                i.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
                appContext.sendBroadcast(i);
                broadcastResult = "sent";
            } catch (Throwable t) {
                broadcastResult = "FAILED " + t;
            }
            xlog("AlarmCountdown DIAG reason=" + reason
                    + " settingsGlobal=" + globalResult
                    + " broadcast=" + broadcastResult);
        } catch (Throwable t) {
            // Diagnostic only; never break SystemUI for it.
        }
    }

    // --------------------------------------------------------------- hooks
    private void installHooks(ClassLoader cl, String from, boolean authoritative) {
        if (cl == null) {
            xlog("AlarmCountdown installHooks from " + from + ": null classloader");
            return;
        }
        synchronized (INSTALLED_CLS) {
            if (INSTALLED_CLS.contains(cl)) {
                xlog("AlarmCountdown installHooks from " + from
                        + ": already installed for this classloader id="
                        + System.identityHashCode(cl));
                return;
            }
            INSTALLED_CLS.add(cl);
        }
        xlog("AlarmCountdown installHooks from " + from + " classLoader=" + cl
                + " id=" + System.identityHashCode(cl));
        for (String name : TARGETS) {
            hookTargetClass(cl, name, authoritative);
        }
        for (String name : BOUNCER_HOOK_CLASSES) {
            hookBouncerClass(cl, name, authoritative);
        }
        for (String name : SCENE_HOOK_CLASSES) {
            hookSceneClass(cl, name, authoritative);
        }
        xlog("AlarmCountdown installHooks done sceneClassFound=" + sceneClassFound);
    }

    private void hookTargetClass(ClassLoader cl, final String name,
                                 boolean authoritative) {
        final Class<?> cls;
        try {
            cls = Class.forName(name, false, cl);
        } catch (Throwable t) {
            logNotFound("", name, authoritative);
            return;
        }
        markFound(name);
        if (SCENE_ROOT.equals(name)) sceneClassFound = true;
        if (logOnce(HOST_LOG_ONCE, "found:" + name)) {
            xlog("AlarmCountdown class found " + name
                    + " superclass=" + (cls.getSuperclass() == null
                            ? "none" : cls.getSuperclass().getName()));
        }

        // Only constructors/methods declared by the exact class. Never walk
        // superclasses (that turned v1.1 into a global View hook).
        hookConstructor(cls, name, Context.class, AttributeSet.class);
        hookConstructor(cls, name, Context.class);
        hookDeclaredMethod(cls, name, "onFinishInflate");
        hookDeclaredMethod(cls, name, "onAttachedToWindow");
    }

    private void hookConstructor(final Class<?> cls, final String name,
                                 Class<?>... params) {
        final Constructor<?> ctor;
        try {
            ctor = cls.getDeclaredConstructor(params);
        } catch (Throwable t) {
            if (logOnce(HOST_LOG_ONCE, "noctor:" + name + params.length)) xlog("AlarmCountdown no ctor " + name + " params=" + params.length);
            return;
        }
        try {
            hook(ctor)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) throws Throwable {
                            Object result = chain.proceed();
                            try {
                                Object o = chain.getThisObject();
                                if (o instanceof View && cls.isInstance(o)) {
                                    onHostCreated((View) o, name + " ctor");
                                }
                            } catch (Throwable t) {
                                xlog("AlarmCountdown ctor intercept failed " + name, t);
                            }
                            return result;
                        }
                    });
            if (logOnce(HOST_LOG_ONCE, "hctor:" + name + params.length)) xlog("AlarmCountdown hooked ctor " + name + " params=" + params.length);
        } catch (Throwable t) {
            xlog("AlarmCountdown hook ctor FAILED " + name, t);
        }
    }

    private void hookDeclaredMethod(final Class<?> cls, final String name,
                                    final String methodName) {
        final Method m;
        try {
            m = cls.getDeclaredMethod(methodName);
        } catch (Throwable t) {
            if (logOnce(HOST_LOG_ONCE, "nomethod:" + name + methodName)) xlog("AlarmCountdown method not declared " + name + "." + methodName);
            return;
        }
        try {
            hook(m)
                    .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                    .intercept(new XposedInterface.Hooker() {
                        @Override
                        public Object intercept(XposedInterface.Chain chain) throws Throwable {
                            Object result = chain.proceed();
                            try {
                                Object o = chain.getThisObject();
                                if (o instanceof View && cls.isInstance(o)) {
                                    onHostCreated((View) o, name + "." + methodName);
                                }
                            } catch (Throwable t) {
                                xlog("AlarmCountdown intercept failed "
                                        + name + "." + methodName, t);
                            }
                            return result;
                        }
                    });
            if (logOnce(HOST_LOG_ONCE, "hmethod:" + name + methodName)) xlog("AlarmCountdown hooked " + name + "." + methodName);
        } catch (Throwable t) {
            xlog("AlarmCountdown hook FAILED " + name + "." + methodName, t);
        }
    }

    // ----------------------------------------------------- bouncer hooks
    private static boolean bouncerShowing() {
        if (!settings.hidePin) return false; // v2.3 toggle, default on
        return bouncerHook || bouncerView || bouncerScene || bouncerQuery;
    }

    private static void setBouncerQuery(boolean showing, String source) {
        if (bouncerQuery == showing) return;
        bouncerQuery = showing;
        xlog("AlarmCountdown BOUNCER query-state -> " + showing
                + " via " + source + " effective=" + bouncerShowing());
        updateAll("bouncer-query:" + source);
    }

    /** Capture `this` from a hook intercept for later state queries. */
    private static void captureInstance(String clsName, Object o) {
        if (o == null) return;
        synchronized (CAPTURED) {
            WeakReference<Object> cur = CAPTURED.get(clsName);
            if (cur != null && cur.get() == o) return;
            CAPTURED.put(clsName, new WeakReference<Object>(o));
        }
        if (logOnce(CAPTURE_LOG_ONCE, clsName)) {
            xlog("AlarmCountdown QUERY captured instance " + clsName
                    + " actual=" + o.getClass().getName());
        }
        // v2.1: prove the query executes -- force-log the next
        // snapshot and run one query now (main thread) for the
        // classes the probes/getters read.
        if (clsName.endsWith(".PrimaryBouncerInteractor")
                || clsName.endsWith(".StatusBarKeyguardViewManager")
                || clsName.endsWith(".AlternateBouncerInteractor")
                || clsName.endsWith(".SceneInteractor")
                || clsName.endsWith(".SceneContainerRepository")) {
            forceNextQueryLog = true;
            if (!unlocked && !screenOff) {
                HANDLER.post(new Runnable() {
                    @Override public void run() {
                        queryBouncerState("capture");
                    }
                });
            }
        }
    }

    private static Object captured(String clsName) {
        synchronized (CAPTURED) {
            WeakReference<Object> r = CAPTURED.get(clsName);
            return r == null ? null : r.get();
        }
    }

    /** First captured instance whose class name ends with suffix. */
    private static Object capturedBySuffix(String suffix, String[] outName) {
        synchronized (CAPTURED) {
            for (Map.Entry<String, WeakReference<Object>> e
                    : CAPTURED.entrySet()) {
                if (e.getKey().endsWith(suffix)) {
                    Object o = e.getValue().get();
                    if (o != null) {
                        if (outName != null) outName[0] = e.getKey();
                        return o;
                    }
                }
            }
        }
        return null;
    }

    /** Resolve+cache a no-arg method on the instance's class hierarchy. */
    private static Method queryMethod(Object inst, String clsName,
                                      String method) {
        String key = clsName + "#" + method;
        synchronized (QUERY_METHODS) {
            Method m = QUERY_METHODS.get(key);
            if (m != null) return m;
            if (QUERY_METHOD_MISSING.contains(key)) return null;
        }
        Method found = null;
        Class<?> c = inst.getClass();
        while (c != null && found == null) {
            try {
                found = c.getDeclaredMethod(method);
            } catch (Throwable t) {
                c = c.getSuperclass();
            }
        }
        synchronized (QUERY_METHODS) {
            if (found == null) {
                QUERY_METHOD_MISSING.add(key);
            } else {
                try { found.setAccessible(true); } catch (Throwable t) { }
                QUERY_METHODS.put(key, found);
            }
        }
        return found;
    }

    /** Invoke a no-arg getter; unwrap StateFlow-like getValue(). */
    private static Object invokeGetter(Object inst, String clsName,
                                       String method) throws Throwable {
        Method m = queryMethod(inst, clsName, method);
        if (m == null) return null;
        Object r = m.invoke(inst);
        if (r != null && !(r instanceof Boolean) && !(r instanceof Number)
                && !(r instanceof CharSequence) && !r.getClass().isEnum()) {
            try {
                Method gv = r.getClass().getMethod("getValue");
                Object v = gv.invoke(r);
                if (v != null) r = v;
            } catch (Throwable t) { /* not a flow; keep raw */ }
        }
        return r;
    }

    /**
     * v2.2: describe a scene TransitionState object for parsing.
     * Reflective fields (overlay/isShowing/currentOverlays/
     * currentScene/fromOrToScene) if accessible, plus toString()
     * as fallback -- Kotlin data-class toString already renders
     * e.g. ShowOrHideOverlay(overlay=bouncer, ..., isShowing=true)
     * and Idle(currentScene=..., currentOverlays={OverlayKey(...)}).
     */
    private static String describeTransitionState(Object r) {
        if (r == null) return "null";
        StringBuilder b = new StringBuilder();
        b.append(r.getClass().getSimpleName());
        String[] fields = {"overlay", "isShowing", "currentOverlays",
                "currentScene", "fromOrToScene"};
        boolean anyField = false;
        for (String f : fields) {
            Class<?> c = r.getClass();
            while (c != null) {
                try {
                    java.lang.reflect.Field fld = c.getDeclaredField(f);
                    try { fld.setAccessible(true); } catch (Throwable t) { }
                    Object v = fld.get(r);
                    b.append(anyField ? ", " : "(").append(f).append('=')
                     .append(String.valueOf(v));
                    anyField = true;
                    break;
                } catch (Throwable t) {
                    c = c.getSuperclass();
                }
            }
        }
        if (anyField) b.append(')');
        b.append(" | ").append(String.valueOf(r));
        return b.toString();
    }

    /**
     * v2.2: parse SceneInteractor.getTransitionState() description.
     * TRUE  = overlay=bouncer with isShowing=true (PIN opening), or
     *         Idle whose currentOverlays contains bouncer (PIN up).
     * FALSE = overlay=bouncer with isShowing=false (back/hiding), or
     *         Idle with empty / no-bouncer currentOverlays.
     * null  = unrecognised state; keep previous bouncerQuery.
     * isShowing=false wins over a still-listed bouncer overlay so
     * DelegatingShowOrHideOverlay on back restores the countdown.
     */
    private static Boolean parseTransitionState(String s, String[] via) {
        if (s == null) return null;
        boolean overlayBouncer = s.contains("overlay=bouncer")
                || s.contains("overlay=OverlayKey(debugName=bouncer)");
        if (overlayBouncer && s.contains("isShowing=true")) {
            if (via != null) via[0] = "overlay=bouncer+isShowing=true";
            return Boolean.TRUE;
        }
        if (overlayBouncer && s.contains("isShowing=false")) {
            if (via != null) via[0] = "overlay=bouncer+isShowing=false";
            return Boolean.FALSE;
        }
        int i = s.indexOf("currentOverlays=");
        if (i >= 0 && s.contains("Idle")) {
            String rest = s.substring(i + "currentOverlays=".length());
            // Only the overlays set itself, up to its closing brace.
            int end = rest.indexOf('}');
            String set = end >= 0 ? rest.substring(0, end) : rest;
            if (set.contains("bouncer")) {
                if (via != null) via[0] = "Idle currentOverlays contains bouncer";
                return Boolean.TRUE;
            }
            if (via != null) via[0] = "Idle currentOverlays no bouncer";
            return Boolean.FALSE;
        }
        if (overlayBouncer) {
            // Bouncer overlay transition without isShowing: treat as up
            // only if it is a show-type state name.
            if (s.contains("ShowOrHideOverlay")
                    || s.contains("DelegatingShowOrHideOverlay")) {
                if (via != null) via[0] = "overlay=bouncer transition";
                return Boolean.TRUE;
            }
        }
        return null;
    }

    /**
     * v2.0 core, v2.1 execution: PIN open fires no show call on this
     * build, so ask the captured bouncer objects directly. v2.0 ran
     * this on scene-root pre-draw only and it never fired (zero
     * QUERY lines); v2.1 runs it on the 100ms QUERY_LOOP while
     * interactive+locked+not unlocked, plus pre-draw/capture as
     * extra triggers. Any true boolean query hides the overlay;
     * all-false restores it (only if it would otherwise show).
     * QUERY snapshot logged on change and force-logged after
     * capture/loop start. v2.2: getTransitionState() is parsed
     * (see parseTransitionState) and drives bouncerQuery together
     * with the boolean probes; parsed sceneBouncer result is put
     * FIRST in the snapshot so the diagnostic line cap keeps it.
     * No lastBaseShow/overlay gate: the snapshot must log even
     * before injection, proving execution.
     */
    private static void queryBouncerState(String source) {
        if (unlocked) return;
        TextView tv = overlay();
        StringBuilder snap = new StringBuilder();
        Boolean anyTrue = null;
        String trueVia = null;
        Boolean sceneBouncer = null;
        String sceneVia = null;
        // {classSuffix, label, method...}
        String[][] probes = {
            {".PrimaryBouncerInteractor", "primary",
             "isFullyShowing", "isShowing", "isVisible"},
            {".StatusBarKeyguardViewManager", "statusbar",
             "primaryBouncerIsOrWillBeShowing", "isBouncerShowing"},
            {".AlternateBouncerInteractor", "alternate",
             "isVisibleState", "isVisible", "isShowing"},
        };
        queryingBouncer = true;
        try {
            for (String[] probe : probes) {
                String[] name = new String[1];
                Object inst = capturedBySuffix(probe[0], name);
                if (inst == null) {
                    snap.append(' ').append(probe[1]).append("=no-instance");
                    continue;
                }
                for (int i = 2; i < probe.length; i++) {
                    if (queryMethod(inst, name[0], probe[i]) == null) continue;
                    Object r;
                    try {
                        r = invokeGetter(inst, name[0], probe[i]);
                    } catch (Throwable t) {
                        snap.append(' ').append(probe[1]).append('.')
                            .append(probe[i]).append("=error");
                        continue;
                    }
                    snap.append(' ').append(probe[1]).append('.')
                        .append(probe[i]).append('=').append(r);
                    if (r instanceof Boolean) {
                        if (anyTrue == null) anyTrue = Boolean.FALSE;
                        if ((Boolean) r) {
                            anyTrue = Boolean.TRUE;
                            if (trueVia == null) {
                                trueVia = name[0] + "." + probe[i] + "=true";
                            }
                        }
                    }
                }
            }
            // Scene state getters. v2.2: getTransitionState() is
            // parsed and drives bouncerQuery (boolean probes all
            // stayed false during PIN in v2.1); the rest log-only.
            String[][] getters = {
                {".SceneContainerRepository", "sceneRepo",
                 "getTransitionState", "getCurrentScene", "currentScene",
                 "getScene", "getCurrentOverlay", "getOverlays"},
                {".SceneInteractor", "sceneInteractor",
                 "getTransitionState", "getCurrentScene", "currentScene",
                 "getScene", "getCurrentOverlay", "getOverlays"},
            };
            for (String[] g : getters) {
                String[] name = new String[1];
                Object inst = capturedBySuffix(g[0], name);
                if (inst == null) {
                    snap.append(' ').append(g[1]).append("=no-instance");
                    continue;
                }
                for (int i = 2; i < g.length; i++) {
                    if (queryMethod(inst, name[0], g[i]) == null) continue;
                    try {
                        Object r = invokeGetter(inst, name[0], g[i]);
                        String v;
                        if ("getTransitionState".equals(g[i])) {
                            v = describeTransitionState(r);
                            String[] via = new String[1];
                            Boolean parsed = parseTransitionState(v, via);
                            if (parsed != null
                                    && (sceneBouncer == null || parsed)) {
                                sceneBouncer = parsed;
                                sceneVia = g[1] + ".getTransitionState "
                                        + via[0];
                            }
                        } else {
                            v = String.valueOf(r);
                        }
                        if (v.length() > 120) v = v.substring(0, 120) + "...";
                        snap.append(' ').append(g[1]).append('.')
                            .append(g[i]).append('=').append(v);
                    } catch (Throwable t) {
                        snap.append(' ').append(g[1]).append('.')
                            .append(g[i]).append("=error");
                    }
                }
            }
        } catch (Throwable t) {
            xlog("AlarmCountdown QUERY failed", t);
        } finally {
            queryingBouncer = false;
        }
        // v2.2: parsed transition state drives the result together
        // with boolean probes. Scene TRUE hides even if every
        // boolean probe is false (the v2.1 PIN case); scene FALSE
        // restores when no boolean probe says true.
        if (Boolean.TRUE.equals(sceneBouncer)) {
            anyTrue = Boolean.TRUE;
            if (trueVia == null) trueVia = sceneVia;
        } else if (Boolean.FALSE.equals(sceneBouncer) && anyTrue == null) {
            anyTrue = Boolean.FALSE;
        }
        // Parsed key part FIRST, uncapped: diagnostic lines are
        // capped, and this is the part that proves PIN detection.
        String snapshot = ("sceneBouncer=" + sceneBouncer
                + " via=" + sceneVia + snap.toString()).trim();
        if (forceNextQueryLog || !snapshot.equals(lastQuerySnapshot)) {
            forceNextQueryLog = false;
            lastQuerySnapshot = snapshot;
            xlog("AlarmCountdown QUERY " + source + " " + snapshot
                    + " -> bouncerQuery=" + Boolean.TRUE.equals(anyTrue));
        }
        if (anyTrue == null) return; // no instance/method yet: keep state
        boolean up = anyTrue;
        if (up != bouncerQuery) {
            // Apply immediately; setBouncerQuery->updateAll re-applies
            // the full visibility rule right after.
            try {
                if (tv != null && tv.getParent() != null) {
                    if (up) {
                        tv.setVisibility(View.GONE);
                    } else if (lastBaseShow && !bouncerHook
                            && !bouncerView && !bouncerScene) {
                        tv.setVisibility(View.VISIBLE);
                        tv.bringToFront();
                    }
                }
            } catch (Throwable t) {
                xlog("AlarmCountdown QUERY apply failed", t);
            }
            setBouncerQuery(up, up ? trueVia : "all-query-false sceneVia=" + sceneVia);
        }
    }

    private static void setBouncerHook(boolean showing, String source) {
        if (bouncerHook == showing) return;
        bouncerHook = showing;
        xlog("AlarmCountdown BOUNCER hook-state -> " + showing
                + " via " + source + " effective=" + bouncerShowing());
        updateAll("bouncer-hook:" + source);
    }

    private static void setBouncerView(boolean showing, String source) {
        if (bouncerView == showing) return;
        bouncerView = showing;
        xlog("AlarmCountdown BOUNCER view-state -> " + showing
                + " via " + source + " effective=" + bouncerShowing());
        updateAll("bouncer-view:" + source);
    }

    private static void setBouncerScene(boolean showing, String source) {
        lastSceneEvent = source + " -> " + showing;
        if (bouncerScene == showing) return; // no unchanged spam (v1.9)
        bouncerScene = showing;
        xlog("AlarmCountdown BOUNCER scene-state -> " + showing
                + " via " + source + " effective=" + bouncerShowing());
        updateAll("bouncer-scene:" + source);
    }

    private static String describeArg(Object a) {
        if (a == null) return "null";
        try {
            String s = String.valueOf(a);
            if (s.length() > 160) s = s.substring(0, 160) + "...";
            return a.getClass().getSimpleName() + "(" + s + ")";
        } catch (Throwable t) {
            return a.getClass().getName() + "(toString-failed)";
        }
    }

    private static boolean argMentions(Object a, String needle) {
        if (a == null) return false;
        try {
            return String.valueOf(a).toLowerCase().contains(needle)
                    || a.getClass().getName().toLowerCase().contains(needle);
        } catch (Throwable t) {
            return false;
        }
    }

    private static final Set<String> SCENE_CALL_LOGGED = new HashSet<String>();

    /** Strip volatile bits (transition progress value, floats) so the
     *  same logical call logs only once. */
    private static String normalizeForLog(String s) {
        return s.replaceAll("value=[0-9.]+", "value=*")
                .replaceAll("diffMs=[0-9]+", "diffMs=*");
    }

    /**
     * Interpret one scene-framework / transition / bouncer call.
     * Bouncer as scene, overlay, or transition target
     * (to=PRIMARY_BOUNCER) = PIN up. A scene/transition change to any
     * non-bouncer target (Lockscreen/Gone/Shade/...) clears.
     * hideOverlay(bouncer) clears; other overlays are log-only.
     * TransitionInfo/Step args contain both from= and to=, so the
     * to= target is parsed before any generic bouncer mention.
     * Getter results (isBouncerShowing) only ever set true: in scene
     * mode the legacy repository may stay false while PIN is up, so a
     * false getter must never clear a scene-detected bouncer.
     */
    private static void onSceneCall(String clsName, String method,
                                    Object[] args, Object result) {
        StringBuilder sb = new StringBuilder();
        StringBuilder all = new StringBuilder();
        for (int i = 0; i < args.length; i++) {
            if (i > 0) sb.append(", ");
            sb.append(describeArg(args[i]));
            all.append(' ').append(describeArg(args[i]).toLowerCase());
            if (args[i] != null) {
                all.append(' ').append(args[i].getClass().getName().toLowerCase());
            }
        }
        String source = clsName + "." + method + "(" + sb + ")";
        String ml = method.toLowerCase();
        String a = all.toString();
        // Transition RUNNING/progress steps: state is still processed
        // below, but never logged (v1.8 flooded on value= changes).
        boolean progressSpam = (ml.contains("updatetransition")
                || ml.contains("emittransition")
                || ml.contains("sendtransitionstep"))
                && (a.contains("running") || a.contains("progress"));
        if (!progressSpam
                && logOnce(SCENE_CALL_LOGGED, normalizeForLog(source))) {
            xlog("AlarmCountdown SCENE CALL " + source);
        }
        Object a0 = args.length > 0 ? args[0] : null;
        Object a1 = args.length > 1 ? args[1] : null;
        boolean toBouncer = a.contains("to=primary_bouncer")
                || a.contains("to=alternate_bouncer")
                || a.contains("to=bouncer")
                || a.contains("to = primary_bouncer")
                || a.contains("to = alternate_bouncer");
        boolean toOther = a.contains("to=lockscreen") || a.contains("to=gone")
                || a.contains("to=aod") || a.contains("to=dozing")
                || a.contains("to=dreaming") || a.contains("to=occluded")
                || a.contains("to=communal") || a.contains("to=shade")
                || a.contains("to = lockscreen") || a.contains("to = gone");
        boolean anyBouncer = a.contains("bouncer");
        boolean anyOther = a.contains("lockscreen") || a.contains("gone")
                || a.contains("shade") || a.contains("quicksettings")
                || a.contains("dream") || a.contains("communal")
                || a.contains("occluded") || a.contains("aod");

        if (ml.startsWith("is") || ml.startsWith("has")
                || ml.startsWith("can") || ml.startsWith("current")
                || ml.startsWith("get")) {
            // Query, not a state change: only a true result about the
            // bouncer counts; false never clears (scene-mode legacy
            // state may stay false while PIN is up).
            if (Boolean.TRUE.equals(result) && anyBouncer) {
                setBouncerScene(true, source + " -> true");
            }
        } else if ("hidealloverlays".equals(ml)) {
            setBouncerScene(false, source);
        } else if ("replaceoverlay".equals(ml)) {
            if (argMentions(a1, "bouncer")) setBouncerScene(true, source);
            else if (argMentions(a0, "bouncer")) setBouncerScene(false, source);
        } else if ("hideoverlay".equals(ml)) {
            if (anyBouncer) setBouncerScene(false, source);
        } else if (ml.startsWith("hide") || ml.startsWith("dismiss")) {
            setBouncerScene(false, source);
        } else if (toBouncer) {
            setBouncerScene(true, source);
        } else if (toOther) {
            setBouncerScene(false, source);
        } else if ("showbouncerorkeyguard".equals(ml)) {
            // showBouncerOrKeyguard(hideBouncerWhenShowing,
            // isFalsingReset): AOSP decides internally via
            // needsFullscreenBouncer() && !dozing, so the args prove
            // nothing ((true,false) and (false,false) both fired at
            // init in v1.8). Log-only; PIN state comes from
            // emitTransition to=PRIMARY_BOUNCER, showOverlay(bouncer)
            // or PrimaryBouncerInteractor.show.
        } else if (ml.contains("showorunlock") || ml.contains("showprimarybouncer")
                || ml.contains("showbouncer") || ml.contains("forceshow")
                || ml.contains("dispatchstartingtoShow".toLowerCase())
                || "show".equals(ml)) {
            setBouncerScene(true, source);
        } else if (ml.contains("overlay")) {
            if (anyBouncer) setBouncerScene(true, source);
        } else if (ml.contains("scene") || ml.contains("transition")) {
            if (anyBouncer) setBouncerScene(true, source);
            else if (anyOther) setBouncerScene(false, source);
        } else if (ml.contains("setshowing") || ml.contains("setisshowing")
                || ml.contains("setvisible") || ml.contains("setbouncershowing")
                || ml.contains("notifyprimarybouncershowing")
                || ml.contains("setprimarybouncershowing")
                || ml.contains("setprimaryshow")) {
            if (a0 instanceof Boolean) setBouncerScene((Boolean) a0, source);
        } else if (ml.contains("dispatchvisibilitychanged")) {
            if (a0 instanceof Integer) {
                int v = (Integer) a0;
                if (v == View.VISIBLE) setBouncerScene(true, source);
                else if (v == View.GONE || v == View.INVISIBLE) {
                    setBouncerScene(false, source);
                }
            }
        } else if ((ml.contains("isbouncershowing") || "isshowing".equals(ml))
                && Boolean.TRUE.equals(result)) {
            setBouncerScene(true, source + " -> true");
        }
        // else: log-only call, no state change.
    }

    /**
     * Hook declared scene/overlay/transition/bouncer methods; fail-silent.
     * SceneInteractor: ALL declared methods whose name contains
     * scene/overlay/transition (v1.9 -- setCurrentScene was the gap),
     * except synthetic bridges, getters, and Flow-returning accessors.
     * Other classes: whitelist + any transition/bouncer-named method;
     * generic show/hide only on bouncer classes. Hooked list logged once.
     */
    private void hookSceneClass(ClassLoader cl, final String name,
                                boolean authoritative) {
        final Class<?> cls;
        try {
            cls = Class.forName(name, false, cl);
        } catch (Throwable t) {
            logNotFound("scene", name, authoritative);
            return;
        }
        markFound(name);
        boolean sceneInteractor = name.endsWith(".SceneInteractor");
        boolean bouncerClass = name.contains("Bouncer");
        StringBuilder hookedList = new StringBuilder();
        int hooked = 0;
        for (final Method m : cls.getDeclaredMethods()) {
            final String mn = m.getName();
            if (mn.contains("$")) continue; // Kotlin synthetic/default bridges
            String ml = mn.toLowerCase();
            String ret = m.getReturnType().getName();
            boolean selected;
            if (sceneInteractor) {
                selected = (ml.contains("scene") || ml.contains("overlay")
                        || ml.contains("transition"))
                        && !ml.startsWith("get") && !ret.contains("Flow");
            } else {
                selected = contains(SCENE_METHODS, mn)
                        || ml.contains("transition") || ml.contains("bouncer")
                        || (bouncerClass && (ml.contains("showing")
                                || ml.contains("visible")
                                || ml.startsWith("show") || ml.startsWith("hide")
                                || ml.startsWith("dismiss")));
                if (("show".equals(mn) || "hide".equals(mn)) && !bouncerClass) {
                    selected = false;
                }
                // Flow accessors (e.g. transition(from,to),
                // currentScene) are setup queries, not state changes;
                // their args mention PRIMARY_BOUNCER without PIN up.
                if (ret.contains("Flow")) selected = false;
            }
            if (!selected) continue;
            try {
                hook(m)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept(new XposedInterface.Hooker() {
                            @Override
                            public Object intercept(XposedInterface.Chain chain)
                                    throws Throwable {
                                captureInstance(name, chain.getThisObject());
                                Object result = chain.proceed();
                                if (queryingBouncer) return result;
                                try {
                                    List<Object> args = chain.getArgs();
                                    onSceneCall(name, mn,
                                            args == null ? new Object[0]
                                                    : args.toArray(),
                                            result);
                                } catch (Throwable t) {
                                    xlog("AlarmCountdown scene intercept failed "
                                            + name + "." + mn, t);
                                }
                                return result;
                            }
                        });
                hooked++;
                if (hookedList.length() > 0) hookedList.append(',');
                hookedList.append(mn).append('/').append(m.getParameterTypes().length);
            } catch (Throwable t) {
                xlog("AlarmCountdown hook scene FAILED " + name + "." + mn, t);
            }
        }
        if (logOnce(HOOKED_LIST_LOGGED, "scene:" + name)) {
            xlog("AlarmCountdown hooked scene " + name + " methods=["
                    + hookedList + "] count=" + hooked);
        }
    }

    /**
     * Hook declared bouncer show/hide methods by name on one class.
     * Only exact-class declared methods; name whitelist; fail-silent.
     * setAlpha(float)/setBouncerShowing(boolean) use their argument.
     */
    private void hookBouncerClass(ClassLoader cl, final String name,
                                  boolean authoritative) {
        final Class<?> cls;
        try {
            cls = Class.forName(name, false, cl);
        } catch (Throwable t) {
            logNotFound("bouncer", name, authoritative);
            return;
        }
        markFound(name);
        int hooked = 0;
        StringBuilder hookedList = new StringBuilder();
        for (final Method m : cls.getDeclaredMethods()) {
            final String mn = m.getName();
            // 1=show, -1=hide, 2=alpha arg, 3=boolean arg,
            // 4=boolean true-only (showing-soon), 5=int visibility arg
            final int kind;
            if (contains(BOUNCER_SHOW_METHODS, mn)) kind = 1;
            else if (contains(BOUNCER_HIDE_METHODS, mn)) kind = -1;
            else if ("setAlpha".equals(mn) && m.getParameterTypes().length == 1
                    && m.getParameterTypes()[0] == float.class) kind = 2;
            else if (("setBouncerShowing".equals(mn)
                    || "notifyBouncerShowing".equals(mn)
                    || "setBouncerVisible".equals(mn)
                    || "notifyPrimaryBouncerShowing".equals(mn)
                    || "setPrimaryBouncerShowing".equals(mn)
                    || "setPrimaryShow".equals(mn)
                    || "setShowing".equals(mn)
                    || "setIsShowing".equals(mn))
                    && m.getParameterTypes().length >= 1
                    && m.getParameterTypes()[0] == boolean.class) kind = 3;
            else if (("setPrimaryShowingSoon".equals(mn)
                    || "setShowingSoon".equals(mn))
                    && m.getParameterTypes().length >= 1
                    && m.getParameterTypes()[0] == boolean.class) kind = 4;
            else if ("dispatchVisibilityChanged".equals(mn)
                    && m.getParameterTypes().length >= 1
                    && m.getParameterTypes()[0] == int.class) kind = 5;
            else continue;
            // onResume/onPause only mean bouncer on the security container
            // itself; on other classes they are generic lifecycle.
            if (("onResume".equals(mn) || "onPause".equals(mn))
                    && !name.endsWith("KeyguardSecurityContainer")) continue;
            try {
                hook(m)
                        .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
                        .intercept(new XposedInterface.Hooker() {
                            @Override
                            public Object intercept(XposedInterface.Chain chain)
                                    throws Throwable {
                                captureInstance(name, chain.getThisObject());
                                Object result = chain.proceed();
                                try {
                                    if (kind == 1) {
                                        setBouncerHook(true, name + "." + mn);
                                    } else if (kind == -1) {
                                        setBouncerHook(false, name + "." + mn);
                                    } else if (kind == 2) {
                                        Object a = chain.getArg(0);
                                        if (a instanceof Float) {
                                            setBouncerHook(((Float) a) > 0.05f,
                                                    name + ".setAlpha(" + a + ")");
                                        }
                                    } else if (kind == 3) {
                                        Object a = chain.getArg(0);
                                        if (a instanceof Boolean) {
                                            setBouncerHook((Boolean) a,
                                                    name + "." + mn + "(" + a + ")");
                                        }
                                    } else if (kind == 4) {
                                        // Showing-soon true = PIN imminent;
                                        // false also fires right after show,
                                        // so it must never clear.
                                        Object a = chain.getArg(0);
                                        if (Boolean.TRUE.equals(a)) {
                                            setBouncerHook(true,
                                                    name + "." + mn + "(true)");
                                        }
                                    } else if (kind == 5) {
                                        Object a = chain.getArg(0);
                                        if (a instanceof Integer) {
                                            int v = (Integer) a;
                                            if (v == View.VISIBLE) {
                                                setBouncerHook(true, name + "."
                                                        + mn + "(VISIBLE)");
                                            } else if (v == View.GONE
                                                    || v == View.INVISIBLE) {
                                                setBouncerHook(false, name + "."
                                                        + mn + "(" + v + ")");
                                            }
                                        }
                                    }
                                } catch (Throwable t) {
                                    xlog("AlarmCountdown bouncer intercept failed "
                                            + name + "." + mn, t);
                                }
                                return result;
                            }
                        });
                hooked++;
                if (hookedList.length() > 0) hookedList.append(',');
                hookedList.append(mn).append(":k").append(kind);
            } catch (Throwable t) {
                xlog("AlarmCountdown hook bouncer FAILED " + name + "." + mn, t);
            }
        }
        if (logOnce(HOOKED_LIST_LOGGED, "bouncer:" + name)) {
            xlog("AlarmCountdown hooked bouncer " + name + " methods=["
                    + hookedList + "] count=" + hooked);
        }
    }

    private static boolean contains(String[] arr, String s) {
        for (String a : arr) if (a.equals(s)) return true;
        return false;
    }

    // ------------------------------------------------- bouncer view watch
    private static View refGet(WeakReference<View> r) {
        return r == null ? null : r.get();
    }

    /** Find bouncer-related views in the scene tree by class/id name. */
    private static void findBouncerViews(ViewGroup scene) {
        try {
            int[] budget = {4000};
            findBouncerViewsInner(scene, budget);
            String viewsLog = "AlarmCountdown bouncer views security="
                    + describe(refGet(securityContainerRef))
                    + " bouncerContainer=" + describe(refGet(bouncerContainerRef))
                    + " legacyRoot=" + describe(refGet(legacyRootRef))
                    + " panel=" + describe(refGet(panelRef));
            if (!viewsLog.equals(lastBouncerViewsLog)) {
                lastBouncerViewsLog = viewsLog;
                xlog(viewsLog);
            }
            listenBouncerView(refGet(securityContainerRef));
            listenBouncerView(refGet(bouncerContainerRef));
            listenBouncerView(refGet(legacyRootRef));
            listenBouncerView(refGet(panelRef));
            evaluateBouncerViews("find");
        } catch (Throwable t) {
            xlog("AlarmCountdown findBouncerViews failed", t);
        }
    }

    private static String describe(View v) {
        if (v == null) return "null";
        return v.getClass().getSimpleName() + "/" + idName(v)
                + " vis=" + visName(v.getVisibility())
                + " alpha=" + (v.getAlpha() > 0.05f ? ">0" : "0")
                + " shown=" + v.isShown();
    }

    private static void findBouncerViewsInner(View v, int[] budget) {
        if (v == null || budget[0]-- <= 0) return;
        String cn = v.getClass().getName();
        String id = idName(v);
        if (cn.endsWith("KeyguardSecurityContainer")
                || id.contains("keyguard_security_container")
                || id.contains("keyguard_bouncer")
                || id.contains("sec_keyguard_bouncer")) {
            if (refGet(securityContainerRef) != v) {
                securityContainerRef = new WeakReference<View>(v);
            }
        } else if (id.contains("keyguard_bouncer_container")) {
            if (refGet(bouncerContainerRef) != v) {
                bouncerContainerRef = new WeakReference<View>(v);
            }
        } else if (id.contains("legacy_window_root")) {
            if (refGet(legacyRootRef) != v) {
                legacyRootRef = new WeakReference<View>(v);
            }
        } else if (id.contains("notification_panel")) {
            if (refGet(panelRef) != v) {
                panelRef = new WeakReference<View>(v);
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                findBouncerViewsInner(g.getChildAt(i), budget);
            }
        }
    }

    private static void listenBouncerView(final View v) {
        if (v == null) return;
        synchronized (BOUNCER_LISTENING) {
            if (BOUNCER_LISTENING.contains(v)) return;
            BOUNCER_LISTENING.add(v);
        }
        v.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View view, int l, int t, int r, int b,
                                                 int ol, int ot, int orr, int ob) {
                evaluateBouncerViews("layout:" + view.getClass().getSimpleName());
            }
        });
        v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) {
                evaluateBouncerViews("attach:" + view.getClass().getSimpleName());
            }
            @Override public void onViewDetachedFromWindow(View view) {
                evaluateBouncerViews("detach:" + view.getClass().getSimpleName());
            }
        });
    }

    /**
     * Cheap state read of cached views (no traversal). Positive signals:
     * security container alpha>0.05 (0.0 at rest) or shown; bouncer
     * container shown; legacy window root shown (GONE at lockscreen
     * clock; visible means bouncer/shade legacy window is up).
     */
    /** Global visible rect actually intersects the screen. */
    private static boolean onScreen(View v) {
        try {
            Rect r = new Rect();
            return v.getGlobalVisibleRect(r)
                    && r.width() > 40 && r.height() > 40;
        } catch (Throwable t) {
            return true;
        }
    }

    private static void evaluateBouncerViews(String source) {
        try {
            View sec = refGet(securityContainerRef);
            View bc = refGet(bouncerContainerRef);
            View legacy = refGet(legacyRootRef);
            // isShown required: alpha may stay 1 after dismiss while the
            // container is hidden again; method hooks cover the case
            // where alpha animates inside the GONE legacy tree.
            boolean secUp = sec != null && sec.isShown()
                    && sec.getVisibility() == View.VISIBLE
                    && sec.getAlpha() > 0.05f && onScreen(sec);
            boolean bcUp = bc != null && bc.isShown()
                    && bc.getVisibility() == View.VISIBLE
                    && bc.getAlpha() > 0.05f && onScreen(bc)
                    && bc != sec;
            boolean legacyUp = legacy != null && legacy.isShown()
                    && legacy.getVisibility() == View.VISIBLE
                    && onScreen(legacy);
            boolean up = secUp || bcUp || legacyUp;
            if (up != bouncerView) {
                xlog("AlarmCountdown BOUNCER eval " + source
                        + " secUp=" + secUp + " bcUp=" + bcUp
                        + " legacyUp=" + legacyUp
                        + " security=" + describe(sec)
                        + " bouncerContainer=" + describe(bc)
                        + " legacyRoot=" + describe(legacy));
            }
            setBouncerView(up, source);
        } catch (Throwable t) {
            xlog("AlarmCountdown evaluateBouncerViews failed", t);
        }
    }

    /** A discovery host exists; find the scene root from it and inject. */
    private static void onHostCreated(final View host, final String why) {
        if (logOnce(HOST_LOG_ONCE, "host:" + why)) {
            xlog("AlarmCountdown host created via " + why
                    + " attached=" + host.isAttachedToWindow()
                    + " visibility=" + visName(host.getVisibility()));
        }
        synchronized (HOSTS) { HOSTS.add(host); }
        synchronized (LISTENING) {
            if (!LISTENING.contains(host)) {
                LISTENING.add(host);
                host.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                    @Override public void onViewAttachedToWindow(View v) {
                        if (logOnce(HOST_LOG_ONCE,
                                "attach:" + v.getClass().getName())) {
                            xlog("AlarmCountdown host attached "
                                    + v.getClass().getName());
                        }
                        scheduleEnsure(v, "attach");
                    }
                    @Override public void onViewDetachedFromWindow(View v) {
                        if (logOnce(HOST_LOG_ONCE,
                                "detach:" + v.getClass().getName())) {
                            xlog("AlarmCountdown host detached "
                                    + v.getClass().getName());
                        }
                    }
                });
            }
        }
        scheduleEnsure(host, why);
    }

    private static void scheduleEnsure(final View host, final String why) {
        // Parents may not be set at ctor time; retry briefly. Idempotent:
        // exactly one overlay is ever created/reused.
        long[] delays = {0L, 400L, 1200L};
        for (final long delay : delays) {
            HANDLER.postDelayed(new Runnable() {
                @Override public void run() {
                    try {
                        ensureOverlay(host, why + " +" + delay + "ms");
                    } catch (Throwable t) {
                        xlog("AlarmCountdown ensureOverlay failed via " + why, t);
                    }
                }
            }, delay);
        }
    }

    // ------------------------------------------------------------ injection
    private static ViewGroup findSceneRoot(View host) {
        View cur = host;
        while (cur != null) {
            if (SCENE_ROOT.equals(cur.getClass().getName())
                    && cur instanceof ViewGroup) {
                return (ViewGroup) cur;
            }
            cur = cur.getParent() instanceof View ? (View) cur.getParent() : null;
        }
        return null;
    }

    /** v2.8: ancestor chain host -> window root, for candidate logging. */
    private static List<View> ancestorChain(View host) {
        List<View> chain = new ArrayList<View>();
        View cur = host;
        while (cur != null && chain.size() < 24) {
            chain.add(cur);
            cur = cur.getParent() instanceof View ? (View) cur.getParent() : null;
        }
        return chain;
    }

    private static String describeCandidate(View v) {
        return v.getClass().getName() + "/" + idName(v)
                + " vis=" + visName(v.getVisibility())
                + " alpha=" + v.getAlpha()
                + " shown=" + v.isShown()
                + " attached=" + v.isAttachedToWindow()
                + " bounds=[" + v.getLeft() + "," + v.getTop()
                + "-" + v.getRight() + "," + v.getBottom() + "]";
    }

    private static final Set<String> CANDIDATE_LOG_ONCE = new HashSet<String>();

    /** Log + remember the candidate chain (deduped by signature) so a
     *  Samsung diagnostic shows exactly which roots exist next time. */
    private static void logCandidates(View host, ViewGroup chosen, String why) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("host=").append(host.getClass().getName())
              .append(" via=").append(why)
              .append(" chosen=").append(chosen == null ? "none"
                      : chosen.getClass().getName());
            for (View v : ancestorChain(host)) {
                sb.append("\n  cand ").append(describeCandidate(v));
            }
            String summary = sb.toString();
            lastCandidates = summary;
            // Dedupe on class/vis/shown signature, ignore bounds churn.
            String sig = summary.replaceAll("bounds=\\[[^]]*\\]", "bounds=*")
                    .replaceAll("alpha=[0-9.]+", "alpha=*");
            if (logOnce(CANDIDATE_LOG_ONCE, sig)) {
                xlog("AlarmCountdown CANDIDATES " + summary);
            }
        } catch (Throwable t) {
            xlog("AlarmCountdown logCandidates failed", t);
        }
    }

    /**
     * v2.8 root selection. Pixel priority unchanged: SceneWindowRootView
     * in the chain always wins. Otherwise (Samsung OneUI: no scene root,
     * or scene class exists but is unused) score every ViewGroup
     * ancestor and pick the best lockscreen root: shown/attached/
     * visible/full-screen, known shade/panel/keyguard names preferred,
     * scroll layouts and the PIN security container penalised, GONE /
     * alpha~0 roots rejected unless nothing else exists.
     */
    private static ViewGroup chooseRoot(View host) {
        ViewGroup scene = findSceneRoot(host);
        if (scene != null) return scene;
        int screenW = 0, screenH = 0;
        try {
            android.util.DisplayMetrics dm =
                    host.getResources().getDisplayMetrics();
            screenW = dm.widthPixels;
            screenH = dm.heightPixels;
        } catch (Throwable t) { /* size scoring just skipped */ }
        ViewGroup best = null;
        int bestScore = Integer.MIN_VALUE;
        List<View> chain = ancestorChain(host);
        for (int i = 0; i < chain.size(); i++) {
            View v = chain.get(i);
            if (!(v instanceof ViewGroup)) continue;
            if (VIEW_TAG.equals(v.getTag())) continue;
            String cn = v.getClass().getName();
            int score = i * 2; // higher ancestor = closer to window root
            if (v.getVisibility() == View.VISIBLE) score += 40;
            else if (v.getVisibility() == View.INVISIBLE) score += 5;
            else score -= 200; // GONE legacy roots (Pixel v1.3 lesson)
            if (v.getAlpha() > 0.05f) score += 20; else score -= 120;
            if (v.isShown()) score += 80;
            if (v.isAttachedToWindow()) score += 30;
            if (screenW > 0 && v.getWidth() >= screenW * 0.8f) score += 30;
            if (screenH > 0 && v.getHeight() >= screenH * 0.6f) score += 30;
            if (cn.endsWith("NotificationShadeWindowView")) score += 60;
            else if (cn.endsWith("NotificationPanelView")) score += 55;
            else if (cn.endsWith("KeyguardRootView")) score += 50;
            else if (cn.endsWith(".PanelView")) score += 35;
            else if (cn.endsWith("StatusBarWindowView")) score += 25;
            else if (cn.endsWith("KeyguardStatusView")) score += 10;
            else if (cn.endsWith("KeyguardBottomAreaView")) score += 5;
            if (cn.contains("NotificationStackScrollLayout")) score -= 80;
            if (cn.endsWith("KeyguardSecurityContainer")) score -= 90;
            if (cn.endsWith("KeyguardClockSwitch")) score -= 30;
            if (score > bestScore) {
                bestScore = score;
                best = (ViewGroup) v;
            }
        }
        return best;
    }

    private static TextView findOurs(ViewGroup parent) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View c = parent.getChildAt(i);
            if (VIEW_TAG.equals(c.getTag()) && c instanceof TextView) {
                return (TextView) c;
            }
        }
        return null;
    }

    private static TextView overlay() {
        return overlayRef == null ? null : overlayRef.get();
    }

    private static void ensureOverlay(View host, String why) {
        Context ctx = host.getContext();
        if (ctx == null) {
            xlog("AlarmCountdown ensureOverlay: host context null via " + why);
            return;
        }
        ensureReceiver(ctx);

        // v2.8: Pixel scene root wins when present; Samsung/OneUI
        // falls back to the best shown full-screen ancestor. If a
        // scene root appears later, ensureOverlay moves the overlay.
        ViewGroup scene = chooseRoot(host);
        logCandidates(host, scene, why);
        if (scene == null) {
            diagTarget = "none (no root from "
                    + host.getClass().getName() + ")";
            writeDiagState("no-root");
            return;
        }
        diagTarget = scene.getClass().getName() + "/" + idName(scene)
                + " shown=" + scene.isShown()
                + " vis=" + visName(scene.getVisibility());
        // Do not move a working overlay out of a shown root into a
        // not-shown one (SCREEN_ON re-ensures every host; last host
        // must not win over the good root). Scene root always wins.
        TextView current = overlay();
        if (current != null
                && current.getParent() instanceof ViewGroup
                && current.getParent() != scene
                && !SCENE_ROOT.equals(scene.getClass().getName())) {
            ViewGroup curParent = (ViewGroup) current.getParent();
            boolean curGood = curParent.isShown()
                    && curParent.getVisibility() == View.VISIBLE
                    && curParent.getAlpha() > 0.05f;
            boolean newGood = scene.isShown()
                    && scene.getVisibility() == View.VISIBLE
                    && scene.getAlpha() > 0.05f;
            boolean curIsScene = SCENE_ROOT.equals(
                    curParent.getClass().getName());
            // Never leave the Pixel scene root for a non-scene root,
            // and never flap between two shown Samsung roots.
            if (curIsScene || (curGood && !newGood)
                    || (curGood && newGood)) {
                sceneRootRef = new WeakReference<ViewGroup>(curParent);
                updateAll("keep-shown-root");
                return;
            }
        }
        sceneRootRef = new WeakReference<ViewGroup>(scene);
        listenToSceneRoot(scene);
        findBouncerViews(scene);

        TextView tv = overlay();
        if (tv != null && tv.getParent() == scene) {
            tv.bringToFront();
            writeDiagState("already-injected");
            updateAll("already-injected");
            return;
        }
        TextView existing = findOurs(scene);
        if (existing != null) {
            overlayRef = new WeakReference<TextView>(existing);
            existing.bringToFront();
            xlog("AlarmCountdown reusing existing overlay in scene root via " + why);
            updateAll("reuse-existing");
            return;
        }
        if (tv != null && tv.getParent() instanceof ViewGroup) {
            ((ViewGroup) tv.getParent()).removeView(tv);
            xlog("AlarmCountdown moved overlay from "
                    + tv.getClass().getName() + " parent to scene root");
        }
        if (tv == null) tv = createOverlay(ctx);
        overlayRef = new WeakReference<TextView>(tv);

        ViewGroup.LayoutParams lp = overlayLayoutParams(scene, ctx);
        scene.addView(tv, lp); // last child = topmost
        tv.bringToFront();

        xlog("AlarmCountdown INJECTED overlay into " + scene.getClass().getName()
                + " via " + why
                + " childCount=" + scene.getChildCount()
                + " sceneVis=" + visName(scene.getVisibility())
                + " sceneShown=" + scene.isShown()
                + " sceneBounds=[" + scene.getLeft() + "," + scene.getTop()
                + "-" + scene.getRight() + "," + scene.getBottom() + "]");
        dumpSceneChildren(scene);
        writeDiagState("inject");
        updateAll("injected");
        scheduleMinute();
        scheduleBoundsCheck("post-inject");
    }

    private static TextView createOverlay(Context ctx) {
        TextView tv = new TextView(ctx);
        tv.setTag(VIEW_TAG);
        tv.setTextColor(Color.WHITE);
        // Match Pixel lockscreen date line: medium sans, ~16sp.
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, settings.sizeTenths / 10f);
        tv.setLetterSpacing(0.02f);
        tv.setIncludeFontPadding(false);
        tv.setGravity(Gravity.CENTER);
        // Soft shadow only, no box/pill (user said no box).
        tv.setShadowLayer(6f, 0f, 1.5f, 0x66000000);
        tv.setBackgroundColor(Color.TRANSPARENT);
        int padH = (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 4f, ctx.getResources().getDisplayMetrics());
        int padV = (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 2f, ctx.getResources().getDisplayMetrics());
        tv.setPadding(padH, padV, padH, padV);
        tv.setElevation(100f);
        tv.setTranslationZ(100f);
        tv.setClickable(false);
        tv.setFocusable(false);
        tv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return tv;
    }

    private static int topMarginPx(Context ctx) {
        int screenH = ctx.getResources().getDisplayMetrics().heightPixels;
        return (int) (screenH * (settings.posTenths / 1000f));
    }

    /** v2.3: apply position + text size to the live overlay. */
    private static void applySettingsToOverlay(TextView tv) {
        try {
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP,
                    settings.sizeTenths / 10f);
            ViewGroup.LayoutParams lp = tv.getLayoutParams();
            if (lp == null || appContext == null) return;
            int margin = topMarginPx(appContext);
            boolean changed = false;
            if (lp instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams fl = (FrameLayout.LayoutParams) lp;
                if (fl.topMargin != margin) { fl.topMargin = margin; changed = true; }
            } else if (lp instanceof RelativeLayout.LayoutParams) {
                RelativeLayout.LayoutParams rl = (RelativeLayout.LayoutParams) lp;
                if (rl.topMargin != margin) { rl.topMargin = margin; changed = true; }
            } else if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams ml =
                        (ViewGroup.MarginLayoutParams) lp;
                if (ml.topMargin != margin) { ml.topMargin = margin; changed = true; }
            }
            if (changed) tv.setLayoutParams(lp);
            positionGeneric(tv);
        } catch (Throwable t) {
            xlog("AlarmCountdown applySettings failed", t);
        }
    }

    private static ViewGroup.LayoutParams overlayLayoutParams(ViewGroup parent, Context ctx) {
        int margin = topMarginPx(ctx);
        if (parent instanceof FrameLayout) {
            FrameLayout.LayoutParams fl = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            fl.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            fl.topMargin = margin;
            xlog("AlarmCountdown layout: FrameLayout wrap top|center margin=" + margin);
            return fl;
        }
        if (parent instanceof RelativeLayout) {
            RelativeLayout.LayoutParams rl = new RelativeLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            rl.addRule(RelativeLayout.ALIGN_PARENT_TOP);
            rl.addRule(RelativeLayout.CENTER_HORIZONTAL);
            rl.topMargin = margin;
            xlog("AlarmCountdown layout: RelativeLayout wrap top|center margin=" + margin);
            return rl;
        }
        if (parent instanceof android.widget.LinearLayout) {
            android.widget.LinearLayout.LayoutParams ll =
                    new android.widget.LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            ll.gravity = Gravity.CENTER_HORIZONTAL;
            ll.topMargin = margin;
            xlog("AlarmCountdown layout: LinearLayout wrap center margin=" + margin);
            return ll;
        }
        xlog("AlarmCountdown layout: generic wrap into " + parent.getClass().getName()
                + " (will position via X/Y after layout) margin=" + margin);
        ViewGroup.MarginLayoutParams ml = new ViewGroup.MarginLayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        ml.topMargin = margin;
        return ml;
    }

    /** Non-Frame/Relative parents (some OneUI roots): centre via X/Y. */
    private static void positionGeneric(TextView tv) {
        try {
            if (!(tv.getParent() instanceof ViewGroup)) return;
            ViewGroup parent = (ViewGroup) tv.getParent();
            if (parent instanceof FrameLayout
                    || parent instanceof RelativeLayout) return;
            if (parent.getWidth() == 0 || tv.getWidth() == 0) return;
            float x = (parent.getWidth() - tv.getWidth()) / 2f;
            float y = topMarginPx(tv.getContext());
            if (Math.abs(tv.getX() - x) > 1f) tv.setX(x);
            if (Math.abs(tv.getY() - y) > 1f) tv.setY(y);
        } catch (Throwable t) { /* cosmetic */ }
    }

    private static final Set<ViewTreeObserver> PREDRAW_OBSERVERS =
            Collections.newSetFromMap(new WeakHashMap<ViewTreeObserver, Boolean>());

    /**
     * Pre-draw on the scene root: fires only when the window actually
     * draws (bouncer/shade transitions animate, so they draw), reads
     * cached view alpha/visibility only, acts only on transitions.
     * Not polling: a static lock screen does not draw.
     */
    private static void registerPreDraw(View scene) {
        try {
            ViewTreeObserver obs = scene.getViewTreeObserver();
            if (obs == null || !obs.isAlive()) return;
            synchronized (PREDRAW_OBSERVERS) {
                if (PREDRAW_OBSERVERS.contains(obs)) return;
                PREDRAW_OBSERVERS.add(obs);
            }
            obs.addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override public boolean onPreDraw() {
                    queryBouncerState("predraw");
                    evaluateBouncerViews("predraw");
                    ViewGroup scene = sceneRootRef == null
                            ? null : sceneRootRef.get();
                    if (scene != null) {
                        maybeDumpSceneChildren(scene, "predraw-child-change");
                    }
                    return true;
                }
            });
            xlog("AlarmCountdown pre-draw bouncer watch registered");
        } catch (Throwable t) {
            xlog("AlarmCountdown registerPreDraw failed", t);
        }
    }

    private static void listenToSceneRoot(final ViewGroup scene) {
        synchronized (LISTENING) {
            if (LISTENING.contains(scene)) return;
            LISTENING.add(scene);
        }
        scene.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                xlog("AlarmCountdown scene root attached shown=" + v.isShown());
                registerPreDraw(v);
                scheduleEnsure(v, "scene-attach");
            }
            @Override public void onViewDetachedFromWindow(View v) {
                xlog("AlarmCountdown scene root detached");
            }
        });
        registerPreDraw(scene);
        // v2.8: only the Pixel scene root gets a hierarchy listener;
        // replacing OneUI panel's own listener could break Samsung.
        if (!SCENE_ROOT.equals(scene.getClass().getName())) {
            xlog("AlarmCountdown root watch (non-scene) "
                    + scene.getClass().getName()
                    + " shown=" + scene.isShown());
            return;
        }
        scene.setOnHierarchyChangeListener(
                new ViewGroup.OnHierarchyChangeListener() {
                    @Override public void onChildViewAdded(View parent, View child) {
                        xlog("AlarmCountdown scene child ADDED "
                                + child.getClass().getName()
                                + " id=" + idName(child));
                        maybeDumpSceneChildren(scene, "child-added");
                    }
                    @Override public void onChildViewRemoved(View parent, View child) {
                        xlog("AlarmCountdown scene child REMOVED "
                                + child.getClass().getName()
                                + " id=" + idName(child));
                        maybeDumpSceneChildren(scene, "child-removed");
                    }
                });
        scene.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
            @Override public void onLayoutChange(View v, int l, int t, int r, int b,
                                                 int ol, int ot, int orr, int ob) {
                if (r - l == orr - ol && b - t == ob - ot) return;
                if (logOnce(HOST_LOG_ONCE, "scene-layout")) {
                    xlog("AlarmCountdown scene root layout bounds=[" + l + "," + t
                            + "-" + r + "," + b + "] shown=" + v.isShown());
                }
                TextView tv = overlay();
                if (tv != null && tv.getParent() == v
                        && tv.getVisibility() == View.VISIBLE) {
                    tv.bringToFront();
                }
            }
        });
    }

    /** After layout, log overlay bounds; self-heal zero-size placement. */
    private static void scheduleBoundsCheck(final String why) {
        HANDLER.postDelayed(new Runnable() {
            @Override public void run() {
                try {
                    TextView tv = overlay();
                    if (tv == null || tv.getParent() == null) return;
                    Rect r = new Rect();
                    boolean vis = tv.getGlobalVisibleRect(r);
                    xlog("AlarmCountdown overlay bounds check " + why
                            + " w=" + tv.getWidth() + " h=" + tv.getHeight()
                            + " x=" + tv.getX() + " y=" + tv.getY()
                            + " vis=" + visName(tv.getVisibility())
                            + " shown=" + tv.isShown()
                            + " globalVisible=" + vis + " rect=" + r
                            + " text=" + tv.getText());
                    dumpParentChain(why, tv);
                    if (tv.getVisibility() == View.VISIBLE && tv.isShown()
                            && (tv.getWidth() == 0 || tv.getHeight() == 0 || !vis)) {
                        selfHeal(tv);
                    } else if (tv.getVisibility() == View.VISIBLE && tv.isShown()) {
                        tv.bringToFront();
                    }
                } catch (Throwable t) {
                    xlog("AlarmCountdown bounds check failed", t);
                }
            }
        }, 350L);
    }

    private static void selfHeal(TextView tv) {
        try {
            int unspecified = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
            tv.measure(unspecified, unspecified);
            int w = Math.max(tv.getMeasuredWidth(), 1);
            int h = Math.max(tv.getMeasuredHeight(), 1);
            ViewGroup.LayoutParams lp = tv.getLayoutParams();
            if (lp == null) {
                lp = new FrameLayout.LayoutParams(w, h);
            } else {
                lp.width = w;
                lp.height = h;
            }
            if (lp instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams fl = (FrameLayout.LayoutParams) lp;
                fl.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                fl.topMargin = topMarginPx(tv.getContext());
            } else if (lp instanceof RelativeLayout.LayoutParams) {
                RelativeLayout.LayoutParams rl = (RelativeLayout.LayoutParams) lp;
                rl.topMargin = topMarginPx(tv.getContext());
            }
            tv.setLayoutParams(lp);
            tv.requestLayout();
            tv.bringToFront();
            xlog("AlarmCountdown SELF-HEAL explicit size w=" + w + " h=" + h
                    + " topMargin=" + topMarginPx(tv.getContext()));
            scheduleBoundsCheck("post-self-heal");
        } catch (Throwable t) {
            xlog("AlarmCountdown selfHeal failed", t);
        }
    }

    // ----------------------------------------------------------- diagnostics
    private static String idName(View v) {
        try {
            int id = v.getId();
            if (id == View.NO_ID) return "no-id";
            return v.getResources().getResourceEntryName(id) + "(" + id + ")";
        } catch (Throwable t) {
            return "id?" + v.getId();
        }
    }

    private static String visName(int v) {
        return v == View.VISIBLE ? "VISIBLE" : v == View.INVISIBLE ? "INVISIBLE" : "GONE";
    }

    private static void dumpSceneChildren(ViewGroup scene) {
        dumpSceneChildren(scene, "inject", true);
    }

    /** Deduped hierarchy dump: logs only when child-set signature changes. */
    private static void maybeDumpSceneChildren(ViewGroup scene, String why) {
        try {
            String sig = sceneChildrenSignature(scene);
            if (sig.equals(lastSceneChildrenSignature)) return;
            lastSceneChildrenSignature = sig;
            dumpSceneChildren(scene, why, false);
        } catch (Throwable t) {
            xlog("AlarmCountdown maybeDumpSceneChildren failed", t);
        }
    }

    private static String sceneChildrenSignature(ViewGroup scene) {
        StringBuilder sb = new StringBuilder();
        signatureInner(scene, 0, sb, new int[]{60});
        return sb.toString();
    }

    private static void signatureInner(View v, int depth, StringBuilder sb,
                                       int[] budget) {
        if (v == null || budget[0]-- <= 0 || depth > 3) return;
        sb.append(depth).append(':').append(v.getClass().getName())
          .append('/').append(idName(v))
          .append('/').append(visName(v.getVisibility()))
          .append('/').append(v.isShown()).append(';');
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                signatureInner(g.getChildAt(i), depth + 1, sb, budget);
            }
        }
    }

    private static void dumpSceneChildren(ViewGroup scene, String why,
                                          boolean force) {
        if (!force) {
            // signature already updated by caller
        } else {
            lastSceneChildrenSignature = sceneChildrenSignature(scene);
        }
        try {
            StringBuilder sb = new StringBuilder("AlarmCountdown SCENE CHILDREN why=")
                    .append(why).append(" count=").append(scene.getChildCount())
                    .append(" bouncerScene=").append(bouncerScene)
                    .append(" lastSceneEvent=").append(lastSceneEvent);
            dumpChildrenInner(scene, 0, sb, new int[]{60});
            xlog(sb.toString());
        } catch (Throwable t) {
            xlog("AlarmCountdown dumpSceneChildren failed", t);
        }
    }

    private static void dumpChildrenInner(View v, int depth, StringBuilder sb,
                                          int[] budget) {
        if (v == null || budget[0]-- <= 0 || depth > 3) return;
        if (depth > 0) {
            sb.append("\n");
            for (int i = 0; i < depth; i++) sb.append("  ");
            sb.append(v.getClass().getName())
              .append(" id=").append(idName(v))
              .append(" vis=").append(visName(v.getVisibility()))
              .append(" alpha=").append(v.getAlpha())
              .append(" shown=").append(v.isShown())
              .append(" bounds=[").append(v.getLeft()).append(',')
              .append(v.getTop()).append('-').append(v.getRight())
              .append(',').append(v.getBottom()).append(']');
            if (VIEW_TAG.equals(v.getTag())) sb.append(" <-- OURS");
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                dumpChildrenInner(g.getChildAt(i), depth + 1, sb, budget);
            }
        }
    }

    private static void dumpParentChain(String why, View tv) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("AlarmCountdown PARENTCHAIN ").append(why)
              .append(" tv vis=").append(visName(tv.getVisibility()))
              .append(" alpha=").append(tv.getAlpha())
              .append(" shown=").append(tv.isShown())
              .append(" bounds=[").append(tv.getLeft()).append(',').append(tv.getTop())
              .append('-').append(tv.getRight()).append(',').append(tv.getBottom()).append(']');
            Rect r = new Rect();
            boolean vis = tv.getGlobalVisibleRect(r);
            sb.append(" globalVisible=").append(vis).append(" rect=").append(r);
            View cur = tv;
            while (cur.getParent() instanceof View) {
                cur = (View) cur.getParent();
                sb.append("\n  parent ").append(cur.getClass().getName())
                  .append(" id=").append(idName(cur))
                  .append(" vis=").append(visName(cur.getVisibility()))
                  .append(" alpha=").append(cur.getAlpha())
                  .append(" shown=").append(cur.isShown())
                  .append(" bounds=[").append(cur.getLeft()).append(',').append(cur.getTop())
                  .append('-').append(cur.getRight()).append(',').append(cur.getBottom()).append(']');
            }
            xlog(sb.toString());
        } catch (Throwable t) {
            xlog("AlarmCountdown dumpParentChain failed", t);
        }
    }

    // -------------------------------------------------------------- updates
    private static synchronized void ensureReceiver(Context ctx) {
        if (receiver != null) return;
        appContext = ctx.getApplicationContext();
        receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                String a = i.getAction();
                xlog("AlarmCountdown broadcast " + a);
                if (Intent.ACTION_SCREEN_OFF.equals(a)) {
                    screenOff = true;
                    stopQueryLoop("SCREEN_OFF");
                    unlocked = false; // next wake is lock screen / AOD
                    bouncerHook = false;
                    bouncerView = false;
                    // bouncerScene kept: wake may return straight to PIN
                    // without a new showOverlay/changeScene call.
                    HANDLER.removeCallbacks(MINUTE);
                } else if (Intent.ACTION_USER_PRESENT.equals(a)
                        || Intent.ACTION_USER_UNLOCKED.equals(a)) {
                    unlocked = true; // hide immediately, stay hidden till screen off
                    stopQueryLoop(a);
                    bouncerHook = false;
                    bouncerView = false;
                    bouncerScene = false;
                    bouncerQuery = false;
                } else if (Intent.ACTION_SCREEN_ON.equals(a)) {
                    screenOff = false;
                }
                updateAll("broadcast:" + a);
                if (Intent.ACTION_SCREEN_ON.equals(a)) {
                    startQueryLoop("SCREEN_ON");
                    scheduleMinute();
                    ViewGroup scene = sceneRootRef == null ? null : sceneRootRef.get();
                    if (scene != null) {
                        maybeDumpSceneChildren(scene, "screen_on");
                    }
                    if (scene != null) scheduleEnsure(scene, "screen_on");
                    List<View> hosts;
                    synchronized (HOSTS) { hosts = new ArrayList<View>(HOSTS); }
                    xlog("AlarmCountdown SCREEN_ON re-ensure hosts=" + hosts.size());
                    writeDiagState("SCREEN_ON");
                    for (View h : hosts) scheduleEnsure(h, "screen_on");
                }
            }
        };
        IntentFilter f = new IntentFilter();
        f.addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED);
        f.addAction(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_USER_UNLOCKED);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        try {
            appContext.registerReceiver(receiver, f, Context.RECEIVER_EXPORTED);
            xlog("AlarmCountdown receiver registered");
        } catch (Throwable t) {
            try {
                appContext.registerReceiver(receiver, f);
                xlog("AlarmCountdown receiver registered (legacy)");
            } catch (Throwable t2) {
                xlog("AlarmCountdown receiver FAILED", t2);
            }
        }
    }

    private static void scheduleMinute() {
        HANDLER.removeCallbacks(MINUTE);
        if (!isInteractive()) return;
        long now = System.currentTimeMillis();
        long delay = 60000L - (now % 60000L) + 60L;
        HANDLER.postDelayed(MINUTE, delay);
    }

    private static boolean isInteractive() {
        try {
            if (appContext == null) return true;
            PowerManager pm = (PowerManager) appContext.getSystemService(Context.POWER_SERVICE);
            return pm == null || pm.isInteractive();
        } catch (Throwable t) {
            return true;
        }
    }

    private static String keyguardState = "?";
    private static long lastAlarmTriggerLogged = Long.MIN_VALUE;

    private static boolean isKeyguardShowing() {
        try {
            if (appContext == null) return true;
            KeyguardManager km =
                    (KeyguardManager) appContext.getSystemService(Context.KEYGUARD_SERVICE);
            if (km == null) return true;
            boolean locked = km.isKeyguardLocked();
            boolean deviceLocked = km.isDeviceLocked();
            String showing = "n/a";
            boolean showingVal = false;
            try {
                Object r = km.getClass().getMethod("isKeyguardShowing").invoke(km);
                showingVal = Boolean.TRUE.equals(r);
                showing = String.valueOf(showingVal);
            } catch (Throwable t) {
                showing = "reflect-failed";
            }
            keyguardState = "locked=" + locked + " deviceLocked=" + deviceLocked
                    + " showing=" + showing;
            if (locked || deviceLocked) return true;
            if ("true".equals(showing)) return true;
            if ("false".equals(showing)) return false;
            // Reflection unavailable: swipe-only lock screen reports
            // locked=false. Default to showing; the explicit unlocked flag
            // (USER_PRESENT) still hides us after a real unlock.
            return true;
        } catch (Throwable t) {
            keyguardState = "error";
            return true;
        }
    }

    /** v3.3: running-timer second line, end time published by the
     *  app in Settings.Global. Fail-silent: any error = no line. */
    private static volatile boolean timerActive;
    private static String timerLine() {
        try {
            long end = android.provider.Settings.Global.getLong(
                    appContext.getContentResolver(),
                    "alarmcountdown_timer_end", 0L);
            long diff = end - System.currentTimeMillis();
            timerActive = diff > 0;
            if (!timerActive) return null;
            long secs = (diff + 999L) / 1000L;
            long h = secs / 3600, m = (secs % 3600) / 60, s = secs % 60;
            return h > 0
                    ? String.format(java.util.Locale.US,
                            "Timer %d:%02d:%02d", h, m, s)
                    : String.format(java.util.Locale.US,
                            "Timer %02d:%02d", m, s);
        } catch (Throwable t) {
            timerActive = false;
            return null;
        }
    }

    private static String countdownText() {
        try {
            if (appContext == null) return null;
            String timer = timerLine();
            AlarmManager am = (AlarmManager) appContext.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return null;
            AlarmManager.AlarmClockInfo info = am.getNextAlarmClock();
            if (info == null) {
                if (lastAlarmTriggerLogged != -1L) {
                    lastAlarmTriggerLogged = -1L;
                    xlog("AlarmCountdown getNextAlarmClock=null (no alarm-clock alarm)");
                }
                return timer;
            }
            long diff = info.getTriggerTime() - System.currentTimeMillis();
            lastAlarmDiffMs = diff; // v3.2 sunrise
            if (info.getTriggerTime() != lastAlarmTriggerLogged) {
                lastAlarmTriggerLogged = info.getTriggerTime();
                xlog("AlarmCountdown getNextAlarmClock trigger="
                        + info.getTriggerTime() + " diffMs=" + diff);
            }
            if (diff <= 0) return timer;
            long mins = (diff + 59999L) / 60000L;
            long h = mins / 60, m = mins % 60;
            String dur = h >= 24 ? (h / 24) + "d " + (h % 24) + "h"
                    : h > 0 ? h + "h " + m + "m" : m + "m";
            String alarm;
            if (settings.showTime) {
                String when = new java.text.SimpleDateFormat("HH:mm",
                        java.util.Locale.getDefault())
                        .format(new java.util.Date(info.getTriggerTime()));
                alarm = "Alarm " + when + " \u00b7 in " + dur;
            } else {
                alarm = "Alarm in " + dur;
            }
            return timer == null ? alarm : alarm + "\n" + timer;
        } catch (Throwable t) {
            xlog("AlarmCountdown countdownText failed", t);
            return null;
        }
    }

    /**
     * Premium two-tone: "Alarm in " in softer white, the duration
     * ("7h 26m") full white, bold, a touch larger. No emoji/icon:
     * the date line above already carries the alarm glyph.
     */
    private static CharSequence styledCountdown(String plain) {
        try {
            if (plain == null) return plain;
            int nl = plain.indexOf('\n');
            if (nl >= 0) {
                // Alarm line styled as before, timer line smaller mint.
                SpannableString both = new SpannableString(plain);
                CharSequence head = styledCountdown(plain.substring(0, nl));
                if (head instanceof Spanned) {
                    Object[] spans = ((Spanned) head).getSpans(
                            0, nl, Object.class);
                    for (Object sp : spans) {
                        both.setSpan(sp, ((Spanned) head).getSpanStart(sp),
                                ((Spanned) head).getSpanEnd(sp),
                                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
                both.setSpan(new ForegroundColorSpan(0xE69FD8B4),
                        nl + 1, plain.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                both.setSpan(new RelativeSizeSpan(0.85f),
                        nl + 1, plain.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                return both;
            }
            int inIdx = plain.indexOf(" in ");
            if (inIdx < 0) {
                // Timer-only line.
                SpannableString ts = new SpannableString(plain);
                ts.setSpan(new ForegroundColorSpan(0xE69FD8B4), 0,
                        plain.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                return ts;
            }
            int prefixLen = inIdx + 4; // "Alarm in " / "Alarm 08:30 \u00b7 in "
            if (plain.length() <= prefixLen) return plain;
            int style = AlarmSettings.clamp(settings.style, 0,
                    AlarmSettings.STYLE_NAMES.length - 1);
            // v3.2 sunrise: warm glow in last 15 min before alarm.
            boolean sunriseGlow = settings.sunrise
                    && lastAlarmDiffMs > 0
                    && lastAlarmDiffMs <= 15L * 60000L;
            int prefixColor = sunriseGlow ? 0xE6FFC08A
                    : AlarmSettings.STYLE_PREFIX[style];
            int durationColor = sunriseGlow ? 0xFFFF9E45
                    : AlarmSettings.STYLE_DURATION[style];
            SpannableString ss = new SpannableString(plain);
            ss.setSpan(new ForegroundColorSpan(
                    prefixColor), 0, prefixLen,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            ss.setSpan(new ForegroundColorSpan(
                    durationColor), prefixLen,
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

    private static volatile long lastAlarmDiffMs = -1L; // v3.2 sunrise
    private static boolean evaluatingBouncer;
    private static Boolean lastShowApplied;
    private static Boolean lastLoggedShow;
    private static String lastLoggedText;
    private static Boolean lastLoggedBouncer;
    private static Boolean lastLoggedUnlocked;

    private static void updateAll(final String why) {
        refreshSettings();
        // Refresh view-based bouncer state first (cached views only).
        // Guard: a transition inside evaluate posts its own updateAll.
        if (!evaluatingBouncer) {
            evaluatingBouncer = true;
            try {
                evaluateBouncerViews("updateAll:" + why);
            } finally {
                evaluatingBouncer = false;
            }
        }
        final String text = countdownText();
        final boolean interactive = isInteractive();
        final boolean keyguard = isKeyguardShowing();
        final boolean bouncer = bouncerShowing();
        lastBaseShow = (settings.enabled || timerActive) && text != null && interactive && keyguard && !unlocked; // v2.5 master toggle; v3.3 timer line independent
        // v2.1: query loop active only while interactive + locked
        // + not unlocked + screen on (base-show = would show ignoring
        // bouncer). Idempotent; logs transitions only.
        if (lastBaseShow && !screenOff) {
            startQueryLoop("updateAll:" + why);
        } else if (unlocked || screenOff || !interactive) {
            stopQueryLoop("updateAll:" + why);
        }
        final boolean show = lastBaseShow && !bouncer;
        HANDLER.post(new Runnable() {
            @Override public void run() {
                TextView tv = overlay();
                boolean applied = false;
                if (tv != null && tv.getParent() != null) {
                    try {
                        applySettingsToOverlay(tv);
                        if (show) {
                            tv.setText(styledCountdown(text));
                            tv.setVisibility(View.VISIBLE);
                            tv.bringToFront();
                        } else {
                            tv.setVisibility(View.GONE);
                        }
                        applied = true;
                    } catch (Throwable t) {
                        xlog("AlarmCountdown updateAll overlay failed", t);
                    }
                }
                // State-change-only logging (v1.9): v1.8 logged every
                // already-injected retry because lastScene changed on
                // each transition step, truncating the diagnostic
                // before the PIN test. Log only when show / bouncer /
                // unlocked / text actually changes.
                boolean showChanged = lastLoggedShow == null
                        || lastLoggedShow != show;
                String logText = text == null ? null
                        : text.replaceAll("Timer [0-9:]+", "Timer *");
                boolean stateChanged = showChanged
                        || lastLoggedBouncer == null
                        || lastLoggedBouncer != bouncer
                        || lastLoggedUnlocked == null
                        || lastLoggedUnlocked != unlocked
                        || (logText == null ? lastLoggedText != null
                                         : !logText.equals(lastLoggedText));
                if (stateChanged) {
                    lastLoggedShow = show;
                    lastLoggedBouncer = bouncer;
                    lastLoggedUnlocked = unlocked;
                    lastLoggedText = logText;
                    xlog("AlarmCountdown " + (showChanged ? "SHOWCHANGE " : "")
                            + "updateAll why=" + why
                            + " text=" + text + " show=" + show
                            + " applied=" + applied
                            + " interactive=" + interactive
                            + " keyguardShowing=" + keyguard
                            + " " + keyguardState
                            + " unlocked=" + unlocked
                            + " bouncer=" + bouncer
                            + " (hook=" + bouncerHook + " view=" + bouncerView
                            + " scene=" + bouncerScene
                            + " query=" + bouncerQuery
                            + " lastScene=" + lastSceneEvent + ")"
                            + " overlay=" + (tv == null ? "null"
                                    : tv.getParent() == null
                                            ? "no-parent" : "attached"));
                    writeDiagState("updateAll:" + why);
                }
                if (show && applied
                        && (lastShowApplied == null || lastShowApplied != show)) {
                    scheduleBoundsCheck("showchange:" + why);
                }
                lastShowApplied = show;
            }
        });
    }
}
