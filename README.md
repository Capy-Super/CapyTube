<div align="center">

<img src="docs/images/capytube.svg" width="128" alt="CapyTube logo">

# CapyTube

**An ad-free YouTube client for Android, with a liquid glass interface.**

A native app written from scratch in Kotlin and Jetpack Compose, not a patched YouTube APK.

[![Latest release](https://img.shields.io/github/v/release/CodeForFee/CapyTube?color=E78E48&label=release)](https://github.com/CodeForFee/CapyTube/releases/latest)
[![Licence: GPL-3.0](https://img.shields.io/badge/licence-GPL--3.0-E78E48)](LICENSE)
![Android 11+](https://img.shields.io/badge/Android-11%2B-E78E48)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-E78E48)

[**Download**](https://github.com/CodeForFee/CapyTube/releases/latest) · [Features](#features) · [The Capy apps](#the-capy-apps) · [Signing in](#signing-in) · [Privacy](#privacy) · [Building](#building-from-source)

</div>

---

## Getting started

1. Open the [latest release](https://github.com/CodeForFee/CapyTube/releases/latest) and download `CapyManager-<version>.apk`.
2. Open Capy Manager and tap **Install** on CapyTube, and on Capycro-G if you want to sign in.
3. From then on, Capy Manager keeps all three apps up to date.

Requires Android 11 or later on an arm64 phone. On Android 11 the glass surfaces are drawn solid, since it has no blur. The app is in English and Vietnamese and follows the phone's language, or the one you choose in Settings.

## The Capy apps

| | App | What it does | Source |
|:-:|---|---|---|
| <img src="docs/images/capytube.svg" width="48"> | **CapyTube** | The YouTube client | [`app/`](app) |
| <img src="docs/images/capy-manager.svg" width="48"> | **Capy Manager** | Installs, updates and removes the three apps with its own installer, and checks for new versions once a day | [`manager/`](manager) |
| <img src="docs/images/capycro-g.svg" width="48"> | **Capycro-G** | The Capy team's microG, for signing in to CapyTube with a Google account | [`capycro-g/`](capycro-g) |

Every release contains all three apps, named after the app and its version, for example `CapyTube-0.5.0.apk`. The three are signed with the same key:

- Capy Manager installs only files signed with that key.
- CapyTube only works with a Capycro-G signed with that key.
- The first install of each app shows Android's confirmation once. Later updates install without a tap.

## Features

### No ads

CapyTube never requests ads. It only shows the kinds of content it recognises: videos, Shorts, channels and playlists. Sponsored segments inside videos are skipped with [SponsorBlock](https://sponsor.ajay.app).

### Home and library

- Home loads fresh every time the app opens, with placeholders while it loads. Tap the logo or the Home tab to reload it.
- Your account's playlists appear on Home and in the Library without searching.
- Mixes, Watch later, likes, history and subscriptions come from your account when you are signed in, or are kept on the phone when you are not.
- Offline downloads, as video or sound only, that can also be saved to the phone's gallery.
- Local playlists, incognito mode, backup and restore, and channel import from NewPipe.

### Playback

- Adaptive quality up to 4K with a default of your choice, a default speed, live streams and Shorts.
- Background playback, a queue and autoplay.
- Picture-in-picture, with a listen-only button that hides the window but keeps the sound, even with the screen off.
- A–B loop, sleep timer, silence skipping and volume levelling.
- Chapters, the most replayed parts drawn on the seek bar, frame previews while seeking, and screenshots.
- Casting to Chromecast and Google TV, without Google Play services.
- A playing card outside the app with the video's picture behind frosted glass.

### Gestures

- Swipe up or down on the right for volume, on the left for brightness.
- Drag sideways to seek. Double-tap either side to skip 5, 10, 15 or 30 seconds.
- Hold for 2× speed, pinch to fill the screen, and lock the controls in full screen.

### Subtitles

- Always show captions in your language, styled the way Android's caption settings say.
- Show the original and a translation together.
- Search the transcript and jump to a line.

### A feed you control

- Block channels and keywords, and hide Shorts, watched videos, comments or related videos.
- Get a reminder after a set viewing time each day.
- Speed, quality and subtitles are remembered per channel.
- Dislike counts from [Return YouTube Dislike](https://returnyoutubedislike.com) and less sensational titles from [DeArrow](https://dearrow.ajay.app).

### Settings

Settings come in two parts. **YouTube settings** come first, in YouTube's order: account, general, video quality, subtitles, notifications, downloads, history and privacy. **CapyTube settings** follow, with everything CapyTube adds: playback extras, content filters, appearance (liquid glass, pure black) and backup.

## Signing in

You do not need an account to watch. If you want one, sign in with [Capycro-G](capycro-g), installed from Capy Manager, or on Google's own sign-in page. CapyTube only contacts Capycro-G while CapyTube is on screen, so **Capycro-G does not need permission to run in the background**.

Once you are signed in, recommendations, subscriptions, playlists, Watch later, likes and history come from your account. Settings has a check that shows which of these work.

> [!WARNING]
> Signing in is experimental. CapyTube is an unofficial client and using it may put your account at risk. Try it with a secondary account first.

## Limitations

- Private and age-restricted videos, and videos made for kids, cannot be played yet.
- Paid content is not available: members-only videos, films and 1080p Premium.
- YouTube changes often. CapyTube has two independent playback sources, but it may still stop working until an update is released.

## Privacy

CapyTube has no server of its own and does no tracking. It connects to:

| Service | When | What is sent |
|---|---|---|
| YouTube | Always | What is needed to browse and play |
| SponsorBlock and DeArrow | When enabled | The first 4 characters of a hash of the video ID |
| Return YouTube Dislike | When enabled | The video ID |
| Google Translate | When translated subtitles are on | The subtitle text |
| GitHub | When Capy Manager checks for updates | Nothing about you or what you watch |
| Your TV | While casting | The title and cover of the video; the video itself passes through your phone |

## Building from source

You need JDK 21 and Android SDK 37. Capycro-G is a separate Gradle build that needs JDK 17; its [README](capycro-g/README.md) explains how.

| Module | Contents |
|---|---|
| `app` | CapyTube |
| `manager` | Capy Manager |
| `common` | The theme, glass and controls the two share |
| `capycro-g` | Capycro-G (separate build) |

```sh
./gradlew assembleDebug
./gradlew testDebugUnitTest

# Test against the real YouTube
CAPY_LIVE=1 ./gradlew testDebugUnitTest --tests '*LiveYouTubeTest*'
```

When a `v*` tag is pushed, GitHub Actions builds all three apps and publishes them in one release.

## Licence

CapyTube and Capy Manager are released under the [GPL-3.0](LICENSE). Capycro-G keeps microG's [Apache-2.0](capycro-g/LICENSE) licence. Third-party components are listed in [NOTICE](NOTICE) and [capycro-g/NOTICE](capycro-g/NOTICE).

<sub>CapyTube is not affiliated with YouTube or Google.</sub>
