# Resonance for Android

<p align="center">
  <img src="app/src/main/assets/resonance-logo.svg" alt="Resonance logo" width="112" />
</p>

<p align="center">
  <strong>An unofficial Android companion for <a href="https://resonance.env.pm">Resonance</a>.</strong><br />
  Automatically scrobble music from your Android players and explore your listening activity.
</p>

<p align="center">
  <a href="https://github.com/Mr-Rex69/resonance-android/actions/workflows/android-ci.yml"><img src="https://github.com/Mr-Rex69/resonance-android/actions/workflows/android-ci.yml/badge.svg?branch=main" alt="Android CI" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-Compose-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin and Jetpack Compose" />
</p>

## Features

- **Automatic scrobbling** — detects playback through Android media sessions and submits eligible listens to your Resonance account.
- **Offline queue** — keeps pending listens locally and retries delivery in the background.
- **Home** — recent listens, recommendations and a compact now-playing display.
- **History** — cache-first listening history that refreshes from the service.
- **Stats** — listening summaries, activity heatmap, listening clock, top artists/albums/tracks and shareable recap cards.
- **Profile** — account details, media-app selection, scrobble settings, privacy controls and pending upload count.
- **Personalisation** — dark/light theme options, multiple accent colours and a floating navigation dock with optional blur.
- **Now Playing sharing** — optional presence sharing with the Resonance service; disabled unless you enable it.
- <p align="center">
  <img src="https://resonance.env.pm/user/ado/playback.svg" alt="now playing" width="112" />
</p>
- **No playback controls** — Resonance observes your music apps; it does not pause, skip or control playback.

## Screenshots

The repository currently contains the app logo but does not yet include captured screenshots of the running app. I have not used mockups in place of real app screenshots.

## Getting started

1. Install the app on Android 8.0 or newer.
2. Sign in with your existing Resonance account.
3. Open Android Settings and grant **Notification Access** to Resonance.
4. Choose which media apps should be detected and adjust the scrobble settings in Profile.
5. Play music in a supported player. Resonance detects the media session and queues eligible listens automatically.

Detection depends on the music app publishing an Android media session with usable track metadata. Some players may expose incomplete information or may not be detected.

## Build from source

**Requirements**
- JDK 17
- Android SDK Platform 35
- Gradle 8.13

Open the project in Android Studio and sync Gradle, or build the debug APK from the repository root:

```bash
gradle assembleDebug
```

The APK is generated at:

```
app/build/outputs/apk/debug/app-debug.apk
```

GitHub Actions runs the Android debug build on pushes and pull requests to `main`. The workflow uploads a temporary debug APK artifact (14-day retention); this repository does not currently publish a signed release APK.

## Privacy and permissions

- **Internet** — communicates with the hosted Resonance service.
- **Notification Access** — reads media-session metadata and playback state from supported player apps.
- Session credentials and queued listens are stored in encrypted app preferences.
- No microphone or audio-recording permission is requested.
- Now Playing sharing is optional. Review the privacy controls in Profile before enabling it.

## Service links

- [Resonance](https://resonance.env.pm)
- [API documentation](https://resonance.env.pm/docs)
- [Upstream Resonance project](https://github.com/itsmeadarsh2008/resonance)

This is an independent companion app and is not an official Resonance release.


### GitHub Releases and in-app updates

The Profile screen checks the latest stable GitHub Release. When a newer version is available, you can download it in-app; Resonance verifies the published SHA-256 checksum and opens Android's package installer. Android requires you to approve installation, and you may need to allow installs from Resonance in system settings.

Release builds must always use the same private signing key. Before creating the first release, add these repository Actions secrets under Settings > Secrets and variables > Actions:

- RELEASE_KEYSTORE_BASE64 — the release keystore encoded as one-line Base64.
- RELEASE_STORE_PASSWORD — keystore password.
- RELEASE_KEY_ALIAS — key alias.
- RELEASE_KEY_PASSWORD — key password.

Create a private keystore once and keep a secure backup. For example:

```bash
keytool -genkeypair -v -keystore resonance-release.jks -alias resonance -keyalg RSA -keysize 4096 -validity 10000
base64 -w 0 resonance-release.jks
```

Copy the Base64 output into RELEASE_KEYSTORE_BASE64; enter the alias and passwords in the other secrets. Never commit the keystore or its passwords. Do not regenerate or lose this key: Android will reject future updates signed with a different key.

After configuring the secrets, create and push a version tag such as v0.2.0. The release workflow builds the signed APK and publishes resonance-release.apk plus its SHA-256 checksum. The first transition from a previously installed CI/debug APK may require uninstalling that build and installing the signed release once; uninstalling clears local app data. Future releases signed with the same key can be installed as updates.
