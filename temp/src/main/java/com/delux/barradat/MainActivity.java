package com.delux.barradat;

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

/** حرارة برّادات Delux Grill — the screen is assets/index.html.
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
                i.putExtra(RecognizerIntent.EXTRA_PROMPT, "احكي الحرارة: بيتزا فوق ثلاثة…");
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

    /** German temperature list, A4 landscape. */
    private byte[] buildPdf(JSONObject o) throws Exception {
        final int W = 842, H = 595, M = 28;
        PdfDocument doc = new PdfDocument();
        PdfDocument.Page page = doc.startPage(new PdfDocument.PageInfo.Builder(W, H, 1).create());
        Canvas c = page.getCanvas();
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(Color.BLACK);
        Paint line = new Paint();
        line.setColor(Color.BLACK);
        line.setStrokeWidth(0.7f);
        Paint fill = new Paint();

        // title
        t.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        t.setTextSize(17);
        c.drawText("Temperaturkontrolle Kühlung – " + o.getString("company"), M, M + 14, t);
        t.setTextSize(12);
        t.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));
        c.drawText("Monat: " + o.getString("month"), M, M + 34, t);
        c.drawText("Bereich: " + o.getString("area"), M + 220, M + 34, t);
        c.drawText("Angaben in °C", W - M - 90, M + 34, t);

        JSONArray fr = o.getJSONArray("fridges");
        JSONArray rows = o.getJSONArray("rows");
        int n = fr.length();
        float x0 = M, top = M + 46;
        float wDate = 62, wSign = 86;
        float wCol = (W - 2 * M - wDate - wSign) / n;
        float hHead = 30;
        float hRow = Math.min(13.2f, (H - top - hHead - 88) / Math.max(rows.length(), 1));

        // header
        fill.setColor(Color.rgb(225, 225, 225));
        c.drawRect(x0, top, W - M, top + hHead, fill);
        t.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
        t.setTextSize(9.5f);
        t.setTextAlign(Paint.Align.CENTER);
        c.drawText("DATUM", x0 + wDate / 2, top + 19, t);
        for (int i = 0; i < n; i++) {
            JSONObject f = fr.getJSONObject(i);
            float cx = x0 + wDate + wCol * i + wCol / 2;
            c.drawText(f.getString("name"), cx, top + 13, t);
            t.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));
            t.setTextSize(7.5f);
            c.drawText(f.getString("limit"), cx, top + 25, t);
            t.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD));
            t.setTextSize(9.5f);
        }
        c.drawText("Unterschrift", W - M - wSign / 2, top + 19, t);

        // rows
        t.setTypeface(Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL));
        t.setTextSize(Math.min(9f, hRow - 3.5f));
        float y = top + hHead;
        for (int r = 0; r < rows.length(); r++) {
            JSONObject row = rows.getJSONObject(r);
            if (row.optBoolean("weekend")) {
                fill.setColor(Color.rgb(246, 246, 246));
                c.drawRect(x0, y, W - M, y + hRow, fill);
            }
            float by = y + hRow - 3.5f;
            t.setColor(Color.BLACK);
            c.drawText(row.getString("d"), x0 + wDate / 2, by, t);
            JSONArray vals = row.getJSONArray("vals");
            JSONArray bad = row.optJSONArray("bad");
            for (int i = 0; i < n; i++) {
                String s = vals.optString(i, "");
                t.setColor(bad != null && bad.optBoolean(i) ? Color.rgb(200, 0, 0) : Color.BLACK);
                c.drawText(s, x0 + wDate + wCol * i + wCol / 2, by, t);
            }
            t.setColor(Color.BLACK);
            c.drawText(row.optString("sign", ""), W - M - wSign / 2, by, t);
            y += hRow;
            c.drawLine(x0, y, W - M, y, line);
        }
        // grid
        c.drawRect(x0, top, W - M, y, strokePaint());
        c.drawLine(x0, top + hHead, W - M, top + hHead, line);
        float gx = x0 + wDate;
        c.drawLine(gx, top, gx, y, line);
        for (int i = 1; i <= n; i++) { gx = x0 + wDate + wCol * i; c.drawLine(gx, top, gx, y, line); }

        // footer
        t.setTextAlign(Paint.Align.LEFT);
        t.setTextSize(8.5f);
        float fy = y + 13;
        c.drawText(o.optString("legend", ""), M, fy, t);
        JSONArray notes = o.optJSONArray("notes");
        if (notes != null) {
            for (int i = 0; i < notes.length() && i < 4; i++) { fy += 11; c.drawText(notes.getString(i), M, fy, t); }
        }
        t.setTextSize(11);
        float sy = H - M - 4;
        c.drawText("Unterschrift (" + o.getString("sign") + "):", M, sy, t);
        c.drawLine(M + 150, sy + 2, M + 400, sy + 2, line);
        c.drawText("Datum:", M + 450, sy, t);
        c.drawLine(M + 495, sy + 2, M + 640, sy + 2, line);

        doc.finishPage(page);
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        doc.writeTo(bos);
        doc.close();
        return bos.toByteArray();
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
