package com.tagtracker.app;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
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

import java.util.Locale;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** Local check statistics and a chronological list of recent background activity. */
public class BatteryActivity extends Activity {
    private LinearLayout root;
    private int background, surface, ink, muted, accent, tint, border, ok, failed;
    private boolean dark;
    private int generation;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setTitle("バッテリーと動作状況");
        if (getActionBar() != null) getActionBar().hide();
        buildScreen();
    }

    @Override
    public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        if (dark != isDark()) buildScreen();
    }

    private boolean isDark() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
    }

    private void buildScreen() {
        dark = isDark();
        background = dark ? 0xff121418 : 0xfff6f7fb;
        surface = dark ? 0xff202328 : 0xffffffff;
        ink = dark ? 0xffe5e8ee : 0xff202124;
        muted = dark ? 0xffb7bfcb : 0xff5e6470;
        accent = dark ? 0xffb4caff : 0xff375ca8;
        tint = dark ? 0xff293955 : 0xffe2e8fa;
        border = dark ? 0xff373b43 : 0xffe9ebf0;
        ok = dark ? 0xff8cdbba : 0xff19724e;
        failed = dark ? 0xffffb4ac : 0xffb3261e;

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(0x00000000);
        getWindow().setNavigationBarColor(Build.VERSION.SDK_INT >= 26 ? 0x00000000 : 0xff000000);
        LinearLayout screen = group(false);
        screen.setBackgroundColor(background);
        screen.setGravity(Gravity.CENTER_HORIZONTAL);
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(!dark);
        bars.setAppearanceLightNavigationBars(!dark);
        ViewCompat.setOnApplyWindowInsetsListener(screen, (v, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });

        LinearLayout header = group(true);
        header.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int margin = Math.max(0, (r - l - dp(640)) / 2);
            if (v.getPaddingLeft() != margin + dp(8)) v.setPadding(margin + dp(8), dp(8), margin + dp(14), dp(8));
        });
        header.addView(iconButton(Symbol.BACK, "戻る", v -> finish()), dp(48), dp(48));
        TextView name = text(getTitle().toString(), 22, ink, true);
        name.setPadding(dp(8), 0, dp(8), 0);
        ViewCompat.setAccessibilityHeading(name, true);
        header.addView(name, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        header.addView(iconButton(Symbol.REFRESH, "履歴を更新", v -> load()), dp(48), dp(48));
        screen.addView(header, MATCH_PARENT, WRAP_CONTENT);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int side = Math.max(dp(16), (r - l - dp(608)) / 2);
            if (v.getPaddingLeft() != side) v.setPadding(side, 0, side, dp(28));
        });
        root = group(false);
        scroll.addView(root, MATCH_PARENT, WRAP_CONTENT);
        screen.addView(scroll, new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1));
        setContentView(screen);
        ViewCompat.requestApplyInsets(screen);
        root.addView(text("確認履歴を読み込み中…", 15, muted, false));
        load();
    }

    private void load() {
        final int request = ++generation;
        new Thread(() -> {
            JSONObject result;
            try {
                result = new JSONObject(TagApp.py(this).callAttr("battery_log").toString());
            } catch (Exception e) {
                result = null;
            }
            final JSONObject stats = result;
            runOnUiThread(() -> {
                if (request == generation && !isFinishing() && !isDestroyed()) render(stats);
            });
        }, "battery-log").start();
    }

    private void render(JSONObject stats) {
        root.removeAllViews();
        LinearLayout summary = card(tint);
        if (stats != null) {
            summary.addView(text("直近 24 時間の確認回数", 14, accent, true));
            summary.addView(text(stats.optInt("checks_today") + " 回", 34, ink, true));
            summary.addView(text("合計動作時間　約 " + seconds(stats.optDouble("active_seconds_today", 0))
                    + "\n1 回あたりの平均　約 " + seconds(stats.optInt("avg_ms") / 1000.0), 14, ink, false));
        } else {
            summary.addView(text("確認履歴を読み込めませんでした。右上の更新ボタンで再試行してください。", 15, ink, false));
        }
        boolean paused = TagApp.prefs(this).getBoolean(TagApp.KEY_PAUSED, false);
        LinearLayout battery = group(true);
        battery.setBackground(ripple(surface, 22));
        battery.setPadding(dp(16), dp(16), dp(16), dp(16));
        battery.setFocusable(true);
        battery.setOnClickListener(v -> openBatterySettings());
        battery.addView(new SettingsIcon(this, Symbol.BATTERY, accent, 24), dp(28), dp(28));
        LinearLayout labels = group(false);
        labels.setPadding(dp(12), 0, dp(6), 0);
        labels.addView(text("バッテリー設定", 16, ink, true));
        labels.addView(text("Android のアプリ情報を開く", 13, muted, false));
        battery.addView(labels, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
        battery.addView(new SettingsIcon(this, Symbol.NEXT, muted, 20), dp(20), dp(20));
        add(battery, 12);

        TextView note = text((paused ? "バックグラウンドの記録は停止中です。" :
                "確認間隔は " + TagApp.intervalMinutes(this) + " 分です。")
                + "スマートフォンの GPS や位置情報の権限は使いません。Android が確認時刻を調整し、"
                + "Google から位置情報を取得すると接続を閉じて休止します。", 13, muted, false);
        note.setLineSpacing(dp(3), 1.08f);
        note.setPadding(dp(14), 0, dp(14), 0);
        add(note, 12);
        if (stats == null) return;

        TextView heading = text("最近の確認履歴", 14, accent, true);
        heading.setPadding(dp(14), 0, dp(8), 0);
        ViewCompat.setAccessibilityHeading(heading, true);
        add(heading, 22);
        LinearLayout log = card(surface);
        JSONArray checks = stats.optJSONArray("checks");
        if (checks == null || checks.length() == 0) {
            log.addView(text("まだ履歴はありません。位置情報を確認すると、ここに日時と結果が表示されます。", 15, muted, false));
            return;
        }

        log.setPadding(dp(16), dp(2), dp(16), dp(2));
        for (int i = 0; i < checks.length(); i++) {
            JSONObject check = checks.optJSONObject(i);
            if (check == null) continue;
            if (i != 0) {
                View rule = new View(this);
                rule.setBackgroundColor(border);
                log.addView(rule, MATCH_PARENT, 1);
            }
            boolean success = check.optBoolean("ok", true);
            int color = success ? ok : failed;
            int added = check.optInt("added");
            LinearLayout row = group(true);
            row.setPadding(0, dp(14), 0, dp(14));
            row.addView(new SettingsIcon(this, success ? Symbol.CHECK : Symbol.INFO, color, 19), dp(24), dp(24));
            LinearLayout detail = group(false);
            detail.setPadding(dp(12), 0, dp(8), 0);
            detail.addView(text(DateFormat.format("M月d日 HH:mm", check.optLong("ts") * 1000L).toString(),
                    15, ink, true));
            detail.addView(text(seconds(check.optInt("ms") / 1000.0)
                    + (added > 0 ? "　" + added + " 件追加" : ""), 13, muted, false));
            row.addView(detail, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1));
            row.addView(text(success ? "完了" : "失敗", 13, color, true));
            log.addView(row);
        }
        TextView scope = text("集計は直近 60 回まで、履歴は新しい順に 40 回まで表示します。", 13, muted, false);
        scope.setPadding(dp(8), 0, dp(8), 0);
        add(scope, 12);
    }

    private void openBatterySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception unavailable) {
                Toast.makeText(this, "Android の設定を開けませんでした", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private String seconds(double value) {
        if (value > 0 && value < 0.1) return String.format(Locale.JAPAN, "%.0f ミリ秒", value * 1000);
        return String.format(Locale.JAPAN, "%.1f 秒", value);
    }

    private LinearLayout group(boolean horizontal) {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(horizontal ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        if (horizontal) view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    private TextView text(String value, int sp, int color, boolean medium) {
        TextView v = new TextView(this);
        v.setText(value);
        v.setTextSize(sp);
        v.setTextColor(color);
        v.setTypeface(Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        v.setLineSpacing(0, 1.08f);
        return v;
    }

    private void add(View view, int gap) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
        params.topMargin = dp(gap);
        root.addView(view, params);
    }

    private LinearLayout card(int color) {
        LinearLayout card = group(false);
        card.setBackground(round(color, 23));
        card.setPadding(dp(18), dp(16), dp(18), dp(16));
        add(card, 10);
        return card;
    }

    private View iconButton(Symbol symbol, String label, View.OnClickListener listener) {
        SettingsIcon icon = new SettingsIcon(this, symbol, ink, 25);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        icon.setContentDescription(label);
        icon.setFocusable(true);
        icon.setBackground(ripple(0x00000000, 24));
        icon.setOnClickListener(listener);
        return icon;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private RippleDrawable ripple(int color, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(dark ? 0x30c7d6ff : 0x1e375ca8),
                round(color, radius), round(0xffffffff, radius));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
