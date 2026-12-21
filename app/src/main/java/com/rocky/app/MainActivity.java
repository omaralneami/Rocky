package com.rocky.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;
import org.json.JSONObject;

public class MainActivity extends Activity {
    private WebView webView;
    private FrameLayout root;
    private View customView;
    private WebChromeClient.CustomViewCallback customViewCallback;
    private boolean playerOpened = false;
    private static final String HOME_URL = "https://rocky-mark-achievement-sensor.trycloudflare.com";

    public class RockyBridge {
        @JavascriptInterface public void openPlayer(String json) {
            runOnUiThread(() -> {
                if (playerOpened || isFinishing()) return;
                try {
                    JSONObject data = new JSONObject(json);
                    String video = data.optString("video", "");
                    if (video.isEmpty()) return;
                    playerOpened = true;
                    Intent intent = new Intent(MainActivity.this, PlayerActivity.class);
                    intent.putExtra(PlayerActivity.EXTRA_URL, video);
                    intent.putExtra(PlayerActivity.EXTRA_QUALITIES, data.optJSONArray("qualities") == null ? "[]" : data.optJSONArray("qualities").toString());
                    intent.putExtra(PlayerActivity.EXTRA_SUBTITLES, data.optJSONArray("subtitles") == null ? "[]" : data.optJSONArray("subtitles").toString());
                    intent.putExtra(PlayerActivity.EXTRA_COOKIE, CookieManager.getInstance().getCookie(webView.getUrl()));
                    intent.putExtra(PlayerActivity.EXTRA_USER_AGENT, webView.getSettings().getUserAgentString());
                    startActivity(intent);
                } catch (Exception e) {
                    playerOpened = false;
                    Toast.makeText(MainActivity.this, "تعذر تجهيز بيانات المشغل", Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        hideSystemUI();
        root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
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
        settings.setUserAgentString(settings.getUserAgentString() + " RockyTV/1.3");
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);
        webView.addJavascriptInterface(new RockyBridge(), "RockyBridge");
        webView.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                injectPlayerButton();
            }
        });
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) { callback.onCustomViewHidden(); return; }
                customView = view; customViewCallback = callback;
                webView.setVisibility(View.GONE);
                root.addView(customView, new FrameLayout.LayoutParams(-1, -1));
                hideSystemUI();
            }
            @Override public void onHideCustomView() { closeCustomView(); }
        });
        root.addView(webView, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        if (savedInstanceState == null) webView.loadUrl(HOME_URL);
        else webView.restoreState(savedInstanceState);
    }

    private void injectPlayerButton() {
        String js = "(function(){if(window.__rockyHook)return;window.__rockyHook=true;" +
          "var n=0,t=setInterval(function(){n++;var v=document.querySelector('#vid');if(!v||!v.currentSrc){if(n>240)clearInterval(t);return;}" +
          "if(!document.getElementById('__rocky_external_btn')){var b=document.createElement('button');b.id='__rocky_external_btn';b.textContent='تشغيل بمشغل Rocky';" +
          "b.style.cssText='position:fixed;z-index:2147483647;bottom:22px;right:18px;padding:13px 18px;background:#1565c0;color:white;border:0;border-radius:12px;font-size:16px;font-weight:bold';" +
          "b.onclick=function(){var x=document.querySelector('#vid');var d={video:x?x.currentSrc:'',qualities:(function(){try{var list=(typeof qualities!=='undefined')?qualities:(window.qualities||[]);return Array.prototype.slice.call(list).map(function(q){return {guid:q.guid,res:q.res,name:q.name};});}catch(e){return [];}})()," +
          "subtitles:[].slice.call(document.querySelectorAll('#vid_track track,video track')).map(function(s){return {language:s.srclang||'',label:s.label||s.srclang||'Subtitle',url:s.src||''};}).filter(function(s){return !!s.url;})};" +
          "if(window.RockyBridge)RockyBridge.openPlayer(JSON.stringify(d));};document.body.appendChild(b);}clearInterval(t);},1000);})();";
        webView.evaluateJavascript(js, null);
    }

    private void closeCustomView() {
        if (customView == null) return;
        root.removeView(customView); customView = null; webView.setVisibility(View.VISIBLE);
        if (customViewCallback != null) { customViewCallback.onCustomViewHidden(); customViewCallback = null; }
        hideSystemUI();
    }
    private void hideSystemUI() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY |
          View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
          View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
          View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }
    @Override public void onWindowFocusChanged(boolean focus) { super.onWindowFocusChanged(focus); if (focus) hideSystemUI(); }
    @Override public void onBackPressed() {
        if (customView != null) closeCustomView();
        else if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }
    @Override protected void onSaveInstanceState(Bundle out) { if (webView != null) webView.saveState(out); super.onSaveInstanceState(out); }
    @Override protected void onResume() { super.onResume(); playerOpened = false; }
    @Override protected void onDestroy() { closeCustomView(); if (webView != null) { webView.destroy(); webView = null; } super.onDestroy(); }
}