package com.carhotspot.app;

import android.content.Context;
import android.content.SharedPreferences;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

final class Prefs {
    private final SharedPreferences sp;
    Prefs(Context c) { sp = c.getSharedPreferences("carhotspot", Context.MODE_PRIVATE); }

    /** Bluetooth device name(s) of the car, one per line; a device matches if its name contains one. */
    String carNames()   { return sp.getString("cars", ""); }
    String tileLabels() { return sp.getString("tiles", "Hotspot\nPersonal hotspot\nMobile hotspot\n热点"); }
    boolean enabled()   { return sp.getBoolean("enabled", true); }
    boolean pending()   { return sp.getBoolean("pending", false); }
    long pendingSince() { return sp.getLong("pendingSince", 0); }

    void save(String cars, String tiles, boolean en) {
        sp.edit().putString("cars", cars).putString("tiles", tiles).putBoolean("enabled", en).apply();
    }
    void setPending(boolean p) {
        sp.edit().putBoolean("pending", p).putLong("pendingSince", p ? System.currentTimeMillis() : 0).apply();
    }

    boolean isCar(String btName) {
        if (btName == null) return false;
        String n = btName.toLowerCase();
        for (String line : carNames().split("\\r?\\n")) {
            String t = line.trim().toLowerCase();
            if (!t.isEmpty() && n.contains(t)) return true;
        }
        return false;
    }

    synchronized void log(String msg) {
        String ts = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date());
        String[] lines = (ts + "  " + msg + "\n" + sp.getString("log", "")).split("\n");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(lines.length, 60); i++) sb.append(lines[i]).append('\n');
        sp.edit().putString("log", sb.toString()).apply();
    }
    String logText() { return sp.getString("log", "(empty)"); }
    void clearLog()  { sp.edit().remove("log").apply(); }
}
