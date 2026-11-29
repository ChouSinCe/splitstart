package com.splitstart.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        Prefs p = new Prefs(c);
        p.log("Boot broadcast: " + i.getAction());
        if (A11y.ensureEnabled(c)) p.log("Re-enabled accessibility service");
        // The service also starts the sequence itself when it connects after boot;
        // the 90 s guard stops it running twice.
        SplitService.triggerWhenReady(p, "boot", 45);
    }
}
