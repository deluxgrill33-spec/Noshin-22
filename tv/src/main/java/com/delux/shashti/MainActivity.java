package com.delux.shashti;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import androidx.webkit.WebViewAssetLoader;

/** The whole app is the web page in assets/index.html, shown full screen.
 *  To change the app, change index.html and build the APK again. */
public class MainActivity extends Activity {

    private static final String HOME = "https://appassets.androidplatform.net/assets/index.html";
    private WebView web;
    private WebChromeClient chrome;
    private FrameLayout root;
    private View fullView;
    private WebChromeClient.CustomViewCallback fullCallback;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        web = new WebView(this);
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setAllowFileAccess(false);

        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return loader.shouldInterceptRequest(r.getUrl());
            }
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if ("appassets.androidplatform.net".equals(u.getHost())) return false;
                openOutside(u);
                return true;
            }
        });

        chrome = new WebChromeClient() {
            // full screen video
            @Override
            public void onShowCustomView(View view, CustomViewCallback cb) {
                if (fullView != null) { cb.onCustomViewHidden(); return; }
                fullView = view;
                fullCallback = cb;
                root.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                web.setVisibility(View.GONE);
                hideBars(true);
            }
            @Override
            public void onHideCustomView() {
                if (fullView == null) return;
                root.removeView(fullView);
                fullView = null;
                web.setVisibility(View.VISIBLE);
                hideBars(false);
                if (fullCallback != null) fullCallback.onCustomViewHidden();
                fullCallback = null;
            }
        };
        web.setWebChromeClient(chrome);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        // sound in the background + sleep timer
        web.addJavascriptInterface(new Object() {
            @JavascriptInterface public void on(final String name) { runOnUiThread(() -> {
                PlayService.start(MainActivity.this, name);
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }); }
            @JavascriptInterface public void off() { runOnUiThread(() -> PlayService.stop(MainActivity.this)); }
            @JavascriptInterface public void wide(final boolean on) { runOnUiThread(() -> setWide(on)); }
            @JavascriptInterface public void sleepAt(final double atMs, final String label) { runOnUiThread(() -> setSleep((long) atMs, label)); }
        }, "TvApp");
        PlayService.onStopPressed = () -> runOnUiThread(() -> { cancelSleep(); if (web != null) web.evaluateJavascript("window.tvStop&&tvStop()", null); });
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        web.requestFocus();
        if (saved != null) web.restoreState(saved); else web.loadUrl(HOME);
    }

    // ⛶ full screen: turn the phone sideways and hide the status/navigation bars
    @SuppressWarnings("deprecation")
    private void setWide(boolean on) {
        View d = getWindow().getDecorView();
        if (on) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
            d.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
            d.setSystemUiVisibility(0);
        }
    }

    // 🌙 sleep timer: runs here (not only in the page) so it also works with the screen off
    private final Handler sleepHandler = new Handler(Looper.getMainLooper());
    private final Runnable sleepRun = () -> {
        if (web != null) web.evaluateJavascript("window.tvSleepNow&&tvSleepNow()", null);
        PlayService.stop(this);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); // the screen may turn off by itself now
    };
    private void setSleep(long atMs, String label) {
        sleepHandler.removeCallbacks(sleepRun);
        if (atMs <= 0) { PlayService.setSub("شاشتي TV شغّال"); return; }
        long delay = Math.max(0, atMs - System.currentTimeMillis());
        sleepHandler.postDelayed(sleepRun, delay);
        PlayService.setSub("🌙 بيطفي الساعة " + label);
    }
    private void cancelSleep() { sleepHandler.removeCallbacks(sleepRun); }

    // TV remote: channel +/- and play/pause buttons
    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            String cmd = null;
            switch (e.getKeyCode()) {
                case KeyEvent.KEYCODE_CHANNEL_UP: case KeyEvent.KEYCODE_MEDIA_PREVIOUS: cmd = "up"; break;
                case KeyEvent.KEYCODE_CHANNEL_DOWN: case KeyEvent.KEYCODE_MEDIA_NEXT: cmd = "down"; break;
                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: case KeyEvent.KEYCODE_MEDIA_PLAY: case KeyEvent.KEYCODE_MEDIA_PAUSE: cmd = "power"; break;
            }
            if (cmd != null) { web.evaluateJavascript("window.tvRemote&&tvRemote('" + cmd + "')", null); return true; }
        }
        return super.dispatchKeyEvent(e);
    }

    private void openOutside(Uri u) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
    }

    @SuppressWarnings("deprecation")
    private void hideBars(boolean hide) {
        View d = getWindow().getDecorView();
        d.setSystemUiVisibility(hide
                ? View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                : View.SYSTEM_UI_FLAG_VISIBLE);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (fullView != null) { chrome.onHideCustomView(); return; }
        // first let the page close the settings panel (⚙) if it is open
        web.evaluateJavascript("(window.tvBack&&tvBack())?'1':'0'", r -> {
            if (r != null && r.contains("1")) return;
            if (web.canGoBack()) { web.goBack(); return; }
            moveTaskToBack(true); // keep playing in the background
        });
    }

    @Override
    protected void onDestroy() {
        cancelSleep();
        PlayService.onStopPressed = null;
        PlayService.stop(this);
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
