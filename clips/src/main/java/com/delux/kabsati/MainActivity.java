package com.delux.kabsati;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.app.RemoteAction;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Rational;
import android.view.Gravity;
import android.view.PixelCopy;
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
import java.io.OutputStream;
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
    // the small floating window (picture in picture) with its play / pause button
    private static final String TOGGLE = "com.delux.kabsati.TOGGLE";
    private static final String OFF = "com.delux.kabsati.OFF";
    private static final String RESUME = "com.delux.kabsati.RESUME";
    private static final int NOTE = 7;
    private boolean playing = false;
    private boolean visible = false;   // full, split screen or small window
    private boolean askedNotes = false;
    private String name = "";          // the open video; empty = nothing open, no notification
    private final BroadcastReceiver toggle = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) { sendType(OFF.equals(i.getAction()) ? "off" : "toggle", null); }
    };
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

        IntentFilter f = new IntentFilter(TOGGLE);
        f.addAction(OFF);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(toggle, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(toggle, f);

        if (saved == null) { takeShare(getIntent()); takeResume(getIntent()); }
        web.loadUrl(HOME);
    }

    private void handle(String data) {
        try {
            JSONObject m = new JSONObject(data == null ? "{}" : data);
            switch (m.optString("do")) {
                case "ready":
                    pageReady = true;
                    if (pending != null) { send(pending); pending = null; }
                    if (resumeWaiting) { resumeWaiting = false; sendType("resume", null); }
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
                case "playing":
                    playing = m.optBoolean("on");
                    if (m.optString("name").length() > 0) name = m.optString("name");
                    updatePip();
                    updateNote();
                    if (playing) askForNotes();
                    break;
                case "gone":
                    playing = false;
                    name = "";
                    updatePip();
                    updateNote();
                    break;
                case "pip":
                    if (!enterPip()) sendType("nopip", null);
                    break;
                case "shot":
                    shoot(m.optDouble("x"), m.optDouble("y"), m.optDouble("w"), m.optDouble("h"), m.optString("name"));
                    break;
                case "seeshot":
                    if (lastShot != null) startActivity(new Intent(Intent.ACTION_VIEW)
                            .setDataAndType(lastShot, "image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                    break;
                case "awake": // the screen stays on only while a clip is open
                    if (m.optBoolean("on")) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    break;
                case "open":
                    String id = m.optString("id");
                    if (id.matches("[\\w-]{11}")) openBrave(id);
                    break;
            }
        } catch (Exception ignored) { }
    }

    private void send(JSONObject o) {
        if (web != null) web.evaluateJavascript("window.fromApp&&fromApp(" + o + ")", null);
    }

    private void sendType(String type, Boolean on) {
        try {
            JSONObject o = new JSONObject().put("type", type);
            if (on != null) o.put("on", on.booleanValue());
            send(o);
        } catch (Exception ignored) { }
    }

    private NotificationManager notes() { return (NotificationManager) getSystemService(NOTIFICATION_SERVICE); }

    private void askForNotes() {
        if (askedNotes || Build.VERSION.SDK_INT < 33) return;
        askedNotes = true;
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        updateNote();
    }

    private PendingIntent openApp(String action, int code) {
        return PendingIntent.getActivity(this, code,
                new Intent(this, MainActivity.class).setAction(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private PendingIntent tell(String action, int code) {
        return PendingIntent.getBroadcast(this, code, new Intent(action).setPackage(getPackageName()),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** The notification: name, play or pause, off. It steers the video that is on the screen; when the app is
     *  hidden the video is paused, and "play" brings the app back and goes on there. */
    @SuppressWarnings("deprecation")
    private void updateNote() {
        if (name.isEmpty()) { notes().cancel(NOTE); return; }
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel("player", "تشغيل الفيديو", NotificationManager.IMPORTANCE_LOW);
            ch.setShowBadge(false);
            notes().createNotificationChannel(ch);
            b = new Notification.Builder(this, "player");
        } else b = new Notification.Builder(this);
        Icon icon = Icon.createWithResource(this, playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play);
        PendingIntent go = visible ? tell(TOGGLE, 1) : openApp(RESUME, 2);
        b.setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(name)
                .setContentText(playing ? "فيديوهاتي شغّال" : "موقّف. اكبس تشغيل ليكمّل")
                .setContentIntent(openApp(Intent.ACTION_MAIN, 3))
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setOngoing(playing)
                .addAction(new Notification.Action.Builder(icon, playing ? "⏸ توقيف" : "▶ تشغيل", go).build())
                .addAction(new Notification.Action.Builder(null, "✕ إطفاء", tell(OFF, 4)).build());
        try { notes().notify(NOTE, b.build()); } catch (Exception ignored) { }
    }

    private boolean resumeWaiting = false;

    private void takeResume(Intent i) {
        if (i == null || !RESUME.equals(i.getAction())) return;
        if ((i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return;
        if (pageReady) sendType("resume", null); else resumeWaiting = true;
    }

    private Uri lastShot;

    /** Copies the part of the window where the video is (page pixels) and saves it in the album. */
    private void shoot(double x, double y, double w, double h, final String title) {
        if (Build.VERSION.SDK_INT < 29) { sendType("shot", false); return; }
        int[] at = new int[2];
        web.getLocationInWindow(at);
        Rect r = new Rect(at[0] + (int) Math.round(x), at[1] + (int) Math.round(y),
                at[0] + (int) Math.round(x + w), at[1] + (int) Math.round(y + h));
        if (!r.intersect(0, 0, getWindow().getDecorView().getWidth(), getWindow().getDecorView().getHeight())
                || r.width() < 10 || r.height() < 10) { sendType("shot", false); return; }
        final Bitmap b = Bitmap.createBitmap(r.width(), r.height(), Bitmap.Config.ARGB_8888);
        try {
            PixelCopy.request(getWindow(), r, b, result -> {
                if (result != PixelCopy.SUCCESS) { sendType("shot", false); return; }
                new Thread(() -> {
                    final boolean ok = saveShot(b, title);
                    runOnUiThread(() -> sendType("shot", ok));
                }).start();
            }, new Handler(Looper.getMainLooper()));
        } catch (Exception e) { sendType("shot", false); }
    }

    private boolean saveShot(Bitmap b, String title) {
        String t = title.replaceAll("[^\\p{L}\\p{N} ]", " ").replaceAll(" +", " ").trim();
        if (t.length() > 40) t = t.substring(0, 40).trim();
        String when = new java.text.SimpleDateFormat("yyyy-MM-dd HH-mm-ss", java.util.Locale.US).format(new java.util.Date());
        ContentValues v = new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME, (t.isEmpty() ? "" : t + " ") + when + ".jpg");
        v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        v.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/فيديوهاتي");
        v.put(MediaStore.Images.Media.IS_PENDING, 1);
        Uri u = null;
        try {
            u = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (u == null) return false;
            boolean done;
            try (OutputStream out = getContentResolver().openOutputStream(u)) {
                done = out != null && b.compress(Bitmap.CompressFormat.JPEG, 95, out);
            }
            if (!done) throw new java.io.IOException();
            ContentValues end = new ContentValues();
            end.put(MediaStore.Images.Media.IS_PENDING, 0);
            getContentResolver().update(u, end, null, null);
            lastShot = u;
            return true;
        } catch (Exception e) {
            if (u != null) try { getContentResolver().delete(u, null, null); } catch (Exception ignored) { }
            return false;
        }
    }

    private boolean canPip() {
        return Build.VERSION.SDK_INT >= 26 && getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE);
    }

    private PictureInPictureParams pipParams() {
        String label = playing ? "توقيف" : "تشغيل";
        PendingIntent tap = PendingIntent.getBroadcast(this, 1, new Intent(TOGGLE).setPackage(getPackageName()),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Icon icon = Icon.createWithResource(this, playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play);
        PictureInPictureParams.Builder b = new PictureInPictureParams.Builder()
                .setAspectRatio(new Rational(16, 9))
                .setActions(Collections.singletonList(new RemoteAction(icon, label, label, tap)));
        if (Build.VERSION.SDK_INT >= 31) b.setAutoEnterEnabled(playing); // the home gesture
        return b.build();
    }

    private void updatePip() {
        if (!canPip()) return;
        try { setPictureInPictureParams(pipParams()); } catch (Exception ignored) { }
    }

    private boolean enterPip() {
        if (!canPip()) return false;
        try { return enterPictureInPictureMode(pipParams()); } catch (Exception e) { return false; }
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (playing && Build.VERSION.SDK_INT < 31) enterPip(); // newer phones do it by themselves
    }

    @Override
    public void onPictureInPictureModeChanged(boolean small, Configuration c) {
        super.onPictureInPictureModeChanged(small, c);
        sendType("pip", small);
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
        takeResume(i);
    }

    /** Opens a video in the Brave browser; without Brave, in whatever the phone uses for links. */
    private void openBrave(String id) {
        Uri u = Uri.parse("https://m.youtube.com/watch?v=" + id);
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, u).addCategory(Intent.CATEGORY_BROWSABLE).setPackage("com.brave.browser"));
        } catch (Exception e) {
            openOutside(u);
            try { send(new JSONObject().put("type", "missing")); } catch (Exception ignored) { }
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
    protected void onStop() {
        // the video plays only while it can be seen: in the app, in a split screen or in the small window.
        // Screen off, small window closed or app hidden: pause, as YouTube asks of its player
        if (web != null) { web.evaluateJavascript("window.pauseNow&&pauseNow()", null); web.onPause(); }
        if (finderWeb != null) {
            finderWeb.evaluateJavascript("document.querySelectorAll('video').forEach(function(v){v.pause()})", null);
            finderWeb.onPause();
        }
        visible = false;
        playing = false;
        updatePip();
        updateNote();
        super.onStop();
    }

    @Override
    protected void onStart() {
        super.onStart();
        visible = true;
        if (web != null) web.onResume();
        if (finderWeb != null) finderWeb.onResume();
        updateNote();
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
        notes().cancel(NOTE);
        try { unregisterReceiver(toggle); } catch (Exception ignored) { }
        closeFinder();
        if (web != null) { root.removeView(web); web.destroy(); web = null; }
        super.onDestroy();
    }
}
