# Video Widget Player (Android)

A starter Android Studio project implementing:
- Multiple home-screen **widgets**, each bound to its own video collection
- Tapping a widget opens a **transparent "popup" Activity** (not the main app) with a vertically-swipeable video feed (ExoPlayer)
- A main app screen to create collections and **upload raw video files**, which are automatically compressed on import

## How to turn this into a running app on your phone

1. **Install Android Studio** (free, from developer.android.com/studio).
2. **Open this folder** in Android Studio (`File → Open`, select `VideoWidgetPlayer/`).
3. Let Gradle sync — it will download the dependencies listed in `app/build.gradle.kts` (Glance, Room, Media3/ExoPlayer, Compose). This needs an internet connection the first time.
4. **Connect your Android phone** via USB with Developer Options + USB Debugging enabled (Settings → About phone → tap "Build number" 7 times → Developer Options → USB debugging), or use an emulator.
5. Click **Run ▶** in Android Studio. This installs the app on your phone.
6. Open the app, tap **+** to create a collection (e.g. "Workout Clips"), tap **Upload videos**, and pick files from your phone.
7. Long-press your home screen → **Widgets** → **Video Widget Player** → drag it onto the home screen. Android will show the configuration screen from `WidgetConfigureActivity` — pick which collection this widget instance plays.
8. Repeat step 7 to add more widgets, each pointing at a different collection.
9. Tap a widget → the popup player opens over your home screen; swipe vertically to move through that collection's videos; tap outside or press back to dismiss.

You do **not** need to publish to the Play Store to use this yourself — "Run" from Android Studio (or building a signed APK/AAB and installing it directly, i.e. "sideloading") is enough for personal use.

## About video compression and app size — the two are separate things

**App size (the .apk itself)** is only the compiled code + your fixed UI assets. Uploaded videos are **not** bundled into the app — they're saved to the app's private storage on your phone *after* install (`filesDir`), so they never make the installable package bigger. What they do affect is **device storage used by the app**, which is what you were really asking about.

**Why compress anyway:**
- Raw phone-camera footage (often 1080p/4K, high bitrate) can easily be 100–300MB per minute of video.
- Re-encoded to 720p at a standard bitrate, the same clip is typically 60–85% smaller with no visible quality loss on a phone screen.
- Smaller files also mean the popup player starts playback instantly instead of buffering.

This project handles it via `util/VideoCompressor.kt`, using Android's own **Media3 Transformer** library: every video is downscaled to a 720p cap and re-encoded at import time, once, in `MainActivity.importVideos()`. If you'd rather keep full original quality for some collections, you can add a toggle later to skip compression per-upload.

## About YouTube / TikTok links

Reliable, ToS-compliant background/native playback from arbitrary TikTok or YouTube links inside a custom popup isn't really available:
- **YouTube**: only playable via their official embeddable player (WebView), which opens as a visible YouTube-branded player, not a silent custom overlay.
- **TikTok**: no public embeddable player for this kind of native swipe-through use case; downloading/rehosting their clips yourself would violate their Terms of Service.

So this project is built around **your own uploaded files**, which is the reliable, fully-working path — exactly what you said you're fine doing.

## Project structure
```
app/src/main/java/com/uservideo/widgetplayer/
  data/        Room database: CollectionEntity, VideoEntity, DAOs
  widget/      The Glance home-screen widget + its configuration screen
  player/      The transparent popup Activity + swipeable ExoPlayer feed
  util/        Video compression (Media3 Transformer)
  MainActivity.kt   Library screen: create collections, upload videos
```

## Known gaps to be aware of (this is a working skeleton, not a polished app)
- No thumbnails generated yet for the widget preview (`thumbnailPath` is unused) — nice next step.
- No delete/reorder UI for videos within a collection yet, only insert.
- No app icon supplied — Android Studio will prompt you to generate one, or it'll fall back to a default.
- Minimal error handling on compression failures — good enough to build on, not production-hardened.
