---
layout: home

hero:
  name: "TCraft Launcher "
  text: 外掛開發文件
  tagline: 以 Java + JavaFX 擴充頁面、指令、網路、檔案、程序與桌面控制。
  image:
    src: /logo.png
    alt: TCraft Launcher
  actions:
    - theme: brand
      text: 五分鐘上手
      link: /zh-tw/guide
    - theme: alt
      text: API 參考
      link: /zh-tw/api

features:
  - icon: ▤
    title: 頁面與按鈕
    details: 在「更多」加入 JavaFX 頁面，使用四個按鈕位置。
  - icon: ⇄
    title: 網路
    details: HTTP、下載、WebSocket、TCP、UDP，連線隨外掛關閉。
  - icon: ⚙
    title: 系統與程序
    details: 檔案、環境變數、剪貼簿、子程序、逾時與輸出擷取。
  - icon: ⌨
    title: 桌面控制
    details: 螢幕擷取、滑鼠、鍵盤、組合鍵，適合自動化操作。
  - icon: ⏱
    title: 背景工作
    details: 每個外掛獨立排程器，async、delay、repeat、UI 回呼。
  - icon: ⌘
    title: 指令與事件
    details: 指令、對話框、自訂事件、外掛間廣播與生命週期清理。
  - icon: 🧩
    title: 可攜外掛
    details: 宣告式頁面與指令，電腦版與 Android 版共用，依宣告權限執行。
---

## 是什麼

外掛分兩類：API v1 是桌面 JavaFX 程式碼外掛，僅電腦版；API v2 是可攜宣告式外掛，電腦版與 Android 版共用。

## 最短路徑

1. 撰寫 `plugin.json`，宣告 `id`、`name`、`version` 與 `main`/`api`。
2. v1 實作 `TcraftPlugin.onLoad(PluginContext ctx)`；v2 撰寫頁面 JSON 與指令宣告。
3. 打成 zip 在「更多 → 外掛」匯入；日誌出現 `[外掛][id] 已載入` 即完成。

## 能力速查

| 能力 | API | 位置 |
| --- | --- | --- |
| 頁面 | `ctx.ui().page(...)` | 「更多」左欄 |
| 標題列按鈕 | `ctx.ui().titleButton(...)` | 視窗右上角 |
| 首頁按鈕 | `ctx.ui().launchButton(...)` | 首頁「外掛擴充」 |
| 工具按鈕 | `ctx.ui().toolButton(...)` | 「更多 → 實用工具」 |
| 懸浮按鈕 | `ctx.ui().floatButton(...)` | 視窗右下角 |
| 指令 | `ctx.commands().register(...)` | 全域搜尋、外掛詳情、按鈕 |
| 對話框 | `ctx.dialogs()` | 訊息、確認、輸入、原生檔案選擇 |
| 網路 | `ctx.network()` | HTTP、下載、WebSocket、TCP、UDP |
| 檔案 | `ctx.files()` | 讀寫、遍歷、複製、刪除、zip |
| 系統 | `ctx.system()` | 環境變數、剪貼簿、開啟檔案、通知 |
| 程序 | `ctx.processes()` | 執行指令、逾時、stdout/stderr |
| 桌面 | `ctx.desktop()` | 螢幕擷取、滑鼠、鍵盤、組合鍵 |
| 排程 | `ctx.scheduler()` | 背景工作、延遲、輪詢、UI 回呼 |
| 啟動器 | `ctx.launcher()` | 實例清單、選擇、啟動 |
| 事件 | `ctx.events()` | 生命週期事件、外掛間廣播 |
| 可攜外掛 | 頁面 JSON 與宣告式動作 | 電腦版與 Android 版共用，見 [可攜外掛](/zh-tw/portable) |

## 官方入口

- [TCraft 官網](https://tcraft.pages.dev)
- [TCWiki](https://tcwiki.pages.dev)
- [啟動器 Releases](https://github.com/Damianjiang/TCraft-Launcher/releases/latest)
- [進階參考](/zh-tw/references)

::: warning 安全邊界
外掛與啟動器同程序，權限不受限制。只安裝可信來源的外掛。
:::
