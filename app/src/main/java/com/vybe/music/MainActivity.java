package com.vybe.music;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.JavascriptInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

public class MainActivity extends Activity {
    public class SpotifyBridge {
        @JavascriptInterface public boolean isInstalled() {
            try { getPackageManager().getPackageInfo("com.spotify.music", 0); return true; }
            catch (Exception e) { return false; }
        }
        @JavascriptInterface public void openSpotify() {
            Intent launch = getPackageManager().getLaunchIntentForPackage("com.spotify.music");
            if (launch != null) startActivity(launch);
            else { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.spotify.music"))); } catch (Exception ignored) {} }
        }
    }
    private WebView webView;
    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(android.graphics.Color.rgb(8,9,13));
        getWindow().setNavigationBarColor(android.graphics.Color.rgb(8,9,13));
        webView = new WebView(this);
        webView.setBackgroundColor(android.graphics.Color.rgb(8,9,13));
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        webView.addJavascriptInterface(new SpotifyBridge(), "VYBESpotify");
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadsImagesAutomatically(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient());
        setContentView(webView);
        try {
            InputStream input = getAssets().open("index.html");
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            input.close();
            String page = output.toString("UTF-8");
            // A secure HTTPS base origin gives YouTube's embedded player a valid Referer.
            webView.loadDataWithBaseURL(
                "https://appassets.androidplatform.net/assets/",
                page,
                "text/html",
                "UTF-8",
                null
            );
        } catch (Exception error) {
            webView.loadUrl("file:///android_asset/index.html");
        }
    }
    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack(); else super.onBackPressed();
    }
}
