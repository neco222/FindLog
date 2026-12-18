package com.tagtracker.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.webkit.WebViewAssetLoader;
import android.widget.FrameLayout;
import android.os.Build;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Standalone map screen. Everything runs on the phone: the bundled web UI (web/) is served
 * from the APK assets and talks to the Python core through the "Native" JS bridge instead of
 * an HTTP server. No login, no remote server.
 */
public class MainActivity extends Activity {
    /** Set on the intent fired by the "update available" notification, so opening from it jumps
     *  straight to the install dialog. */
    public static final String EXTRA_CHECK_UPDATE = "check_update";

    private WebView web;
    private WebViewAssetLoader loader;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        final boolean fresh = savedInstanceState == null;
        if (!TagApp.prefs(this).getBoolean(TagApp.KEY_ONBOARDED, false)) {
            // Brand-new user: show the illustrated "how it works" guide, which leads into setup.
            startActivity(new Intent(this, HelpActivity.class).putExtra(HelpActivity.EXTRA_ONBOARD, true));
        } else if (fresh) {
            // Returning user: route to setup if not signed in yet. Off the main thread (avoids ANR).
            new Thread(() -> {
                boolean signedIn = false;
                try {
                    signedIn = new JSONObject(TagApp.py(this).callAttr("account_json").toString())
                            .optBoolean("signed_in");
                } catch (Exception ignored) {
                }
                if (!signedIn) runOnUiThread(() -> startActivity(new Intent(this, SettingsActivity.class)));
            }).start();
        }

        loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        web = new WebView(this);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        FrameLayout layout = new FrameLayout(this);
        layout.addView(web);
        ViewCompat.setOnApplyWindowInsetsListener(layout, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        setContentView(layout);
        ViewCompat.requestApplyInsets(layout);
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::navigateBack);
        }
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.setWebChromeClient(new android.webkit.WebChromeClient());
        web.addJavascriptInterface(new Native(), "Native");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return loader.shouldInterceptRequest(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if ("https".equals(u.getScheme()) && "appassets.androidplatform.net".equals(u.getHost())) return false;
                if (!request.isForMainFrame() || !"https".equals(u.getScheme())) return true;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (Exception ignored) {
                }
                return true;
            }
        });

        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 9);
        }
        if (!TagApp.prefs(this).getBoolean(TagApp.KEY_PAUSED, false)) PollWorker.schedule(this);
        maybeRestoreFromDrive();
        if (getIntent() != null && getIntent().getBooleanExtra(EXTRA_CHECK_UPDATE, false)) {
            // Opened from the "update available" notification: show the install dialog right away.
            UpdateChecker.check(this, true);
        } else {
            maybeCheckForUpdate();
        }
        if (savedInstanceState != null) web.restoreState(savedInstanceState);
        else web.loadUrl("https://appassets.androidplatform.net/assets/web/index.html");
    }

    /** JS -> Python bridge. Method names match the fetch() paths the web UI would call on the server. */
    class Native {
        @JavascriptInterface
        public String devices() {
            return TagApp.py(MainActivity.this).callAttr(
                    "devices_json", TagApp.intervalMinutes(MainActivity.this),
                    DriveBackup.enabled(MainActivity.this),
                    TagApp.prefs(MainActivity.this).getBoolean(TagApp.KEY_GUARD, false)).toString();
        }

        @JavascriptInterface
        public void share(String text) {
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("text/plain");
                i.putExtra(Intent.EXTRA_TEXT, text);
                startActivity(Intent.createChooser(i, "位置情報を共有"));
            });
        }

        @JavascriptInterface
        public void setParked(boolean parked) {
            TagApp.prefs(MainActivity.this).edit().putBoolean(TagApp.KEY_GUARD, parked).apply();
            if (parked) {
                // Arm from the CURRENT position: don't alert on the move that's already stored.
                new Thread(() -> {
                    try {
                        TagApp.py(MainActivity.this).callAttr("new_movements");
                    } catch (Exception ignored) {
                    }
                }).start();
            }
        }

        @JavascriptInterface
        public String history(String deviceId, long start, long end) {
            return TagApp.py(MainActivity.this).callAttr("history_json", deviceId, start, end).toString();
        }

        @JavascriptInterface
        public String historyPage(String deviceId, long start, long end, int limit, long beforeTs, long beforeId) {
            return TagApp.py(MainActivity.this).callAttr("history_page_json", deviceId,
                    start, end, limit, beforeTs, beforeId).toString();
        }

        @JavascriptInterface
        public void pollNow() {
            PollWorker.runNow(MainActivity.this);
        }

        @JavascriptInterface
        public void locateNow(String deviceId) {
            new Thread(() -> {
                try {
                    int n = TagApp.py(MainActivity.this).callAttr("locate_now", deviceId).toInt();
                    toastUi(n > 0 ? "最新の位置情報を履歴に保存しました" : "新しい位置情報はありません");
                    DriveBackup.backupIfDue(MainActivity.this, n > 0);
                    runOnUiThread(() -> {
                        if (!isDestroyed() && web != null)
                            web.evaluateJavascript("window.__ttRefresh && window.__ttRefresh()", null);
                    });
                } catch (Exception e) {
                    toastUi(msg(e));
                }
            }).start();
        }

        @JavascriptInterface
        public void playSound(String deviceId) {
            new Thread(() -> {
                try {
                    TagApp.py(MainActivity.this).callAttr("play_sound", deviceId);
                    toastUi("タグを鳴らしています…");
                } catch (Exception e) {
                    toastUi(msg(e));
                }
            }).start();
        }

        @JavascriptInterface
        public void rename(String deviceId, String name) {
            TagApp.py(MainActivity.this).callAttr("rename", deviceId, name);
        }

        @JavascriptInterface
        public void openSettings() {
            runOnUiThread(() -> startActivity(new Intent(MainActivity.this, SettingsActivity.class)));
        }

        /** Writes an export to the cache and hands it to a share/save chooser. */
        @JavascriptInterface
        public void export(String deviceId, long start, long end, String format) {
            new Thread(() -> {
                try {
                    String name = "track-" + start + "-" + end + "." + format;
                    File out = new File(getCacheDir(), name);
                    if (format.equals("gpx")) {
                        TagApp.py(MainActivity.this).callAttr("export_gpx", out.getAbsolutePath(), deviceId, start, end);
                    } else {
                        TagApp.py(MainActivity.this).callAttr("export_csv", out.getAbsolutePath(), deviceId, start, end);
                    }
                    Uri uri = androidx.core.content.FileProvider.getUriForFile(
                            MainActivity.this, getPackageName() + ".files", out);
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType(format.equals("gpx") ? "application/gpx+xml" : "text/csv");
                    share.putExtra(Intent.EXTRA_STREAM, uri);
                    share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    runOnUiThread(() -> startActivity(Intent.createChooser(share, "保存または共有するファイル　" + name)));
                } catch (Exception e) {
                    runOnUiThread(() -> Toast.makeText(MainActivity.this,
                            "エクスポートに失敗しました。詳細　" + e.getMessage(), Toast.LENGTH_LONG).show());
                }
            }).start();
        }
    }

    private void toastUi(String m) {
        runOnUiThread(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show());
    }

    /** On a fresh device with automatic Drive sync on, pull history back from the default folder. */
    private void maybeRestoreFromDrive() {
        if (!TagApp.prefs(this).getBoolean(TagApp.KEY_DRIVE_AUTO, false)) return;
        new Thread(() -> {
            try {
                int got = TagApp.py(this).callAttr("drive_default_restore").toInt();
                if (got > 0) {
                    toastUi("位置情報を" + got + "件、Google ドライブから復元しました");
                    runOnUiThread(() -> { if (web != null) web.reload(); });
                }
            } catch (Exception ignored) {
                // Not signed in yet, or offline; ignore silently.
            }
        }).start();
    }

    private static String msg(Exception e) {
        return e.getMessage() != null ? e.getMessage() : e.toString();
    }

    /** Quiet once-a-day update check when the app is opened, in case the background worker has
     *  been throttled. UpdateChecker.checkDaily() self-gates to 24h (shared with the worker, so at
     *  most one check per day) and only notifies the user. */
    private void maybeCheckForUpdate() {
        new Thread(() -> UpdateChecker.checkDaily(this)).start();
    }

    @Override
    public boolean onCreateOptionsMenu(android.view.Menu menu) {
        menu.add(0, 1, 0, "今すぐ位置情報を確認");
        menu.add(0, 2, 0, "再読み込み");
        menu.add(0, 3, 0, "初期設定と各種設定");
        menu.add(0, 6, 0, "バッテリーと動作状況");
        menu.add(0, 7, 0, "更新を確認");
        menu.add(0, 4, 0, "ヘルプ");
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(android.view.MenuItem item) {
        switch (item.getItemId()) {
            case 1:
                PollWorker.runNow(this);
                Toast.makeText(this, "Find Hub を確認中…", Toast.LENGTH_SHORT).show();
                return true;
            case 2:
                web.reload();
                return true;
            case 3:
                startActivity(new Intent(this, SettingsActivity.class));
                return true;
            case 4:
                startActivity(new Intent(this, HelpActivity.class));
                return true;
            case 6:
                startActivity(new Intent(this, BatteryActivity.class));
                return true;
            case 7:
                Toast.makeText(this, "更新を確認中…", Toast.LENGTH_SHORT).show();
                UpdateChecker.check(this, true);
                return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Notification tapped while the app was already open: show the install dialog.
        if (intent != null && intent.getBooleanExtra(EXTRA_CHECK_UPDATE, false)) {
            setIntent(intent);
            UpdateChecker.check(this, true);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // App lock gate: require the app password (this phone only) once per launch.
        if (TagApp.hasAppLock(this) && !TagApp.appUnlocked) {
            startActivity(new Intent(this, LockActivity.class));
            return;
        }
        // Reload device data after returning from settings.
        if (web != null) {
            web.evaluateJavascript("window.__ttRefresh && window.__ttRefresh();", null);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    public void onBackPressed() {
        navigateBack();
    }

    private void navigateBack() {
        if (web == null) { finish(); return; }
        web.evaluateJavascript("Boolean(window.__ttBack && window.__ttBack())", handled -> {
            if (!"true".equals(handled) && !isDestroyed() && !isFinishing()) {
                if (web.canGoBack()) web.goBack();
                else moveTaskToBack(true);
            }
        });
    }
}
