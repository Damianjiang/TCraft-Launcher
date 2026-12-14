**简体中文** · [English](README.en.md) · [繁體中文](README.zh-TW.md)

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
  <a href="https://damianjiang.github.io/TCraft-Launcher/wiki/">插件文档</a>
</p>

![TCraft Launcher 主界面](website/assets/screenshots/01-home.jpg)

## 功能
- 实例隔离：Mod、存档、资源包、光影按版本独立保存。
- 账户与 Java：微软、离线、外置 Authlib 登录；Java 8、17、21、25。
- 下载：原版、Forge、NeoForge、Fabric、OptiFine 及 Mod、整合包、资源包、光影、世界。
- 联机与插件：EasyTier 用户态组网；api=2 便携插件与桌面共用。
- 界面：壁纸、主题、字体、音乐、皮肤，支持简中、繁中、English。
## 下载与要求
- 电脑版：[Releases Latest](https://github.com/Damianjiang/TCraft-Launcher/releases/latest)，每个文件附 `.sha256`；桌面需 Java 17+、64 位，Linux 另需 GTK 运行库。
- 安卓版：[预发布](https://github.com/Damianjiang/TCraft-Launcher/releases)，标签带 `-android` 后缀，Android 8.0 以上，仅 arm64-v8a。
- 插件文档：[简体中文](https://damianjiang.github.io/TCraft-Launcher/wiki/) · [English](https://damianjiang.github.io/TCraft-Launcher/wiki/en/) · [繁體中文](https://damianjiang.github.io/TCraft-Launcher/wiki/zh-tw/)
## 快速开始
1. 按平台下载：Windows `win.exe`，macOS / Linux `jar` 或 `linux.sh`，安卓安装 APK。
2. 首次启动把 JavaFX 与 WebP 解码库下载到 `.tcl`；配置、日志和数据也在 `.tcl`，不写注册表、不装服务。
3. 添加账户，创建实例，安装版本与 Mod。
## 目录结构
- `src/` 启动器源码（JavaFX）；`res/` 图标、语言表、样式、壁纸；`plugin-docs/` 插件文档站源码（VitePress）；`website/` 官网源码；`Android/` 安卓客户端，随 `android` 分支维护，整体 GPLv3。
## 许可
- 桌面版、文档站与官网为 [MIT License](LICENSE)；安卓版按 [GNU GPLv3](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/LICENSE) 发布，第三方组件见 [NOTICE](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/NOTICE.md)。Minecraft 是 Mojang / Microsoft 商标，本项目与其无关。
## 联系
- TCraftLauncher 开发组：orange38665@qq.com · QQ 群 1131373915 · [用户协议](https://damianjiang.github.io/TCraft-Launcher/wiki/legal/terms.html) · [隐私政策](https://damianjiang.github.io/TCraft-Launcher/wiki/legal/privacy.html)
