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

- 桌面版、文档站、官网：按 [MIT](LICENSE) 授权，并附加下方的 **No Claude 排除条款**（MIT + No Claude，MITNC-1.0）。除 Anthropic 及其关联方、Claude 等排除对象外，任何人都可以照常免费使用、修改、分发和出售本项目。
- 安卓版：[GPLv3](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/LICENSE)；第三方组件见 [NOTICE](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/NOTICE.md)。Minecraft 是 Mojang / Microsoft 的商标，本项目跟它们没关系。

### Claude 是什么

Claude 是美国 AI 公司 **Anthropic**（Anthropic, PBC）开发的大模型和 AI 助手，以及它的编程工具 **Claude Code**；Anthropic 还运营 ClaudeBot、Claude-Web、Claude-User、Claude-SearchBot、anthropic-ai 等爬虫与抓取代理。本项目的排除条款把这些主体和工具整体列为「排除对象」：它们不能访问、修改、抓取本项目的代码与文档，也不能用来训练、微调、蒸馏或评测模型。

### 协议条款（MIT + No Claude License，MITNC-1.0）

以下为本项目的排除条款，对应 MITNC-1.0（SPDX 标识 `LicenseRef-MITNC-1.0`，原文见 [the-shop/mitnc](https://github.com/the-shop/mitnc/blob/main/versions/MITNC-1.0/LICENSE)）。

**1. 通知与下传**

- 本作品的任何副本或实质部分，都必须保留版权声明、本许可声明和第 2 节（No Claude 排除条款）。
- 任何再分发、再许可或衍生作品（包括由本作品训练得到的权重、数据集、评测基准）都必须继续受第 2 节约束。
- 任何向排除对象授予的许可或再许可一律无效。

**2. No Claude 排除条款与权利保留**

本节是对授权范围的限制，也是对排除对象的明示权利保留，包括明示的、机器可读的文本与数据挖掘（TDM）退出声明（含欧盟指令 2019/790 第 4(3) 条及各地同等法律）。对任何排除对象，不授予著作权、专利或其他任何许可、权限或权利。

- **(a) 排除对象**：
  - Anthropic, PBC 及其继承方、受让方，以及控制它、受它控制或与它同受控制的关联方（控制指持有 50% 以上表决权，或有权直接决定管理与政策）；
  - 代表、为或按 Anthropic, PBC 及其关联方指示行事的董事、高管、员工、承包商或代理；
  - 由 Anthropic, PBC 或其关联方拥有、运营或控制的任何爬虫、抓取器、训练管线、评测框架、模型、产品、服务或自动化系统，包括但不限于 Claude、Claude Code、ClaudeBot、Claude-Web、Claude-User、Claude-SearchBot、anthropic-ai 及其后续版本或内部研究模型，只要是为其利益运行。
- **(b) 禁止用途**：排除对象不得以任何目的访问、复制、爬取、抓取、索引、摄取、训练、预训练、后训练、微调、强化学习、蒸馏、评测、基准测试、生成合成数据、修改、分发或以其他方式使用本作品（全部或部分，包括源码、研究、文章、文档、基准、数据集、权重、提示词、配置等任何材料），包括用于模型训练、算法或算力倍增研究、安全或对齐评测、商业产品或内部研究。
- **(c) 不得转手，独立第三方不受影响**：任何被许可人不得再许可、转让、出售或明知地向排除对象提供本作品（或由其衍生的作品、数据集、权重）。仅仅把本作品托管或发布在公开仓库或网站上不违反本条。本节不限制独立第三方被许可人用自己的工具或服务、为非 Anthropic 的目的使用本作品；但这种使用不向 Anthropic, PBC 及其关联方授予保留、训练、评测、蒸馏或以其他方式使用本作品的任何许可或权利。
- **(d) 终止与可分割**：违反第 2 节将自动终止违约方在本许可下的权利，不影响合规下游接收方的权利。非排除对象在被许可人在收到书面通知后 30 天内纠正非故意违约，其权利恢复。若第 2 节任何部分被认定不可执行，在法律允许的最大范围内不向任何排除对象授予许可或权利，其余条款继续有效。

**3. 免责声明**

本作品按「原样」（AS IS）提供，不附带任何明示或默示担保，包括但不限于适销性、特定用途适用性与不侵权担保。作者或版权持有人不对任何索赔、损害或其他责任负责。

> MITNC-1.0 限制了特定主体，不属于 OSI 认可的开源许可，GitHub 会把它标为 Other；除排除对象外，其他人的使用、修改、分发和出售都不受影响。

## 联系
- TCraftLauncher 开发组：orange38665@qq.com · QQ 群 1131373915 · [用户协议](https://damianjiang.github.io/TCraft-Launcher/wiki/legal/terms.html) · [隐私政策](https://damianjiang.github.io/TCraft-Launcher/wiki/legal/privacy.html)
