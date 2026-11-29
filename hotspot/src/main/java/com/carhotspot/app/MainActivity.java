package com.carhotspot.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private Prefs prefs;
    private EditText cars, tiles;
    private CheckBox enabled;
    private TextView status, log;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = new Prefs(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(16);
        root.setPadding(pad, pad, pad, pad);

        status = new TextView(this);
        status.setTextSize(18);
        status.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(status);

        root.addView(button("1. Allow Bluetooth access", v -> askBt()));
        root.addView(button("2. Open Accessibility settings (turn CarHotspot ON)", v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));

        root.addView(label("Car Bluetooth name(s), one per line:"));
        cars = multi(prefs.carNames());
        root.addView(cars);
        root.addView(button("3. Pick from paired devices", v -> pickDevice()));

        root.addView(label("Hotspot tile name(s) in Quick Settings, one per line:"));
        tiles = multi(prefs.tileLabels());
        root.addView(tiles);

        enabled = new CheckBox(this);
        enabled.setText("Turn hotspot on when the car connects");
        enabled.setChecked(prefs.enabled());
        root.addView(enabled);

        root.addView(button("4. Save", v -> { save(); toast("Saved"); }));
        root.addView(button("5. Test now (turn hotspot OFF first)", v -> {
            save();
            toast("Testing in 2 s...");
            new Handler(Looper.getMainLooper()).postDelayed(() -> HotspotService.request(this, "test"), 2000);
        }));
        root.addView(button("Refresh log", v -> refresh()));
        root.addView(button("Clear log", v -> { prefs.clearLog(); refresh(); }));

        log = new TextView(this);
        log.setTypeface(Typeface.MONOSPACE);
        log.setTextSize(12);
        root.addView(log);

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
    }

    @Override protected void onResume() { super.onResume(); refresh(); }

    private void refresh() {
        boolean on = HotspotService.isActive();
        boolean bt = Build.VERSION.SDK_INT < 31
                || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
        String s = (on ? "Accessibility: ON" : "Accessibility: OFF (step 2)")
                + "\n" + (bt ? "Bluetooth access: OK" : "Bluetooth access: needed (step 1)")
                + "\n" + (prefs.carNames().trim().isEmpty() ? "Car: not set (step 3)" : "Car: " + prefs.carNames().trim().replace('\n', ','));
        status.setText(s);
        status.setTextColor(on && bt && !prefs.carNames().trim().isEmpty() ? 0xFF2E7D32 : 0xFFC62828);
        log.setText(prefs.logText());
    }

    private void askBt() {
        if (Build.VERSION.SDK_INT >= 31) requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 1);
        else toast("Not needed on this Android version");
    }

    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] r) { refresh(); }

    private void pickDevice() {
        if (Build.VERSION.SDK_INT >= 31
                && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            askBt();
            return;
        }
        BluetoothAdapter a = ((BluetoothManager) getSystemService(BLUETOOTH_SERVICE)).getAdapter();
        if (a == null) { toast("No Bluetooth"); return; }
        List<String> names = new ArrayList<>();
        try { for (BluetoothDevice d : a.getBondedDevices()) if (d.getName() != null) names.add(d.getName()); }
        catch (SecurityException e) { askBt(); return; }
        if (names.isEmpty()) { toast("No paired devices - turn Bluetooth on"); return; }
        String[] arr = names.toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle("Which one is your car?")
                .setItems(arr, (d, i) -> {
                    String cur = cars.getText().toString().trim();
                    cars.setText(cur.isEmpty() ? arr[i] : cur + "\n" + arr[i]);
                    save();
                    refresh();
                }).show();
    }

    private void save() {
        prefs.save(cars.getText().toString().trim(), tiles.getText().toString().trim(), enabled.isChecked());
    }

    private TextView label(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setPadding(0, dp(12), 0, 0);
        return t;
    }

    private EditText multi(String v) {
        EditText e = new EditText(this);
        e.setText(v);
        e.setMinLines(2);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        return e;
    }

    private Button button(String s, android.view.View.OnClickListener l) {
        Button btn = new Button(this);
        btn.setText(s);
        btn.setAllCaps(false);
        btn.setOnClickListener(l);
        return btn;
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
