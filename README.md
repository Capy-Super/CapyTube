<div align="center">

<img src="docs/images/capytube.svg" width="128" alt="CapyTube logo">

# CapyTube

**YouTube without ads, with a capybara's touch.**

CapyTube is the official YouTube app for Android, patched on your phone by Capy Manager: everything YouTube does, without the ads, with dozens of features YouTube does not have.

[![Latest release](https://img.shields.io/github/v/release/Capy-Super/CapyTube?color=E78E48&label=release)](https://github.com/Capy-Super/CapyTube/releases/latest)
[![Licence: GPL-3.0](https://img.shields.io/badge/licence-GPL--3.0-E78E48)](LICENSE)
![Android 11+](https://img.shields.io/badge/Android-11%2B-E78E48)

[**Download**](https://github.com/Capy-Super/CapyTube/releases/latest) · [How it works](#how-it-works) · [Features](#features) · [Signing in](#signing-in) · [Privacy](#privacy) · [Building](#building-from-source)

</div>

---

## Getting started

1. Open the [latest release](https://github.com/Capy-Super/CapyTube/releases/latest) and install `CapyManager-<version>.apk`.
2. Open Capy Manager and tap **Install CapyTube**. That is all: Capy Manager does the rest.
3. Android asks you to confirm the first installs of Capycro-G and CapyTube. From then on Capy Manager keeps both up to date; Android 11 also asks to confirm each update.

Requires Android 11 or later. The app is in your phone's language: CapyTube in every language YouTube has, Capy Manager in English, Vietnamese and many more.

## How it works

CapyTube is not a copy of YouTube and no patched YouTube is ever published. When you tap **Install CapyTube**, Capy Manager:

1. installs **Capycro-G**, which comes inside Capy Manager, so you can sign in with a Google account;
2. downloads the **original YouTube app**, the version the patches are made for, and checks that it is signed by Google;
3. **patches it on your phone** with the CapyTube patches, signed by the CapyTube key, which Capy Manager checks;
4. **installs CapyTube** next to YouTube, as its own app.

When new patches come out, Capy Manager tells you and patches CapyTube again.

| | App | What it does | Source |
|:-:|---|---|---|
| <img src="docs/images/capytube.svg" width="48"> | **CapyTube** | YouTube, patched | [`patches/`](patches) |
| <img src="docs/images/capy-manager.svg" width="48"> | **Capy Manager** | Downloads YouTube, patches it, installs and updates CapyTube and Capycro-G | [`capy-manager/`](capy-manager) |
| <img src="docs/images/capycro-g.svg" width="48"> | **Capycro-G** | Signing in with a Google account, without Google Play services | [`capycro-g/`](capycro-g) |

## Features

All of these are settings in CapyTube, under **Settings → CapyTube**.

- **No ads**: video ads, banners, Premium promotions and sponsored cards are hidden. [SponsorBlock](https://sponsor.ajay.app) skips sponsored segments inside videos.
- **Playback**: background play, picture-in-picture, a default quality and speed, an A–B loop, playback speeds beyond 2×, hold to speed up, swipe for volume and brightness, double tap to seek by your own step.
- **Downloads**: save videos and sound to the phone.
- **Layout**: hide Shorts, the parts of Home and the player you do not use, and the buttons you never press; open Shorts in the regular player; choose the start page.
- **Return YouTube Dislike** and **DeArrow** (titles and thumbnails without clickbait).
- **Subtitles**: captions in your language by default, and other caption options.
- **Casting** to Chromecast and Google TV without Google Play services.
- **CapyTube's look**: the capybara icon in five styles, the CapyTube logo at the top of Home and a CapyTube start animation.

## Signing in

You do not need an account to watch. To sign in, use your Google account in CapyTube as in YouTube: Capycro-G handles it. Capy Manager installs Capycro-G with CapyTube.

> [!WARNING]
> CapyTube is unofficial. Signing in may put your account at risk; try a secondary account first.

## Privacy

CapyTube and Capy Manager have no server of their own and do no tracking.

| Service | When | What is sent |
|---|---|---|
| YouTube and Google | Always | What YouTube itself sends |
| APKMirror | When Capy Manager downloads YouTube | Which YouTube version it needs |
| GitHub | When Capy Manager checks for updates | Nothing about you or what you watch |
| SponsorBlock and DeArrow | When enabled | The first 4 characters of a hash of the video ID |
| Return YouTube Dislike | When enabled | The video ID |

## Building from source

| Folder | Contents | Build |
|---|---|---|
| `patches` | The CapyTube patches | JDK 21: `./gradlew :patches:buildAndroid` |
| `capy-manager` | Capy Manager | JDK 17, 21 and 25, Android NDK: `./gradlew :app:assembleDebug` |
| `capycro-g` | Capycro-G | JDK 17, see its [README](capycro-g/README.md) |

Each folder's own `capytube/` scripts hold what CapyTube changes: see the [patches README](patches/README.md). When a `v*` tag is pushed, GitHub Actions builds all three and publishes them in one release.

The CapyTube client written from scratch, used up to 0.5, is still in `app/`, `manager/` and `common/`; it is no longer released.

## Licence

GPL-3.0, with the additional terms in [patches/NOTICE](patches/NOTICE) and [capy-manager/NOTICE](capy-manager/NOTICE), which every copy must keep. Capycro-G keeps microG's [Apache-2.0](capycro-g/LICENSE) licence. Other components are listed in [NOTICE](NOTICE).

<sub>CapyTube is not affiliated with YouTube or Google.</sub>
