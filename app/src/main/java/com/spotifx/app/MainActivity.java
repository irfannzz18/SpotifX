package com.spotifx.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;

public class MainActivity extends Activity {
    private static final String HOME = "https://com.spotifx.app/";
    private WebView web;
    private ValueCallback<Uri[]> picker;
    private View full;
    private WebChromeClient.CustomViewCallback fullDone;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        web.setWebViewClient(new WebViewClient() {
            // only links you tap leave the app, never the YouTube player frame
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (!r.isForMainFrame()) return false;
                startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl()));
                return true;
            }
            // serve the page from a real https address so YouTube gets a referrer (error 153)
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                if ((HOME + "dl").equals(r.getUrl().toString().split("[?]")[0])) return download(r.getUrl().getQueryParameter("u"));
                if (!HOME.equals(r.getUrl().toString())) return null;
                try {
                    Map<String, String> h = new HashMap<String, String>();
                    h.put("Referrer-Policy", "strict-origin-when-cross-origin");
                    return new WebResourceResponse("text/html", "UTF-8", 200, "OK", h, getAssets().open("index.html"));
                } catch (IOException e) {
                    return null;
                }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onShowCustomView(View view, CustomViewCallback done) {
                if (full != null) { done.onCustomViewHidden(); return; }
                full = view;
                fullDone = done;
                view.setBackgroundColor(0xff000000);
                ((ViewGroup) getWindow().getDecorView()).addView(view, new ViewGroup.LayoutParams(-1, -1));
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
            }
            @Override public void onHideCustomView() { exitFull(); }
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (picker != null) picker.onReceiveValue(null);
                picker = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                startActivityForResult(i, 1);
                return true;
            }
        });
        web.loadUrl(HOME);
    }

    // fetches a Jamendo file for the page, avoiding browser cross-site limits
    private WebResourceResponse download(String address) {
        try {
            Uri u = Uri.parse(address);
            if (!"https".equals(u.getScheme()) || !u.getHost().endsWith(".jamendo.com")) return null;
            HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
            if (c.getResponseCode() != 200) return null;
            return new WebResourceResponse("audio/mpeg", null, c.getInputStream());
        } catch (Exception e) {
            return null;
        }
    }

    // YouTube may not play in the background; downloaded and local audio can
    @Override protected void onStop() {
        super.onStop();
        web.evaluateJavascript("window.__appHidden && window.__appHidden()", null);
    }

    private void exitFull() {
        if (full == null) return;
        ((ViewGroup) getWindow().getDecorView()).removeView(full);
        full = null;
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        fullDone.onCustomViewHidden();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req != 1 || picker == null) return;
        Uri[] uris = null;
        if (res == RESULT_OK && data != null) {
            if (data.getClipData() != null) {
                uris = new Uri[data.getClipData().getItemCount()];
                for (int i = 0; i < uris.length; i++) uris[i] = data.getClipData().getItemAt(i).getUri();
            } else if (data.getData() != null) {
                uris = new Uri[]{data.getData()};
            }
        }
        picker.onReceiveValue(uris);
        picker = null;
    }

    @Override public void onBackPressed() {
        if (full != null) { exitFull(); return; }
        web.evaluateJavascript("window.__spotifxHandleBack()", new ValueCallback<String>() {
            @Override public void onReceiveValue(String handled) {
                if (!"true".equals(handled)) moveTaskToBack(true);
            }
        });
    }
}
