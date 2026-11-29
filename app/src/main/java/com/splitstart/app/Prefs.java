package com.splitstart.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** All user settings plus a small rolling log, stored in SharedPreferences. */
final class Prefs {
    static final String DEFAULT_LABEL = "YouTube|Waze";
    static final String DEFAULT_ALL_APPS = "All apps";

    private final SharedPreferences sp;

    Prefs(Context c) {
        // Device-protected storage so it can be read during early boot as well.
        Context dc = c.createDeviceProtectedStorageContext();
        sp = dc.getSharedPreferences("splitstart", Context.MODE_PRIVATE);
    }

    String label()       { return sp.getString("label", DEFAULT_LABEL); }
    String allAppsText() { return sp.getString("allApps", DEFAULT_ALL_APPS); }
    int gridX()          { return sp.getInt("gridX", 1866); }
    int gridY()          { return sp.getInt("gridY", 798); }
    int delaySec()       { return sp.getInt("delaySec", 20); }
    int cooldownMin()    { return sp.getInt("cooldownMin", 30); }
    boolean onScreenOn() { return sp.getBoolean("onScreenOn", true); }
    /** Extra taps after the split opens, one label per line (e.g. Playlists / My songs / Shuffle). */
    String afterSteps()  { return sp.getString("afterSteps", ""); }
    void setAfterSteps(String v) { sp.edit().putString("afterSteps", v).apply(); }
    long lastRun()       { return sp.getLong("lastRun", 0); }

    void save(String label, String allApps, int x, int y, int delay, int cooldown, boolean screenOn) {
        sp.edit().putString("label", label).putString("allApps", allApps)
                .putInt("gridX", x).putInt("gridY", y)
                .putInt("delaySec", delay).putInt("cooldownMin", cooldown)
                .putBoolean("onScreenOn", screenOn).apply();
    }

    void setLastRun(long t) { sp.edit().putLong("lastRun", t).apply(); }

    synchronized void log(String msg) {
        String ts = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date());
        String all = ts + "  " + msg + "\n" + sp.getString("log", "");
        String[] lines = all.split("\n");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(lines.length, 60); i++) sb.append(lines[i]).append('\n');
        sp.edit().putString("log", sb.toString()).apply();
    }

    String logText() { return sp.getString("log", "(empty)"); }
    void clearLog()  { sp.edit().remove("log").apply(); }
}
