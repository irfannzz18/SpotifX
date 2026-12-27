# SpotifX — Android APK project

SpotifX is an Android-only music player. It keeps one interface in the APK and uses AndroidX Media3 for native audio playback.

## App workflow

- Song search uses YouTube Data API metadata and opens eligible results in the official embedded YouTube player. The API key searches videos; it does not provide downloadable audio streams.
- The home switch is **Song | Lyrics**. The separate Video switch is not shown.
- The Lyrics view imports user-provided \`.lrc\` (timestamped) or \`.txt\` lyric files. LRC timestamps are highlighted against the current playback position.
- Jamendo search and Jamendo downloading have been removed.
- Users can import audio files from Android's document picker. These local files use native ExoPlayer and the Android MediaSessionService for background playback with the screen off or app minimized.
- ExoPlayer manages Android audio focus and pauses for audio interruptions. It resumes according to system focus behavior.
- YouTube embedded playback is subject to YouTube's player restrictions and is not treated as background audio playback.

## Build

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools 35.0.0, and Gradle 8.9.

\`\`\`bash
gradle --no-daemon clean assembleDebug
\`\`\`

APK output: \`app/build/outputs/apk/debug/app-debug.apk\`.

## GitHub Actions

Every push to \`main\` runs the Android build workflow. It checks the HTML/JavaScript syntax, builds the debug APK, verifies the APK archive, and uploads \`SpotifX-debug-apk\` as a workflow artifact.

## Source layout

- \`app/src/main/assets/index.html\`: the single SpotifX interface, Song/Lyrics switch, YouTube search, and LRC/text lyrics viewer.
- \`app/src/main/java/com/spotifx/app/MainActivity.kt\`: WebView, audio/lyrics document pickers, and native bridge.
- \`app/src/main/java/com/spotifx/app/PlaybackService.kt\`: ExoPlayer, audio focus, background playback, and media session.
- \`app/src/main/AndroidManifest.xml\`: app components and media playback permissions.

A successful CI build confirms compilation and APK packaging. Real-device testing is still required to confirm playback, call interruptions, notification controls, and lyric file selection on the target Android device.
