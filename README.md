# CapyTube

An ad-free, lightweight YouTube client for Android with a liquid glass interface. It is a native app written from scratch in Kotlin and Jetpack Compose, not a patched YouTube APK.

**[Download the latest release](https://github.com/CodeForFee/CapyTube/releases/latest)** (Android 13 or later, arm64), or install **Capy Manager** and let it install and update everything.

The interface is currently available in Vietnamese only.

## The Capy apps

| App | What it does | Releases |
|---|---|---|
| CapyTube | The YouTube client | tags `v*` in this repository |
| Capy Manager | Installs, updates and removes the three apps with its own installer screen. Checks once a day | tags `manager-v*` in this repository |
| [Capycro-G](https://github.com/CodeForFee/Capycro-G) | Our build of microG, for signing in to CapyTube with a Google account | its own repository |

All three are signed with the same key. Capy Manager installs only files signed with it, and CapyTube talks only to a Capycro-G signed with it. The first install of each app shows Android's confirmation once; later updates install without a tap.

## Features

**No ads.** CapyTube never requests ads, and it only displays content types it recognises: videos, Shorts, channels and playlists. Sponsored segments inside videos are skipped using [SponsorBlock](https://sponsor.ajay.app).

**Playback**
- Adaptive quality up to 4K with an optional default, live streams and Shorts
- Background playback, a queue and autoplay
- Picture-in-picture with a listen-only button that hides the window and keeps the sound, even with the screen off
- Playback speed, A–B loop, sleep timer, silence skipping and volume levelling
- Chapters, the most replayed parts on the seek bar, frame previews while seeking and screenshots
- Casting to Chromecast and Google TV, without Google Play services

**Gestures**
- Swipe up or down on the right for volume, on the left for brightness
- Drag sideways to seek, double-tap either side to skip 10 seconds
- Hold for 2x speed, pinch to fill the screen, and lock the controls in full screen

**Subtitles.** Show the original and a translation together, and search the transcript to jump to a line.

**Library**
- Offline downloads (video or audio only) that can also be saved to the phone's gallery
- Local playlists, Watch later, likes and watch history
- Incognito mode, backup and restore, and channel import from NewPipe

**A feed you control.** Block channels and keywords, hide Shorts or watched videos, and get a reminder after a set viewing time each day. Speed, quality and subtitles are remembered per channel.

**Extras.** Dislike counts from [Return YouTube Dislike](https://returnyoutubedislike.com) and less sensational titles from [DeArrow](https://dearrow.ajay.app).

## Signing in

You do not need an account to watch. If you want one, you can sign in through [Capycro-G](https://github.com/CodeForFee/Capycro-G) (install it from Capy Manager) or Google's own sign-in page. CapyTube only contacts Capycro-G while the app is on screen, so **Capycro-G does not need permission to run in the background**.

Once signed in, recommendations, subscriptions, playlists, Watch later, likes and history come from your account. Settings has a check that shows which of these work.

Signing in is experimental. CapyTube is an unofficial client and using it may put your account at risk, so try it with a secondary account first.

## Limitations

- Private and age-restricted videos, and videos made for kids, cannot be played yet.
- Paid content is not available: members-only videos, films and 1080p Premium.
- YouTube changes often. CapyTube has two independent playback sources, but it may still break until an update is released.

## Privacy

CapyTube has no server of its own and does no tracking. It connects to:

| Service | When | What is sent |
|---|---|---|
| YouTube | Always | Whatever is needed to browse and play |
| SponsorBlock and DeArrow | When enabled | The first 4 characters of a hash of the video ID |
| Return YouTube Dislike | When enabled | The video ID |
| Google Translate | When translated subtitles are on | The subtitle text |
| GitHub | When Capy Manager checks for updates | Nothing about you or what you watch |
| Your TV | While casting | The title and cover of the video; the video itself passes through your phone |

## Building from source

You need JDK 21 and Android SDK 37.

Modules: `app` (CapyTube), `manager` (Capy Manager) and `common` (the theme and glass they share).

```sh
./gradlew assembleDebug
./gradlew testDebugUnitTest

# Test against the real YouTube
CAPY_LIVE=1 ./gradlew testDebugUnitTest --tests '*LiveYouTubeTest*'
```

GitHub Actions publishes CapyTube when a `v*` tag is pushed and Capy Manager when a `manager-v*` tag is pushed.

## Licence

CapyTube is released under the [GPL-3.0](LICENSE). Third-party components are listed in [NOTICE](NOTICE).

CapyTube is not affiliated with YouTube or Google.
