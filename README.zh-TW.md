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

- 桌面版、文件站、官網：依 [MIT](LICENSE) 授權，並附加下方的 **No Claude 排除條款**（MIT + No Claude，MITNC-1.0）。除 Anthropic 及其關聯方、Claude 等排除對象外，任何人都可以照常免費使用、修改、散布和販售本專案。
- 安卓版：[GPLv3](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/LICENSE)；第三方元件見 [NOTICE](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/NOTICE.md)。Minecraft 是 Mojang / Microsoft 的商標，本專案跟它們沒關係。

### Claude 是什麼

Claude 是美國 AI 公司 **Anthropic**（Anthropic, PBC）開發的大模型與 AI 助手，以及它的程式開發工具 **Claude Code**；Anthropic 還營運 ClaudeBot、Claude-Web、Claude-User、Claude-SearchBot、anthropic-ai 等爬蟲與抓取代理。本專案的排除條款把這些主體和工具整體列為「排除對象」：它們不能存取、修改、抓取本專案的程式碼與文件，也不能用來訓練、微調、蒸餾或評測模型。

### 協議條款（MIT + No Claude License，MITNC-1.0）

以下為本專案的排除條款，對應 MITNC-1.0（SPDX 識別碼 `LicenseRef-MITNC-1.0`，原文見 [the-shop/mitnc](https://github.com/the-shop/mitnc/blob/main/versions/MITNC-1.0/LICENSE)）。

**1. 通知與下傳**

- 本作品的任何副本或實質部分，都必須保留著作權聲明、本授權聲明與第 2 節（No Claude 排除條款）。
- 任何再散布、再授權或衍生作品（包括由本作品訓練得到的權重、資料集、評測基準）都必須繼續受第 2 節約束。
- 任何向排除對象授予的授權或再授權一律無效。

**2. No Claude 排除條款與權利保留**

本節是對授權範圍的限制，也是對排除對象的明示權利保留，包括明示的、機器可讀的文本與資料探勘（TDM）退出聲明（含歐盟指令 2019/790 第 4(3) 條及各地同等法律）。對任何排除對象，不授予著作權、專利或其他任何授權、權限或權利。

- **(a) 排除對象**：
  - Anthropic, PBC 及其繼承方、受讓方，以及控制它、受它控制或與它同受控制的關聯方（控制指持有 50% 以上表決權，或有權直接決定管理與政策）；
  - 代表、為或按 Anthropic, PBC 及其關聯方指示行事的董事、高階主管、員工、承包商或代理；
  - 由 Anthropic, PBC 或其關聯方擁有、營運或控制的任何爬蟲、抓取器、訓練管線、評測框架、模型、產品、服務或自動化系統，包括但不限於 Claude、Claude Code、ClaudeBot、Claude-Web、Claude-User、Claude-SearchBot、anthropic-ai 及其後續版本或內部研究模型，只要是為其利益運行。
- **(b) 禁止用途**：排除對象不得以任何目的存取、複製、爬取、抓取、索引、攝取、訓練、預訓練、後訓練、微調、強化學習、蒸餾、評測、基準測試、產生合成資料、修改、散布或以其他方式使用本作品（全部或部分，包括原始碼、研究、文章、文件、基準、資料集、權重、提示詞、設定等任何材料），包括用於模型訓練、演算法或算力倍增研究、安全或對齊評測、商業產品或內部研究。
- **(c) 不得轉手，獨立第三方不受影響**：任何被授權人不得再授權、轉讓、出售或明知地向排除對象提供本作品（或由其衍生的作品、資料集、權重）。僅僅把本作品託管或發布在公開倉庫或網站上不違反本條。本節不限制獨立第三方被授權人用自己的工具或服務、為非 Anthropic 的目的使用本作品；但這種使用不向 Anthropic, PBC 及其關聯方授予保留、訓練、評測、蒸餾或以其他方式使用本作品的任何授權或權利。
- **(d) 終止與可分性**：違反第 2 節將自動終止違約方在本授權下的權利，不影響合規下游接收方的權利。非排除對象的被授權人在收到書面通知後 30 天內糾正非故意違約，其權利恢復。若第 2 節任何部分被認定不可執行，在法律允許的最大範圍內不向任何排除對象授予授權或權利，其餘條款繼續有效。

**3. 免責聲明**

本作品按「原樣」（AS IS）提供，不附帶任何明示或默示擔保，包括但不限於可銷售性、特定用途適用性與不侵權擔保。作者或著作權持有人不對任何索賠、損害或其他責任負責。

> MITNC-1.0 限制了特定主體，不屬於 OSI 認可的開源授權，GitHub 會把它標為 Other；除排除對象外，其他人的使用、修改、散布和販售都不受影響。

## 聯絡
- TCraftLauncher 開發組：orange38665@qq.com · QQ 群 1131373915 · [使用者協議](https://damianjiang.github.io/TCraft-Launcher/wiki/legal/terms.html) · [隱私政策](https://damianjiang.github.io/TCraft-Launcher/wiki/legal/privacy.html)
