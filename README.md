# SpotifX Android

SpotifX is an Android music player built around one shared HTML interface hosted inside an Android WebView and a native AndroidX Media3 playback service.

## Android-only project

- The app interface lives at `app/src/main/assets/index.html`.
- There is no separate web app or GitHub Pages deployment.
- Native audio playback uses AndroidX Media3 ExoPlayer and MediaSessionService.
- The app supports importing audio files selected by the user.
- Offline audio downloads are limited to Jamendo tracks whose artists explicitly allow downloads. It does not download videos or extract audio from video services.

## Build

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools 35.0.0, and Gradle 8.9.

Run:

```bash
gradle --no-daemon clean assembleDebug
```

APK output:

`app/build/outputs/apk/debug/app-debug.apk`

## GitHub Actions

Pushing to `main` runs the Android APK build workflow. A successful run publishes the debug APK as the `SpotifX-debug-apk` workflow artifact.

## Architecture

- `app/src/main/assets/index.html`: the single SpotifX interface.
- `app/src/main/java/com/spotifx/app/MainActivity.kt`: Android WebView and native JavaScript bridge.
- `app/src/main/java/com/spotifx/app/PlaybackService.kt`: background playback, audio focus, and media session.
- `app/src/main/AndroidManifest.xml`: app components and media playback permissions.

A successful GitHub Actions build verifies compilation and packaging. Device testing is still required to verify playback, notification controls, file import, and downloads on the target Android version.
