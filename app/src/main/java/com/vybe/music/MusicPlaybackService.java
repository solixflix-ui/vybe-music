package com.vybe.music;

import android.content.Intent;
import android.net.Uri;
import androidx.annotation.Nullable;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.session.MediaSession;
import androidx.media3.session.MediaSessionService;

public class MusicPlaybackService extends MediaSessionService {
    public static final String ACTION_PLAY = "com.vybe.music.PLAY";
    public static final String ACTION_PAUSE = "com.vybe.music.PAUSE";
    public static final String ACTION_RESUME = "com.vybe.music.RESUME";
    public static final String EXTRA_URL = "url";
    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_ARTIST = "artist";
    public static final String EXTRA_ART = "art";

    private ExoPlayer player;
    private MediaSession mediaSession;

    @Override public void onCreate() {
        super.onCreate();
        player = new ExoPlayer.Builder(this).build();
        mediaSession = new MediaSession.Builder(this, player).build();
    }

    @Nullable
    @Override public MediaSession onGetSession(MediaSession.ControllerInfo controllerInfo) {
        return mediaSession;
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            if (ACTION_PLAY.equals(action)) {
                String url = intent.getStringExtra(EXTRA_URL);
                if (url != null && (url.startsWith("https://") || url.startsWith("http://"))) {
                    String title = intent.getStringExtra(EXTRA_TITLE);
                    String artist = intent.getStringExtra(EXTRA_ARTIST);
                    String art = intent.getStringExtra(EXTRA_ART);
                    MediaMetadata.Builder metadata = new MediaMetadata.Builder()
                        .setTitle(title == null ? "VYBE Music" : title)
                        .setArtist(artist == null ? "VYBE" : artist);
                    if (art != null && art.startsWith("https://")) metadata.setArtworkUri(Uri.parse(art));
                    MediaItem item = new MediaItem.Builder()
                        .setUri(Uri.parse(url))
                        .setMediaMetadata(metadata.build())
                        .build();
                    player.setMediaItem(item);
                    player.prepare();
                    player.play();
                }
            } else if (ACTION_PAUSE.equals(action)) {
                player.pause();
            } else if (ACTION_RESUME.equals(action)) {
                player.play();
            }
        }
        return super.onStartCommand(intent, flags, startId);
    }

    @Override public void onDestroy() {
        if (mediaSession != null) { mediaSession.release(); mediaSession = null; }
        if (player != null) { player.release(); player = null; }
        super.onDestroy();
    }
}