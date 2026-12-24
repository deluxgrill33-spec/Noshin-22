package com.delux.nafidha;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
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

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** مجلة نافذة — the magazine is assets/index.html. Java adds one thing a page may not do:
 *  read the public news feeds of the sites listed in HOSTS. Nothing is ever uploaded. */
public class MainActivity extends Activity {

    private static final String HOME = "https://appassets.androidplatform.net/assets/index.html";
    private static final Set<String> HOSTS = new HashSet<>(Arrays.asList(
            "www.aljazeera.net", "news.google.com", "aitnews.com", "www.aitnews.com",
            "earthquake.usgs.gov", "ar.wikipedia.org", "upload.wikimedia.org", "thumb.wikimedia.org"));
    private static final int MAX = 4 * 1024 * 1024;
    private final ExecutorService pool = Executors.newFixedThreadPool(5);
    private WebView web;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(12, 47, 63));
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(12, 47, 63));
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        getWindow().setStatusBarColor(Color.rgb(12, 47, 63));
        getWindow().setNavigationBarColor(Color.rgb(12, 47, 63));
        root.setOnApplyWindowInsetsListener((v, in) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets b = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(b.left, b.top, b.right, b.bottom);
                return WindowInsets.CONSUMED;
            }
            return v.onApplyWindowInsets(in);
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
                Uri u = r.getUrl();
                if ("appassets.androidplatform.net".equals(u.getHost())) return false;
                if ("https".equals(u.getScheme())) {
                    try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (ActivityNotFoundException ignored) { }
                }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage m) {
                Log.i("nafidha", m.message());
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(), "App");
        web.loadUrl(HOME);
    }

    class Bridge {
        @JavascriptInterface
        public void get(final int id, final String url) {
            pool.execute(() -> {
                String text = null;
                try { text = new String(read(url), "UTF-8"); } catch (Exception e) { Log.i("nafidha", "feed failed " + Uri.parse(url).getHost() + " " + e); }
                final String js = "self.__net&&__net(" + id + "," + (text == null ? "null" : JSONObject.quote(text)) + ")";
                runOnUiThread(() -> { if (web != null) web.evaluateJavascript(js, null); });
            });
        }

        /** A photo of an article, as a data address the page can draw. */
        @JavascriptInterface
        public void img(final int id, final String url) {
            pool.execute(() -> {
                String data = null;
                try { data = "data:image/jpeg;base64," + Base64.encodeToString(read(url), Base64.NO_WRAP); } catch (Exception e) { Log.i("nafidha", "photo failed " + e); }
                final String js = "self.__net&&__net(" + id + "," + (data == null ? "null" : JSONObject.quote(data)) + ")";
                runOnUiThread(() -> { if (web != null) web.evaluateJavascript(js, null); });
            });
        }
    }

    private static byte[] read(String address) throws Exception {
        boolean again = false;
        for (int hop = 0; hop < 5; hop++) {
            URL u = new URL(address);
            if (!"https".equals(u.getProtocol()) || !HOSTS.contains(u.getHost())) throw new SecurityException("host");
            HttpURLConnection c = (HttpURLConnection) u.openConnection();
            try {
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(9000);
                c.setReadTimeout(12000);
                c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Nafidha/2.0 (personal magazine; github.com/deluxgrill33-spec/Noshin-22)");
                if (!again) c.setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml, */*");
                int code = c.getResponseCode();
                if (code >= 300 && code < 400) { address = new URL(u, c.getHeaderField("Location")).toString(); continue; }
                if (code != 200 && !again) { again = true; Thread.sleep(1500); continue; }
                if (code != 200) throw new Exception("http " + code);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                try (InputStream in = c.getInputStream()) {
                    byte[] b = new byte[16384];
                    int n;
                    while ((n = in.read(b)) > 0) { out.write(b, 0, n); if (out.size() > MAX) throw new Exception("too big"); }
                }
                return out.toByteArray();
            } finally { c.disconnect(); }
        }
        throw new Exception("redirects");
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("self.appBack?appBack():false", r -> { if (!"true".equals(r)) finish(); });
    }

    @Override
    protected void onDestroy() {
        pool.shutdownNow();
        if (web != null) { web.destroy(); web = null; }
        super.onDestroy();
    }
}
