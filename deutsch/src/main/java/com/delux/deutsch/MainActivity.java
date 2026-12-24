package com.delux.deutsch;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.util.Log;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.webkit.ConsoleMessage;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import androidx.webkit.WebViewAssetLoader;

import java.util.Locale;

/** دفتر الألماني — the notebook is assets/index.html and works without internet.
 *  Java adds one thing: the phone's own German voice reads a sentence aloud. */
public class MainActivity extends Activity {

    private static final String HOME = "https://appassets.androidplatform.net/assets/index.html";
    private WebView web;
    private TextToSpeech tts;
    private volatile boolean voice;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        final int bar = Color.rgb(38, 50, 72);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(bar);
        web = new WebView(this);
        web.setBackgroundColor(bar);
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        getWindow().setStatusBarColor(bar);
        getWindow().setNavigationBarColor(bar);
        root.setOnApplyWindowInsetsListener((v, in) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets b = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(b.left, b.top, b.right, b.bottom);
                return WindowInsets.CONSUMED;
            }
            return v.onApplyWindowInsets(in);
        });

        tts = new TextToSpeech(getApplicationContext(), status -> {
            if (status != TextToSpeech.SUCCESS || tts == null) return;
            int r = tts.setLanguage(Locale.GERMANY);
            voice = r >= TextToSpeech.LANG_AVAILABLE;
            tts.setSpeechRate(0.85f);
            Log.i("daftar", "voice " + r);
        });

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setTextZoom(100);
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
                return !"appassets.androidplatform.net".equals(r.getUrl().getHost());
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage m) {
                Log.i("daftar", m.message());
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(), "App");
        web.loadUrl(HOME);
    }

    class Bridge {
        /** Reads German text aloud; false when the phone has no German voice. */
        @JavascriptInterface
        public boolean say(String text) {
            if (!voice || text == null || text.length() > 400) return false;
            return tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "s") == TextToSpeech.SUCCESS;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (tts != null) tts.stop();
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("self.appBack?appBack():false", r -> { if (!"true".equals(r)) finish(); });
    }

    @Override
    protected void onDestroy() {
        if (tts != null) { tts.shutdown(); tts = null; }
        if (web != null) { web.destroy(); web = null; }
        super.onDestroy();
    }
}
