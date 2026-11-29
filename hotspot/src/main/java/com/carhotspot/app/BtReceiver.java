package com.carhotspot.app;

import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BtReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        Prefs p = new Prefs(c);
        BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
        String name = null;
        try { name = d == null ? null : d.getName(); } catch (SecurityException e) { p.log("No Bluetooth permission"); }
        boolean connected = BluetoothDevice.ACTION_ACL_CONNECTED.equals(i.getAction());
        p.log((connected ? "BT connected: " : "BT disconnected: ") + name);
        if (!p.isCar(name)) return;
        if (connected) {
            if (!p.enabled()) return;
            HotspotService.request(c, "car Bluetooth");
        } else {
            p.setPending(false);
        }
    }
}
