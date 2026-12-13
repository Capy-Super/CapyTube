# Capycro-G

Capycro-G is the Capy team's build of [microG](https://github.com/microg/GmsCore), made from the source of [MicroG RE](https://github.com/MorpheApp/MicroG-RE). It lets CapyTube sign in to a Google account. It lives in the CapyTube repository and ships in every CapyTube release; install and update it with **Capy Manager**.

Capycro-G is the build of microG that CapyTube trusts: CapyTube and Capy Manager accept it only when it is signed with the same key as they are.

## What differs from MicroG RE

| | MicroG RE | Capycro-G |
|---|---|---|
| Package | `app.revanced.android.gms` | `app.capytube.android.gms` |
| Account type | `app.revanced` | `app.capytube` |
| Name, icon, accent colour | MicroG RE | Capycro-G, shield icon, CapyTube's tangerine |
| Version | `7.6.1` | `7.6.1.1`: the upstream version, then our build number |
| Releases | six variants | one APK for arm64, `Capycro-G-<version>.apk` in each CapyTube release |

Everything else is MicroG RE's code. The full list of changed files is in [NOTICE](NOTICE) and in the git history.

## Following upstream

This folder was added with `git subtree`, so upstream changes come in from the root of the CapyTube repository:

```sh
git subtree pull --prefix=capycro-g https://github.com/MorpheApp/MicroG-RE.git main --squash
# then set ourGmsVersionCode and ourGmsVersionName in capycro-g/build.gradle to the new
# upstream values and reset capyBuild to 1; for a change of our own, raise capyBuild
```

## Building

A Gradle build of its own, separate from CapyTube's. JDK 17 and the Android SDK, from this folder:

```sh
GRADLE_MICROG_VERSION_WITHOUT_GIT=1 ./gradlew :play-services-core:assembleDefaultRelease -Pabi=arm64-v8a
```

GitHub Actions builds it with CapyTube and Capy Manager when a `v*` tag is pushed, signed with the same key.

## Licence

Apache License 2.0, as microG and MicroG RE. See [LICENSE](LICENSE) and [LICENSES](LICENSES). The original README is kept in [README.upstream.md](README.upstream.md).

Capycro-G is not affiliated with Google, microG or Morphe.
