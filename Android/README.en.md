**English** · [简体中文](README.md) · [繁體中文](README.zh-TW.md)

# TCraft Launcher for Android

## Overview

The Android client of TCraft Launcher, written in Kotlin and Jetpack Compose, targeting Android 8.0 and above on arm64 devices. Version installation, instance management, resource downloads, accounts and settings are usable; a few pages and device-specific compatibility will be covered in later prereleases.

## Build

Requires Gradle 8.9, JDK 17 or later, and Android SDK 35:

```bash
./gradlew :app:assembleDebug
```

On Windows use `gradlew.bat`. The APK lands at `app/build/outputs/apk/debug/app-debug.apk`.

- Only `arm64-v8a` is packaged; x86 emulators cannot install it.
- `assets` holds the rendering runtime; the JRE is not bundled and downloads on first launch into the app's private directory.
- `local.properties` is not committed; both debug and release currently use the debug signing key.

## Layout

```
app/src/main/java/top/tcraft/launcher/    Kotlin source
app/src/main/res/                         Icons, layouts and strings
app/src/main/assets/                      LWJGL, Caciocavallo and game runtime
app/src/main/jniLibs/                     Prebuilt native libraries
```

## Plugin Support

Supports API level 2 portable plugins; plugin packages follow the same specification as the desktop edition.

## License

The Android client is released as a whole under [GNU GPLv3](LICENSE); `LICENSE` and `NOTICE.md` must be kept. Third-party components and sources are listed in [NOTICE.md](NOTICE.md).

Minecraft is a trademark of Mojang / Microsoft; this project is not affiliated with them.
