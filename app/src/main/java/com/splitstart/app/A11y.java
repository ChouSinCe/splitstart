package com.splitstart.app;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.provider.Settings;

/** Checks / re-enables our accessibility service (re-enabling needs WRITE_SECURE_SETTINGS via ADB). */
final class A11y {
    static String component(Context c) {
        return new ComponentName(c, SplitService.class).flattenToString();
    }

    static boolean enabledInSettings(Context c) {
        String list = Settings.Secure.getString(c.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return list != null && list.contains(component(c));
    }

    static boolean canSelfEnable(Context c) {
        return c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Returns true if it switched the service on. */
    static boolean ensureEnabled(Context c) {
        if (enabledInSettings(c) || !canSelfEnable(c)) return false;
        String key = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES;
        String cur = Settings.Secure.getString(c.getContentResolver(), key);
        String val = (cur == null || cur.isEmpty()) ? component(c) : cur + ":" + component(c);
        Settings.Secure.putString(c.getContentResolver(), key, val);
        Settings.Secure.putInt(c.getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 1);
        return true;
    }
}
