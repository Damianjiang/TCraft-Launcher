**English** · [简体中文](README.md) · [繁體中文](README.zh-TW.md)

<p align="center">
  <img src="website/assets/icon.png" width="96" height="96" alt="TCraft Launcher">
</p>

<h1 align="center">TCraft Launcher</h1>

<p align="center">A pretty simple Minecraft launcher · Windows / macOS / Linux / Android</p>

<p align="center">
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases/latest"><img src="https://img.shields.io/github/v/release/Damianjiang/TCraft-Launcher?style=flat-square&label=release&labelColor=3d443a&color=1e6b6b" alt="Latest release"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases"><img src="https://img.shields.io/github/downloads/Damianjiang/TCraft-Launcher/total?style=flat-square&label=downloads&labelColor=3d443a&color=1e6b6b" alt="Total downloads"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/stargazers"><img src="https://img.shields.io/github/stars/Damianjiang/TCraft-Launcher?style=flat-square&label=stars&labelColor=3d443a&color=1e6b6b" alt="Stars"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/forks"><img src="https://img.shields.io/github/forks/Damianjiang/TCraft-Launcher?style=flat-square&label=forks&labelColor=3d443a&color=1e6b6b" alt="Forks"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/issues"><img src="https://img.shields.io/github/issues/Damianjiang/TCraft-Launcher?style=flat-square&label=issues&labelColor=3d443a&color=1e6b6b" alt="Issues"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/commits/main"><img src="https://img.shields.io/github/last-commit/Damianjiang/TCraft-Launcher?style=flat-square&label=last%20commit&labelColor=3d443a&color=1e6b6b" alt="Last commit"></a>
</p>

<p align="center">
  <a href="https://damianjiang.github.io/TCraft-Launcher/"><img src="https://img.shields.io/badge/website-damianjiang.github.io-1e6b6b?style=flat-square&labelColor=3d443a" alt="Website"></a>
  <a href="#license"><img src="https://img.shields.io/badge/license-MITNC--1.0%20%2F%20GPLv3-1e6b6b?style=flat-square&labelColor=3d443a" alt="License"></a>
  <img src="https://img.shields.io/badge/platform-Windows%20%7C%20macOS%20%7C%20Linux%20%7C%20Android-1e6b6b?style=flat-square&labelColor=3d443a" alt="Platforms">
  <img src="https://img.shields.io/badge/Java-17%2B-1e6b6b?style=flat-square&labelColor=3d443a" alt="Java 17+">
  <a href="https://github.com/Damianjiang/TCraft-Launcher"><img src="https://img.shields.io/badge/GitHub-Damianjiang%2FTCraft--Launcher-24251f?style=flat-square&logo=github&logoColor=white" alt="GitHub"></a>
</p>

<p align="center">
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases/latest">Download latest</a> ·
  <a href="https://damianjiang.github.io/TCraft-Launcher/">Website</a> ·
  <a href="https://github.com/Damianjiang/TCraft-Launcher/issues">Issues</a> ·
  <a href="https://damianjiang.github.io/TCraft-Launcher/wiki/">Docs</a>
</p>

![TCraft Launcher home screen](website/assets/screenshots/01-home.jpg)

## What it does
- Instance isolation: mods, saves, resource packs and shaders kept per version
- Accounts: Microsoft / offline / external Authlib, Java 8, 17, 21, 25
- Downloads: vanilla, Forge, NeoForge, Fabric, OptiFine, plus mods, modpacks, resource packs, shaders, worlds
- Online play: EasyTier networking; TPS portable plugins shared with desktop
- UI: wallpapers, themes, fonts, music, skins; Simplified Chinese / Traditional Chinese / English

## Get it
- Desktop: [Releases Latest](https://github.com/Damianjiang/TCraft-Launcher/releases/latest), each file ships a `.sha256`; Java 17+, 64-bit, GTK runtime on Linux
- Android: [prereleases](https://github.com/Damianjiang/TCraft-Launcher/releases), tags end with `-android`; Android 8.0+, arm64-v8a only
- Docs: [Simplified Chinese](https://damianjiang.github.io/TCraft-Launcher/wiki/) · [English](https://damianjiang.github.io/TCraft-Launcher/wiki/en/) · [Traditional Chinese](https://damianjiang.github.io/TCraft-Launcher/wiki/zh-tw/)

## Quick start
1. Grab `win.exe` on Windows, `jar` or `linux.sh` on macOS / Linux, APK on Android
2. First launch pulls JavaFX and the WebP decoder into `.tcl` — config, logs and data live there too~ No registry, no services
3. Add an account → create an instance → install a version and mods, done

## Repo layout
- `src/` launcher source (JavaFX) · `res/` icons, language tables, styles, wallpapers · `plugin-docs/` plugin docs site (VitePress) · `website/` official site · `Android/` Android client (on `android` branch, GPLv3)

## License

- Desktop, docs site and website: [MIT](LICENSE) plus the **No Claude exclusion** (MIT + No Claude, MITNC-1.0): Anthropic, its affiliates, Claude / Claude Code and other Excluded Parties may not access, modify or scrape this project, nor use it for training, fine-tuning, distillation or evaluation; everyone else can keep using, modifying, distributing and selling it for free.
- Full terms (what Claude is, excluded parties, excluded uses, flow-down, termination and disclaimer): [License and terms](https://damianjiang.github.io/TCraft-Launcher/wiki/en/license).
- Android: [GPLv3](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/LICENSE); third-party bits in [NOTICE](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/NOTICE.md). Minecraft is a Mojang / Microsoft trademark; this project is not affiliated.

## Contact
- TCraftLauncher Development Group: orange38665@qq.com · QQ group 1131373915 · [Terms](https://damianjiang.github.io/TCraft-Launcher/wiki/en/legal/terms.html) · [Privacy Policy](https://damianjiang.github.io/TCraft-Launcher/wiki/en/legal/privacy.html)
