"""Remove the upstream purchase screen and phone identifier in the GPL Japanese fork."""
from pathlib import Path
import re


def _once(text, old, replacement=""):
    if text.count(old) != 1:
        raise ValueError(f"Review Android edition change near {old.strip().splitlines()[0]!r}")
    return text.replace(old, replacement, 1)


def apply(root):
    """Run on a fresh localized tree, retaining the tag IDs, app lock and account checks."""
    base = Path(root) / "android/app/src/main"
    java = base / "java/com/tagtracker/app"
    main = java / "MainActivity.java"
    app = java / "TagApp.java"
    manifest = base / "AndroidManifest.xml"
    purchase = java / "LicenseActivity.java"

    xml = _once(manifest.read_text("utf-8"), '''        <activity
            android:name=".LicenseActivity"
            android:configChanges="orientation|screenSize|screenLayout|keyboardHidden|uiMode"
            android:exported="false" />

''')
    activity = _once(main.read_text("utf-8"), '''        new Thread(() -> {
            try { TagApp.py(this).callAttr("set_phone_id", TagApp.deviceId(this)); } catch (Exception ignored) {}
        }).start();
''')
    # Both Python calls accept three arguments. Keep the tag identifier for history queries.
    activity = _once(activity, '''TagApp.KEY_GUARD, false),
                    TagApp.deviceId(MainActivity.this)).toString();''',
                     'TagApp.KEY_GUARD, false)).toString();')
    activity = _once(activity, '''"history_json", deviceId, start, end,
                    TagApp.deviceId(MainActivity.this)).toString();''',
                     '"history_json", deviceId, start, end).toString();')
    activity = _once(activity, '''        @JavascriptInterface
        public void openLicense() {
            runOnUiThread(() -> startActivity(new Intent(MainActivity.this, LicenseActivity.class)));
        }

''')
    activity = _once(activity, '        menu.add(0, 5, 0, "Tag Tracker Pro");\n')
    activity = _once(activity, '''            case 5:
                startActivity(new Intent(this, LicenseActivity.class));
                return true;
''')
    activity = re.sub(r"        // Coming back to the map .*unlocking Pro.*\n(?:        // .*\n)*",
                      "        // Reload device data after returning from settings.\n", activity)

    application = _once(app.read_text("utf-8"), '''    /** Stable per-install id used to bind a license key to one phone.
     *  Stored in SharedPreferences so it SURVIVES app updates (unlike ANDROID_ID, which changes
     *  when the signing key changes). Only resets on uninstall / clear-data. */
    static String deviceId(Context ctx) {
        SharedPreferences p = prefs(ctx);
        String id = p.getString("device_uuid", null);
        if (id == null || id.isEmpty()) {
            id = "TT-" + java.util.UUID.randomUUID().toString().substring(0, 13).toUpperCase();
            p.edit().putString("device_uuid", id).apply();
        }
        return id;
    }

''')
    edits = {manifest: xml, main: activity, app: application}
    # Also check new Java files so a future upstream change cannot silently add the old UI.
    hooks = re.compile(r'LicenseActivity|TagApp\.deviceId\(|device_uuid|openLicense|Tag Tracker Pro|'
                       r'"(?:set_phone_id|license_state|set_license|clear_license)"')
    for path in [manifest, *(base / "java").rglob("*.java")]:
        if path == purchase:
            continue
        if hooks.search(edits[path] if path in edits else path.read_text("utf-8")):
            raise ValueError(f"Unexpected purchase hook in {path.name}")
    purchase.unlink()
    for path, content in edits.items():
        path.write_text(content, encoding="utf-8")
