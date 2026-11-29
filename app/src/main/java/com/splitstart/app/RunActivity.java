package com.splitstart.app;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

/** Invisible. Select "SplitStart Run" as the head unit's Bootup APP. */
public class RunActivity extends Activity {
    private static final Handler H = new Handler(Looper.getMainLooper());

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        final Prefs p = new Prefs(this);
        p.log("Run launched (Bootup APP / icon)");
        if (A11y.ensureEnabled(this)) p.log("Re-enabled accessibility service");

        if (!SplitService.trigger("bootup app", true, -1)) {
            if (!A11y.enabledInSettings(this) && !A11y.canSelfEnable(this)) {
                Toast.makeText(this, "SplitStart: turn on the accessibility service first",
                        Toast.LENGTH_LONG).show();
                p.log("Accessibility service is OFF");
            } else {
                // Service not bound yet (early boot) - retry for up to 60 s.
                retry(p, 0);
            }
        }
        finish();
    }

    private static void retry(Prefs p, int n) {
        H.postDelayed(() -> {
            if (SplitService.trigger("bootup app (retry)", true, -1)) return;
            if (n < 30) retry(p, n + 1); else p.log("Service never connected");
        }, 2000);
    }
}
