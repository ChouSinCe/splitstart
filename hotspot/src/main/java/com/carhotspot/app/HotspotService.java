package com.carhotspot.app;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.DisplayMetrics;
import android.graphics.Path;
import android.accessibilityservice.GestureDescription;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.ArrayList;
import java.util.List;

/**
 * Turns the hotspot on by opening Quick Settings and tapping the Hotspot tile.
 * If the phone is locked when the car connects, the request waits and runs at the next unlock.
 */
public class HotspotService extends AccessibilityService {
    private static HotspotService instance;
    private static final Handler H = new Handler(Looper.getMainLooper());
    private static final long PENDING_MAX_MS = 30 * 60_000L;

    private Prefs prefs;
    private boolean busy;
    private int tries;

    private final BroadcastReceiver unlock = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (prefs.pending() && System.currentTimeMillis() - prefs.pendingSince() < PENDING_MAX_MS) {
                prefs.log("Phone unlocked - doing pending hotspot");
                H.postDelayed(() -> run("after unlock"), 1200);
            }
        }
    };

    static boolean isActive() { return instance != null; }

    /** Called by the Bluetooth receiver or the Test button. */
    static void request(Context c, String reason) {
        Prefs p = new Prefs(c);
        if (hotspotOn(c)) { p.log("Hotspot already on (" + reason + ")"); p.setPending(false); return; }
        HotspotService s = instance;
        if (s == null) { p.log("Accessibility service OFF - cannot switch hotspot"); return; }
        KeyguardManager km = (KeyguardManager) c.getSystemService(KEYGUARD_SERVICE);
        boolean locked = Build.VERSION.SDK_INT >= 22 && km.isDeviceLocked();
        if (locked) {
            p.setPending(true);
            p.log("Phone is locked - will turn hotspot on when you unlock (" + reason + ")");
            return;
        }
        s.wakeScreen();
        H.postDelayed(() -> s.run(reason), 800);
    }

    @Override protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        prefs = new Prefs(this);
        registerReceiver(unlock, new IntentFilter(Intent.ACTION_USER_PRESENT));
        prefs.log("Service connected");
    }

    @Override public boolean onUnbind(Intent intent) {
        instance = null;
        try { unregisterReceiver(unlock); } catch (Exception ignored) { }
        return super.onUnbind(intent);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { }

    // ------------------------------------------------------------------ sequence

    private void run(String reason) {
        if (busy) return;
        if (hotspotOn(this)) { prefs.log("Hotspot already on"); prefs.setPending(false); return; }
        busy = true;
        tries = 0;
        prefs.log("Opening Quick Settings (" + reason + ")");
        performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS);
        H.postDelayed(this::findTile, 1200);
    }

    private void findTile() {
        AccessibilityNodeInfo tile = findTileNode();
        if (tile != null) {
            Boolean on = tileState(tile);
            if (Boolean.TRUE.equals(on)) {
                prefs.log("Tile shows hotspot already ON");
            } else {
                click(tile);
                prefs.log("Tapped Hotspot tile");
            }
            H.postDelayed(this::done, 1500);
            return;
        }
        tries++;
        if (tries == 1) {                 // first pull may only show the compact row; pull again for full panel
            performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS);
        } else if (tries <= 4) {          // swipe to next tile page
            DisplayMetrics m = getResources().getDisplayMetrics();
            swipe(m.widthPixels * 0.8f, m.heightPixels * 0.35f, m.widthPixels * 0.15f, m.heightPixels * 0.35f);
        } else {
            prefs.log("Could not find a Hotspot tile - check the tile name in settings");
            performGlobalAction(GLOBAL_ACTION_BACK);
            busy = false;
            return;
        }
        H.postDelayed(this::findTile, 1200);
    }

    private void done() {
        performGlobalAction(GLOBAL_ACTION_BACK);
        H.postDelayed(() -> performGlobalAction(GLOBAL_ACTION_BACK), 400);
        H.postDelayed(() -> {
            boolean on = hotspotOn(this);
            Boolean known = hotspotState(this);
            prefs.log(known == null ? "Finished (hotspot state not readable on this phone)"
                    : on ? "Hotspot is ON" : "Hotspot still OFF - phone may need unlocking first");
            if (on || known == null) prefs.setPending(false);
            busy = false;
        }, 2500);
    }

    // ------------------------------------------------------------------ helpers

    private AccessibilityNodeInfo findTileNode() {
        List<AccessibilityNodeInfo> roots = new ArrayList<>();
        try { for (AccessibilityWindowInfo w : getWindows()) if (w.getRoot() != null) roots.add(w.getRoot()); }
        catch (Exception ignored) { }
        if (roots.isEmpty() && getRootInActiveWindow() != null) roots.add(getRootInActiveWindow());
        for (String label : prefs.tileLabels().split("\\r?\\n")) {
            String t = label.trim().toLowerCase();
            if (t.isEmpty()) continue;
            for (AccessibilityNodeInfo r : roots) {
                AccessibilityNodeInfo hit = find(r, t);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private AccessibilityNodeInfo find(AccessibilityNodeInfo n, String t) {
        if (n == null) return null;
        String text = n.getText() == null ? "" : n.getText().toString().toLowerCase();
        String desc = n.getContentDescription() == null ? "" : n.getContentDescription().toString().toLowerCase();
        if (n.isVisibleToUser() && (text.startsWith(t) || desc.startsWith(t))) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo h = find(n.getChild(i), t);
            if (h != null) return h;
        }
        return null;
    }

    /** true/false if the tile tells us, null if unknown. */
    private Boolean tileState(AccessibilityNodeInfo n) {
        for (AccessibilityNodeInfo p = n; p != null; p = p.getParent()) {
            if (p.isCheckable()) return p.isChecked();
            if (Build.VERSION.SDK_INT >= 30 && p.getStateDescription() != null) {
                String s = p.getStateDescription().toString().toLowerCase();
                if (s.contains("off") || s.contains("关")) return false;
                if (s.contains("on") || s.contains("开")) return true;
            }
            if (p.isClickable()) break;
        }
        return null;
    }

    private void click(AccessibilityNodeInfo n) {
        for (AccessibilityNodeInfo p = n; p != null; p = p.getParent()) {
            if (p.isClickable() && p.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return;
        }
        android.graphics.Rect b = new android.graphics.Rect();
        n.getBoundsInScreen(b);
        Path path = new Path();
        path.moveTo(b.centerX(), b.centerY());
        dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 80)).build(), null, null);
    }

    private void swipe(float x1, float y1, float x2, float y2) {
        Path p = new Path();
        p.moveTo(x1, y1);
        p.lineTo(x2, y2);
        dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 300)).build(), null, null);
    }

    @SuppressWarnings("deprecation")
    private void wakeScreen() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm.isInteractive()) return;
        PowerManager.WakeLock wl = pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK
                | PowerManager.ACQUIRE_CAUSES_WAKEUP, "carhotspot:wake");
        wl.acquire(10_000);
    }

    /** Reads hotspot state via a hidden but widely available WifiManager method; null if blocked. */
    static Boolean hotspotState(Context c) {
        try {
            WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(WIFI_SERVICE);
            return (Boolean) wm.getClass().getMethod("isWifiApEnabled").invoke(wm);
        } catch (Throwable t) { return null; }
    }
    static boolean hotspotOn(Context c) { return Boolean.TRUE.equals(hotspotState(c)); }
}
