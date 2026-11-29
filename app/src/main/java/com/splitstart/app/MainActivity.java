package com.splitstart.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Settings, test button and log. Built in code so the app needs no layout resources. */
public class MainActivity extends Activity {
    private Prefs prefs;
    private EditText label, allApps, x, y, delay, cooldown;
    private CheckBox screenOn;
    private EditText after;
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

        root.addView(button("1. Open Accessibility settings (turn SplitStart ON)", v ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));

        label    = field(root, "Shortcut label (as shown under the icon)", prefs.label(), false);
        allApps  = field(root, "All apps button text", prefs.allAppsText(), false);
        x        = field(root, "Fallback: All apps icon X", String.valueOf(prefs.gridX()), true);
        y        = field(root, "Fallback: All apps icon Y", String.valueOf(prefs.gridY()), true);
        delay    = field(root, "Wait after start (seconds)", String.valueOf(prefs.delaySec()), true);
        cooldown = field(root, "Screen-on cooldown (minutes)", String.valueOf(prefs.cooldownMin()), true);

        TextView ah = new TextView(this);
        ah.setText("After the split opens, tap these in order (one per line, exactly as shown on screen; "
                + "'wait 3' pauses 3 s, 'menu: Name' taps the three-dot button of that item, 'tap X,Y' taps a spot). "
                + "Example for VLC:\nPlaylists\nmenu: All\nShuffle");
        ah.setPadding(0, dp(10), 0, 0);
        root.addView(ah);
        after = new EditText(this);
        after.setText(prefs.afterSteps());
        after.setMinLines(3);
        after.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        root.addView(after);

        screenOn = new CheckBox(this);
        screenOn.setText("Also run when the screen turns on (after the cooldown)");
        screenOn.setChecked(prefs.onScreenOn());
        root.addView(screenOn);

        root.addView(button("2. Save", v -> { save(); toast("Saved"); }));
        root.addView(button("3. Test now (runs in 3 s)", v -> {
            save();
            SplitService.resetGuard();
            if (SplitService.trigger("test", true, 3)) toast("Running - hands off the screen");
            else toast("Accessibility service is OFF - do step 1");
        }));
        root.addView(button("Refresh log", v -> refresh()));
        root.addView(button("Clear log", v -> { prefs.clearLog(); refresh(); }));

        log = new TextView(this);
        log.setTypeface(Typeface.MONOSPACE);
        log.setTextSize(12);
        log.setPadding(0, dp(12), 0, 0);
        root.addView(log);

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
    }

    @Override protected void onResume() { super.onResume(); refresh(); }

    private void refresh() {
        boolean on = SplitService.isActive();
        String extra = A11y.canSelfEnable(this) ? "  (auto re-enable: ready)" : "";
        status.setText(on ? "Service: ON" + extra : "Service: OFF - do step 1" + extra);
        status.setTextColor(on ? 0xFF2E7D32 : 0xFFC62828);
        log.setText(prefs.logText());
    }

    private void save() {
        prefs.save(label.getText().toString().trim(), allApps.getText().toString().trim(),
                num(x, 1866), num(y, 798), num(delay, 20), num(cooldown, 30), screenOn.isChecked());
        prefs.setAfterSteps(after.getText().toString());
    }

    private int num(EditText e, int def) {
        try { return Integer.parseInt(e.getText().toString().trim()); } catch (Exception ex) { return def; }
    }

    private EditText field(LinearLayout root, String hint, String value, boolean numeric) {
        TextView t = new TextView(this);
        t.setText(hint);
        t.setPadding(0, dp(10), 0, 0);
        root.addView(t);
        EditText e = new EditText(this);
        e.setText(value);
        e.setSingleLine(true);
        if (numeric) e.setInputType(InputType.TYPE_CLASS_NUMBER);
        root.addView(e, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return e;
    }

    private Button button(String text, android.view.View.OnClickListener l) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setOnClickListener(l);
        return btn;
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
