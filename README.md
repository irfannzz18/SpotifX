# SpotifX — Android APK project

SpotifX is an Android-only music player. The app keeps the approved SpotifX interface in a single HTML asset inside the APK and uses AndroidX Media3 for native audio playback.

## App workflow

- One SpotifX interface: `app/src/main/assets/index.html`.
- Song search uses Jamendo's music catalogue and plays its audio stream URLs through native ExoPlayer.
- Background audio uses a MediaSessionService so playback can continue with the screen off or while the app is minimized.
- ExoPlayer manages Android audio focus and noisy-audio interruptions. It pauses/resumes according to the system's audio-focus signals.
- Song and Video remain separate pages. The Video page is opened only by choosing the Video tab; video playback remains embedded and is not downloaded.
- Audio downloads are limited to Jamendo tracks where the artist explicitly permits downloads.
- Users can import audio files through Android's document picker for local playback.

## Build

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools 35.0.0, and Gradle 8.9.

```bash
gradle --no-daemon clean assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## GitHub Actions

Every push to `main` runs the Android build workflow. It checks the HTML/JavaScript syntax, builds the debug APK, verifies the APK archive, and uploads `SpotifX-debug-apk` as a workflow artifact.

## Source layout

- `app/src/main/assets/index.html`: the single SpotifX interface.
- `app/src/main/java/com/spotifx/app/MainActivity.kt`: WebView, document picker, and native bridge.
- `app/src/main/java/com/spotifx/app/PlaybackService.kt`: ExoPlayer, audio focus, background playback, and media session.
- `app/src/main/AndroidManifest.xml`: app components and media playback permissions.

A successful CI build confirms compilation and APK packaging. Real-device testing is still required to confirm playback, call interruptions, notification controls, and downloads on the target Android device.
