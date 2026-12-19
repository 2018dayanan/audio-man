# Audi Man - Audio Management

Audi Man is an Android audio recorder and recording manager built with Kotlin and Jetpack Compose. It provides a draggable floating recording button through Android's AccessibilityService overlay, records microphone audio to `.m4a` files, and lets you play recordings in the app.

## Features

- Draggable floating button that can be used over other apps after Accessibility is enabled.
- Start and stop microphone recording from the floating button.
- Persistent foreground notification while recording.
- Save recordings in AAC audio inside MPEG-4 (`.m4a`) files.
- Browse and refresh the recordings list in Audi Man.
- Play and pause recordings, seek within a recording, view elapsed and total time, and adjust playback speed (0.75×, 1×, 1.25×, 1.5×, or 2×).
- Keep recordings in app-specific storage; no storage permission is required.

## Requirements

- Android Studio with the Android SDK installed.
- JDK 17 (as configured for the Gradle build environment).
- An Android device or emulator. Microphone recording requires a working microphone; test the floating service on a physical device where possible.

The project currently uses `minSdk 24`, `compileSdk 36`, and `targetSdk 36`.

## Build and install

Open this project in Android Studio and allow Gradle sync to complete, or build from the project root:

```bash
./gradlew :app:assembleDebug
```

The debug APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Install using Android Studio or `adb install -r app/build/outputs/apk/debug/app-debug.apk`.

## First-time setup

1. Open **Audi Man - Audio Management**.
2. Tap **Grant permissions** and allow microphone access. On Android 13 and newer, allow notifications too, so the recording foreground notification can be shown.
3. Tap **Enable floating button (Accessibility)**. In Android Accessibility settings, find **Audi Man Floating Button** and enable it. Android requires this explicit user action; the app cannot enable the service on your behalf.
4. Return to Audi Man. The floating record button should appear. If it does not, check that the service is enabled in Accessibility settings.

## Record and manage audio

1. Tap the floating red button to start microphone recording. It turns green while recording.
2. A foreground notification remains visible during recording.
3. Tap the floating button again to stop. The recording is saved as a timestamped `.m4a` file.
4. Return to the app and tap **Refresh list** if the new recording is not yet visible.
5. Tap a recording to play or pause it. Use the playback controls to seek and change speed.

Recordings are stored under the app's private external files directory in `recordings/` (typically `/Android/data/com.eonpulsetech.audioman/files/recordings/`). They are not shared automatically and are removed if the app's data is cleared or the app is uninstalled.

## Permissions and privacy

- `RECORD_AUDIO`: captures sound from the device microphone only.
- `POST_NOTIFICATIONS`: requested on Android 13+ to display recording notifications.
- Accessibility service: used to draw and handle the floating button. The service does not request window content; the user must enable it manually.
- Foreground microphone service: keeps an active recording visible to the user through a system notification.

This app does **not** capture internal audio or other apps' audio. Recording conversations may be regulated by local consent and privacy laws; get the necessary consent before recording.

## Troubleshooting

- **No floating button:** ensure **Audi Man Floating Button** is enabled under Android Accessibility settings. Some devices may stop services under aggressive battery management.
- **Recording does not start:** grant microphone permission, ensure another app is not exclusively using the microphone, and inspect Logcat for Android foreground-service restrictions.
- **No recording in the list:** stop the recording first, then tap **Refresh list**.
- **Playback fails:** verify the file is a completed `.m4a` recording and try another recording.

## Current scope

Server upload, cloud backup, deletion, and sharing are not implemented yet. Recordings remain on-device in app-specific storage.