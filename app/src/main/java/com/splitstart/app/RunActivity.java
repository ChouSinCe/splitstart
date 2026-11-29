package com.splitstart.app;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Toast;

/** Invisible. Select "SplitStart Run" as the head unit's Bootup APP. */
public class RunActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        final Prefs p = new Prefs(this);
        p.log("Run launched (Bootup APP / icon)");
        if (A11y.ensureEnabled(this)) p.log("Re-enabled accessibility service");

        if (!SplitService.isActive() && !A11y.enabledInSettings(this) && !A11y.canSelfEnable(this)) {
            Toast.makeText(this, "SplitStart: turn on the accessibility service first",
                    Toast.LENGTH_LONG).show();
            p.log("Accessibility service is OFF");
        } else {
            SplitService.triggerWhenReady(p, "bootup app", 45);
        }
        finish();
    }

}
