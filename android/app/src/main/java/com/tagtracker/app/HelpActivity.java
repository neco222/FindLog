package com.tagtracker.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.webkit.WebViewAssetLoader;

/** First-run setup and help, both rendered from the bundled guide. */
public class HelpActivity extends Activity {
    /** Set true when opened as first-run onboarding, so "Got it" goes to setup. */
    static final String EXTRA_ONBOARD = "onboard";

    private boolean onboard;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(getString(R.string.app_name) + " の使い方");
        onboard = getIntent().getBooleanExtra(EXTRA_ONBOARD, false);
        if (onboard && Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::finishAffinity);
        }

        WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();
        WebView web = new WebView(this);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        FrameLayout surface = new FrameLayout(this);
        surface.addView(web);
        ViewCompat.setOnApplyWindowInsetsListener(surface, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        setContentView(surface);
        ViewCompat.requestApplyInsets(surface);
        web.getSettings().setJavaScriptEnabled(true);
        web.addJavascriptInterface(new Bridge(), "TagTrackerApp");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return loader.shouldInterceptRequest(r.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if ("appassets.androidplatform.net".equals(r.getUrl().getHost())) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl()));
                } catch (Exception ignored) {
                }
                return true;
            }
        });
        web.loadUrl("https://appassets.androidplatform.net/assets/web/help.html");
    }

    @Override
    public void onBackPressed() {
        if (onboard) finishAffinity();
        else super.onBackPressed();
    }

    class Bridge {
        @JavascriptInterface
        public boolean isOnboarding() {
            return onboard;
        }

        @JavascriptInterface
        public void doneHelp() {
            runOnUiThread(() -> {
                if (isFinishing()) return;
                if (onboard) {
                    TagApp.prefs(HelpActivity.this).edit().putBoolean(TagApp.KEY_ONBOARDED, true).apply();
                    startActivity(new Intent(HelpActivity.this, SettingsActivity.class));
                }
                finish();
            });
        }
    }
}
