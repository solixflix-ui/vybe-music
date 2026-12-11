# VYBE Music

Android music app with a WebView UI and native AndroidX Media3 background playback.

## Multi-source music

- **Audius**: catalogue search, track streaming, album artwork, and provider-enabled downloads.
- **Internet Archive**: audio search and playback. Downloads are enabled only when Archive metadata identifies a Creative Commons or public-domain license and an MP3 file is available.
- **Jamendo**: optional catalogue. Add a Jamendo developer client ID to the `JAMENDO_CLIENT_ID` constant in the bundled music-engine script near the bottom of `app/src/main/assets/index.html`. Without a key, the app continues to work with Audius and Internet Archive.
- **Lyrics**: LRCLIB lookup (synced lyrics where available, otherwise plain lyrics).
- **Playlists and favourites**: stored locally on the device using WebView local storage.
- **Background playback**: AndroidX Media3 `MediaSessionService`, with media notification and system playback controls.
- **Downloads**: Android DownloadManager. The UI disables downloads unless the source marks the track as downloadable.

## Build

The project uses Android Gradle Plugin 8.7.3, Gradle 8.9, Java 17, Android SDK 35, and Media3 1.5.1.

Run the GitHub Actions workflow **Build VYBE APK** on this branch, or build locally:

```bash
gradle --no-daemon assembleDebug
```

APK output:

`app/build/outputs/apk/debug/app-debug.apk`

## Important

Free API access does not mean every recording is free to redistribute. Respect each track's provider terms and license. VYBE does not download YouTube videos or bypass provider restrictions. Jamendo is optional and requires a developer client ID. The app's existing YouTube demo catalogue remains separate from the new provider-based audio catalogue.
