# CapyTube Patches

The patches that turn the official YouTube app into CapyTube: no ads, SponsorBlock, background play, CapyTube's look and the rest of its features. Capy Manager downloads YouTube, applies these patches on the phone and keeps the patched app up to date. Signing in goes through [Capycro-G](../capycro-g).

The patched app is `app.capytube.android.youtube` and installs next to the YouTube app.

## Building

JDK 21 and the Android SDK, from this folder:

```sh
./gradlew :patches:buildAndroid
```

The bundle is `patches/build/libs/patches-<version>.mpp`.

## What is CapyTube's own

Everything CapyTube changes is made by the scripts in [`capytube/`](capytube):

| Script | What it does |
|---|---|
| `rebrand.py` | Names, package names, the sign-in app and the bundle's details; runs the two scripts below |
| `make_icons.py` | App icons in five styles, the notification icon, the settings icon, the header logo, share card icons |
| `make_splash.py` | The startup animation: the capybara lands, then the play mark pops |

They draw from the CapyTube icon in [`app/src/main/res/drawable`](../app/src/main/res/drawable), and the header text is set in Roboto Flex (SIL Open Font License) from Android Studio.

## Following upstream

This folder was added with `git subtree`. From the root of the repository:

```sh
git subtree pull --prefix=patches <upstream URL, at the top of capytube/rebrand.py> main --squash
python patches/capytube/rebrand.py
```

`rebrand.py` changes nothing twice and says which edit no longer applies when the upstream code has moved.

## Licence

GNU General Public License v3.0, with the additional terms of section 7 in [NOTICE](NOTICE), which every copy of this software, source or app, must include. The licence and notices are also copied into every patched app.

CapyTube is not affiliated with YouTube or Google.
