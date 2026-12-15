**English** · [简体中文](README.md) · [繁體中文](README.zh-TW.md)

<p align="center">
  <img src="website/assets/icon.png" width="96" height="96" alt="TCraft Launcher">
</p>

<h1 align="center">TCraft Launcher</h1>

<p align="center">A Minecraft Java Edition launcher for Windows, macOS, Linux and Android.</p>

<p align="center">
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases/latest"><img src="https://img.shields.io/github/v/release/Damianjiang/TCraft-Launcher?style=flat-square&label=release&labelColor=3d443a&color=1e6b6b" alt="Latest release"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases"><img src="https://img.shields.io/github/downloads/Damianjiang/TCraft-Launcher/total?style=flat-square&label=downloads&labelColor=3d443a&color=1e6b6b" alt="Total downloads"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/stargazers"><img src="https://img.shields.io/github/stars/Damianjiang/TCraft-Launcher?style=flat-square&label=stars&labelColor=3d443a&color=1e6b6b" alt="Stars"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/forks"><img src="https://img.shields.io/github/forks/Damianjiang/TCraft-Launcher?style=flat-square&label=forks&labelColor=3d443a&color=1e6b6b" alt="Forks"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/issues"><img src="https://img.shields.io/github/issues/Damianjiang/TCraft-Launcher?style=flat-square&label=issues&labelColor=3d443a&color=1e6b6b" alt="Issues"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/commits/main"><img src="https://img.shields.io/github/last-commit/Damianjiang/TCraft-Launcher?style=flat-square&label=last%20commit&labelColor=3d443a&color=1e6b6b" alt="Last commit"></a>
</p>

<p align="center">
  <a href="https://tcraft.pages.dev"><img src="https://img.shields.io/badge/website-tcraft.pages.dev-1e6b6b?style=flat-square&labelColor=3d443a" alt="Website"></a>
  <a href="#license"><img src="https://img.shields.io/badge/license-MIT%20%2F%20GPLv3-1e6b6b?style=flat-square&labelColor=3d443a" alt="License"></a>
  <img src="https://img.shields.io/badge/platform-Windows%20%7C%20macOS%20%7C%20Linux%20%7C%20Android-1e6b6b?style=flat-square&labelColor=3d443a" alt="Platforms">
  <img src="https://img.shields.io/badge/Java-17%2B-1e6b6b?style=flat-square&labelColor=3d443a" alt="Java 17+">
  <a href="https://github.com/Damianjiang/TCraft-Launcher"><img src="https://img.shields.io/badge/GitHub-Damianjiang%2FTCraft--Launcher-24251f?style=flat-square&logo=github&logoColor=white" alt="GitHub"></a>
</p>

<p align="center">
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases/latest">Download latest</a> ·
  <a href="https://tcraft.pages.dev">Website</a> ·
  <a href="https://github.com/Damianjiang/TCraft-Launcher/issues">Issues</a> ·
  <a href="https://damianjiang.github.io/TCraft-Launcher/wiki/">Plugin docs</a>
</p>

![TCraft Launcher home screen](website/assets/screenshots/01-home.jpg)

## Features
- Instance isolation: mods, saves, resource packs and shaders are kept separately per version.
- Accounts and Java: Microsoft, offline and external Authlib login; Java 8, 17, 21, 25.
- Downloads: vanilla, Forge, NeoForge, Fabric, OptiFine, plus mods, modpacks, resource packs, shaders and worlds.
- Online play and plugins: EasyTier peer-to-peer networking; API level 2 portable plugins are shared with the desktop.
- UI: wallpapers, themes, fonts, music and skins; Simplified Chinese, Traditional Chinese and English.
## Downloads and Requirements
- Desktop: [Releases Latest](https://github.com/Damianjiang/TCraft-Launcher/releases/latest); each file ships with a `.sha256`. Requires Java 17+, 64-bit; Linux additionally needs the GTK runtime.
- Android: [prereleases](https://github.com/Damianjiang/TCraft-Launcher/releases), tags carry the `-android` suffix; Android 8.0 and above, arm64-v8a only.
- Plugin docs: [Simplified Chinese](https://damianjiang.github.io/TCraft-Launcher/wiki/) · [English](https://damianjiang.github.io/TCraft-Launcher/wiki/en/) · [Traditional Chinese](https://damianjiang.github.io/TCraft-Launcher/wiki/zh-tw/)
## Quick Start
1. Download the matching file: `win.exe` on Windows, `jar` or `linux.sh` on macOS and Linux; install the APK on Android.
2. First launch downloads JavaFX and the WebP decoder into `.tcl`; config, logs and data also live there. No registry entries or services are installed.
3. Add an account, create an instance, install the version and mods.
## Repository Layout
- `src/` launcher source (JavaFX); `res/` icons, language tables, styles, wallpapers; `plugin-docs/` plugin documentation site source (VitePress); `website/` official website source; `Android/` Android client, maintained on the `android` branch, GPLv3 as a whole.
## License
- Desktop, documentation site and website use the [MIT License](LICENSE). Android is released under [GNU GPLv3](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/LICENSE); third-party components are listed in [NOTICE](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/NOTICE.md). Minecraft is a trademark of Mojang / Microsoft; this project is not affiliated with them.
## Contact
- TCraftLauncher Development Group: orange38665@qq.com · QQ group 1131373915 · [Terms](https://damianjiang.github.io/TCraft-Launcher/wiki/legal/terms.html) · [Privacy Policy](https://damianjiang.github.io/TCraft-Launcher/wiki/legal/privacy.html)
