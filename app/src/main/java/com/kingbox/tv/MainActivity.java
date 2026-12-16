package com.kingbox.tv;

import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shows the KING BOX site full screen and fetches the provider's addresses on its behalf
 * ("/native-relay?u=..."), so plain http providers and providers that refuse hosted servers still work.
 */
public class MainActivity extends Activity {
    private static final String RELAY_PATH = "/native-relay";
    private static final String PLAYER_AGENT = "VLC/3.0.20 LibVLC/3.0.20";
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final Pattern URI_ATTR = Pattern.compile("URI=\"([^\"]+)\"");

    private WebView web;
    private String appHost;
    private View fullscreenView;
    private WebChromeClient.CustomViewCallback fullscreenCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        final String appUrl = getString(R.string.app_url);
        appHost = Uri.parse(appUrl).getHost();

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0B1020"));
        setContentView(web, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        hideSystemBars();

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setUserAgentString(s.getUserAgentString() + " KingBoxApp/1");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                // Stay inside the app's own site.
                return !appHost.equals(request.getUrl().getHost());
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri u = request.getUrl();
                if (!appHost.equals(u.getHost()) || !RELAY_PATH.equals(u.getPath())) return null;
                return relay(u.getQueryParameter("u"), request.getRequestHeaders().get("Range"));
            }

            @Override
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                if (failingUrl == null || !failingUrl.equals(appUrl)) return;
                String page = "<body style='margin:0;background:#0B1020;color:#f4efe6;font-family:sans-serif;"
                        + "display:flex;flex-direction:column;align-items:center;justify-content:center;height:100vh'>"
                        + "<h1>KING BOX</h1><p>No internet connection. Check the network on this device.</p>"
                        + "<button autofocus style='font-size:1.2em;padding:.6em 2em' onclick=\"location.href='"
                        + appUrl + "'\">Try again</button></body>";
                view.loadDataWithBaseURL(null, page, "text/html", "UTF-8", null);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                fullscreenView = view;
                fullscreenCallback = callback;
                ((FrameLayout) getWindow().getDecorView()).addView(view, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }

            @Override
            public void onHideCustomView() {
                if (fullscreenView == null) return;
                ((FrameLayout) getWindow().getDecorView()).removeView(fullscreenView);
                fullscreenView = null;
                fullscreenCallback = null;
            }
        });

        if (savedInstanceState == null) web.loadUrl(appUrl);
        else web.restoreState(savedInstanceState);
        web.requestFocus();
    }

    /** Fetches a provider address from this device and hands the answer to the page. */
    private WebResourceResponse relay(String target, String range) {
        Map<String, String> headers = new HashMap<String, String>();
        headers.put("Cache-Control", "no-store");
        try {
            if (target == null || !(target.startsWith("http://") || target.startsWith("https://")))
                return text(400, "Bad Request", "Bad address", headers);

            URL url = new URL(target);
            HttpURLConnection c = null;
            int status = 0;
            // Follow redirects by hand: providers often hop between http and https, which Android won't do itself.
            for (int hop = 0; hop < 6; hop++) {
                c = (HttpURLConnection) url.openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(15000);
                c.setReadTimeout(30000);
                c.setRequestProperty("User-Agent", PLAYER_AGENT);
                c.setRequestProperty("Accept", "*/*");
                if (range != null) c.setRequestProperty("Range", range);
                status = c.getResponseCode();
                String next = c.getHeaderField("Location");
                if (status < 300 || status >= 400 || next == null) break;
                c.disconnect();
                url = new URL(url, next);
            }
            if (status >= 300 && status < 400) return text(502, "Bad Gateway", "Too many redirects", headers);

            InputStream body = status >= 400 ? c.getErrorStream() : c.getInputStream();
            if (body == null) body = new ByteArrayInputStream(new byte[0]);
            String type = c.getContentType();
            if (type == null) type = "application/octet-stream";
            String mime = type.split(";")[0].trim();
            String path = url.getPath().toLowerCase();

            if (status < 400 && (mime.toLowerCase().contains("mpegurl") || path.endsWith(".m3u8"))) {
                byte[] out = rewritePlaylist(new String(readAll(body, 2 * 1024 * 1024), UTF8), url).getBytes(UTF8);
                return new WebResourceResponse("application/vnd.apple.mpegurl", "UTF-8", 200, "OK", headers,
                        new ByteArrayInputStream(out));
            }

            String contentRange = c.getHeaderField("Content-Range");
            if (contentRange != null) headers.put("Content-Range", contentRange);
            String reason = c.getResponseMessage();
            if (reason == null || reason.isEmpty()) reason = status < 400 ? "OK" : "Error";
            return new WebResourceResponse(mime, null, status, reason, headers, body);
        } catch (Exception e) {
            return text(502, "Bad Gateway", "Couldn't reach the provider: " + e.getClass().getSimpleName(), headers);
        }
    }

    /** Points every address inside a live playlist back at this relay. */
    private static String rewritePlaylist(String playlist, URL base) throws Exception {
        StringBuilder out = new StringBuilder();
        for (String line : playlist.split("\r?\n")) {
            String t = line.trim();
            if (t.isEmpty()) {
                out.append(line);
            } else if (t.startsWith("#")) {
                Matcher m = URI_ATTR.matcher(line);
                StringBuffer sb = new StringBuffer();
                while (m.find())
                    m.appendReplacement(sb, Matcher.quoteReplacement("URI=\"" + relayed(base, m.group(1)) + "\""));
                m.appendTail(sb);
                out.append(sb);
            } else {
                out.append(relayed(base, t));
            }
            out.append('\n');
        }
        return out.toString();
    }

    private static String relayed(URL base, String ref) throws Exception {
        if (ref.startsWith("data:")) return ref;
        return RELAY_PATH + "?u=" + URLEncoder.encode(new URL(base, ref).toString(), "UTF-8");
    }

    private static byte[] readAll(InputStream in, int limit) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0 && out.size() < limit) out.write(buf, 0, n);
        in.close();
        return out.toByteArray();
    }

    private static WebResourceResponse text(int status, String reason, String message, Map<String, String> headers) {
        return new WebResourceResponse("text/plain", "UTF-8", status, reason, headers,
                new ByteArrayInputStream(message.getBytes(UTF8)));
    }

    /** Remote's Back button: closes the open layer (player, settings, search); on the home screen it leaves the app. */
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event);
        if (event.getAction() != KeyEvent.ACTION_UP) return true;
        if (fullscreenCallback != null) {
            fullscreenCallback.onCustomViewHidden();
            return true;
        }
        web.evaluateJavascript("(function(){if(!document.querySelector('[data-nav-scope]'))return false;"
                + "if(document.fullscreenElement)document.exitFullscreen();"
                + "window.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape'}));return true})()",
                new android.webkit.ValueCallback<String>() {
                    @Override
                    public void onReceiveValue(String handled) {
                        if (!"true".equals(handled)) finish();
                    }
                });
        return true;
    }

    private void hideSystemBars() {
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        web.saveState(outState);
    }

    @Override
    protected void onPause() {
        super.onPause();
        web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
    }

    @Override
    protected void onDestroy() {
        web.destroy();
        super.onDestroy();
    }
}
