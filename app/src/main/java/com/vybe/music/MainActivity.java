package com.vybe.music;

import androidx.appcompat.app.AppCompatActivity;
import android.app.DownloadManager;
import android.os.Environment;
import android.os.Build;
import android.widget.Toast;
import android.widget.FrameLayout;
import android.view.Gravity;
import android.view.ViewGroup;
import androidx.mediarouter.app.MediaRouteButton;
import com.google.android.gms.cast.MediaInfo;
import com.google.android.gms.cast.MediaMetadata;
import com.google.android.gms.common.images.WebImage;
import com.google.android.gms.cast.framework.CastContext;
import com.google.android.gms.cast.framework.CastSession;
import com.google.android.gms.cast.framework.CastButtonFactory;
import org.json.JSONObject;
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

public class MainActivity extends AppCompatActivity {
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
        @JavascriptInterface public void openAuth(String url) {
            if (url == null || !url.startsWith("https://accounts.spotify.com/authorize")) return;
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
            catch (Exception e) { runOnUiThread(() -> Toast.makeText(MainActivity.this, "Could not open Spotify login.", Toast.LENGTH_SHORT).show()); }
        }
    }

    public class CastBridge {
        private CastSession session() {
            try { return CastContext.getSharedInstance(MainActivity.this).getSessionManager().getCurrentCastSession(); }
            catch (Exception e) { return null; }
        }
        @JavascriptInterface public boolean isConnected() {
            CastSession s = session();
            return s != null && s.isConnected() && s.getRemoteMediaClient() != null;
        }
        @JavascriptInterface public void showDialog() {
            runOnUiThread(() -> { if (castButton != null) castButton.performClick(); });
        }
        @JavascriptInterface public void play(String url, String title, String artist, String art, String mime) {
            if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) return;
            runOnUiThread(() -> {
                CastSession s = session();
                if (s == null || !s.isConnected() || s.getRemoteMediaClient() == null) {
                    Toast.makeText(MainActivity.this, "Connect a Cast device first.", Toast.LENGTH_SHORT).show(); return;
                }
                try {
                    MediaMetadata md = new MediaMetadata(MediaMetadata.MEDIA_TYPE_MUSIC_TRACK);
                    md.putString(MediaMetadata.KEY_TITLE, title == null ? "VYBE Music" : title);
                    md.putString(MediaMetadata.KEY_ARTIST, artist == null ? "VYBE" : artist);
                    if (art != null && art.startsWith("https://")) md.addImage(new WebImage(Uri.parse(art)));
                    MediaInfo info = new MediaInfo.Builder(url)
                        .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                        .setContentType(mime == null || mime.isEmpty() ? "audio/mpeg" : mime)
                        .setMetadata(md).build();
                    s.getRemoteMediaClient().load(info, true, 0);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "Could not cast this audio format.", Toast.LENGTH_SHORT).show();
                }
            });
        }
        @JavascriptInterface public void pause() { runOnUiThread(() -> { CastSession s=session(); if(s!=null&&s.getRemoteMediaClient()!=null)s.getRemoteMediaClient().pause(); }); }
        @JavascriptInterface public void resume() { runOnUiThread(() -> { CastSession s=session(); if(s!=null&&s.getRemoteMediaClient()!=null)s.getRemoteMediaClient().play(); }); }
    }
    public class AudioBridge {
        private void send(String action, String url, String title, String artist, String art) {
            Intent i = new Intent(MainActivity.this, MusicPlaybackService.class);
            i.setAction(action);
            if (url != null) i.putExtra(MusicPlaybackService.EXTRA_URL, url);
            if (title != null) i.putExtra(MusicPlaybackService.EXTRA_TITLE, title);
            if (artist != null) i.putExtra(MusicPlaybackService.EXTRA_ARTIST, artist);
            if (art != null) i.putExtra(MusicPlaybackService.EXTRA_ART, art);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && MusicPlaybackService.ACTION_PLAY.equals(action))
                startForegroundService(i);
            else startService(i);
        }
        @JavascriptInterface public void play(String url, String title, String artist, String art) {
            if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) return;
            send(MusicPlaybackService.ACTION_PLAY, url, title, artist, art);
        }
        @JavascriptInterface public void pause() { send(MusicPlaybackService.ACTION_PAUSE, null, null, null, null); }
        @JavascriptInterface public void resume() { send(MusicPlaybackService.ACTION_RESUME, null, null, null, null); }
        @JavascriptInterface public void download(String url, String title) {
            if (url == null || !url.startsWith("https://")) {
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "Download link is not secure.", Toast.LENGTH_SHORT).show());
                return;
            }
            try {
                String safe = (title == null ? "VYBE-track" : title).replaceAll("[^a-zA-Z0-9._ -]", "_");
                DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
                request.setTitle(safe);
                request.setDescription("Downloading permitted music from VYBE");
                request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safe + ".mp3");
                DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                manager.enqueue(request);
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "Download started.", Toast.LENGTH_SHORT).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "Download could not start.", Toast.LENGTH_SHORT).show());
            }
        }
    }
    private WebView webView;
    private MediaRouteButton castButton;
    private boolean authHandled = false;
    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(android.graphics.Color.rgb(8,9,13));
        getWindow().setNavigationBarColor(android.graphics.Color.rgb(8,9,13));
        webView = new WebView(this);
        webView.setBackgroundColor(android.graphics.Color.rgb(8,9,13));
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        webView.addJavascriptInterface(new SpotifyBridge(), "VYBESpotify");
        webView.addJavascriptInterface(new AudioBridge(), "VYBEAudio");
        webView.addJavascriptInterface(new CastBridge(), "VYBECast");
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadsImagesAutomatically(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true);
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                handleSpotifyIntent(getIntent());
            }
        });
        FrameLayout root = new FrameLayout(this);
        root.addView(webView, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        castButton = new MediaRouteButton(this);
        FrameLayout.LayoutParams castParams = new FrameLayout.LayoutParams(
            (int)(48 * getResources().getDisplayMetrics().density),
            (int)(48 * getResources().getDisplayMetrics().density),
            Gravity.TOP | Gravity.END);
        castParams.topMargin = (int)(22 * getResources().getDisplayMetrics().density);
        castParams.rightMargin = (int)(60 * getResources().getDisplayMetrics().density);
        root.addView(castButton, castParams);
        setContentView(root);
        try { CastContext.getSharedInstance(this); CastButtonFactory.setUpMediaRouteButton(this, castButton); }
        catch (Exception ignored) { castButton.setVisibility(android.view.View.GONE); }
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
    private void handleSpotifyIntent(Intent intent) {
        if (authHandled || intent == null || intent.getData() == null) return;
        Uri data = intent.getData();
        if (!"vybemusic".equals(data.getScheme()) || !"spotify-callback".equals(data.getHost())) return;
        authHandled = true;
        String code = data.getQueryParameter("code");
        String state = data.getQueryParameter("state");
        final String js = "window.VYBESpotifyCallback && window.VYBESpotifyCallback(" +
            JSONObject.quote(code == null ? "" : code) + "," +
            JSONObject.quote(state == null ? "" : state) + ")";
        if (webView != null) webView.post(() -> webView.evaluateJavascript(js, null));
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        authHandled = false;
        handleSpotifyIntent(intent);
    }
    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack(); else super.onBackPressed();
    }
}
