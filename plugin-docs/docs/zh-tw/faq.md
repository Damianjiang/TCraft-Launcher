---
title: 常見問題
description: TCraft Launcher 外掛常見問題：載入、匯入、Java 版本、空白頁面、權限與發布。
---

# 常見問題

## 外掛沒有出現在「更多」裡

1. 開啟「更多 → 外掛」，確認狀態不是「已停用」。
2. 確認外掛目錄是 `.tcl/plugins/<id>/`，內含 `plugin.json` 和 `main` 指向的 jar。
3. 查看 `.tcl/log/launcher.log` 裡的 `[插件][<id>] 加载失败` 與異常堆疊；點「重新整理」重新掃描。外掛非同步載入，首次進入可能尚未完成。

## 匯入 zip 失敗

- zip 根目錄必須直接包含 `plugin.json`，不能再套一層資料夾。
- 單個外掛最多 4096 個檔案、解壓後不超過 512 MB。
- 路徑中不能出現 `..`；清單 `id` 只能用字母、數字、點、底線和短橫線。

## 提示「缺少 main 類」

`plugin.json` 的 `main` 是完整類名，不是檔名：

```json
{ "main": "com.example.MyPlugin" }
```

類必須 `implements TcraftPlugin`，為 `public` 且有無參建構函式。

## 提示 Java 版本不相容

外掛 jar 必須用 Java 17 編譯：

```bash
javac --release 17 -cp TCraftLauncher-1.4.10.jar -d out src/com/example/MyPlugin.java
```

JDK 21/25 編譯時指定 `--release 17` 也可以；不要用 `--release 21`。

## 外掛載入了但頁面是空白

- builder 傳回 `null` 是正常的，內容透過 `view.add(...)` 新增。
- 確認 builder 內未拋異常；異常記錄在日誌裡。
- 不要複用已屬於其他父節點的 Node；頁面每次開啟都會重建，狀態放進欄位或 `Storage`。

## 修改程式碼後沒有生效

「更多 → 外掛」裡點「重新載入」，或停用再啟用。重新載入會建立新的類載入器，靜態欄位會被重置。

## 刪除外掛提示檔案被佔用

Windows 下 jar 被類載入器持有控制代碼時無法刪除。先停用外掛再刪除；啟動器會把檔案移入回收站，失敗時提示具體檔案。

## 外掛能聯網、執行指令、訪問檔案或控制滑鼠嗎

可以。`ctx.network()` 支援 HTTP/下載/WebSocket/TCP/UDP，`ctx.processes()` 執行指令並讀取輸出，`ctx.desktop()` 截圖、移動滑鼠、點選和輸入。使用前要在清單 `permissions` 宣告所需權限，首次呼叫會彈出 TCL 授權框，拒絕時拋出 `PermissionDeniedException`。權限彈窗只攔截 API 呼叫，程式碼外掛仍同程序執行、沒有完整沙箱；涉及刪除、上傳、鍵鼠操作時先用 `ctx.dialogs().confirmDanger(...)` 確認，只讀寫自己的資料目錄和使用者明確選擇的檔案。

## 為什麼回呼裡直接聯網會卡住介面

`onLoad`、頁面 builder、按鈕和指令回呼都在 JavaFX 執行緒。網路、檔案、程序和截圖放進 `ctx.scheduler().async(...)`，更新控制項再用 `ctx.scheduler().ui(...)`。

## 外掛可以依賴其他庫嗎

可以。依賴一起打進外掛 jar（fat jar），或作為獨立 jar 放在外掛目錄根部 / `lib/`；類載入器按外掛隔離，互不影響。JavaFX 由啟動器提供，不要打進外掛。

## 支援 FXML 和 WebView 嗎

預設只載入 `javafx.controls`、`javafx.graphics`、`javafx.media`，不含 `javafx.fxml` 和 `javafx.web`。需要這些模組聯絡 TCraftLauncher 開發組，或在外掛內用純 Java 構建介面。

## 圖示不顯示

- 內建圖示名必須存在於啟動器 `res/icons/lucide`，例如 `puzzle`、`star`、`package`。
- 目錄外掛可用相對圖片路徑，例如 `"icon": "icon.png"`；jar 外掛建議用內建圖示。
- 名稱拼錯時回退到預設圖示，不會導致載入失敗。

## 外掛會影響啟動器體積嗎

不會。外掛是外部檔案，不參與打包；啟動器本身約 1 MB，外掛按需安裝、按需載入。

## 如何釋出外掛

1. 在倉庫 Release 提供 `xxx-plugin.zip`，附上 `plugin.json`、版本號、相容啟動器版本和截圖。
2. 建議在倉庫 README 標註 `tcraft-plugin` 主題，方便檢索。

外掛市場與線上索引還在規劃中。

## 文件裡的示例能直接執行嗎

可以。示例基於 `tcraft.api` 公開 API，按[快速開始](/zh-tw/guide)編譯即可。文件與啟動器不一致時，以啟動器 JAR 中的 `tcraft.api` 類為準。
