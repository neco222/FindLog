package com.tagtracker.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/** Shows the background-check history and battery model, so users understand the low usage. */
public class BatteryActivity extends Activity {

    private LinearLayout root;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("バッテリーと動作状況");
        ScrollView sc = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = dp(18);
        root.setPadding(p, p, p, p);
        sc.addView(root);
        setContentView(sc);
        new Thread(this::load).start();
    }

    private void load() {
        String json;
        try {
            json = TagApp.py(this).callAttr("battery_log").toString();
        } catch (Exception e) {
            json = "{}";
        }
        final String fj = json;
        runOnUiThread(() -> render(fj));
    }

    private void render(String json) {
        root.removeAllViews();
        title("バッテリー消費を抑える仕組み");
        note("Tag Tracker は次の方法で消費電力を抑えます。\n"
                + "• Google のネットワークから位置情報を取得するため、スマホの GPS や位置情報の権限は使いません。\n"
                + "• " + TagApp.intervalMinutes(this) + " 分ごとに短時間だけ動作し、また休止します。\n"
                + "• 確認が終わるたびにネットワーク接続を閉じます。\n"
                + "• Android の WorkManager が効率のよいタイミングで確認処理をまとめて実行します。");

        int checksToday = 0, avgMs = 0;
        double activeSec = 0;
        JSONArray checks = new JSONArray();
        try {
            JSONObject o = new JSONObject(json);
            checksToday = o.optInt("checks_today");
            avgMs = o.optInt("avg_ms");
            activeSec = o.optDouble("active_seconds_today");
            checks = o.optJSONArray("checks");
            if (checks == null) checks = new JSONArray();
        } catch (Exception ignored) {
        }

        heading("直近 24 時間");
        info("確認回数　" + checksToday);
        info("合計動作時間　約 " + activeSec + " 秒（それ以外は休止）");
        info("1 回あたりの平均　約 " + (avgMs / 1000.0) + " 秒");

        button("このアプリのバッテリー設定を開く", v -> openBatterySettings());

        heading("最近の確認履歴");
        if (checks.length() == 0) {
            note("確認履歴はまだありません。アプリがバックグラウンドで動作すると、ここに履歴が表示されます。");
        }
        for (int i = 0; i < checks.length(); i++) {
            JSONObject c = checks.optJSONObject(i);
            if (c == null) continue;
            long ts = c.optLong("ts") * 1000L;
            String when = DateFormat.format("M月d日 HH:mm", ts).toString();
            String line = when + "  ·  " + (c.optInt("ms") / 1000.0) + "秒"
                    + (c.optInt("added") > 0 ? "  ·  +" + c.optInt("added") + " 件追加" : "")
                    + (c.optBoolean("ok", true) ? "" : "  ·  （失敗）");
            info(line);
        }
    }

    private void openBatterySettings() {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    private void title(String s) { TextView t = new TextView(this); t.setText(s); t.setTextSize(22);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD); t.setPadding(0, dp(4), 0, dp(6)); root.addView(t); }
    private void heading(String s) { TextView t = new TextView(this); t.setText(s); t.setTextSize(16);
        t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD); t.setPadding(0, dp(16), 0, dp(4)); root.addView(t); }
    private void note(String s) { TextView t = new TextView(this); t.setText(s); t.setTextSize(14);
        t.setPadding(0, dp(2), 0, dp(6)); root.addView(t); }
    private void info(String s) { TextView t = new TextView(this); t.setText(s); t.setTextSize(14);
        t.setPadding(0, dp(3), 0, dp(3)); root.addView(t); }
    private void button(String s, android.view.View.OnClickListener onClick) {
        Button b = new Button(this); b.setText(s); b.setAllCaps(false); b.setOnClickListener(onClick);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10); root.addView(b, lp);
    }
}
