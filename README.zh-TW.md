**繁體中文** · [简体中文](README.md) · [English](README.en.md)

<p align="center">
  <img src="website/assets/icon.png" width="96" height="96" alt="TCraft Launcher">
</p>

<h1 align="center">TCraft Launcher</h1>

<p align="center">Minecraft Java 版启动器，支持 Windows、macOS、Linux 和 Android。</p>

<p align="center">
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases/latest"><img src="https://img.shields.io/github/v/release/Damianjiang/TCraft-Launcher?style=flat-square&label=release&labelColor=3d443a&color=1e6b6b" alt="最新版本"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases"><img src="https://img.shields.io/github/downloads/Damianjiang/TCraft-Launcher/total?style=flat-square&label=downloads&labelColor=3d443a&color=1e6b6b" alt="总下载量"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/stargazers"><img src="https://img.shields.io/github/stars/Damianjiang/TCraft-Launcher?style=flat-square&label=stars&labelColor=3d443a&color=1e6b6b" alt="Stars"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/forks"><img src="https://img.shields.io/github/forks/Damianjiang/TCraft-Launcher?style=flat-square&label=forks&labelColor=3d443a&color=1e6b6b" alt="Forks"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/issues"><img src="https://img.shields.io/github/issues/Damianjiang/TCraft-Launcher?style=flat-square&label=issues&labelColor=3d443a&color=1e6b6b" alt="Issues"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/commits/main"><img src="https://img.shields.io/github/last-commit/Damianjiang/TCraft-Launcher?style=flat-square&label=last%20commit&labelColor=3d443a&color=1e6b6b" alt="最近提交"></a>
</p>

<p align="center">
  <a href="https://tcraft.pages.dev"><img src="https://img.shields.io/badge/website-tcraft.pages.dev-1e6b6b?style=flat-square&labelColor=3d443a" alt="官网"></a>
  <a href="#许可"><img src="https://img.shields.io/badge/license-MIT%20%2F%20GPLv3-1e6b6b?style=flat-square&labelColor=3d443a" alt="许可"></a>
  <img src="https://img.shields.io/badge/platform-Windows%20%7C%20macOS%20%7C%20Linux%20%7C%20Android-1e6b6b?style=flat-square&labelColor=3d443a" alt="支持平台">
  <img src="https://img.shields.io/badge/Java-17%2B-1e6b6b?style=flat-square&labelColor=3d443a" alt="Java 17+">
  <a href="https://github.com/Damianjiang/TCraft-Launcher"><img src="https://img.shields.io/badge/GitHub-Damianjiang%2FTCraft--Launcher-24251f?style=flat-square&logo=github&logoColor=white" alt="GitHub"></a>
</p>

<p align="center">
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases/latest">下载最新版</a> ·
  <a href="https://tcraft.pages.dev">官网</a> ·
  <a href="https://github.com/Damianjiang/TCraft-Launcher/issues">问题反馈</a> ·
  <a href="https://damianjiang.github.io/TCraft-Launcher/wiki/">外掛文件</a>
</p>

![TCraft Launcher 主介面](website/assets/screenshots/01-home.jpg)

## 功能
- 實例隔離：Mod、存檔、資源包、光影按版本獨立保存。
- 帳戶與 Java：微軟、離線、外置 Authlib 登入；Java 8、17、21、25。
- 下載：原版、Forge、NeoForge、Fabric、OptiFine 及 Mod、整合包、資源包、光影、世界。
- 聯機與外掛：EasyTier 使用者態組網；api=2 可攜外掛與桌面共用。
- 介面：桌布、主題、字體、音樂、皮膚，支援簡中、繁中、English。
## 下載與需求
- 電腦版：[Releases Latest](https://github.com/Damianjiang/TCraft-Launcher/releases/latest)，每個檔案附 `.sha256`；桌面需 Java 17+、64 位，Linux 另需 GTK 執行庫。
- 安卓版：[預發布](https://github.com/Damianjiang/TCraft-Launcher/releases)，標籤帶 `-android` 後綴，Android 8.0 以上，僅 arm64-v8a。
- 外掛文件：[簡體中文](https://damianjiang.github.io/TCraft-Launcher/wiki/) · [English](https://damianjiang.github.io/TCraft-Launcher/wiki/en/) · [繁體中文](https://damianjiang.github.io/TCraft-Launcher/wiki/zh-tw/)
## 快速開始
1. 依平台下載：Windows `win.exe`，macOS / Linux `jar` 或 `linux.sh`，安卓安裝 APK。
2. 首次啟動把 JavaFX 與 WebP 解碼庫下載到 `.tcl`；設定、日誌和資料也在 `.tcl`，不寫登錄檔、不裝服務。
3. 新增帳戶，建立實例，安裝版本與 Mod。
## 目錄結構
- `src/` 啟動器原始碼（JavaFX）；`res/` 圖示、語言表、樣式、桌布；`plugin-docs/` 外掛文件站原始碼（VitePress）；`website/` 官網原始碼；`Android/` 安卓客戶端，隨 `android` 分支維護，整體 GPLv3。
## 授權
- 桌面版、文件站與官網為 [MIT License](LICENSE)；安卓版按 [GNU GPLv3](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/LICENSE) 發布，第三方元件見 [NOTICE](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/NOTICE.md)。Minecraft 是 Mojang / Microsoft 商標，本專案與其無關。
## 聯絡
- TCraftLauncher 开发组：orange38665@qq.com · QQ 群 1131373915 · [使用者協議](https://damianjiang.github.io/TCraft-Launcher/wiki/legal/terms.html) · [隱私政策](https://damianjiang.github.io/TCraft-Launcher/wiki/legal/privacy.html)
