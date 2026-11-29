# SplitStart

Small Android app for a car head unit. After the unit starts it does what the MacroDroid macro did:

wait → Home → tap **All apps** → find the split-screen shortcut (e.g. `YouTube|Waze`) → tap it.

## Install
1. Download `SplitStart.apk` from the **Releases → latest** page of this repo (built automatically by GitHub Actions on every push).
2. Copy it to the head unit (USB stick + ES File Explorer, or download it on the unit) and install.
3. Open **SplitStart Settings** → button 1 → Accessibility → **SplitStart** → On.
4. Check the shortcut label, tap **Save**, then **Test now**.
5. Head unit Settings → Other → **Bootup APP** → choose **SplitStart Run** (or SplitStart).

## Triggers
- Accessibility service connecting after a real boot
- `BOOT_COMPLETED`
- Head unit "Bootup APP" launching **SplitStart Run**
- Screen on (optional), only if it hasn't run within the cooldown (default 30 min)

## If the unit keeps switching the accessibility service off
Grant this once from a PC with ADB; the app then switches its own service back on at boot:

```
adb shell pm grant com.splitstart.app android.permission.WRITE_SECURE_SETTINGS
```

# CarHotspot (phone app)

Install `CarHotspot.apk` on your **phone**. When the phone connects to the car's Bluetooth it opens
Quick Settings and taps the **Hotspot** tile. If the phone is locked at that moment, it does it as soon
as you unlock. Setup: allow Bluetooth access → turn on CarHotspot in Accessibility → pick your car from
paired devices → Save → Test (with hotspot off).
