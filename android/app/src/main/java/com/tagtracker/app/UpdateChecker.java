package com.tagtracker.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/** FindLog. Background checks can only notify. Download and install require a tap. */
public final class UpdateChecker {
    private static final String REPO = "neco222/FindLog";
    private static final String PREVIOUS_REPO = "neco222/tag-tracker.JP";
    private static final String LAST = "jp_last_update_check";
    private static final long DAY = 86400000L;
    private static final AtomicBoolean downloading = new AtomicBoolean();

    private UpdateChecker() {}

    private static final class Release {
        final String repo, tag, notes, digest;
        final long size;
        final int code;

        Release(String repo, JSONObject release) throws Exception {
            this.repo = repo;
            if (release.getBoolean("draft") || release.getBoolean("prerelease"))
                throw new IOException("正式版ではありません。");
            tag = release.getString("tag_name");
            code = ReleaseChecks.code(tag);
            String body = release.optString("body", "").trim();
            notes = body.length() <= 2400 ? body : body.substring(0, 2400) + "…";
            JSONArray assets = release.getJSONArray("assets");
            for (int i = 0; i < assets.length(); i++) {
                JSONObject asset = assets.getJSONObject(i);
                if (ReleaseChecks.APK.equals(asset.optString("name"))
                        && "uploaded".equals(asset.optString("state"))) {
                    size = asset.getLong("size");
                    digest = asset.optString("digest");
                    ReleaseChecks.checkAsset(size, digest);
                    return;
                }
            }
            throw new IOException("FindLog の APK がありません。");
        }
    }

    public static void check(Activity activity, boolean userInitiated) {
        if (!userInitiated) {
            Context context = activity.getApplicationContext();
            new Thread(() -> checkDaily(context)).start();
            return;
        }
        new Thread(() -> {
            try {
                Release release = latest();
                PackageInfo current = installed(activity, 0);
                activity.runOnUiThread(() -> {
                    if (!alive(activity)) return;
                    if (release.code > versionCode(current)) prompt(activity, current.versionName, release);
                    else toast(activity, "最新の FindLog を使用中です（" + current.versionName + "）。");
                });
            } catch (Exception e) {
                activity.runOnUiThread(() -> toast(activity, "更新を確認できませんでした。しばらくしてからお試しください。"));
            }
        }, "jp-update-check").start();
    }

    /** Called off the UI thread from the existing worker and on app start. */
    static synchronized void checkDaily(Context ctx) {
        long now = System.currentTimeMillis();
        long last = TagApp.prefs(ctx).getLong(LAST, 0L);
        if (now >= last && now - last < DAY) return;
        try {
            File[] cache = ctx.getCacheDir().listFiles((dir, name) ->
                    name.startsWith("jp-update-") && name.endsWith(".apk"));
            if (cache != null) {
                for (File f : cache) if (now - f.lastModified() >= DAY) f.delete();
            }
            Release release = latest();
            if (release.code > versionCode(installed(ctx, 0))) Notify.updateAvailable(ctx, release.tag);
            TagApp.prefs(ctx).edit().putLong(LAST, now).apply();
        } catch (Exception ignored) {
            // A failed check does not advance the timestamp or interrupt Find Hub polling.
        }
    }

    private static HttpURLConnection open(URL url) throws IOException {
        for (int i = 0; i < 5; i++) {
            ReleaseChecks.checkUrl(url);
            HttpURLConnection c = (HttpURLConnection) url.openConnection();
            c.setRequestProperty("User-Agent", "FindLog");
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setUseCaches(false);
            try {
                int status = c.getResponseCode();
                if (status == 200) return c;
                if (status == 404) throw new FileNotFoundException("公開版が見つかりません。");
                String next = c.getHeaderField("Location");
                if (status < 300 || status >= 400 || next == null)
                    throw new IOException("HTTP " + status);
                url = new URL(url, next);
            } catch (IOException e) {
                c.disconnect();
                throw e;
            }
            c.disconnect();
        }
        throw new IOException("リダイレクト回数が多すぎます。");
    }

    private static Release latest() throws Exception {
        // A build installed before the repository rename must also update afterwards.
        // Only try the old endpoint when the canonical one has no published release.
        try {
            return latest(REPO);
        } catch (FileNotFoundException absent) {
            return latest(PREVIOUS_REPO);
        }
    }

    private static Release latest(String repo) throws Exception {
        URL api = new URL("https://api.github.com/repos/" + repo + "/releases/latest");
        HttpURLConnection c = open(api);
        try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            int n;
            byte[] buf = new byte[8192];
            while ((n = in.read(buf)) != -1) {
                if (out.size() + n > 1024 * 1024) throw new IOException("応答が大きすぎます。");
                out.write(buf, 0, n);
            }
            return new Release(repo, new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8)));
        } finally {
            c.disconnect();
        }
    }

    private static void prompt(Activity a, String current, Release r) {
        String message = "インストール済み　" + current + "\n新しいバージョン　" + r.tag
                + String.format(Locale.JAPAN, "\nサイズ　%.1f MiB", r.size / 1048576.0)
                + (r.notes.isEmpty() ? "" : "\n\n変更内容\n" + r.notes);
        AlertDialog dialog = new AlertDialog.Builder(a)
                .setTitle("FindLog の更新があります")
                .setMessage(message)
                .setPositiveButton("ダウンロードして更新", null)
                .setNegativeButton("あとで", null)
                .show();
        // Keep the prompt open when the user visits Android's per-source permission screen.
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
                new AlertDialog.Builder(a)
                        .setTitle("アプリのインストールを許可")
                        .setMessage("設定でこのアプリからのインストールを許可し、戻ってもう一度「ダウンロードして更新」を押してください。")
                        .setPositiveButton("設定を開く", (d, w) -> {
                            try {
                                a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                        Uri.parse("package:" + a.getPackageName())));
                            } catch (RuntimeException e) {
                                toast(a, "設定の「不明なアプリのインストール」を確認してください。");
                            }
                        }).setNegativeButton("キャンセル", null).show();
                return;
            }
            dialog.dismiss();
            download(a, r);
        });
    }

    private static void download(Activity a, Release r) {
        if (!downloading.compareAndSet(false, true)) {
            toast(a, "更新ファイルをダウンロード中です。");
            return;
        }
        AtomicBoolean cancelled = new AtomicBoolean();
        ProgressBar bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        AlertDialog dialog = new AlertDialog.Builder(a)
                .setTitle("ダウンロード中")
                .setMessage("0%")
                .setView(bar)
                .setNegativeButton("キャンセル", (d, w) -> cancelled.set(true))
                .setOnCancelListener(d -> cancelled.set(true))
                .show();
        new Thread(() -> {
            File apk = null;
            try {
                apk = File.createTempFile("jp-update-", ".apk", a.getCacheDir());
                // Construct our own URL. Never use arbitrary fields from release notes as links.
                URL url = new URL("https://github.com/" + r.repo + "/releases/download/" + r.tag
                        + "/" + ReleaseChecks.APK);
                HttpURLConnection c = open(url);
                try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(apk)) {
                    int[] last = {-1};
                    ReleaseChecks.copyVerified(in, out, r.size, r.digest, percent -> {
                        if (cancelled.get() || !alive(a)) throw new IOException("キャンセルされました。");
                        if (percent == last[0]) return;
                        last[0] = percent;
                        a.runOnUiThread(() -> {
                            if (!alive(a) || !dialog.isShowing()) return;
                            bar.setProgress(percent);
                            dialog.setMessage(percent == 100 ? "署名とバージョンを確認中…" : percent + "%");
                        });
                    });
                } finally {
                    c.disconnect();
                }
                if (!apk.setReadOnly()) throw new IOException("ファイルを保護できませんでした。");
                verify(a, r, apk);
                File verified = apk;
                a.runOnUiThread(() -> {
                    if (cancelled.get() || !alive(a) || !dialog.isShowing()) {
                        verified.delete();
                        return;
                    }
                    boolean visible = dialog.getWindow() != null
                            && dialog.getWindow().getDecorView().hasWindowFocus();
                    dialog.dismiss();
                    if (visible) launchInstaller(a, verified);
                    else new AlertDialog.Builder(a)
                            .setTitle("更新の準備ができました")
                            .setMessage(r.tag)
                            .setPositiveButton("インストール", (d, w) -> launchInstaller(a, verified))
                            .setNegativeButton("キャンセル", (d, w) -> verified.delete()).show();
                });
            } catch (Exception e) {
                if (apk != null) apk.delete();
                a.runOnUiThread(() -> {
                    if (!alive(a)) return;
                    dialog.dismiss();
                    if (!cancelled.get()) toast(a, "ダウンロードまたは APK の検証に失敗しました。更新を中止しました。");
                });
            } finally {
                downloading.set(false);
            }
        }, "jp-update-download").start();
    }

    @SuppressWarnings("deprecation")
    private static void verify(Context ctx, Release r, File apk) throws Exception {
        int flags = Build.VERSION.SDK_INT >= 28
                ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        PackageInfo current = installed(ctx, flags);
        PackageInfo next = ctx.getPackageManager().getPackageArchiveInfo(apk.getAbsolutePath(), flags);
        if (next == null) throw new IOException("APK を読み取れません。");
        ReleaseChecks.checkIdentity(ctx.getPackageName(), next.packageName, r.tag, next.versionName,
                versionCode(current), versionCode(next), signer(current), signer(next));
    }

    @SuppressWarnings("deprecation")
    private static byte[] signer(PackageInfo pi) {
        Signature[] signatures;
        if (Build.VERSION.SDK_INT >= 28) {
            if (pi.signingInfo == null) return null;
            signatures = pi.signingInfo.getApkContentsSigners();
        } else {
            signatures = pi.signatures;
        }
        return signatures != null && signatures.length == 1 ? signatures[0].toByteArray() : null;
    }

    @SuppressWarnings("deprecation")
    private static long versionCode(PackageInfo pi) {
        return Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
    }

    private static PackageInfo installed(Context ctx, int flags) throws PackageManager.NameNotFoundException {
        return ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), flags);
    }

    private static void launchInstaller(Activity a, File file) {
        try {
            Uri uri = FileProvider.getUriForFile(a, a.getPackageName() + ".files", file);
            a.startActivity(new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        } catch (RuntimeException e) {
            file.delete();
            toast(a, "インストーラーを開けませんでした。端末のインストール設定を確認してください。");
        }
    }

    private static boolean alive(Activity a) {
        return !a.isDestroyed() && !a.isFinishing();
    }

    private static void toast(Activity a, String message) {
        if (alive(a)) Toast.makeText(a, message, Toast.LENGTH_LONG).show();
    }
}
