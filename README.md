**简体中文** · [English](README.en.md) · [繁體中文](README.zh-TW.md)

<p align="center">
  <img src="website/assets/icon.png" width="96" height="96" alt="TCraft Launcher">
</p>

<h1 align="center">TCraft Launcher</h1>

<p align="center">一个挺简单的 Minecraft 启动器 · Windows / macOS / Linux / Android</p>

<p align="center">
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases/latest"><img src="https://img.shields.io/github/v/release/Damianjiang/TCraft-Launcher?style=flat-square&label=release&labelColor=3d443a&color=1e6b6b" alt="最新版本"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases"><img src="https://img.shields.io/github/downloads/Damianjiang/TCraft-Launcher/total?style=flat-square&label=downloads&labelColor=3d443a&color=1e6b6b" alt="总下载量"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/stargazers"><img src="https://img.shields.io/github/stars/Damianjiang/TCraft-Launcher?style=flat-square&label=stars&labelColor=3d443a&color=1e6b6b" alt="Stars"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/forks"><img src="https://img.shields.io/github/forks/Damianjiang/TCraft-Launcher?style=flat-square&label=forks&labelColor=3d443a&color=1e6b6b" alt="Forks"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/issues"><img src="https://img.shields.io/github/issues/Damianjiang/TCraft-Launcher?style=flat-square&label=issues&labelColor=3d443a&color=1e6b6b" alt="Issues"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/commits/main"><img src="https://img.shields.io/github/last-commit/Damianjiang/TCraft-Launcher?style=flat-square&label=last%20commit&labelColor=3d443a&color=1e6b6b" alt="最近提交"></a>
</p>

<p align="center">
  <a href="https://damianjiang.github.io/TCraft-Launcher/"><img src="https://img.shields.io/badge/website-damianjiang.github.io-1e6b6b?style=flat-square&labelColor=3d443a" alt="官网"></a>
  <a href="#许可"><img src="https://img.shields.io/badge/license-MITNC--1.0%20%2F%20GPLv3-1e6b6b?style=flat-square&labelColor=3d443a" alt="许可"></a>
  <img src="https://img.shields.io/badge/platform-Windows%20%7C%20macOS%20%7C%20Linux%20%7C%20Android-1e6b6b?style=flat-square&labelColor=3d443a" alt="支持平台">
  <img src="https://img.shields.io/badge/Java-17%2B-1e6b6b?style=flat-square&labelColor=3d443a" alt="Java 17+">
  <a href="https://github.com/Damianjiang/TCraft-Launcher"><img src="https://img.shields.io/badge/GitHub-Damianjiang%2FTCraft--Launcher-24251f?style=flat-square&logo=github&logoColor=white" alt="GitHub"></a>
</p>

<p align="center">
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases/latest">下载最新版</a> ·
  <a href="https://damianjiang.github.io/TCraft-Launcher/">官网</a> ·
  <a href="https://github.com/Damianjiang/TCraft-Launcher/issues">问题反馈</a> ·
  <a href="https://damianjiang.github.io/TCraft-Launcher/wiki/">开发文档</a>
</p>

![TCraft Launcher 主界面](website/assets/screenshots/01-home.jpg)

## 能干嘛
- 实例隔离：Mod、存档、资源包、光影按版本分开放
- 账户：微软 / 离线 / 外置 Authlib，Java 8、17、21、25 都能用
- 下载：原版、Forge、NeoForge、Fabric、OptiFine，还有 Mod、整合包、资源包、光影、世界
- 联机：EasyTier 组网，TPS 便携插件和桌面通用
- 界面：壁纸、主题、字体、音乐、皮肤，简中 / 繁中 / English 三语

## 下载
- 电脑版：[Releases Latest](https://github.com/Damianjiang/TCraft-Launcher/releases/latest)，每个文件带 `.sha256`；Java 17+、64 位，Linux 还要 GTK
- 安卓版：[预发布](https://github.com/Damianjiang/TCraft-Launcher/releases)，标签带 `-android`，Android 8.0+、仅 arm64-v8a
- 开发文档：[简体中文](https://damianjiang.github.io/TCraft-Launcher/wiki/) · [English](https://damianjiang.github.io/TCraft-Launcher/wiki/en/) · [繁體中文](https://damianjiang.github.io/TCraft-Launcher/wiki/zh-tw/)

## 上手
1. Windows 拿 `win.exe`，macOS / Linux 拿 `jar` 或 `linux.sh`，安卓装 APK
2. 首次启动往 `.tcl` 下载 JavaFX 和 WebP 解码库，配置、日志也都放那儿～ 不写注册表、不装服务
3. 加账户 → 建实例 → 装版本和 Mod，完事

## 目录
- `src/` 启动器源码（JavaFX）· `res/` 图标、语言表、样式、壁纸 · `plugin-docs/` 插件文档站（VitePress）· `website/` 官网 · `Android/` 安卓端（在 `android` 分支，整体 GPLv3）

## 许可

- 桌面版、文档站、官网按 [MIT](LICENSE) 授权，并附加 **No Claude 排除条款**（MIT + No Claude，MITNC-1.0）：Anthropic 及其关联方、Claude / Claude Code 等排除对象不得访问、修改或抓取本项目，也不得用于训练、微调、蒸馏或评测；其他任何人照常可以免费使用、修改、分发和出售。
- 完整条款（Claude 是什么、排除对象、禁止用途、下传与终止规则、免责声明）见 [许可与条款](https://damianjiang.github.io/TCraft-Launcher/wiki/license)。
- 安卓版：[GPLv3](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/LICENSE)；第三方组件见 [NOTICE](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/NOTICE.md)。Minecraft 是 Mojang / Microsoft 的商标，本项目跟它们没关系。

## 联系
- TCraftLauncher 开发组：orange38665@qq.com · QQ 群 1131373915 · [用户协议](https://damianjiang.github.io/TCraft-Launcher/wiki/legal/terms.html) · [隐私政策](https://damianjiang.github.io/TCraft-Launcher/wiki/legal/privacy.html)
