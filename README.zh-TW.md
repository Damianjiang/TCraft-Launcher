**繁體中文** · [简体中文](README.md) · [English](README.en.md)

<p align="center">
  <img src="website/assets/icon.png" width="96" height="96" alt="TCraft Launcher">
</p>

<h1 align="center">TCraft Launcher</h1>

<p align="center">一個挺簡單的 Minecraft 啟動器 · Windows / macOS / Linux / Android</p>

<p align="center">
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases/latest"><img src="https://img.shields.io/github/v/release/Damianjiang/TCraft-Launcher?style=flat-square&label=release&labelColor=3d443a&color=1e6b6b" alt="最新版本"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases"><img src="https://img.shields.io/github/downloads/Damianjiang/TCraft-Launcher/total?style=flat-square&label=downloads&labelColor=3d443a&color=1e6b6b" alt="總下載量"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/stargazers"><img src="https://img.shields.io/github/stars/Damianjiang/TCraft-Launcher?style=flat-square&label=stars&labelColor=3d443a&color=1e6b6b" alt="Stars"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/forks"><img src="https://img.shields.io/github/forks/Damianjiang/TCraft-Launcher?style=flat-square&label=forks&labelColor=3d443a&color=1e6b6b" alt="Forks"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/issues"><img src="https://img.shields.io/github/issues/Damianjiang/TCraft-Launcher?style=flat-square&label=issues&labelColor=3d443a&color=1e6b6b" alt="Issues"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/commits/main"><img src="https://img.shields.io/github/last-commit/Damianjiang/TCraft-Launcher?style=flat-square&label=last%20commit&labelColor=3d443a&color=1e6b6b" alt="最近提交"></a>
</p>

<p align="center">
  <a href="https://damianjiang.github.io/TCraft-Launcher/"><img src="https://img.shields.io/badge/website-damianjiang.github.io-1e6b6b?style=flat-square&labelColor=3d443a" alt="官網"></a>
  <a href="#授權"><img src="https://img.shields.io/badge/license-MITNC--1.0%20%2F%20GPLv3-1e6b6b?style=flat-square&labelColor=3d443a" alt="授權"></a>
  <img src="https://img.shields.io/badge/platform-Windows%20%7C%20macOS%20%7C%20Linux%20%7C%20Android-1e6b6b?style=flat-square&labelColor=3d443a" alt="支援平台">
  <img src="https://img.shields.io/badge/Java-17%2B-1e6b6b?style=flat-square&labelColor=3d443a" alt="Java 17+">
  <a href="https://github.com/Damianjiang/TCraft-Launcher"><img src="https://img.shields.io/badge/GitHub-Damianjiang%2FTCraft--Launcher-24251f?style=flat-square&logo=github&logoColor=white" alt="GitHub"></a>
</p>

<p align="center">
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases/latest">下載最新版</a> ·
  <a href="https://damianjiang.github.io/TCraft-Launcher/">官網</a> ·
  <a href="https://github.com/Damianjiang/TCraft-Launcher/issues">問題回饋</a> ·
  <a href="https://damianjiang.github.io/TCraft-Launcher/wiki/">開發文件</a>
</p>

![TCraft Launcher 主介面](website/assets/screenshots/01-home.jpg)

## 能幹嘛
- 實例隔離：Mod、存檔、資源包、光影按版本分開放
- 帳戶：微軟 / 離線 / 外置 Authlib，Java 8、17、21、25 都能用
- 下載：原版、Forge、NeoForge、Fabric、OptiFine，還有 Mod、整合包、資源包、光影、世界
- 連線：EasyTier 組網，TPS 可攜外掛和桌面通用
- 介面：桌布、主題、字體、音樂、皮膚，簡中 / 繁中 / English 三語

## 下載
- 電腦版：[Releases Latest](https://github.com/Damianjiang/TCraft-Launcher/releases/latest)，每個檔案帶 `.sha256`；Java 17+、64 位，Linux 還要 GTK
- 安卓版：[預發布](https://github.com/Damianjiang/TCraft-Launcher/releases)，標籤帶 `-android`，Android 8.0+、僅 arm64-v8a
- 開發文件：[簡體中文](https://damianjiang.github.io/TCraft-Launcher/wiki/) · [English](https://damianjiang.github.io/TCraft-Launcher/wiki/en/) · [繁體中文](https://damianjiang.github.io/TCraft-Launcher/wiki/zh-tw/)

## 上手
1. Windows 拿 `win.exe`，macOS / Linux 拿 `jar` 或 `linux.sh`，安卓裝 APK
2. 首次啟動往 `.tcl` 下載 JavaFX 和 WebP 解碼庫，設定、日誌也都放那兒～ 不寫登錄檔、不裝服務
3. 加帳戶 → 建實例 → 裝版本和 Mod，搞定

## 目錄
- `src/` 啟動器原始碼（JavaFX）· `res/` 圖示、語言表、樣式、桌布 · `plugin-docs/` 外掛文件站（VitePress）· `website/` 官網 · `Android/` 安卓端（在 `android` 分支，整體 GPLv3）

## 授權

- 桌面版、文件站、官網依 [MIT](LICENSE) 授權，並附加 **No Claude 排除條款**（MIT + No Claude，MITNC-1.0）：Anthropic 及其關聯方、Claude / Claude Code 等排除對象不得存取、修改或抓取本專案，也不得用於訓練、微調、蒸餾或評測；其他人照常可以免費使用、修改、散布和販售。
- 完整條款（Claude 是什麼、排除對象、禁止用途、下傳與終止規則、免責聲明）見 [授權與條款](https://damianjiang.github.io/TCraft-Launcher/wiki/zh-tw/license)。
- 安卓版：[GPLv3](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/LICENSE)；第三方元件見 [NOTICE](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/NOTICE.md)。Minecraft 是 Mojang / Microsoft 的商標，本專案跟它們沒關係。

## 聯絡
- TCraftLauncher 開發組：orange38665@qq.com · QQ 群 1131373915 · [使用者條款](https://damianjiang.github.io/TCraft-Launcher/wiki/zh-tw/legal/terms.html) · [隱私政策](https://damianjiang.github.io/TCraft-Launcher/wiki/zh-tw/legal/privacy.html)
