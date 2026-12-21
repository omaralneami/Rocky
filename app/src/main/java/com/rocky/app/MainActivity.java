package com.rocky.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class MainActivity extends Activity {
    private WebView webView;
    private static final String HOME_URL = "https://rocky-mark-achievement-sensor.trycloudflare.com";

    public class VideoBridge {
        @JavascriptInterface
        public void playVideo(String url) {
            runOnUiThread(() -> openVideo(url));
        }
    }

    private void openVideo(String url) {
        if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) return;
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra(PlayerActivity.EXTRA_URL, url);
        intent.putExtra(PlayerActivity.EXTRA_COOKIE, CookieManager.getInstance().getCookie(url));
        intent.putExtra(PlayerActivity.EXTRA_USER_AGENT, webView.getSettings().getUserAgentString());
        startActivity(intent);
    }

    private boolean isVideoUrl(String url) {
        if (url == null) return false;
        String value = url.toLowerCase();
        int query = value.indexOf('?');
        if (query >= 0) value = value.substring(0, query);
        int hash = value.indexOf('#');
        if (hash >= 0) value = value.substring(0, hash);
        return value.endsWith(".mp4") || value.endsWith(".m4v") ||
               value.endsWith(".mkv") || value.endsWith(".webm") ||
               value.endsWith(".mov") || value.endsWith(".m3u8") ||
               value.endsWith(".mpd") || value.endsWith(".ts") ||
               value.endsWith(".m4a") || value.endsWith(".mp3");
    }

    private void injectVideoHooks(WebView view) {
        String js = "(function(){if(window.__rockyHooks)return;window.__rockyHooks=true;" +
            "document.addEventListener('click',function(e){" +
            "var v=e.target&&e.target.closest?e.target.closest('video'):null;" +
            "var a=e.target&&e.target.closest?e.target.closest('a'):null;" +
            "var u='';" +
            "if(v){u=v.currentSrc||v.src||'';}" +
            "else if(a){u=a.href||'';}" +
            "if(u && /\\.(mp4|m4v|mkv|webm|mov|m3u8|mpd|ts)([?#]|$)/i.test(u)){" +
            "e.preventDefault();e.stopPropagation();if(v){try{v.pause();}catch(x){}}" +
            "RockyVideo.playVideo(u);}},true);" +
            "})();";
        view.evaluateJavascript(js, null);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        hideSystemUI();

        webView = new WebView(this);
        webView.setBackgroundColor(Color.BLACK);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadsImagesAutomatically(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setUserAgentString(settings.getUserAgentString() + " RockyTV/1.1");
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);
        webView.addJavascriptInterface(new VideoBridge(), "RockyVideo");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                if (isVideoUrl(url)) {
                    openVideo(url);
                    return true;
                }
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                injectVideoHooks(view);
            }
        });
        webView.setWebChromeClient(new WebChromeClient());
        setContentView(webView);

        if (savedInstanceState == null) {
            webView.loadUrl(HOME_URL);
        } else {
            webView.restoreState(savedInstanceState);
        }
    }

    private void hideSystemUI() {
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        );
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUI();
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (webView != null) webView.saveState(outState);
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.removeJavascriptInterface("RockyVideo");
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
