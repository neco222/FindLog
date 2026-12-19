package com.tagtracker.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.tagtracker.app.SettingsIcon.Symbol;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.DateFormat;
import java.util.Date;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** Settings index and focused detail pages, each using the system back stack. */
public class SettingsActivity extends Activity {
    private static final int REQ_SIGN_IN = 1, REQ_UNLOCK = 2, REQ_DRIVE_FILE = 3, REQ_RESTORE = 4, REQ_IMPORT = 5;
    private static final int[] INTERVALS = {15, 30, 60, 120, 240};
    private static final String EXTRA_PAGE = "settings_page";

    private enum Page {
        HOME("設定"), ACCOUNT("Google アカウント"), POLLING("バックグラウンド"),
        STORAGE("保存と同期"), TAGS("登録済みのタグ"), GUARD("ガードモード"),
        SECURITY("アプリロック"), UPDATES("アプリの更新");

        final String title;
        Page(String title) { this.title = title; }
    }

    private Page page;
    private LinearLayout screen, content, group;
    private ScrollView scroll;
    private int bg, surface, ink, muted, accent, tint, divider, ripple;
    private boolean autoUnlockAfterSignIn;
    private boolean syncing;
    private boolean fetchingTags;
    private String tagsResult;
    private int generation;
    private JSONObject account, storage;
    private String version;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String name = getIntent().getStringExtra(EXTRA_PAGE);
        page = name == null ? Page.HOME : Page.valueOf(name);
        autoUnlockAfterSignIn = state != null && state.getBoolean("continueSignIn");
        setTitle(page.title);
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
            version = "";
        }
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        screen = column();
        setContentView(screen);
        ViewCompat.setOnApplyWindowInsetsListener(screen, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        buildFrame();
        ViewCompat.requestApplyInsets(screen);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putBoolean("continueSignIn", autoUnlockAfterSignIn);
        super.onSaveInstanceState(state);
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        int y = scroll.getScrollY();
        buildFrame();
        render();
        scroll.post(() -> scroll.scrollTo(0, y));
    }

    @Override protected void onResume() {
        super.onResume();
        render();
    }

    private void buildFrame() {
        final boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        bg = dark ? 0xff121418 : 0xfff6f7fb;
        surface = dark ? 0xff202328 : 0xffffffff;
        ink = dark ? 0xffe5e8ee : 0xff202124;
        muted = dark ? 0xffb7bfcb : 0xff5e6470;
        accent = dark ? 0xffb4caff : 0xff375ca8;
        tint = dark ? 0xff293955 : 0xffe2e8fa;
        divider = dark ? 0xff373b43 : 0xffe9ebf0;
        ripple = dark ? 0x30c7d6ff : 0x1e375ca8;
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Build.VERSION.SDK_INT < 26 ? Color.BLACK : Color.TRANSPARENT);
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), screen);
        bars.setAppearanceLightStatusBars(!dark);
        bars.setAppearanceLightNavigationBars(!dark);
        screen.removeAllViews();
        screen.setBackgroundColor(bg);
        screen.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout toolbar = horizontal();
        toolbar.setPadding(dp(8), dp(8), dp(14), dp(8));
        SettingsIcon back = new SettingsIcon(this, Symbol.BACK, ink, 25);
        back.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        back.setContentDescription("戻る");
        back.setBackground(pressable(Color.TRANSPARENT, 24));
        back.setOnClickListener(v -> finish());
        toolbar.addView(back, dp(48), dp(48));
        TextView title = label(page.title, page == Page.HOME ? 26 : 22, ink, true);
        title.setPadding(dp(8), 0, 0, 0);
        ViewCompat.setAccessibilityHeading(title, true);
        toolbar.addView(title, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        if (page == Page.HOME) {
            SettingsIcon help = new SettingsIcon(this, Symbol.HELP, muted, 23);
            help.setContentDescription("使い方ガイド");
            help.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            help.setBackground(pressable(Color.TRANSPARENT, 24));
            help.setOnClickListener(v -> startActivity(new Intent(this, HelpActivity.class)));
            toolbar.addView(help, dp(48), dp(48));
        }
        int width = getResources().getConfiguration().screenWidthDp > 640 ? dp(640) : MATCH_PARENT;
        screen.addView(toolbar, width, WRAP_CONTENT);
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        content = column();
        content.setPadding(dp(16), dp(4), dp(16), dp(28));
        scroll.addView(content, MATCH_PARENT, WRAP_CONTENT);
        screen.addView(scroll, new LinearLayout.LayoutParams(width, 0, 1));
    }

    /** Only read local state here. Never block layout on Python startup or access Drive on launch. */
    private void render() {
        if (isFinishing() || isDestroyed()) return;
        int stamp = ++generation;
        paintPage();
        if (page != Page.HOME && page != Page.ACCOUNT && page != Page.STORAGE) return;
        new Thread(() -> {
            JSONObject data;
            try {
                data = new JSONObject(TagApp.py(this).callAttr(
                        page == Page.STORAGE ? "drive_status_json" : "account_json").toString());
            } catch (Exception e) {
                data = new JSONObject();
                try { data.put("error", "状態を取得できませんでした。"); } catch (Exception ignored) {}
            }
            final JSONObject result = data;
            runOnUiThread(() -> {
                if (stamp != generation || isFinishing() || isDestroyed()) return;
                if (page == Page.STORAGE) storage = result; else account = result;
                paintPage();
            });
        }, "settings-state").start();
    }

    private void paintPage() {
        content.removeAllViews();
        group = null;
        switch (page) {
            case HOME: home(); break;
            case ACCOUNT: accountPage(); break;
            case POLLING: pollingPage(); break;
            case STORAGE: storagePage(); break;
            case TAGS: tagsPage(); break;
            case GUARD: guardPage(); break;
            case SECURITY: securityPage(); break;
            case UPDATES: updatesPage(); break;
        }
    }

    private void open(Page target) {
        startActivity(new Intent(this, SettingsActivity.class).putExtra(EXTRA_PAGE, target.name()));
    }

    private void openMap() {
        startActivity(new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }

    private boolean flag(String key, boolean fallback) {
        return TagApp.prefs(this).getBoolean(key, fallback);
    }

    private void setFlag(String key, boolean enabled) {
        TagApp.prefs(this).edit().putBoolean(key, enabled).apply();
    }

    private void home() {
        boolean signed = account != null && account.optBoolean("signed_in");
        boolean ready = signed && account.optBoolean("unlocked");
        String detail = account == null ? "接続状況を確認中…" : !signed ? "未連携 • タップして初期設定"
                : !ready ? "暗号鍵のロック解除が必要です" : account.optString("email", "");
        if (detail.isEmpty()) detail = "連携済み";
        group = column();
        group.setBackground(round(tint, 26));
        group.setClipToOutline(true);
        content.addView(group, MATCH_PARENT, WRAP_CONTENT);
        item(Symbol.USER, Page.ACCOUNT.title, detail, v -> open(Page.ACCOUNT));
        if (!ready && account != null) {
            note("タグの場所を表示するには、Google アカウントを連携して暗号鍵のロックを解除します。");
        }

        section("位置情報と履歴");
        link(Symbol.TAG, Page.TAGS, "タグの再取得と現在地の確認");
        link(Symbol.CLOCK, Page.POLLING, flag(TagApp.KEY_PAUSED, false) ? "記録を停止中"
                : TagApp.intervalMinutes(this) + " 分ごとに確認");
        link(Symbol.CLOUD, Page.STORAGE, flag(TagApp.KEY_DRIVE_AUTO, false) || DriveBackup.enabled(this)
                ? "同期を設定済み" : "端末のみに保存");

        section("セキュリティ");
        link(Symbol.SHIELD, Page.GUARD, flag(TagApp.KEY_GUARD, false) ? "オン • タグの移動を通知" : "オフ");
        link(Symbol.LOCK, Page.SECURITY, TagApp.hasAppLock(this) ? "オン" : "オフ");

        section("このアプリについて");
        link(Symbol.DOWNLOAD, Page.UPDATES, version);
        item(Symbol.INFO, "利用上の注意とプライバシー", null, v -> showLegal());
        primary("地図を開く", v -> openMap());
    }

    private void accountPage() {
        if (account == null) { note("Google アカウントを確認中…"); return; }
        boolean signed = account.optBoolean("signed_in");
        boolean unlocked = account.optBoolean("unlocked");
        String email = account.optString("email", "");
        note("ログインと端末の画面ロックによる本人確認は Google の画面で行います。タグの位置情報を復号するために暗号鍵が必要です。パスワードや PIN はアプリに保存されません。");
        if (signed && unlocked) {
            primary("地図を開く", v -> openMap());
        } else {
            primary(signed ? "暗号鍵のロックを解除" : "Google アカウントを連携", v -> {
                autoUnlockAfterSignIn = !signed;
                if (signed) startAuth(GoogleAuthActivity.MODE_UNLOCK, REQ_UNLOCK);
                else startAuth(GoogleAuthActivity.MODE_SIGN_IN, REQ_SIGN_IN);
            });
        }
        if (account.has("error") && !account.isNull("error")) note(account.optString("error"));
        section("接続状況");
        item(signed ? Symbol.CHECK : Symbol.USER, "ログイン",
                signed ? (email.isEmpty() ? "ログイン済み" : email) : "未ログイン", v -> {
            autoUnlockAfterSignIn = false;
            startAuth(GoogleAuthActivity.MODE_SIGN_IN, REQ_SIGN_IN);
        });
        item(unlocked ? Symbol.CHECK : Symbol.KEY, "暗号鍵のロック解除",
                unlocked ? "解除済み" : "位置情報の表示に必要です",
                v -> startAuth(GoogleAuthActivity.MODE_UNLOCK, REQ_UNLOCK));
        section("別の方法で連携");
        item(Symbol.FILE, "ログインファイルを読み込む", "google_secrets.json", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "*/*"});
            try { startActivityForResult(i, REQ_IMPORT); }
            catch (Exception e) { toast("ファイル選択画面を開けません"); }
        });
        note("パソコンで python -m server.manage google-login を実行して作成した data/google_secrets.json を選びます。ログイン情報を含むため、他の人と共有しないでください。");
    }

    private void pollingPage() {
        boolean paused = flag(TagApp.KEY_PAUSED, false);
        boolean notify = flag(TagApp.KEY_BG_NOTIFY, true);
        section("位置情報の記録");
        toggle(Symbol.LOCATION, "バックグラウンドで記録", "アプリを閉じても定期的に確認します", !paused, v -> {
            setFlag(TagApp.KEY_PAUSED, !paused);
            if (paused) PollWorker.schedule(this); else PollWorker.stop(this);
            toast(paused ? "位置情報の記録を再開しました" : "バックグラウンドでの記録を停止しました");
            render();
        });
        item(Symbol.CLOCK, "確認間隔", TagApp.intervalMinutes(this) + " 分", v -> {
            String[] names = new String[INTERVALS.length];
            int current = -1;
            for (int i = 0; i < INTERVALS.length; i++) {
                names[i] = INTERVALS[i] + " 分";
                if (INTERVALS[i] == TagApp.intervalMinutes(this)) current = i;
            }
            new AlertDialog.Builder(this).setTitle("確認間隔")
                    .setSingleChoiceItems(names, current, (dialog, which) -> {
                        TagApp.prefs(this).edit().putInt(TagApp.KEY_INTERVAL, INTERVALS[which]).apply();
                        if (!flag(TagApp.KEY_PAUSED, false)) PollWorker.schedule(this);
                        dialog.dismiss();
                        render();
                    }).setNegativeButton("キャンセル", null).show();
        });
        toggle(Symbol.BELL, "動作状況を通知に表示", null, notify, v -> {
            setFlag(TagApp.KEY_BG_NOTIFY, !notify);
            render();
        });
        note("このスマートフォンの GPS は使いません。Find Hub を確認する間隔は最短 15 分です。Android の省電力機能により遅れることがあります。");
        section("バッテリー");
        item(Symbol.BATTERY, "バッテリーと動作状況", "最近の確認履歴と処理時間",
                v -> startActivity(new Intent(this, BatteryActivity.class)));
        if (!isIgnoringBattery()) {
            item(Symbol.CLOCK, "バックグラウンド制限を解除", "定期確認が遅れるときに設定します", v -> requestIgnoreBattery());
        } else note("このアプリのバックグラウンド制限は解除されています。");
    }

    private void storagePage() {
        boolean auto = flag(TagApp.KEY_DRIVE_AUTO, false);
        boolean custom = DriveBackup.enabled(this);
        String scope = storage == null ? "確認中…" : storage.optString("scope", "未確認");
        note("位置情報はまず端末に保存します。ドライブへの同期は任意です。端末だけに保存する場合は、両方の同期をオフにしてください。");
        section("Google ドライブ");
        toggle(Symbol.CLOUD, "標準の自動同期", "保存先　TagTracker フォルダ", auto, v -> {
            if (auto) syncDrive(false);
            else new AlertDialog.Builder(this).setTitle("標準の自動同期をオンにしますか？")
                    .setMessage("同じ Google アカウントのドライブから履歴を復元し、設定した期間の位置情報を同期します。")
                    .setPositiveButton("同期する", (d, w) -> syncDrive(true))
                    .setNegativeButton("キャンセル", null).show();
        });
        item(Symbol.CLOCK, "同期する期間を選ぶ", scope, v -> new AlertDialog.Builder(this)
                .setTitle("標準の自動同期の対象")
                .setSingleChoiceItems(new String[]{"直近 24 時間", "全期間"}, scope.startsWith("全期間") ? 1 : 0,
                        (dialog, which) -> {
                            dialog.dismiss();
                            new Thread(() -> {
                                try {
                                    TagApp.py(this).callAttr("set_drive_full_history", which == 1);
                                    toast(which == 1 ? "同期対象を全期間にしました" : "同期対象を直近 24 時間にしました");
                                    runOnUiThread(this::render);
                                } catch (Exception e) {
                                    toast("同期する期間を保存できませんでした");
                                }
                            }).start();
                        })
                .setNegativeButton("キャンセル", null).show());
        note("全期間を選ぶと、次の同期で過去の位置情報もドライブに保存します。期間を短くしても、保存済みのファイルは削除されません。");
        if (auto) {
            section("同期状況");
            long last = storage != null ? storage.optLong("last_sync", 0) : 0;
            item(Symbol.REFRESH, "今すぐ標準フォルダと同期", storage == null ? "確認中…" : lastSync(last * 1000),
                    v -> syncDrive(true));
            item(Symbol.FOLDER, "ドライブの保存内容を確認", "TagTracker / history", v -> verifyDrive());
            if (storage != null && storage.has("locations")) {
                note("端末に保存済みの位置情報　" + storage.optInt("locations") + " 件");
            }
        }
        if (storage != null && storage.has("error") && !storage.isNull("error")) note(storage.optString("error"));

        section("ファイルを指定して同期");
        if (custom) {
            item(Symbol.REFRESH, "今すぐファイルと同期",
                    lastSync(TagApp.prefs(this).getLong(TagApp.KEY_LAST_BACKUP, 0)), v -> new Thread(() -> {
                        String err = DriveBackup.backupNow(this);
                        toast(err == null ? "ドライブに同期しました" : "同期に失敗しました。詳細　" + err);
                        runOnUiThread(this::render);
                    }).start());
            item(Symbol.FOLDER, "別のファイルを選ぶ", null, v -> pickDriveFile());
            item(Symbol.CLOUD, "ファイルとの同期をオフにする", null, v -> {
                TagApp.prefs(this).edit().remove(TagApp.KEY_DRIVE_URI).apply();
                render();
            });
        } else {
            item(Symbol.FOLDER, "保存するファイルを選ぶ", "全期間の CSV ファイル", v -> pickDriveFile());
        }
        item(Symbol.DOWNLOAD, "ファイルから履歴を復元", "CSV ファイルを読み込む", v -> pickRestoreFile());
        note("保存先はファイル選択画面で指定します。こちらの方法では、標準の同期期間にかかわらず全期間の位置情報を CSV に保存します。");
    }

    private String lastSync(long ms) {
        return ms > 0 ? "最終同期　" + DateFormat.getDateTimeInstance(DateFormat.SHORT,
                DateFormat.SHORT).format(new Date(ms)) : "未同期";
    }

    private void syncDrive(boolean enabled) {
        if (syncing) {
            toast("同期処理の完了をお待ちください");
            return;
        }
        syncing = true;
        if (enabled) toast("ドライブと同期中…");
        new Thread(() -> {
            try {
                TagApp.py(this).callAttr("set_drive_default", enabled);
                setFlag(TagApp.KEY_DRIVE_AUTO, enabled);
                runOnUiThread(this::render);
                if (enabled) {
                    int got = TagApp.py(this).callAttr("drive_default_restore").toInt();
                    TagApp.py(this).callAttr("drive_default_upload");
                    toast(got > 0 ? "同期完了。ドライブから位置情報を " + got + " 件取得しました" : "同期しました");
                } else toast("標準の自動同期をオフにしました");
            } catch (Exception e) {
                toast("同期設定を確認してください。詳細　" + e.getMessage());
            }
            runOnUiThread(() -> {
                syncing = false;
                render();
            });
        }, "drive-sync").start();
    }

    private void tagsPage() {
        section("Find Hub");
        item(Symbol.REFRESH, "Google からタグ一覧を再取得",
                fetchingTags ? "確認中…" : "Find Hub での追加や削除を反映します", v -> refreshTags());
        if (tagsResult != null) note(tagsResult);
        note("Find Hub の一覧から外れたタグは、自動でアーカイブに移ります。保存した履歴は「マイデバイス」の「アーカイブ」から確認できます。同じ ID のタグが再び一覧に載ると元に戻ります。");
        item(Symbol.LOCATION, "今すぐ位置情報を確認", "Find Hub に登録中のタグが対象です", v -> {
            PollWorker.runNow(this);
            toast("Find Hub を確認中…");
        });
        primary("地図を開く", v -> openMap());
    }

    private void refreshTags() {
        if (fetchingTags) return;
        fetchingTags = true;
        tagsResult = null;
        render();
        new Thread(() -> {
            String message;
            try {
                message = TagApp.py(this).callAttr("refresh_tags_message").toString();
            } catch (Exception e) {
                message = "タグ一覧を更新できませんでした。もう一度お試しください。";
            }
            String result = message;
            runOnUiThread(() -> {
                fetchingTags = false;
                tagsResult = result;
                if (!isFinishing() && !isDestroyed()) render();
            });
        }, "refresh-tags").start();
    }

    private void guardPage() {
        boolean enabled = flag(TagApp.KEY_GUARD, false);
        section("移動アラート");
        toggle(Symbol.SHIELD, "ガードモード", "アーカイブ中のタグは通知の対象外です", enabled, v -> {
            setFlag(TagApp.KEY_GUARD, !enabled);
            if (!enabled) {
                // Use the current location as baseline, just like the device screen.
                new Thread(() -> {
                    try { TagApp.py(this).callAttr("new_movements"); } catch (Exception ignored) {}
                }).start();
            }
            render();
        });
        note("前回の検出地点から約 150 m 以上移動したとき、Google マップへのリンク付きで通知します。通常の定期確認を使うため、移動直後に届くとは限りません。");
        if (flag(TagApp.KEY_PAUSED, false)) note("バックグラウンドでの記録は停止中です。定期的に確認するには「バックグラウンド」で記録を再開してください。");
        note("盗難に遭った場合、位置情報は警察に提供し、ご自身で相手に接触しないでください。");
    }

    private void securityPage() {
        boolean active = TagApp.hasAppLock(this);
        section("この端末の保護");
        item(Symbol.LOCK, active ? "アプリのパスワードを変更" : "アプリのパスワードを設定",
                active ? "アプリロックはオンです" : "アプリロックはオフです", v -> showAppLockDialog());
        if (active) item(Symbol.KEY, "アプリロックをオフにする", null, v ->
                new AlertDialog.Builder(this).setTitle("アプリロックをオフにしますか？")
                        .setMessage("この端末でパスワードを入力せずに移動履歴を開けるようになります。")
                        .setPositiveButton("オフにする", (d, w) -> {
                            TagApp.setAppLock(this, null, null);
                            render();
                        }).setNegativeButton("キャンセル", null).show());
        note("パスワードとヒントはこの端末にのみ保存されます。Google やドライブには送信されず、他の端末からも復元できません。");
        note("パスワードを忘れてヒントでも思い出せない場合は、再インストールが必要です。端末のみに保存された履歴は削除されます。");
    }

    private void updatesPage() {
        section(getString(R.string.app_name));
        item(Symbol.DOWNLOAD, "今すぐ更新を確認", "現在のバージョン　" + version, v -> {
            toast("更新を確認中…");
            UpdateChecker.check(this, true);
        });
        note("起動時またはバックグラウンド処理時に、1 日 1 回を目安に GitHub で FindLog の更新を確認します。通知から変更内容を確認し、ダウンロードできます。");
    }

    /** On-demand proof: ask Google Drive what's actually in TagTracker/history and show the list. */
    private void verifyDrive() {
        toast("Google ドライブを確認中…");
        new Thread(() -> {
            try {
                JSONObject r = new JSONObject(TagApp.py(this).callAttr("drive_verify_json").toString());
                if (!r.optBoolean("ok")) {
                    toast("ドライブを読み込めませんでした。詳細　" + r.optString("error"));
                    return;
                }
                StringBuilder sb = new StringBuilder();
                sb.append("フォルダ　").append(r.optString("folder")).append("\n");
                sb.append(r.optInt("count")).append(" ファイル、合計 ")
                        .append(r.optLong("bytes") / 1024).append(" KB\n\n");
                JSONArray files = r.optJSONArray("files");
                if (files == null || files.length() == 0) {
                    sb.append("まだ同期したファイルがありません。「今すぐ標準フォルダと同期」をタップしてください。");
                } else {
                    for (int i = 0; i < files.length(); i++) {
                        JSONObject f = files.optJSONObject(i);
                        sb.append("• ").append(f.optString("name"))
                                .append("  (").append(f.optLong("size") / 1024).append(" KB)\n");
                    }
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    new AlertDialog.Builder(this)
                        .setTitle("Google ドライブの保存内容")
                        .setMessage(sb.toString().trim())
                        .setPositiveButton("閉じる", null).show();
                });
            } catch (Exception e) {
                toast("確認に失敗しました。詳細　" + e.getMessage());
            }
        }).start();
    }

    private void pickRestoreFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/csv", "text/comma-separated-values", "text/plain"});
        try {
            startActivityForResult(i, REQ_RESTORE);
        } catch (Exception e) {
            toast("ファイル選択画面を開けません");
        }
    }

    private void showLegal() {
        String t = "Google との関係\n"
                + "FindLog は Tag Tracker をもとにした独立したオープンソースアプリです。Google による開発、推奨、サポートは受けていません。"
                + "「Google」「Find Hub」「Android」は Google LLC の商標です。\n\n"
                + "非公式の接続方法とリスク\n"
                + "オープンソースの GoogleFindMyTools を使い、非公式の方法で Find Hub ネットワークに接続します。"
                + "Google は一般向けの公開 API を提供しておらず、いつでも仕様の変更やアクセスの遮断を行う可能性があります。"
                + "非公式クライアントの使用は Google の利用規約に抵触するおそれがあります。"
                + "Google アカウントへの影響も含め、ご自身の責任でご利用ください。\n\n"
                + "適切な使い方\n"
                + "自分で所有しているタグ、または追跡する権限のあるタグだけにご利用ください。"
                + "本人に知らせず同意も得ないまま居場所を調べたり、行動を監視したりしないでください。多くの地域で違法となります。"
                + "盗難に遭ったときは位置情報を警察に提供し、ご自身で相手に接触しないでください。\n\n"
                + "プライバシー\n"
                + "移動履歴はこの端末と、同期を有効にした場合はご自身の Google ドライブに保存されます。"
                + "地図画像は外部から読み込みます。デバイスの詳細を開くと、住所を表示するため最新の検出地点の緯度と経度を Nominatim に送信します。更新は GitHub に問い合わせます。Google の認証トークンは"
                + "この端末に保存されます。\n\n"
                + "免責事項\n"
                + "このアプリは現状のまま提供され、いかなる保証もありません。作者は、損害、データの消失、"
                + "アカウントの問題、位置情報の欠落や誤りに関して一切の責任を負いません。\n\n"
                + "ライセンス\n"
                + "GNU GPL v3.0。Leon Böttger 氏の GoogleFindMyTools（GPL-3.0）を利用しています。";
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextSize(13);
        int pad = dp(20);
        tv.setPadding(pad, pad, pad, pad);
        ScrollView sc = new ScrollView(this);
        sc.addView(tv);
        new AlertDialog.Builder(this).setTitle("利用上の注意、免責事項とプライバシー")
                .setView(sc).setPositiveButton("閉じる", null).show();
    }

    private void showAppLockDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        box.setPadding(pad, pad, pad, 0);
        EditText pw = new EditText(this);
        pw.setHint("新しいパスワード（4 文字以上）");
        pw.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        EditText hint = new EditText(this);
        hint.setHint("ヒント（例　いつもの暗証番号）");
        box.addView(pw);
        box.addView(hint);
        new AlertDialog.Builder(this)
                .setTitle("アプリのパスワードを設定")
                .setView(box)
                .setPositiveButton("保存", (d, w) -> {
                    String p = pw.getText().toString();
                    if (p.length() < 4) { toast("パスワードは 4 文字以上で入力してください"); return; }
                    TagApp.setAppLock(this, p, hint.getText().toString());
                    TagApp.appUnlocked = true;
                    toast("アプリロックを設定しました");
                    render();
                })
                .setNegativeButton("キャンセル", null)
                .show();
    }

    private void startAuth(String mode, int req) {
        Intent i = new Intent(this, GoogleAuthActivity.class);
        i.putExtra(GoogleAuthActivity.EXTRA_MODE, mode);
        startActivityForResult(i, req);
    }

    private void pickDriveFile() {
        // ACTION_CREATE_DOCUMENT lets the user create a new file (or pick an existing one to overwrite) in Drive.
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/csv");
        i.putExtra(Intent.EXTRA_TITLE, "FindLog-history.csv");
        try {
            startActivityForResult(i, REQ_DRIVE_FILE);
        } catch (Exception e) {
            toast("ファイル選択画面を開けません");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        // Guided flow: once sign-in succeeds, go straight into the unlock step.
        if (requestCode == REQ_SIGN_IN && resultCode == RESULT_OK && autoUnlockAfterSignIn) {
            autoUnlockAfterSignIn = false;
            toast("ログインしました。画面ロックで本人確認をして、位置情報を表示できるようにしてください。");
            startAuth(GoogleAuthActivity.MODE_UNLOCK, REQ_UNLOCK);
            return;
        }
        if (resultCode != RESULT_OK) { autoUnlockAfterSignIn = false; return; }
        if (requestCode == REQ_DRIVE_FILE && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (SecurityException ignored) {
            }
            TagApp.prefs(this).edit().putString(TagApp.KEY_DRIVE_URI, uri.toString())
                    .putLong(TagApp.KEY_LAST_BACKUP, 0).apply();
            new Thread(() -> {
                String err = DriveBackup.backupNow(this);
                toast(err == null ? "ドライブとの同期を設定しました" : "同期に失敗しました。詳細　" + err);
                runOnUiThread(this::render);
            }).start();
        } else if (requestCode == REQ_IMPORT && data != null && data.getData() != null) {
            Uri uri = data.getData();
            new Thread(() -> {
                File tmp = new File(getCacheDir(), "import-secrets.json");
                try {
                    try (InputStream in = getContentResolver().openInputStream(uri);
                         OutputStream out = new FileOutputStream(tmp)) {
                        byte[] buf = new byte[64 * 1024];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    }
                    String stateJson = TagApp.py(this).callAttr("import_secrets", tmp.getAbsolutePath()).toString();
                    JSONObject st = new JSONObject(stateJson);
                    toast(st.optBoolean("unlocked")
                            ? "ログイン情報を読み込み、暗号鍵のロックを解除しました。「今すぐ位置情報を確認」をタップしてください。"
                            : "ログイン情報を読み込みましたが、暗号鍵が含まれていません。位置情報を復号できない場合があります。");
                    runOnUiThread(this::render);
                } catch (Exception e) {
                    toast("読み込みに失敗しました。詳細　" + e.getMessage());
                } finally {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                }
            }).start();
        } else if (requestCode == REQ_RESTORE && data != null && data.getData() != null) {
            Uri uri = data.getData();
            new Thread(() -> {
                try {
                    File tmp = new File(getCacheDir(), "restore.csv");
                    try (InputStream in = getContentResolver().openInputStream(uri);
                         OutputStream out = new FileOutputStream(tmp)) {
                        byte[] buf = new byte[64 * 1024];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    }
                    int added = TagApp.py(this).callAttr("import_csv", tmp.getAbsolutePath()).toInt();
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                    toast("位置情報を" + added + "件、ファイルから復元しました");
                } catch (Exception e) {
                    toast("復元に失敗しました。詳細　" + e.getMessage());
                }
            }).start();
        }
        render();
    }

    // ---------- battery optimisation ----------

    private boolean isIgnoringBattery() {
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
    }

    @SuppressLint("BatteryLife")
    private void requestIgnoreBattery() {
        try {
            Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        }
    }

    // Shared components keep item height fluid on the narrow cover display and at large font sizes.
    private LinearLayout column() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }

    private LinearLayout horizontal() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        return box;
    }

    private TextView label(String text, int size, int color, boolean medium) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        view.setLineSpacing(0, 1.08f);
        return view;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private RippleDrawable pressable(int color, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(ripple), round(color, radius), round(Color.WHITE, radius));
    }

    private void section(String text) {
        TextView caption = label(text, 14, accent, true);
        ViewCompat.setAccessibilityHeading(caption, true);
        caption.setPadding(dp(14), dp(18), dp(8), dp(8));
        content.addView(caption, MATCH_PARENT, WRAP_CONTENT);
        group = column();
        group.setBackground(round(surface, 23));
        group.setClipToOutline(true);
        content.addView(group, MATCH_PARENT, WRAP_CONTENT);
    }

    private void note(String text) {
        TextView paragraph = label(text, 14, muted, false);
        paragraph.setLineSpacing(dp(3), 1.08f);
        paragraph.setPadding(dp(14), dp(12), dp(14), dp(3));
        content.addView(paragraph, MATCH_PARENT, WRAP_CONTENT);
    }

    private void link(Symbol symbol, Page target, String detail) {
        item(symbol, target.title, detail, v -> open(target));
    }

    private void item(Symbol symbol, String title, String detail, View.OnClickListener action) {
        addRow(symbol, title, detail, null, action);
    }

    private void toggle(Symbol symbol, String title, String detail, boolean checked, View.OnClickListener action) {
        addRow(symbol, title, detail, checked, action);
    }

    private void addRow(Symbol symbol, String title, String detail, Boolean checked, View.OnClickListener action) {
        boolean hero = page == Page.HOME && symbol == Symbol.USER;
        if (group.getChildCount() != 0) {
            View rule = new View(this);
            rule.setBackgroundColor(divider);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH_PARENT, Math.max(1, dp(1)));
            p.setMargins(dp(56), 0, dp(16), 0);
            group.addView(rule, p);
        }
        LinearLayout row = horizontal();
        row.setPadding(dp(16), dp(13), dp(14), dp(13));
        row.setMinimumHeight(dp(hero ? 84 : 60));
        row.setBackground(pressable(Color.TRANSPARENT, 0));
        SettingsIcon icon = new SettingsIcon(this, symbol, hero ? accent : muted, hero ? 25 : 22);
        if (hero) icon.setBackground(round(surface, 24));
        int side = dp(hero ? 42 : 26);
        row.addView(icon, side, side);
        LinearLayout texts = column();
        texts.setPadding(dp(14), 0, dp(8), 0);
        texts.addView(label(title, hero ? 17 : 16, ink, true));
        if (detail != null && !detail.isEmpty()) {
            TextView summary = label(detail, 13, hero ? accent : muted, false);
            summary.setPadding(0, dp(2), 0, 0);
            texts.addView(summary);
        }
        row.addView(texts, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        if (checked == null) {
            row.addView(new SettingsIcon(this, Symbol.NEXT, muted, 18), dp(20), dp(20));
            row.setOnClickListener(action);
        } else {
            Switch control = new Switch(this);
            control.setChecked(checked);
            control.setThumbTintList(ColorStateList.valueOf(checked ? accent : muted));
            control.setTrackTintList(ColorStateList.valueOf(checked ? tint : divider));
            control.setContentDescription(detail == null ? title : title + "、" + detail);
            texts.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            row.addView(control, WRAP_CONTENT, WRAP_CONTENT);
            control.setOnCheckedChangeListener((button, value) -> {
                if (value == checked) return;
                // The stored preference drives the switch, including when confirmation is cancelled.
                button.setChecked(checked);
                action.onClick(button);
            });
            row.setOnClickListener(v -> control.toggle());
            row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        group.addView(row, MATCH_PARENT, WRAP_CONTENT);
    }

    private void primary(String text, View.OnClickListener action) {
        TextView cta = label(text, 16, surface, true);
        cta.setGravity(Gravity.CENTER);
        cta.setMinHeight(dp(52));
        cta.setPadding(dp(20), dp(12), dp(20), dp(12));
        cta.setBackground(pressable(accent, 26));
        cta.setOnClickListener(action);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        p.topMargin = dp(20);
        content.addView(cta, p);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String msg) {
        runOnUiThread(() -> Toast.makeText(this, msg, Toast.LENGTH_LONG).show());
    }
}
