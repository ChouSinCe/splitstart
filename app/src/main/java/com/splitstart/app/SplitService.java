package com.splitstart.app;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.ArrayList;
import java.util.List;

/**
 * Does what the MacroDroid macro did:
 *   wait -> Home -> tap "All apps" -> find the split shortcut (swiping pages if needed) -> tap it.
 *
 * Triggers: the service connecting at boot, BOOT_COMPLETED, the head unit's
 * "Bootup APP" launching RunActivity, and (optionally) screen-on after a cooldown.
 */
public class SplitService extends AccessibilityService {

    private static SplitService instance;
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final long RUN_GUARD_MS = 90_000; // ignore duplicate triggers within 90 s

    private Prefs prefs;
    private boolean running;
    // In-memory and based on time since boot, so a restart always starts fresh and a wrong
    // wall clock right after boot (no clock battery) can't block the run.
    private static long lastRunElapsed = -1;
    private int attempt;
    private String[] steps = new String[0];
    private int stepIdx, stepTry;

    private final BroadcastReceiver screenOn = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (prefs.onScreenOn()) trigger("screen on", false, -1);
        }
    };

    static boolean isActive() { return instance != null; }

    /** For the Test button: forget the last run so it can run straight away. */
    static void resetGuard() { lastRunElapsed = -1; }

    private static final Handler RETRY = new Handler(Looper.getMainLooper());

    /** Trigger now, or keep retrying every 2 s for up to 90 s until the service is connected. */
    static void triggerWhenReady(Prefs p, String reason, int tries) {
        if (trigger(reason, true, -1)) return;
        if (tries <= 0) { p.log("Service never connected (" + reason + ")"); return; }
        RETRY.postDelayed(() -> triggerWhenReady(p, reason, tries - 1), 2000);
    }

    /** Entry point for every trigger. delayOverrideSec < 0 means use the saved delay. */
    static boolean trigger(String reason, boolean ignoreCooldown, int delayOverrideSec) {
        SplitService s = instance;
        if (s == null) return false;
        s.start(reason, ignoreCooldown, delayOverrideSec);
        return true;
    }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        prefs = new Prefs(this);
        prefs.log("Service connected");
        registerReceiver(screenOn, new IntentFilter(Intent.ACTION_SCREEN_ON));
        // On a real boot the system binds this service, so this doubles as a boot trigger.
        start("service start", true, -1);
    }

    @Override public boolean onUnbind(Intent intent) {
        instance = null;
        try { unregisterReceiver(screenOn); } catch (Exception ignored) { }
        if (prefs != null) prefs.log("Service stopped");
        return super.onUnbind(intent);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { }

    // ---------------------------------------------------------------- sequence

    private void start(String reason, boolean ignoreCooldown, int delayOverrideSec) {
        long now = SystemClock.elapsedRealtime();
        boolean ranThisBoot = lastRunElapsed >= 0;
        long since = ranThisBoot ? now - lastRunElapsed : Long.MAX_VALUE;
        if (running || since < RUN_GUARD_MS) {
            prefs.log("Skip (" + reason + "): already running/ran " + (since / 1000) + "s ago");
            return;
        }
        if (!ignoreCooldown && ranThisBoot && since < prefs.cooldownMin() * 60_000L) {
            prefs.log("Skip (" + reason + "): cooldown, last run " + (since / 60000) + " min ago");
            return;
        }
        running = true;
        attempt = 0;
        lastRunElapsed = now;
        int delay = delayOverrideSec >= 0 ? delayOverrideSec : prefs.delaySec();
        prefs.log("Start (" + reason + "), waiting " + delay + "s");
        H.postDelayed(this::stepHome, delay * 1000L);
    }

    private void stepHome() {
        performGlobalAction(GLOBAL_ACTION_HOME);
        prefs.log("Home");
        H.postDelayed(this::stepAllApps, 3000);
    }

    private void stepAllApps() {
        // If the shortcut is already visible (e.g. on the home screen), tap it directly.
        if (clickByText(prefs.label())) { afterSplit("Tapped shortcut on home screen"); return; }

        if (clickByText(prefs.allAppsText())) {
            prefs.log("Tapped '" + prefs.allAppsText() + "'");
        } else {
            tap(prefs.gridX(), prefs.gridY());
            prefs.log("Tapped grid icon at " + prefs.gridX() + "," + prefs.gridY());
        }
        H.postDelayed(this::stepShortcut, 2500);
    }

    private void stepShortcut() {
        if (clickByText(prefs.label())) { afterSplit("Tapped '" + prefs.label() + "'"); return; }
        attempt++;
        if (attempt > 4) { finish("Could not find '" + prefs.label() + "'"); return; }
        prefs.log("Shortcut not visible, next page (" + attempt + ")");
        nextPage();
        H.postDelayed(this::stepShortcut, 1800);
    }

    /** Split screen is opening; now run the optional extra taps (e.g. VLC Playlists -> Shuffle). */
    private void afterSplit(String msg) {
        prefs.log(msg);
        java.util.List<String> list = new java.util.ArrayList<>();
        for (String line : prefs.afterSteps().split("\\r?\\n")) {
            String t = line.trim();
            if (!t.isEmpty()) list.add(t);
        }
        steps = list.toArray(new String[0]);
        if (steps.length == 0) { finish("Done"); return; }
        stepIdx = 0;
        stepTry = 0;
        H.postDelayed(this::stepExtra, 4000); // give the apps time to load
    }

    private void stepExtra() {
        if (stepIdx >= steps.length) { finish("Done (all extra taps)"); return; }
        String t = steps[stepIdx];
        if (t.toLowerCase().startsWith("wait ")) {
            int sec = 2;
            try { sec = Integer.parseInt(t.substring(5).trim()); } catch (Exception ignored) { }
            prefs.log("Wait " + sec + "s");
            stepIdx++; stepTry = 0;
            H.postDelayed(this::stepExtra, sec * 1000L);
            return;
        }
        boolean ok;
        String lower = t.toLowerCase();
        if (lower.startsWith("tap ")) {                       // tap 315,198
            String[] xy = t.substring(4).split("[,\\s]+");
            try { tap(Float.parseFloat(xy[0]), Float.parseFloat(xy[1])); ok = true; }
            catch (Exception e) { finish("Bad step '" + t + "' (use: tap X,Y)"); return; }
        } else if (lower.startsWith("menu:") || lower.startsWith("menu ")) { // menu: All
            ok = clickMenuOf(t.substring(5).trim());
        } else {
            ok = clickByText(t);
        }
        if (ok) {
            prefs.log("Tapped '" + t + "'");
            stepIdx++; stepTry = 0;
            H.postDelayed(this::stepExtra, 2000);
            return;
        }
        if (++stepTry > 6) { finish("Could not find '" + t + "' - stopped"); return; }
        H.postDelayed(this::stepExtra, 1500);
    }

    private void finish(String msg) {
        prefs.log(msg);
        running = false;
    }

    // ---------------------------------------------------------------- helpers

    private List<AccessibilityNodeInfo> roots() {
        List<AccessibilityNodeInfo> out = new ArrayList<>();
        try {
            for (AccessibilityWindowInfo w : getWindows()) {
                AccessibilityNodeInfo r = w.getRoot();
                if (r != null) out.add(r);
            }
        } catch (Exception ignored) { }
        if (out.isEmpty()) {
            AccessibilityNodeInfo r = getRootInActiveWindow();
            if (r != null) out.add(r);
        }
        return out;
    }

    private static String norm(CharSequence cs) {
        if (cs == null) return "";
        return cs.toString().replaceAll("\\s+", "").toLowerCase();
    }

    /** Exact match, or a label the launcher cut short with "..." / an ellipsis. */
    private static boolean matches(String shown, String target) {
        if (shown.isEmpty()) return false;
        if (shown.equals(target)) return true;
        String cut = shown.replace("\u2026", "").replace("...", "");
        return cut.length() >= 5 && !cut.equals(shown) && target.startsWith(cut);
    }

    private AccessibilityNodeInfo find(AccessibilityNodeInfo n, String target) {
        if (n == null) return null;
        if (matches(norm(n.getText()), target) || matches(norm(n.getContentDescription()), target)) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo hit = find(n.getChild(i), target);
            if (hit != null) return hit;
        }
        return null;
    }

    /** Finds a visible node whose text/description matches (ignoring case and spaces) and taps it. */
    private boolean clickByText(String text) {
        String target = norm(text);
        if (target.isEmpty()) return false;
        for (AccessibilityNodeInfo root : roots()) {
            AccessibilityNodeInfo hit = find(root, target);
            if (hit == null || !hit.isVisibleToUser()) continue;
            // Prefer a real tap on the centre of the item; launchers react to it most reliably.
            Rect b = new Rect();
            hit.getBoundsInScreen(b);
            if (b.width() > 0 && b.height() > 0) {
                // Labels sit under the icon, so aim a little above the text.
                int y = Math.max(1, b.centerY() - b.height());
                AccessibilityNodeInfo p = hit;
                while (p != null && !p.isClickable()) p = p.getParent();
                if (p != null) { p.performAction(AccessibilityNodeInfo.ACTION_CLICK); return true; }
                tap(b.centerX(), y);
                return true;
            }
        }
        return false;
    }

    /** Taps the "more" (three dots) button that belongs to the item labelled `label`. */
    private boolean clickMenuOf(String label) {
        String target = norm(label);
        for (AccessibilityNodeInfo root : roots()) {
            AccessibilityNodeInfo hit = find(root, target);
            if (hit == null || !hit.isVisibleToUser()) continue;
            AccessibilityNodeInfo p = hit;
            for (int up = 0; up < 4 && p != null; up++) {
                AccessibilityNodeInfo more = findMore(p);
                if (more != null) {
                    if (more.isClickable() && more.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
                    Rect b = new Rect();
                    more.getBoundsInScreen(b);
                    tap(b.centerX(), b.centerY());
                    return true;
                }
                p = p.getParent();
            }
        }
        return false;
    }

    private AccessibilityNodeInfo findMore(AccessibilityNodeInfo n) {
        if (n == null) return null;
        String id = n.getViewIdResourceName() == null ? "" : n.getViewIdResourceName().toLowerCase();
        String d = norm(n.getContentDescription());
        if (n.isVisibleToUser() && (id.contains("more") || id.contains("menu") || id.contains("option")
                || d.contains("more") || d.contains("option"))) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo hit = findMore(n.getChild(i));
            if (hit != null) return hit;
        }
        return null;
    }

    private void nextPage() {
        for (AccessibilityNodeInfo root : roots()) {
            AccessibilityNodeInfo s = findScrollable(root);
            if (s != null && s.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) return;
        }
        DisplayMetrics m = getResources().getDisplayMetrics();
        swipe(m.widthPixels * 0.75f, m.heightPixels * 0.5f, m.widthPixels * 0.2f, m.heightPixels * 0.5f);
    }

    private AccessibilityNodeInfo findScrollable(AccessibilityNodeInfo n) {
        if (n == null) return null;
        if (n.isScrollable()) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo hit = findScrollable(n.getChild(i));
            if (hit != null) return hit;
        }
        return null;
    }

    private void tap(float x, float y) {
        Path p = new Path();
        p.moveTo(x, y);
        dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 80)).build(), null, null);
    }

    private void swipe(float x1, float y1, float x2, float y2) {
        Path p = new Path();
        p.moveTo(x1, y1);
        p.lineTo(x2, y2);
        dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 350)).build(), null, null);
    }
}
