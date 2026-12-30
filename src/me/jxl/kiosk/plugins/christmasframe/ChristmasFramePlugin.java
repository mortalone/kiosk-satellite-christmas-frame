// SPDX-License-Identifier: MIT
package me.jxl.kiosk.plugins.christmasframe;

import android.app.Activity;
import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowManager;
import android.widget.FrameLayout;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import me.jxl.kiosk.plugins.KioskPlugin;
import me.jxl.kiosk.plugins.PluginHost;

public final class ChristmasFramePlugin implements KioskPlugin {
    private static final String[] THEME_MODE_OPTIONS = new String[]{
            "Automatisk",
            "Jul / Vinter",
            "Nytår (Optakt)",
            "Nytår (Fest!)",
            "Fødselsdag",
            "Bryllupsdag",
            "Mærkedag",
            "Slukket"
    };
    private static final String[] SNOW_MODE_OPTIONS = new String[]{
            "Naturlig (med pauser)",
            "Altid let sne",
            "Altid tæt sne",
            "Ingen sne"
    };
    private static final String[] OPACITY_OPTIONS = new String[]{
            "100%", "90%", "85%", "75%", "60%", "40%"
    };
    private static final String[] CANDLE_POSITION_OPTIONS = new String[]{
            "Nederst højre", "Nederst venstre", "Nederst midt", "Øverst højre", "Øverst venstre"
    };
    private static final String[] CANDLE_SIZE_OPTIONS = new String[]{
            "Lille", "Medium", "Stor", "Ekstra stor"
    };

    private static volatile View lastMountedFrame;

    private PluginHost host;
    private Context context;
    private WindowManager windowManager;
    private final Handler main = new Handler(Looper.getMainLooper());

    private BroadcastReceiver dreamReceiver;
    private Application.ActivityLifecycleCallbacks lifecycleCallbacks;
    private Activity currentActivity;

    // Settings
    private boolean enabled = true;
    private String themeMode = "Automatisk";
    private String countdownEntity = "";
    private String overlayTarget = "Screensaver only";
    private String visibilityEntity = "";
    private String visibilityCondition = "Equals";
    private String visibilityValue = "on";
    private String snowMode = "Naturlig (med pauser)";
    private int snowIntensity = 75;
    private boolean showSnowEdges = true;
    private String edgeSize = "Medium";
    private boolean showIcicles = true;
    private boolean iciclesBreak = true;
    private int icicleBreakIntervalSec = 35;
    private int opacity = 85;
    private int targetFps = 30;
    private boolean showCalendarCandle = true;
    private String candlePosition = "Nederst højre";
    private String candleSize = "Medium";
    private int candleOffsetX = 20;
    private int candleOffsetY = 24;

    // Runtime state
    private boolean kioskScreensaverActive = false;
    private boolean dreaming = false;
    private String subscribedVisibilityEntity = "";
    private String visibilityEntityState = "";
    private String subscribedCountdownEntity = "";
    private String countdownEntityState = "";
    private ChristmasFrameView frameView;
    private String lastTelemetry = "";

    @Override
    public void start(PluginHost host, Map<String, Object> settings) throws Exception {
        this.host = host;
        this.context = applicationContext(host);
        if (this.context != null) {
            this.windowManager = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
            registerDreamReceiver();
            registerActivityLifecycle();
        }

        applySettings(settings);
        publishControls();

        if (this.host != null) {
            this.host.subscribe("screensaver.state");
            this.host.subscribe("screensaver.view");
            syncVisibilitySubscription();
            syncCountdownSubscription();

            try {
                this.host.executeCommand("isScreensaverActive", Collections.emptyMap(), (ok, data, err) -> {
                    if (ok && data instanceof Boolean) {
                        kioskScreensaverActive = (Boolean) data;
                        main.post(this::updateOverlayState);
                    }
                });
            } catch (Throwable ignored) {}

            try {
                this.host.status("Christmas Frame Overlay ready.", false);
            } catch (Throwable ignored) {}
        }

        main.post(this::updateOverlayState);
    }

    @Override
    public void configure(Map<String, Object> settings) throws Exception {
        applySettings(settings);
        syncVisibilitySubscription();
        syncCountdownSubscription();
        publishControls();
        main.post(this::updateOverlayState);
    }

    @Override
    public void execute(String command, Map<String, Object> arguments) throws Exception {
        if ("dropIcicleNow".equals(command)) {
            main.post(() -> {
                if (frameView != null) frameView.triggerIcicleBreakNow();
            });
        } else if ("triggerSnowFlurry".equals(command)) {
            main.post(() -> {
                if (frameView != null) frameView.triggerSnowFlurryNow();
            });
        } else if ("triggerFireworkNow".equals(command)) {
            main.post(() -> {
                if (frameView != null) frameView.triggerFireworkNow();
            });
        }
    }

    @Override
    public void onEvent(String event, Map<String, Object> payload) throws Exception {
        if (event == null) return;
        Map<String, Object> safePayload = payload != null ? payload : Collections.emptyMap();

        if ("ks.screensaver.state".equals(event) || "screensaver.state".equals(event)) {
            if (safePayload.containsKey("active")) {
                kioskScreensaverActive = Boolean.TRUE.equals(safePayload.get("active"));
                main.post(this::updateOverlayState);
            }
            return;
        }

        if ("select.juleramme_tema".equals(event)) {
            Object opt = safePayload.get("option");
            if (opt != null) {
                themeMode = String.valueOf(opt);
                persistSingleSetting("themeMode", themeMode);
                publishControls();
                main.post(this::updateOverlayState);
            }
            return;
        }

        if ("switch.juleramme_aktiv".equals(event)) {
            enabled = Boolean.TRUE.equals(safePayload.get("on"));
            persistSingleSetting("enabled", enabled);
            publishControls();
            main.post(this::updateOverlayState);
            return;
        }

        if ("switch.juleramme_istapper".equals(event)) {
            showIcicles = Boolean.TRUE.equals(safePayload.get("on"));
            persistSingleSetting("showIcicles", showIcicles);
            publishControls();
            main.post(this::updateOverlayState);
            return;
        }

        if ("switch.juleramme_snekanter".equals(event)) {
            showSnowEdges = Boolean.TRUE.equals(safePayload.get("on"));
            persistSingleSetting("showSnowEdges", showSnowEdges);
            publishControls();
            main.post(this::updateOverlayState);
            return;
        }

        if ("select.juleramme_snetilstand".equals(event)) {
            Object opt = safePayload.get("option");
            if (opt != null) {
                snowMode = String.valueOf(opt);
                persistSingleSetting("snowMode", snowMode);
                publishControls();
                main.post(this::updateOverlayState);
            }
            return;
        }

        if ("select.juleramme_opacitet".equals(event)) {
            Object opt = safePayload.get("option");
            if (opt != null) {
                try {
                    opacity = clamp(Integer.parseInt(String.valueOf(opt).replace("%", "").trim()), 20, 100);
                    persistSingleSetting("opacity", opacity);
                    publishControls();
                    main.post(this::updateOverlayState);
                } catch (Throwable ignored) {}
            }
            return;
        }

        if ("switch.juleramme_kalenderlys".equals(event)) {
            showCalendarCandle = Boolean.TRUE.equals(safePayload.get("on"));
            persistSingleSetting("showCalendarCandle", showCalendarCandle);
            publishControls();
            main.post(this::updateOverlayState);
            return;
        }

        if ("select.juleramme_lys_placering".equals(event)) {
            Object opt = safePayload.get("option");
            if (opt != null) {
                candlePosition = String.valueOf(opt);
                persistSingleSetting("candlePosition", candlePosition);
                publishControls();
                main.post(this::updateOverlayState);
            }
            return;
        }

        if ("select.juleramme_lys_storrelse".equals(event)) {
            Object opt = safePayload.get("option");
            if (opt != null) {
                candleSize = String.valueOf(opt);
                persistSingleSetting("candleSize", candleSize);
                publishControls();
                main.post(this::updateOverlayState);
            }
            return;
        }

        if (event.startsWith("ks.ha.entity.")) {
            Object idObj = safePayload.get("entityId");
            String id = idObj != null ? String.valueOf(idObj) : event.substring("ks.ha.entity.".length());
            String newState = safePayload.get("state") == null ? "" : String.valueOf(safePayload.get("state"));
            boolean changed = false;
            if (!subscribedVisibilityEntity.isEmpty() && subscribedVisibilityEntity.equals(id)) {
                visibilityEntityState = newState;
                changed = true;
            }
            if (!subscribedCountdownEntity.isEmpty() && subscribedCountdownEntity.equals(id)) {
                countdownEntityState = newState;
                changed = true;
            }
            if (changed) {
                main.post(this::updateOverlayState);
            }
        }
    }

    @Override
    public void stop() throws Exception {
        main.removeCallbacksAndMessages(null);
        if (host != null) {
            try { host.unsubscribe("screensaver.state"); } catch (Throwable ignored) {}
            try { host.unsubscribe("screensaver.view"); } catch (Throwable ignored) {}
            if (!subscribedVisibilityEntity.isEmpty()) {
                try { host.unsubscribe("ha.entity." + subscribedVisibilityEntity); } catch (Throwable ignored) {}
                subscribedVisibilityEntity = "";
            }
            if (!subscribedCountdownEntity.isEmpty()) {
                try { host.unsubscribe("ha.entity." + subscribedCountdownEntity); } catch (Throwable ignored) {}
                subscribedCountdownEntity = "";
            }
            removeControls();
        }
        if (dreamReceiver != null && context != null) {
            try { context.unregisterReceiver(dreamReceiver); } catch (Throwable ignored) {}
            dreamReceiver = null;
        }
        if (lifecycleCallbacks != null && context instanceof Application) {
            try { ((Application) context).unregisterActivityLifecycleCallbacks(lifecycleCallbacks); } catch (Throwable ignored) {}
            lifecycleCallbacks = null;
        }
        main.post(this::teardownFrame);
        host = null;
        context = null;
        windowManager = null;
    }

    private void applySettings(Map<String, Object> values) {
        if (values == null) return;
        enabled = boolSetting(values, "enabled", true);
        themeMode = stringSetting(values, "themeMode", "Automatisk");
        countdownEntity = stringSetting(values, "countdownEntity", "");
        overlayTarget = stringSetting(values, "overlayTarget", "Screensaver only");
        visibilityEntity = stringSetting(values, "visibilityEntity", "");
        visibilityCondition = stringSetting(values, "visibilityCondition", "Equals");
        visibilityValue = stringSetting(values, "visibilityValue", "on");
        snowMode = stringSetting(values, "snowMode", "Naturlig (med pauser)");
        snowIntensity = clamp(intSetting(values, "snowIntensity", 75), 15, 180);
        showSnowEdges = boolSetting(values, "showSnowEdges", true);
        edgeSize = stringSetting(values, "edgeSize", "Medium");
        showIcicles = boolSetting(values, "showIcicles", true);
        iciclesBreak = boolSetting(values, "iciclesBreak", true);
        icicleBreakIntervalSec = clamp(intSetting(values, "icicleBreakIntervalSec", 35), 10, 180);
        opacity = clamp(intSetting(values, "opacity", 85), 20, 100);
        targetFps = clamp(intSetting(values, "targetFps", 30), 15, 60);
        showCalendarCandle = boolSetting(values, "showCalendarCandle", true);
        candlePosition = stringSetting(values, "candlePosition", "Nederst højre");
        candleSize = stringSetting(values, "candleSize", "Medium");
        candleOffsetX = clamp(intSetting(values, "candleOffsetX", 20), 0, 260);
        candleOffsetY = clamp(intSetting(values, "candleOffsetY", 24), 0, 260);
    }

    private String nearestOpacityOption() {
        String best = "85%";
        int bestDiff = 999;
        for (String opt : OPACITY_OPTIONS) {
            int val = Integer.parseInt(opt.replace("%", ""));
            int diff = Math.abs(val - opacity);
            if (diff < bestDiff) {
                bestDiff = diff;
                best = opt;
            }
        }
        return best;
    }

    private void publishControls() {
        if (host == null) return;
        try { host.publishSwitch("juleramme_aktiv", "Juleramme: Aktiv", enabled); } catch (Throwable ignored) {}
        try { host.publishSelect("juleramme_tema", "Juleramme: Tema", THEME_MODE_OPTIONS, themeMode); } catch (Throwable ignored) {}
        try { host.publishSwitch("juleramme_istapper", "Juleramme: Istapper", showIcicles); } catch (Throwable ignored) {}
        try { host.publishSwitch("juleramme_snekanter", "Juleramme: Snekanter", showSnowEdges); } catch (Throwable ignored) {}
        try { host.publishSelect("juleramme_snetilstand", "Juleramme: Snetilstand", SNOW_MODE_OPTIONS, snowMode); } catch (Throwable ignored) {}
        try { host.publishSelect("juleramme_opacitet", "Juleramme: Opacitet", OPACITY_OPTIONS, nearestOpacityOption()); } catch (Throwable ignored) {}
        try { host.publishSwitch("juleramme_kalenderlys", "Juleramme: Kalenderlys", showCalendarCandle); } catch (Throwable ignored) {}
        try { host.publishSelect("juleramme_lys_placering", "Juleramme: Lys placering", CANDLE_POSITION_OPTIONS, candlePosition); } catch (Throwable ignored) {}
        try { host.publishSelect("juleramme_lys_storrelse", "Juleramme: Lys størrelse", CANDLE_SIZE_OPTIONS, candleSize); } catch (Throwable ignored) {}
    }

    private void removeControls() {
        if (host == null) return;
        try { host.removeSwitch("juleramme_aktiv"); } catch (Throwable ignored) {}
        try { host.removeSelect("juleramme_tema"); } catch (Throwable ignored) {}
        try { host.removeSwitch("juleramme_istapper"); } catch (Throwable ignored) {}
        try { host.removeSwitch("juleramme_snekanter"); } catch (Throwable ignored) {}
        try { host.removeSelect("juleramme_snetilstand"); } catch (Throwable ignored) {}
        try { host.removeSelect("juleramme_opacitet"); } catch (Throwable ignored) {}
        try { host.removeSwitch("juleramme_kalenderlys"); } catch (Throwable ignored) {}
        try { host.removeSelect("juleramme_lys_placering"); } catch (Throwable ignored) {}
        try { host.removeSelect("juleramme_lys_storrelse"); } catch (Throwable ignored) {}
        try { host.removeTextSensor("juleramme_telemetri"); } catch (Throwable ignored) {}
    }

    private void persistSingleSetting(String key, Object value) {
        if (host == null) return;
        Map<String, Object> patch = new HashMap<>();
        patch.put(key, value);
        try { host.saveSettings(patch); } catch (Throwable ignored) {}
    }

    private void syncVisibilitySubscription() {
        if (host == null) return;
        String target = visibilityEntity == null ? "" : visibilityEntity.trim();
        if (target.equals(subscribedVisibilityEntity)) return;
        if (!subscribedVisibilityEntity.isEmpty()) {
            try { host.unsubscribe("ha.entity." + subscribedVisibilityEntity); } catch (Throwable ignored) {}
            subscribedVisibilityEntity = "";
            visibilityEntityState = "";
        }
        if (!target.isEmpty()) {
            subscribedVisibilityEntity = target;
            try { host.subscribe("ha.entity." + target); } catch (Throwable ignored) {}
        }
    }

    private void syncCountdownSubscription() {
        if (host == null) return;
        String target = countdownEntity == null ? "" : countdownEntity.trim();
        if (target.equals(subscribedCountdownEntity)) return;
        if (!subscribedCountdownEntity.isEmpty()) {
            try { host.unsubscribe("ha.entity." + subscribedCountdownEntity); } catch (Throwable ignored) {}
            subscribedCountdownEntity = "";
            countdownEntityState = "";
        }
        if (!target.isEmpty()) {
            subscribedCountdownEntity = target;
            try { host.subscribe("ha.entity." + target); } catch (Throwable ignored) {}
        }
    }

    private String evaluateHideReason() {
        if (!enabled) return "disabled_by_switch";
        boolean targetOk;
        if ("Always (Screensaver + Dashboards)".equals(overlayTarget)) {
            targetOk = true;
        } else if ("Screensaver + Fotoo".equals(overlayTarget)) {
            targetOk = kioskScreensaverActive || dreaming;
        } else {
            targetOk = kioskScreensaverActive;
        }
        if (!targetOk) return "screensaver_inactive";

        if (!subscribedVisibilityEntity.isEmpty()) {
            String actual = visibilityEntityState == null ? "" : visibilityEntityState.trim();
            String expected = visibilityValue == null ? "" : visibilityValue.trim();
            boolean match;
            if ("Not equals".equals(visibilityCondition)) {
                match = !actual.equalsIgnoreCase(expected);
            } else if ("Not empty".equals(visibilityCondition)) {
                match = !actual.isEmpty() && !"unknown".equalsIgnoreCase(actual) && !"unavailable".equalsIgnoreCase(actual);
            } else {
                match = actual.equalsIgnoreCase(expected);
            }
            if (!match) return "visibility_entity=" + (actual.isEmpty() ? "unknown" : actual);
        }
        return null;
    }

    private void updateOverlayState() {
        String hideReason = evaluateHideReason();
        if (hideReason != null) {
            teardownFrame();
            publishTelemetry("HIDDEN|" + hideReason);
            return;
        }
        ensureFrameMounted();
    }

    private void ensureFrameMounted() {
        if (context == null) return;
        if (frameView == null) {
            removeStaleFrame();
            String pkgPath = "";
            if (host != null) {
                try {
                    String p = host.packagePath();
                    if (p != null) pkgPath = p;
                } catch (Throwable ignored) {}
            }
            frameView = new ChristmasFrameView(context, pkgPath, (phase, flakes, broken, assetSummary) ->
                    publishTelemetry("SHOWN|" + phase + "|flakes=" + flakes + "|broken=" + broken + "|" + assetSummary));
            frameView.configure(themeMode, countdownEntityState,
                    snowMode, snowIntensity, showSnowEdges, edgeSize,
                    showIcicles, iciclesBreak, icicleBreakIntervalSec, opacity, targetFps,
                    showCalendarCandle, candlePosition, candleSize, candleOffsetX, candleOffsetY);
            if (addFullScreenOverlay(frameView)) {
                lastMountedFrame = frameView;
                frameView.startAnimation();
                publishTelemetry("SHOWN|themeMode=" + themeMode + "|mode=" + snowMode + "|edges=" + showSnowEdges + "|icicles=" + showIcicles + "|candle=" + showCalendarCandle);
            }
        } else {
            frameView.configure(themeMode, countdownEntityState,
                    snowMode, snowIntensity, showSnowEdges, edgeSize,
                    showIcicles, iciclesBreak, icicleBreakIntervalSec, opacity, targetFps,
                    showCalendarCandle, candlePosition, candleSize, candleOffsetX, candleOffsetY);
            frameView.startAnimation();
        }
    }

    private void teardownFrame() {
        if (frameView != null) {
            frameView.destroyBitmaps();
            removeOverlayView(frameView);
            if (lastMountedFrame == frameView) lastMountedFrame = null;
            frameView = null;
        }
    }

    private void removeStaleFrame() {
        View stale = lastMountedFrame;
        lastMountedFrame = null;
        if (stale != null && stale != frameView) {
            if (stale instanceof ChristmasFrameView) ((ChristmasFrameView) stale).stopAnimation();
            removeOverlayView(stale);
        }
        try {
            Activity activity = activeKioskActivity();
            if (activity == null) return;
            View content = activity.findViewById(android.R.id.content);
            if (!(content instanceof ViewGroup)) return;
            ViewGroup root = (ViewGroup) content;
            for (int i = root.getChildCount() - 1; i >= 0; i--) {
                View child = root.getChildAt(i);
                if (child != frameView && child.getClass().getName().equals(ChristmasFrameView.class.getName())) {
                    root.removeViewAt(i);
                }
            }
        } catch (Throwable ignored) {}
    }

    private void publishTelemetry(String state) {
        if (host == null || state == null) return;
        String trimmed = state.length() > 240 ? state.substring(0, 240) : state;
        if (trimmed.equals(lastTelemetry)) return;
        lastTelemetry = trimmed;
        try {
            host.publishTextSensor("juleramme_telemetri", "Juleramme: Telemetri", trimmed);
        } catch (Throwable ignored) {}
    }

    private boolean addFullScreenOverlay(View view) {
        if (view == null) return false;
        if (!dreaming) {
            Activity activity = activeKioskActivity();
            if (activity != null) {
                View content = activity.findViewById(android.R.id.content);
                if (content instanceof FrameLayout) {
                    FrameLayout root = (FrameLayout) content;
                    FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            Gravity.FILL);
                    root.addView(view, params);
                    if (Build.VERSION.SDK_INT >= 21) view.setZ(92000f);
                    view.bringToFront();
                    root.invalidate();
                    return true;
                }
            }
        }

        if (windowManager == null) return false;
        try {
            WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    Build.VERSION.SDK_INT >= 26
                            ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                            : WindowManager.LayoutParams.TYPE_PHONE,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            params.gravity = Gravity.FILL;
            windowManager.addView(view, params);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void removeOverlayView(View view) {
        if (view == null) return;
        try {
            ViewParent parent = view.getParent();
            if (parent instanceof ViewGroup) {
                ((ViewGroup) parent).removeView(view);
                return;
            }
        } catch (Throwable ignored) {}
        if (windowManager != null) {
            try { windowManager.removeViewImmediate(view); } catch (Throwable ignored) {}
        }
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static String stringSetting(Map<String, Object> m, String k, String def) {
        Object v = m.get(k);
        return v != null ? String.valueOf(v).trim() : def;
    }

    private static int intSetting(Map<String, Object> m, String k, int def) {
        Object v = m.get(k);
        if (v instanceof Number) return ((Number) v).intValue();
        if (v != null) {
            try { return Integer.parseInt(String.valueOf(v).trim()); } catch (Throwable ignored) {}
        }
        return def;
    }

    private static boolean boolSetting(Map<String, Object> m, String k, boolean def) {
        Object v = m.get(k);
        if (v instanceof Boolean) return (Boolean) v;
        if (v != null) {
            String s = String.valueOf(v).trim().toLowerCase(Locale.US);
            if ("true".equals(s) || "1".equals(s) || "on".equals(s)) return true;
            if ("false".equals(s) || "0".equals(s) || "off".equals(s)) return false;
        }
        return def;
    }

    private void registerDreamReceiver() {
        dreamReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                String act = intent.getAction();
                if ("android.intent.action.DREAMING_STARTED".equals(act)) {
                    dreaming = true;
                    updateOverlayState();
                } else if ("android.intent.action.DREAMING_STOPPED".equals(act)) {
                    dreaming = false;
                    updateOverlayState();
                }
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction("android.intent.action.DREAMING_STARTED");
        filter.addAction("android.intent.action.DREAMING_STOPPED");
        try { context.registerReceiver(dreamReceiver, filter); } catch (Throwable ignored) {}
    }

    private void registerActivityLifecycle() {
        if (!(context instanceof Application)) return;
        lifecycleCallbacks = new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityResumed(Activity activity) {
                currentActivity = activity;
                main.post(ChristmasFramePlugin.this::updateOverlayState);
            }
            @Override public void onActivityPaused(Activity activity) {}
            @Override public void onActivityStarted(Activity activity) {}
            @Override public void onActivityStopped(Activity activity) {}
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle outState) {}
            @Override public void onActivityCreated(Activity activity, Bundle savedInstanceState) {}
            @Override public void onActivityDestroyed(Activity activity) {
                if (currentActivity == activity) currentActivity = null;
            }
        };
        ((Application) context).registerActivityLifecycleCallbacks(lifecycleCallbacks);
    }

    private Activity activeKioskActivity() {
        if (currentActivity != null && !currentActivity.isFinishing()
                && (Build.VERSION.SDK_INT < 17 || !currentActivity.isDestroyed())) {
            return currentActivity;
        }
        Activity activity = findResumedActivity();
        if (activity != null) currentActivity = activity;
        return activity;
    }

    private Activity findResumedActivity() {
        try {
            Class<?> threadClass = Class.forName("android.app.ActivityThread");
            Method currentThread = threadClass.getDeclaredMethod("currentActivityThread");
            currentThread.setAccessible(true);
            Object thread = currentThread.invoke(null);
            if (thread == null) return null;

            Field activitiesField = threadClass.getDeclaredField("mActivities");
            activitiesField.setAccessible(true);
            Object activitiesObject = activitiesField.get(thread);
            if (!(activitiesObject instanceof Map)) return null;

            Activity fallback = null;
            for (Object record : ((Map<?, ?>) activitiesObject).values()) {
                if (record == null) continue;
                Class<?> recordClass = record.getClass();
                Field activityField = recordClass.getDeclaredField("activity");
                activityField.setAccessible(true);
                Object activityValue = activityField.get(record);
                if (!(activityValue instanceof Activity)) continue;
                Activity activity = (Activity) activityValue;
                if (!activity.getPackageName().equals(context.getPackageName())
                        || activity.isFinishing()
                        || (Build.VERSION.SDK_INT >= 17 && activity.isDestroyed())) {
                    continue;
                }
                if (activity.hasWindowFocus()) return activity;
                fallback = activity;
            }
            return fallback;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Context applicationContext(PluginHost host) {
        try {
            Class<?> activityThread = Class.forName("android.app.ActivityThread");
            Method currentApplication = activityThread.getDeclaredMethod("currentApplication");
            currentApplication.setAccessible(true);
            Object value = currentApplication.invoke(null);
            if (value instanceof Application) return ((Application) value).getApplicationContext();
            if (value instanceof Context) return ((Context) value).getApplicationContext();
        } catch (Throwable ignored) {}
        return null;
    }
}
