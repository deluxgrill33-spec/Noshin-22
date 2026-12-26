package com.delux.kabsati;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.webkit.WebViewAssetLoader;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The app is the page in assets/index.html. This class adds what a page cannot do alone:
 *  receive "Share" from YouTube, read the clipboard, and look up a video's title. */
public class MainActivity extends Activity {

    private static final String ORIGIN = "https://appassets.androidplatform.net";
    private static final String HOME = ORIGIN + "/assets/index.html";
    private WebView web;
    private WebChromeClient chrome;
    private FrameLayout root;
    private View fullView;
    private WebChromeClient.CustomViewCallback fullCallback;
    // the YouTube search, shown over the page
    private LinearLayout finder;
    private WebView finderWeb;
    private Button addButton;
    private final Set<String> added = new HashSet<>();
    private static final Pattern VIDEO = Pattern.compile("youtube\\.com/(?:watch\\?(?:[^#]*&)?v=|shorts/|live/)([\\w-]{11})(?![\\w-])");
    private boolean pageReady = false;
    private JSONObject pending; // a shared link that arrived before the page was ready

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(18, 20, 23));
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(18, 20, 23));
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        // keep the page clear of the status bar, the navigation bar and the keyboard
        root.setOnApplyWindowInsetsListener((v, in) -> {
            if (fullView != null) { v.setPadding(0, 0, 0, 0); return in; }
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets b = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(b.left, b.top, b.right, b.bottom);
                return WindowInsets.CONSUMED;
            }
            return v.onApplyWindowInsets(in);
        });

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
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
                if (!r.isForMainFrame()) return false; // the YouTube player lives in a frame
                Uri u = r.getUrl();
                if ("appassets.androidplatform.net".equals(u.getHost())) return false;
                openOutside(u);
                return true;
            }
        });

        chrome = new WebChromeClient() {
            @Override
            public void onShowCustomView(View view, CustomViewCallback cb) {
                if (fullView != null) { cb.onCustomViewHidden(); return; }
                fullView = view;
                fullCallback = cb;
                root.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                web.setVisibility(View.GONE);
                if (finder != null) finder.setVisibility(View.GONE);
                hideBars(true);
            }
            @Override
            public void onHideCustomView() {
                if (fullView == null) return;
                root.removeView(fullView);
                fullView = null;
                web.setVisibility(View.VISIBLE);
                if (finder != null) finder.setVisibility(View.VISIBLE);
                hideBars(false);
                if (fullCallback != null) fullCallback.onCustomViewHidden();
                fullCallback = null;
            }
        };
        web.setWebChromeClient(chrome);

        // window.App.postMessage(...) exists only for our own page, not for the YouTube frame
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(web, "App", Collections.singleton(ORIGIN),
                    (view, message, sourceOrigin, isMainFrame, reply) -> {
                        if (isMainFrame) handle(message.getData());
                    });
        }

        if (saved == null) takeShare(getIntent());
        web.loadUrl(HOME);
    }

    private void handle(String data) {
        try {
            JSONObject m = new JSONObject(data == null ? "{}" : data);
            switch (m.optString("do")) {
                case "ready":
                    pageReady = true;
                    if (pending != null) { send(pending); pending = null; }
                    break;
                case "paste":
                    send(new JSONObject().put("type", "pasted").put("text", clipboard()));
                    break;
                case "title":
                    lookUp(m.optString("id"));
                    break;
                case "search":
                    openFinder(m.optString("q"));
                    break;
                case "awake": // the screen stays on only while a clip is open
                    if (m.optBoolean("on")) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    break;
                case "open":
                    String id = m.optString("id");
                    if (id.matches("[\\w-]{11}")) openIn(m.optString("to"), id);
                    break;
            }
        } catch (Exception ignored) { }
    }

    private void send(JSONObject o) {
        if (web != null) web.evaluateJavascript("window.fromApp&&fromApp(" + o + ")", null);
    }

    private String clipboard() {
        ClipboardManager c = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData d = c == null ? null : c.getPrimaryClip();
        if (d == null || d.getItemCount() == 0) return "";
        CharSequence t = d.getItemAt(0).coerceToText(this);
        return t == null ? "" : t.toString();
    }

    /** Asks YouTube's public oEmbed address for the title. 401 = the owner does not allow playing outside YouTube. */
    private void lookUp(final String id) {
        if (!id.matches("[\\w-]{11}")) return;
        new Thread(() -> {
            int code = 0;
            String title = "";
            HttpURLConnection c = null;
            try {
                String v = URLEncoder.encode("https://www.youtube.com/watch?v=" + id, "UTF-8");
                c = (HttpURLConnection) new URL("https://www.youtube.com/oembed?format=json&url=" + v).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                code = c.getResponseCode();
                if (code == 200) {
                    InputStream in = c.getInputStream();
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    title = new JSONObject(out.toString("UTF-8")).optString("title");
                }
            } catch (Exception ignored) {
            } finally { if (c != null) c.disconnect(); }
            final int fc = code;
            final String ft = title;
            runOnUiThread(() -> {
                try { send(new JSONObject().put("type", "title").put("id", id).put("code", fc).put("title", ft)); }
                catch (Exception ignored) { }
            });
        }).start();
    }

    private static String videoOf(String url) {
        Matcher m = VIDEO.matcher(url == null ? "" : url);
        return m.find() ? m.group(1) : null;
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private Button barButton(String text, int back, int ink) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(17);
        b.setTextColor(ink);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(back);
        g.setCornerRadius(dp(24));
        b.setBackground(g);
        b.setPadding(dp(18), 0, dp(18), 0);
        return b;
    }

    /** YouTube's own site with a bar on top: back, and add the video that is open. */
    private void openFinder(String q) {
        closeFinder();
        finder = new LinearLayout(this);
        finder.setOrientation(LinearLayout.VERTICAL);
        finder.setBackgroundColor(Color.rgb(18, 20, 23));
        finder.setClickable(true);

        LinearLayout bar = new LinearLayout(this);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(6), dp(8), dp(6));
        Button back = barButton("رجوع", Color.rgb(35, 39, 46), Color.WHITE);
        back.setOnClickListener(v -> closeFinder());
        addButton = barButton("", Color.rgb(62, 230, 196), Color.rgb(6, 18, 15));
        addButton.setOnClickListener(v -> addFound());
        bar.addView(back, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)));
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, dp(48), 1);
        wide.setMarginStart(dp(8));
        bar.addView(addButton, wide);
        finder.addView(bar);

        finderWeb = new WebView(this);
        WebSettings s = finderWeb.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        finderWeb.setWebChromeClient(chrome);
        finderWeb.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (!r.isForMainFrame()) return false;
                Uri u = r.getUrl();
                String h = u.getHost() == null ? "" : u.getHost();
                if (!"https".equals(u.getScheme())) return true; // links that would jump to the YouTube app
                if (h.equals("youtube.com") || h.endsWith(".youtube.com") || h.equals("youtu.be")
                        || h.equals("consent.google.com") || h.equals("accounts.google.com")) return false;
                openOutside(u);
                return true;
            }
            @Override
            public void doUpdateVisitedHistory(WebView v, String url, boolean reload) { showAdd(); }
            @Override
            public void onPageFinished(WebView v, String url) { showAdd(); }
        });
        finder.addView(finderWeb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        root.addView(finder, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        showAdd();
        finderWeb.loadUrl("https://m.youtube.com/results?search_query=" + Uri.encode(q));
        finderWeb.requestFocus();
    }

    private void showAdd() {
        if (finderWeb == null) return;
        String id = videoOf(finderWeb.getUrl());
        boolean done = id != null && added.contains(id);
        addButton.setEnabled(id != null && !done);
        addButton.setAlpha(id != null && !done ? 1f : .6f);
        addButton.setText(id == null ? "افتح الفيديو أول" : done ? "انضاف ✔" : "＋ إضافة لفيديوهاتي");
    }

    private void addFound() {
        if (finderWeb == null) return;
        String id = videoOf(finderWeb.getUrl());
        if (id == null) return;
        try {
            send(new JSONObject().put("type", "found").put("text", "https://youtu.be/" + id));
            added.add(id);
            Toast.makeText(this, "انضاف لفيديوهاتي", Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) { }
        showAdd();
    }

    private void closeFinder() {
        if (finder == null) return;
        root.removeView(finder);
        finderWeb.stopLoading();
        finderWeb.destroy();
        finderWeb = null;
        finder = null;
        added.clear();
    }

    private void takeShare(Intent i) {
        if (i == null || !Intent.ACTION_SEND.equals(i.getAction())) return;
        if ((i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return; // do not add it again
        String text = i.getStringExtra(Intent.EXTRA_TEXT);
        String subject = i.getStringExtra(Intent.EXTRA_SUBJECT);
        if (text == null) return;
        try {
            JSONObject o = new JSONObject().put("type", "shared").put("text", text).put("subject", subject == null ? "" : subject);
            if (pageReady) send(o); else pending = o;
        } catch (Exception ignored) { }
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        if (Intent.ACTION_SEND.equals(i.getAction())) closeFinder();
        takeShare(i);
    }

    /** Opens a video in the app chosen in the settings; without that app, in whatever the phone uses for links. */
    private void openIn(String to, String id) {
        boolean yt = "yt".equals(to);
        Uri u = Uri.parse((yt ? "https://www.youtube.com" : "https://m.youtube.com") + "/watch?v=" + id);
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, u).addCategory(Intent.CATEGORY_BROWSABLE)
                    .setPackage(yt ? "com.google.android.youtube" : "com.brave.browser"));
        } catch (Exception e) {
            openOutside(u);
            try { send(new JSONObject().put("type", "missing").put("to", to)); } catch (Exception ignored) { }
        }
    }

    private void openOutside(Uri u) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
    }

    @SuppressWarnings("deprecation")
    private void hideBars(boolean hide) {
        getWindow().getDecorView().setSystemUiVisibility(hide
                ? View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                : View.SYSTEM_UI_FLAG_VISIBLE);
        root.requestApplyInsets();
    }

    @Override
    protected void onPause() {
        // YouTube does not allow its player to go on in the background
        if (web != null) { web.evaluateJavascript("window.pauseNow&&pauseNow()", null); web.onPause(); }
        if (finderWeb != null) {
            finderWeb.evaluateJavascript("document.querySelectorAll('video').forEach(function(v){v.pause()})", null);
            finderWeb.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
        if (finderWeb != null) finderWeb.onResume();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (fullView != null) { chrome.onHideCustomView(); return; }
        if (finder != null) { if (finderWeb.canGoBack()) finderWeb.goBack(); else closeFinder(); return; }
        web.evaluateJavascript("(window.goBack&&goBack())?'1':'0'", r -> {
            if (r != null && r.contains("1")) return;
            moveTaskToBack(true);
        });
    }

    @Override
    protected void onDestroy() {
        closeFinder();
        if (web != null) { root.removeView(web); web.destroy(); web = null; }
        super.onDestroy();
    }
}
