---
title: 外掛系統概覽
description: TCraft Launcher 外掛格式、能力、目錄結構、載入流程與執行緒模型。
---

# 外掛系統概覽

外掛是帶 `plugin.json` 的 Java 目錄或 jar。可加入頁面、按鈕、指令、對話框、事件，也可直接操作 JavaFX 場景樹。

除 `api = 1` 程式外掛外，`api = 2` 可攜外掛是純宣告式套件，不含可執行程式碼，電腦版與 Android 版依同一份頁面與指令原生渲染，見 [可攜外掛（API v2）](/zh-tw/portable)。

## 能力

| 能力 | 入口 | 位置 / 說明 |
| --- | --- | --- |
| 可攜外掛 | 頁面 JSON、指令與宣告式動作 | 電腦版與 Android 版共用，見 [可攜外掛](/zh-tw/portable) |
| 完整頁面 | `ctx.ui().page(...)` | 「更多」左欄 |
| 標題列按鈕 | `ctx.ui().titleButton(...)` | 視窗右上角 |
| 首頁按鈕 | `ctx.ui().launchButton(...)` | 首頁「外掛擴充」 |
| 工具按鈕 | `ctx.ui().toolButton(...)` | 「更多 → 實用工具」 |
| 懸浮按鈕 | `ctx.ui().floatButton(...)` | 右下角 |
| 指令 | `ctx.commands().register(...)` | 搜尋、詳情、外掛按鈕 |
| 對話框與檔案選擇 | `ctx.dialogs()` | 訊息、確認、輸入、原生選擇器 |
| 網路 | `ctx.network()` | HTTP、下載、WebSocket、TCP、UDP |
| 檔案 | `ctx.files()` | 文字/位元組讀寫、遍歷、複製、刪除、zip |
| 系統 | `ctx.system()` | 環境變數、剪貼簿、開啟檔案、通知 |
| 程序 | `ctx.processes()` | 執行指令、逾時、stdout/stderr |
| 桌面 | `ctx.desktop()` | 螢幕擷取、滑鼠、鍵盤、組合鍵 |
| 排程 | `ctx.scheduler()` | 背景工作、延遲、輪詢、UI 回呼 |
| JSON | `ctx.json()` | 解析、序列化、安全取值 |
| 啟動器 | `ctx.launcher()` | 實例清單、選擇、啟動 |
| 事件 | `ctx.events()` | 生命週期事件、外掛間廣播 |
| 任意版面 | `ctx.stage()` | 直接修改 `Stage` / `Scene` |

::: warning 安全邊界
外掛擁有完整權限；啟動器只隔離類別載入器，不限制行為。只安裝可信外掛。
:::

## 外掛目錄

外掛位於 `.tcl/plugins/`，支援兩種形態。

### 目錄外掛

```text
.tcl/plugins/demo.hello/
├── plugin.json          # 必需
├── hello.jar            # 至少一個 jar
├── lib/                 # 選用依賴
│   └── some-lib.jar
├── icon.png             # 選用清單圖示
└── thumbnail.png        # 選用詳情封面
```

### 單一 jar 外掛

清單放在 jar 根目錄，匯入時展開成目錄：

```text
demo-hello.jar
├── plugin.json
└── demo/HelloPlugin.class
```

入口在「更多 → 外掛」：重新整理、匯入、啟停、詳情、指令、開啟目錄、刪除。

## 載入流程

1. 啟動約 1.2 秒後掃描 `.tcl/plugins/`，依目錄名排序。
2. 讀取 `plugin.json`，驗證 `id`、`main`、API 版本。
3. 建立獨立 `URLClassLoader`，父載入器為啟動器。
4. 實例化 `main` 類別並呼叫 `onLoad(ctx)`。
5. 手動啟用時再呼叫 `onEnable()`。
6. 停用或卸載時呼叫 `onDisable()`，關閉頁面、指令、事件、排程器、網路連線、子程序與類別載入器。

::: tip 執行緒模型
回呼與事件都在 JavaFX 執行緒執行。耗時工作放 `ctx.scheduler().async(...)`，更新 UI 用 `ctx.scheduler().ui(...)`。
:::

## 確認載入

日誌 `.tcl/log/launcher.log` 出現下面一行，即載入成功：

```text
[09:19:51] [外掛][demo.hello] 已載入 Hello 外掛 1.0.0
```

「更多」左欄出現外掛頁面，「更多 → 外掛」顯示「已啟用」。失敗會顯示異常。

## 下一步

- [第一個外掛](/zh-tw/guide)
- [plugin.json](/zh-tw/manifest)
- [可攜外掛（API v2）](/zh-tw/portable)
- [進階參考](/zh-tw/references)
