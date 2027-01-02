---
title: Android version
description: TCraft Launcher for Android — Kotlin and Jetpack Compose, Android 8.0+, arm64, portable plugin support.
---

# Android version

TCraft Launcher for Android is written in Kotlin with Jetpack Compose, targets Android 8.0+ on arm64, and lives on the `android` branch of the repository.

## Current state

The current version is **1.0.26 beta**. Launching, version installation, instance management, downloads, accounts and settings work; some UI details and features are still being completed.

| Module | Status |
| --- | --- |
| Version installation | Vanilla, Forge, NeoForge, Fabric, Quilt |
| Launch chain | Bundled JRE 8 / 17 / 21, automatic runtime layout detection |
| Instances | Multiple instances, version isolation, memory and JVM arguments, renderer selection |
| Downloads | Vanilla game, mods, modpacks, resource packs, shaders, worlds |
| Accounts | Microsoft login, offline accounts, external login |
| Other | Wallpaper and themes, download tasks, logs, crash analysis |
| Plugins | Declarative portable plugins; JavaFX code plugins are desktop only |

The beta may have issues. Include the version, device model, Android version and logs when reporting.

## Plugins

- Portable declarative plugins: `"standard": "tps-2027.1"` without `main`; import, enable, disable and delete on desktop and Android, with pages and commands rendered natively under declared permissions.
- JavaFX code plugins: `"standard": "tps-2027.1"` with `main`; desktop only, Android marks them Desktop only and cannot enable them.
- Event standard: both clients share the [TCraft Plugin Standard and event list](/en/events) with the same names, envelope and payload fields. Android event emission is not connected yet and will follow in a later update; portable `events` declarations can already follow the same standard.

Fields, limits and actions are in [Portable plugins](/en/portable); interfaces and limits follow the actual client version.

## Branches

| Branch | Purpose |
| --- | --- |
| `main` | Desktop (Windows / macOS / Linux) |
| `android` | Android |
| `android/<topic>` | Android feature branches, PR into `android` |

Android code is not merged into `main`, and desktop code is not merged into `android`.

## Build

Requires JDK 17+ and Android SDK 35. Run in the repository `Android/` directory:

```bash
./gradlew :app:assembleDebug
```

Use `gradlew.bat` on Windows. Output: `app/build/outputs/apk/debug/app-debug.apk`.

- Only `arm64-v8a` is packaged; x86 emulators cannot install it. `app/src/main/assets` contains the JRE and renderer libraries and is large; these are required at runtime.
- The beta uses a debug signature; the release signature is configured separately for a stable release. The local SDK path goes in `local.properties`, which is not committed.

## Request identifiers and per-platform UA

Requests made by plugin `http` actions carry a User-Agent that differs by platform:

- Desktop: `TCraft-Launcher/<version>`
- Android: `TCraft-Launcher-Android/<version>`

`<version>` is the current client version number.

## Versions and releases

- Android uses its own version numbers; beta tags are `vX.Y.Z-android` and marked pre-release. Release assets are the APK and its `.sha256`.
- The first beta is `v1.0.0-android`; desktop `v1.0.0` is unaffected.

## License

The Android client is licensed under GNU GPLv3; see `Android/LICENSE`, and `Android/NOTICE.md` for third-party components. Desktop, documentation and website at the repository root remain MIT.

## Development

- Commit messages use `module: short Chinese sentence`, for example `安卓：补齐实例名称输入`; do not commit build output, logs, screenshots, `local.properties`, signing files or APKs.
- New or changed comments use concise English single-line `//`. downloads: [Releases](https://github.com/Damianjiang/TCraft-Launcher/releases).
