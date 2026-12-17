package com.delux.saat;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.speech.RecognizerIntent;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.webkit.WebViewAssetLoader;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;

/** ساعات العمال Delux Grill — the screen is assets/index.html.
 *  Java adds: speech input (Arabic), saving PDF/CSV to Downloads. */
public class MainActivity extends Activity {

    private static final String HOME = "https://appassets.androidplatform.net/assets/index.html";
    private static final int REQ_SPEECH = 41;
    private WebView web;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        web = new WebView(this);
        web.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);   // data stays on the phone (localStorage)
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
        web.addJavascriptInterface(new Bridge(), "App");
        if (saved != null) web.restoreState(saved); else web.loadUrl(HOME);
    }

    class Bridge {
        @JavascriptInterface
        public void listen() {
            runOnUiThread(() -> {
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-JO");
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-JO");
                i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);
                i.putExtra(RecognizerIntent.EXTRA_PROMPT, "احكي الساعات: مجد من اتناعش لستة…");
                try {
                    startActivityForResult(i, REQ_SPEECH);
                } catch (ActivityNotFoundException e) {
                    js("window.onSpeechError&&onSpeechError('nomic')");
                }
            });
        }

        @JavascriptInterface
        public void saveText(String name, String mime, String text) {
            byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
            byte[] body = text.getBytes(StandardCharsets.UTF_8);
            byte[] all = new byte[bom.length + body.length];
            System.arraycopy(bom, 0, all, 0, bom.length);
            System.arraycopy(body, 0, all, bom.length, body.length);
            runOnUiThread(() -> save(name, mime, all, false));
        }

        @JavascriptInterface
        public void savePdf(String json) {
            runOnUiThread(() -> {
                try {
                    JSONObject o = new JSONObject(json);
                    byte[] pdf = buildPdf(o);
                    save(o.getString("file"), "application/pdf", pdf, true);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "ما زبط الـ PDF: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    private void js(String code) { runOnUiThread(() -> web.evaluateJavascript(code, null)); }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_SPEECH) return;
        if (res != RESULT_OK || data == null) { js("window.onSpeechError&&onSpeechError('cancel')"); return; }
        ArrayList<String> list = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        JSONArray a = new JSONArray();
        if (list != null) for (String t : list) a.put(t);
        js("window.onSpeech&&onSpeech(" + a.toString() + ")");
    }

    /** Saves into the phone's Downloads folder, then opens (PDF) or shares (CSV) it. */
    private void save(String name, String mime, byte[] bytes, boolean open) {
        try {
            ContentResolver cr = getContentResolver();
            ContentValues v = new ContentValues();
            v.put(MediaStore.Downloads.DISPLAY_NAME, name);
            v.put(MediaStore.Downloads.MIME_TYPE, mime);
            v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Delux Grill");
            Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new Exception("no uri");
            try (OutputStream os = cr.openOutputStream(uri)) { os.write(bytes); }
            Toast.makeText(this, "انحفظ بـ Download/Delux Grill: " + name, Toast.LENGTH_LONG).show();
            Intent i;
            if (open) {
                i = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime);
            } else {
                i = Intent.createChooser(new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri), name);
            }
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try { startActivity(i); } catch (Exception ignored) { }
        } catch (Exception e) {
            Toast.makeText(this, "ما قدرت احفظ الملف: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /** Generic German table sheet (A4). JSON: file, landscape, title, lines[], cols[{name,w,align}], rows[{c:[],bold,shade,red:[]}], foot[], signs[] */
    private byte[] buildPdf(JSONObject o) throws Exception {
        boolean land = o.optBoolean("landscape");
        final int W = land ? 842 : 595, H = land ? 595 : 842, M = 32;
        PdfDocument doc = new PdfDocument();
        PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(W, H, 1).create());
        Canvas c = page.getCanvas();
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint line = new Paint(); line.setStrokeWidth(0.6f); line.setColor(Color.rgb(90, 90, 90));
        Paint fill = new Paint();
        Typeface B = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD), N = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL);

        float y = M + 14;
        t.setTypeface(B); t.setTextSize(15); t.setColor(Color.BLACK);
        c.drawText(o.getString("title"), M, y, t);
        t.setTypeface(N); t.setTextSize(10.5f);
        JSONArray lines = o.optJSONArray("lines");
        if (lines != null) for (int i = 0; i < lines.length(); i++) { y += 15; c.drawText(lines.getString(i), M, y, t); }
        y += 12;

        JSONArray cols = o.getJSONArray("cols"), rows = o.getJSONArray("rows");
        float tw = W - 2 * M, sum = 0;
        for (int i = 0; i < cols.length(); i++) sum += (float) cols.getJSONObject(i).getDouble("w");
        float[] xs = new float[cols.length() + 1];
        xs[0] = M;
        for (int i = 0; i < cols.length(); i++) xs[i + 1] = xs[i] + tw * (float) cols.getJSONObject(i).getDouble("w") / sum;
        JSONArray foot = o.optJSONArray("foot");
        int footN = foot == null ? 0 : foot.length();
        float hHead = 20;
        float avail = H - y - hHead - 30 - footN * 13 - 70;
        float hRow = Math.min(17f, avail / Math.max(rows.length(), 1));

        fill.setColor(Color.rgb(222, 222, 222));
        c.drawRect(M, y, W - M, y + hHead, fill);
        t.setTypeface(B); t.setTextSize(8.8f); t.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < cols.length(); i++) c.drawText(cols.getJSONObject(i).getString("name"), (xs[i] + xs[i + 1]) / 2, y + 13.5f, t);
        float top = y; y += hHead;
        float fs = Math.min(9.5f, hRow - 4f);
        for (int r = 0; r < rows.length(); r++) {
            JSONObject row = rows.getJSONObject(r);
            if (row.optBoolean("shade")) { fill.setColor(Color.rgb(244, 244, 244)); c.drawRect(M, y, W - M, y + hRow, fill); }
            t.setTypeface(row.optBoolean("bold") ? B : N); t.setTextSize(fs);
            JSONArray cells = row.getJSONArray("c"); JSONArray red = row.optJSONArray("red");
            for (int i = 0; i < cols.length(); i++) {
                String s = cells.optString(i, "");
                String al = cols.getJSONObject(i).optString("align", "c");
                t.setColor(red != null && red.optBoolean(i) ? Color.rgb(200, 0, 0) : Color.BLACK);
                if (al.equals("l")) { t.setTextAlign(Paint.Align.LEFT); c.drawText(fit(s, t, xs[i + 1] - xs[i] - 6), xs[i] + 3, y + hRow - 4.5f, t); }
                else { t.setTextAlign(Paint.Align.CENTER); c.drawText(fit(s, t, xs[i + 1] - xs[i] - 4), (xs[i] + xs[i + 1]) / 2, y + hRow - 4.5f, t); }
            }
            y += hRow;
            c.drawLine(M, y, W - M, y, line);
        }
        Paint st = strokePaint();
        c.drawRect(M, top, W - M, y, st);
        for (int i = 1; i < cols.length(); i++) c.drawLine(xs[i], top, xs[i], y, line);

        t.setColor(Color.BLACK); t.setTextAlign(Paint.Align.LEFT); t.setTypeface(N); t.setTextSize(9.5f);
        for (int i = 0; i < footN; i++) { y += 13; c.drawText(foot.getString(i), M, y, t); }

        JSONArray signs = o.optJSONArray("signs");
        if (signs != null && signs.length() > 0) {
            float sy = H - M - 8, gap = (W - 2 * M) / signs.length();
            t.setTextSize(9.5f);
            for (int i = 0; i < signs.length(); i++) {
                float x = M + gap * i;
                c.drawLine(x, sy - 14, x + gap - 24, sy - 14, strokePaint());
                c.drawText(signs.getString(i), x, sy, t);
            }
        }
        doc.finishPage(page);
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        doc.writeTo(bos);
        doc.close();
        return bos.toByteArray();
    }

    private String fit(String s, Paint p, float w) {
        if (p.measureText(s) <= w) return s;
        while (s.length() > 1 && p.measureText(s + "…") > w) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private Paint strokePaint() {
        Paint p = new Paint();
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.2f);
        p.setColor(Color.BLACK);
        return p;
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        web.evaluateJavascript("(window.appBack&&appBack())?'1':'0'", r -> {
            if (r != null && r.contains("1")) return;
            finish();
        });
    }
}
