package com.tagtracker.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.DateFormat;
import java.util.Date;

/** Setup and settings: Google connection, background checking, Google Drive backup. */
public class SettingsActivity extends Activity {
    private static final int REQ_SIGN_IN = 1, REQ_UNLOCK = 2, REQ_DRIVE_FILE = 3, REQ_RESTORE = 4, REQ_IMPORT = 5;
    private static final int[] INTERVALS = {15, 30, 60, 120, 240};

    private LinearLayout root;
    private TextView status;
    /** When the user taps the guided "Connect" button, chain straight into the unlock step
     *  after sign-in succeeds, so it feels like a single login. */
    private boolean autoUnlockAfterSignIn = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("Tag Tracker の設定");

        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root);
        setContentView(scroll);

        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        root.removeAllViews();
        TextView loading = new TextView(this);
        loading.setText("読み込み中…");
        loading.setPadding(0, dp(20), 0, 0);
        root.addView(loading);
        // Read the Google auth state OFF the UI thread — Python start can take seconds (avoids ANR).
        new Thread(() -> {
            boolean signedIn = false, unlocked = false;
            String email = "", error = null;
            try {
                JSONObject a = new JSONObject(TagApp.py(this).callAttr("account_json").toString());
                signedIn = a.optBoolean("signed_in");
                unlocked = a.optBoolean("unlocked");
                email = a.optString("email");
                error = a.has("error") && !a.isNull("error") ? a.optString("error") : null;
            } catch (Exception e) {
                error = e.getMessage();
            }
            final boolean fSignedIn = signedIn, fUnlocked = unlocked;
            final String fEmail = email, fError = error;
            runOnUiThread(() -> buildUi(fSignedIn, fUnlocked, fEmail, fError));
        }).start();
    }

    private void buildUi(boolean signedIn, boolean unlocked, String email, String error) {
        if (isFinishing() || isDestroyed()) return;
        root.removeAllViews();

        // Welcome / onboarding intro
        TextView welcome = new TextView(this);
        welcome.setText("Tag Tracker を設定");
        welcome.setTextSize(22);
        welcome.setTypeface(welcome.getTypeface(), android.graphics.Typeface.BOLD);
        welcome.setPadding(0, dp(6), 0, dp(2));
        root.addView(welcome);
        note("Find Hub では、タグが最後に検出された場所を確認できます。Tag Tracker では検出した位置を履歴に残し、タグが移動したときに通知できます。"
                + "初めて使う方は、まずガイドをご覧ください。");
        Button guide = new Button(this);
        guide.setText("📖  使い方ガイド");
        guide.setAllCaps(false);
        guide.setOnClickListener(v -> startActivity(new Intent(this, HelpActivity.class)));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        glp.bottomMargin = dp(8);
        root.addView(guide, glp);
        progress(signedIn, unlocked);

        heading("1. Google アカウントを連携");
        note("Google の画面で、アカウントへのログインとスマートフォンの画面ロックの確認を行います。"
                + "パスワードや PIN はアプリに渡りません。"
                + "画面ロックの確認は、タグの位置情報を復号するための鍵を取得する手続きです。"
                + "Google がエンドツーエンドの暗号化のために求めているので、省略できません。"
                + "下のボタンをタップし、画面の案内に沿って初回の設定を済ませてください。"
                + "アプリを上書き更新してもログイン状態は維持されます。");

        // One guided flow: sign-in, then automatically straight into the unlock step.
        if (!(signedIn && unlocked)) {
            Button connect = new Button(this);
            connect.setText("🔗  案内に沿って Google アカウントを連携");
            connect.setAllCaps(false);
            connect.setOnClickListener(v -> {
                autoUnlockAfterSignIn = true;
                if (signedIn) startAuth(GoogleAuthActivity.MODE_UNLOCK, REQ_UNLOCK);
                else startAuth(GoogleAuthActivity.MODE_SIGN_IN, REQ_SIGN_IN);
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.topMargin = dp(6);
            root.addView(connect, clp);
            note("手順を個別に進める場合は、下のボタンを使ってください。");
        }

        // Step 1
        info((signedIn ? "✓ " : "① ") + "手順 1　ログイン"
                + (signedIn && !email.isEmpty() ? " – " + email : ""));
        button(signedIn ? "もう一度ログイン" : "Google にログイン",
                v -> startAuth(GoogleAuthActivity.MODE_SIGN_IN, REQ_SIGN_IN));

        // Step 2
        info((unlocked ? "✓ " : "② ") + "手順 2　暗号鍵のロック解除（位置の表示に必要）");
        button(unlocked ? "もう一度ロックを解除" : "暗号鍵のロックを解除",
                v -> startAuth(GoogleAuthActivity.MODE_UNLOCK, REQ_UNLOCK));
        if (signedIn && !unlocked) {
            note("⚠ ログイン済みです。タグは一覧に表示されますが、手順 2 が完了するまで地図に位置は表示されません。"
                    + "「暗号鍵のロックを解除」をタップし、スマートフォンの画面ロックで本人確認を行ってください。");
        }
        if (signedIn && unlocked) info("✓ 設定が完了しました。タグの位置情報を取得して復号できます。");
        if (error != null) info("注記　" + error);

        // Option B alternative: import a login file made on a PC (most reliable).
        note("または");
        note("方法 B　上の手順で連携できない場合は、パソコンで一度だけセットアップを行います。"
                + "「python -m server.manage google-login」を実行して作成された data/google_secrets.json をこのスマートフォンにコピーし、"
                + "下のボタンから読み込んでください。スマートフォンでの再ログインは不要です。");
        button("ログインファイルを読み込む（google_secrets.json）", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/json", "text/plain", "*/*"});
            try {
                startActivityForResult(i, REQ_IMPORT);
            } catch (Exception e) {
                toast("ファイル選択画面を開けません");
            }
        });

        heading("2. バックグラウンドでの確認");
        note("Android の省電力機能 WorkManager を使い、"
                + "バックグラウンドで Find Hub を定期的に確認して、検出した位置情報を保存します。"
                + "確認時だけネットワークに接続し、待機中のバッテリー消費を抑えます。"
                + "Google のネットワークで検出した位置情報を使うため、このスマートフォンの GPS や位置情報へのアクセス権限は不要です。"
                + "Android で設定できる最短の確認間隔は 15 分です。間隔を長くすると、バッテリーの消費をさらに抑えられます。");
        int interval = TagApp.intervalMinutes(this);
        info("現在は " + interval + " 分ごとに確認します。");
        LinearLayout rowI = row();
        for (int m : INTERVALS) {
            Button b = chip(m + "分", v -> {
                TagApp.prefs(this).edit().putInt(TagApp.KEY_INTERVAL, m).apply();
                PollWorker.schedule(this);
                render();
            });
            if (m == interval) b.setEnabled(false);
            rowI.addView(b);
        }
        root.addView(rowI);
        note("最も節電できる設定は 240 分です。"
                + "アプリの動作内容や稼働時間は「バッテリーと動作状況」で確認できます。");
        button("バッテリーと動作状況 →", v -> startActivity(new Intent(this, BatteryActivity.class)));
        if (!isIgnoringBattery()) {
            note("Galaxy や Xiaomi などでバックグラウンド動作が制限され、定期的な確認が実行されない場合は、制限を解除できます。"
                    + "通常は変更する必要はありません。");
            button("バックグラウンド動作の制限を解除（任意）", v -> requestIgnoreBattery());
        } else {
            info("✓ バックグラウンドでの動作に制限はありません。");
        }
        boolean bgNotify = TagApp.prefs(this).getBoolean(TagApp.KEY_BG_NOTIFY, true);
        info(bgNotify ? "✓ バックグラウンドでの動作中は通知に状況を表示します。"
                : "バックグラウンドの状況通知はオフです。");
        button(bgNotify ? "バックグラウンドの通知を非表示にする" : "バックグラウンドの通知を表示する", v -> {
            TagApp.prefs(this).edit().putBoolean(TagApp.KEY_BG_NOTIFY, !bgNotify).apply();
            render();
        });

        note("最近使ったアプリの一覧でスワイプして閉じても、バックグラウンドで位置情報の確認と記録を続けます。"
                + "記録を完全に停止する場合は、下のボタンを使ってください。");
        boolean paused = TagApp.prefs(this).getBoolean(TagApp.KEY_PAUSED, false);
        if (paused) {
            info("⏸ バックグラウンドでの記録は停止中です。新しい位置情報は保存されません。");
            button("バックグラウンドでの記録を再開", v -> {
                TagApp.prefs(this).edit().putBoolean(TagApp.KEY_PAUSED, false).apply();
                PollWorker.schedule(this);
                toast("位置情報の記録を再開しました");
                render();
            });
        } else {
            button("⏹ 位置情報の記録を停止（完全終了）", v -> {
                TagApp.prefs(this).edit().putBoolean(TagApp.KEY_PAUSED, true).apply();
                PollWorker.stop(this);
                toast("バックグラウンドでの記録を停止しました。再開するには「バックグラウンドでの記録を再開」をタップしてください。");
                render();
            });
        }

        heading("3. 保存と同期");
        note("取得した位置情報は必ず先にスマートフォンに保存します。"
                + "オフラインのときや同期できないときも、端末に記録が残ります。Google ドライブにはそのコピーを保存できます。\n"
                + "• 自動同期（推奨）　位置情報を確認するたびに Google ドライブと同期します。"
                + "オフラインや通信制限などで同期できない場合は、後で再試行します。\n"
                + "• 端末のみ　データは手元のスマートフォンだけに保存します。下の 2 つの同期設定を両方ともオフにしてください。");

        note("標準の自動同期は初期設定で直近 24 時間が対象です。全期間を選ぶと、次の同期でこの端末に記録した過去の位置情報も Google ドライブに保存します。同期範囲を狭めても保存済みのファイルは削除されません。");
        button("同期する期間を選ぶ", v -> new AlertDialog.Builder(this)
                .setTitle("標準の自動同期の対象")
                .setItems(new String[]{"直近 24 時間", "全期間"}, (dialog, which) -> new Thread(() -> {
                    try {
                        TagApp.py(this).callAttr("set_drive_full_history", which == 1);
                        toast(which == 1 ? "同期対象を全期間にしました" : "同期対象を直近 24 時間にしました");
                        runOnUiThread(this::render);
                    } catch (Exception e) {
                        toast("同期する期間を保存できませんでした");
                    }
                }).start())
                .setNegativeButton("キャンセル", null).show());

        // Default (automatic) mode: one fixed folder in the SAME Google account, no file picking.
        // Signing into the app on another phone with the same account pulls the history back.
        boolean autoDrive = TagApp.prefs(this).getBoolean(TagApp.KEY_DRIVE_AUTO, false);
        info(autoDrive ? "✓ 標準の自動同期はオンです。Google ドライブの「TagTracker」フォルダに保存します。"
                : "標準の自動同期では、Google ドライブの「TagTracker」フォルダを使います。"
                  + "ファイルの指定は不要です。別のスマートフォンでも同じアカウントでログインすると履歴を自動で復元します。");
        button(autoDrive ? "今すぐ標準フォルダと同期" : "標準の自動同期を使う（推奨）", v -> {
            TagApp.prefs(this).edit().putBoolean(TagApp.KEY_DRIVE_AUTO, true).apply();
            new Thread(() -> {
                try {
                    TagApp.py(this).callAttr("set_drive_default", true);
                    int got = TagApp.py(this).callAttr("drive_default_restore").toInt();
                    TagApp.py(this).callAttr("drive_default_upload");
                    toast(got > 0 ? "標準の自動同期をオンにし、ドライブから位置情報を " + got + " 件取得しました"
                            : "標準の自動同期をオンにしました。ドライブのフォルダを使用できます。");
                } catch (Exception e) {
                    toast("自動同期には Google へのログインが必要です。詳細　" + e.getMessage());
                }
                runOnUiThread(this::render);
            }).start();
        });
        if (autoDrive) {
            showDriveSummary();
            button("ドライブの保存内容を確認", v -> verifyDrive());
            button("自動同期をオフにする", v -> {
                TagApp.prefs(this).edit().putBoolean(TagApp.KEY_DRIVE_AUTO, false).apply();
                new Thread(() -> { try { TagApp.py(this).callAttr("set_drive_default", false); } catch (Exception ignored) {} }).start();
                render();
            });
        }

        note("別の保存先を選ぶ（全期間の CSV ファイル）\n"
                + "ファイル選択画面で ☰ から「Google ドライブ」を選び、保存先のフォルダとファイル名を指定してください。"
                + "ファイル名の例は TagTracker-history.csv です。");
        if (DriveBackup.enabled(this)) {
            long last = TagApp.prefs(this).getLong(TagApp.KEY_LAST_BACKUP, 0);
            info("✓ 指定したドライブのファイルに自動同期しています。" + (last > 0
                    ? "  最終同期　" + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                        .format(new Date(last)) : "（未同期）"));
            button("今すぐドライブと同期", v -> new Thread(() -> {
                String err = DriveBackup.backupNow(this);
                toast(err == null ? "ドライブに同期しました" : "同期に失敗しました。詳細　" + err);
                runOnUiThread(this::render);
            }).start());
            button("ドライブのファイルから履歴を復元", v -> pickRestoreFile());
            button("別のファイルを選ぶ", v -> pickDriveFile());
            button("ドライブとの同期をオフにする", v -> {
                TagApp.prefs(this).edit().remove(TagApp.KEY_DRIVE_URI).apply();
                render();
            });
        } else {
            button("Google ドライブのファイルを選ぶ", v -> pickDriveFile());
            button("ドライブのファイルから履歴を復元", v -> pickRestoreFile());
        }

        heading("4. 登録済みのタグ");
        button("Google からタグ一覧を再取得", v -> new Thread(() -> {
            try {
                JSONArray tags = new JSONArray(TagApp.py(this).callAttr("list_tags_json").toString());
                toast(tags.length() + " 個のタグが見つかりました");
            } catch (Exception e) {
                toast("タグ一覧を取得できませんでした。詳細　" + e.getMessage());
            }
        }).start());
        button("今すぐ位置情報を確認", v -> {
            PollWorker.runNow(this);
            toast("Find Hub を確認中…");
        });

        heading("5. 盗難・移動アラート");
        note("自転車を停めたときなどに、ガードモードをオンにしてください。タグが約 150 m 以上移動すると、"
                + "Google マップへのリンク付きの通知が音とともに届きます。"
                + "通常のバックグラウンド確認を利用するため、追加の確認は発生しません。盗難に遭ったときは、現在地と移動履歴を警察に提供し、"
                + "ご自身で相手に接触しないでください。");
        boolean guard = TagApp.prefs(this).getBoolean(TagApp.KEY_GUARD, false);
        info(guard ? "✓ ガードモードはオンです。タグが移動すると通知します。"
                : "ガードモードはオフです。");
        button(guard ? "ガードモードをオフにする" : "ガードモードをオンにする", v -> {
            TagApp.prefs(this).edit().putBoolean(TagApp.KEY_GUARD, !guard).apply();
            render();
        });

        heading("6. アプリロック（この端末のみ）");
        note("他の人がこのスマートフォンで履歴を開けないように、アプリをパスワードで保護できます。"
                + "パスワードとヒントの保存先はこの端末だけです。Google やドライブには送られず、別の端末から復元することもできません。"
                + "ヒントを見てもパスワードを思い出せない場合は、アプリの再インストールが必要です。端末にしかないデータは削除されます。");
        if (TagApp.hasAppLock(this)) {
            info("✓ アプリロックはオンです。");
            button("アプリのパスワードを変更", v -> showAppLockDialog());
            button("アプリロックをオフにする", v -> { TagApp.setAppLock(this, null, null); render(); });
        } else {
            button("アプリのパスワードを設定", v -> showAppLockDialog());
        }

        heading("7. アプリの更新");
        note("1 日に 1 回、起動時またはバックグラウンド処理時に GitHub で日本語版の更新を確認します。"
                + "更新通知をタップすると、変更内容を確認してダウンロードできます。");
        button("今すぐ更新を確認", v -> {
            toast("更新を確認中…");
            UpdateChecker.check(this, true);
        });

        heading("利用上の注意とプライバシー");
        note("このアプリは Google と提携していません。非公式の方法で Find Hub ネットワークに接続しているため、"
                + "Google が予告なくアクセスを遮断する可能性や、Google の利用規約に抵触する可能性があります。"
                + "ご自身の持ち物だけに使用し、他人の居場所を本人の同意なく追跡しないでください。"
                + "移動履歴は端末に保存します。Google ドライブへの同期は任意です。住所表示のため、最新の検出地点の緯度と経度を Nominatim に送信します。このアプリは無保証で提供されます。"
                + "GoogleFindMyTools を利用したオープンソースソフトウェアです（GPL-3.0）。");
        button("免責事項とプライバシーの全文を読む", v -> showLegal());

        status = new TextView(this);
        status.setPadding(0, dp(16), 0, 0);
        root.addView(status);
        button("地図を開く", v -> { startActivity(new Intent(this, MainActivity.class)); finish(); });
        button("ヘルプ", v -> startActivity(new Intent(this, HelpActivity.class)));
    }

    /** A no-network summary line: folder, last sync, how many locations are stored. The view is
     *  added in place now and its text filled in once the (fast, local) status is read off-thread. */
    private void showDriveSummary() {
        final TextView t = new TextView(this);
        t.setText("📁 ドライブの状態を確認中…");
        t.setTextSize(14);
        t.setPadding(0, dp(4), 0, dp(4));
        root.addView(t);
        new Thread(() -> {
            String line;
            try {
                JSONObject s = new JSONObject(TagApp.py(this).callAttr("drive_status_json").toString());
                long last = s.optLong("last_sync", 0);
                String when = last > 0 ? DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                        .format(new Date(last * 1000L)) : "未同期";
                line = "📁 " + s.optString("folder") + "  ·  " + s.optInt("locations")
                        + " 件の位置情報を保存済み  ·  同期対象　" + s.optString("scope")
                        + "  ·  最終同期　" + when;
                String err = s.isNull("error") ? null : s.optString("error", null);
                if (err != null && !err.isEmpty()) line += "\n⚠ 直近のエラー　" + err;
            } catch (Exception e) {
                line = "ドライブの状態を取得できません。詳細　" + e.getMessage();
            }
            final String fLine = line;
            runOnUiThread(() -> t.setText(fLine));
        }).start();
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
                runOnUiThread(() -> new AlertDialog.Builder(this)
                        .setTitle("Google ドライブの保存内容")
                        .setMessage(sb.toString().trim())
                        .setPositiveButton("閉じる", null).show());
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

    private void progress(boolean signedIn, boolean unlocked) {
        LinearLayout r = row();
        r.setPadding(0, dp(2), 0, dp(10));
        addStep(r, "ログイン", signedIn);
        addStep(r, "ロック解除", unlocked);
        addStep(r, "定期確認", true);
        root.addView(r);
    }

    private void addStep(LinearLayout r, String label, boolean done) {
        TextView t = new TextView(this);
        t.setText((done ? "✓ " : "○ ") + label);
        t.setTextSize(12);
        t.setPadding(dp(11), dp(6), dp(11), dp(6));
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(dp(999));
        g.setColor(done ? 0xFF16A34A : 0x1A64748B);
        t.setBackground(g);
        t.setTextColor(done ? 0xFFFFFFFF : 0xFF64748B);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        r.addView(t, lp);
    }

    private void showLegal() {
        String t = "Google との関係\n"
                + "Tag Tracker は独立したオープンソースアプリです。Google による開発、推奨、サポートは受けていません。"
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
                + "地図は外部から読み込み、住所表示のため最新の検出地点の緯度と経度を Nominatim に送信します。更新は GitHub に問い合わせます。Google の認証トークンは"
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
        i.putExtra(Intent.EXTRA_TITLE, "TagTracker-history.csv");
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
                try {
                    File tmp = new File(getCacheDir(), "import-secrets.json");
                    try (InputStream in = getContentResolver().openInputStream(uri);
                         OutputStream out = new FileOutputStream(tmp)) {
                        byte[] buf = new byte[64 * 1024];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    }
                    String stateJson = TagApp.py(this).callAttr("import_secrets", tmp.getAbsolutePath()).toString();
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                    JSONObject st = new JSONObject(stateJson);
                    toast(st.optBoolean("unlocked")
                            ? "ログイン情報を読み込み、暗号鍵のロックを解除しました。「今すぐ位置情報を確認」をタップしてください。"
                            : "ログイン情報を読み込みましたが、暗号鍵が含まれていません。位置情報を復号できない場合があります。");
                    runOnUiThread(this::render);
                } catch (Exception e) {
                    toast("読み込みに失敗しました。詳細　" + e.getMessage());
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

    // ---------- tiny view helpers ----------

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        return r;
    }

    private void heading(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(18);
        t.setPadding(0, dp(22), 0, dp(4));
        root.addView(t);
    }

    private void note(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setPadding(0, 0, 0, dp(8));
        root.addView(t);
    }

    private void info(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(14);
        t.setPadding(0, dp(4), 0, dp(4));
        root.addView(t);
    }

    private void button(String text, View.OnClickListener onClick) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(onClick);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6);
        root.addView(b, lp);
    }

    private Button chip(String text, View.OnClickListener onClick) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(onClick);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = dp(6);
        b.setLayoutParams(lp);
        return b;
    }

    private void toast(String msg) {
        runOnUiThread(() -> Toast.makeText(this, msg, Toast.LENGTH_LONG).show());
    }
}
