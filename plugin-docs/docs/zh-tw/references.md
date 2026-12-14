---
title: 進階與參考資料
description: TCraft Launcher 外掛的生命週期、類別載入、執行緒、儲存、效能與外部參考。
---

# 進階與參考資料

這一頁集中放開發時最容易踩到的邊界、效能建議和外部文件入口。第一次寫外掛只需要看
[快速開始](/zh-tw/guide)，遇到問題再回來查。

## 生命週期與狀態

| 狀態 | 何時出現 | 可以做什麼 |
| --- | --- | --- |
| `disabled` | 外掛被停用，或清單校驗透過但還沒載入 | 在外掛頁重新啟用；不能貢獻頁面與指令 |
| `loaded` | `onLoad` 完成；手動啟用時還會執行 `onEnable` | 頁面、按鈕、指令、事件全部可用 |
| `failed` | 清單錯誤、入口類異常、API 版本過高、id 重複 | 看詳情裡的錯誤；修正後重新載入或重灌 |
| `removed` | 刪除流程進行中 | 等待檔案移入回收站，資料目錄仍保留 |

停用會呼叫 `onDisable()` 並關閉該外掛的類載入器；重新啟用會新建類載入器並再次執行 `onLoad`。
所以**不要把必須長期儲存的狀態放在靜態欄位裡**，請寫進 `ctx.storage()`。

## 類載入與依賴

- 每個外掛有獨立 `URLClassLoader`，父載入器是啟動器，`tcraft.api` 與 JavaFX 由啟動器提供。
- 目錄外掛的根目錄、`lib/*.jar` 都會進入同一個類載入器；單 jar 外掛只載入自身。
- 不要把自己的 `tcraft.api`、JavaFX 打進外掛，重複類可能造成 `LinkageError`。
- 第三方庫建議放 `lib/`，不要和入口 jar 一起 shaded；升級庫時只替換依賴檔案即可。
- 外掛的靜態單例只在本次載入期間有效，重新載入後是新的類與新的實例。

## 執行緒模型

生命週期回呼、頁面構建、按鈕與指令回呼都在 **JavaFX Application Thread** 執行。

```java
// 錯誤：在 UI 執行緒裡同步下載，介面會卡住
String json = ctx.network().get(url);

// 正確：背景任務做 IO，回到 UI 執行緒更新控制項
ctx.scheduler().async(() -> {
    try {
        String json = ctx.network().get(url);
        ctx.scheduler().ui(() -> label.setText(json));
    } catch (IOException e) {
        ctx.scheduler().ui(() -> ctx.dialogs().error("請求失敗", e.getMessage()));
    }
});
```

- 不要在 `onLoad` 裡做耗時操作；啟動器會等待它傳回。
- 背景執行緒不要直接改 JavaFX 節點，統一用 `ctx.scheduler().ui(...)`。
- 需要週期任務時用 `ctx.scheduler().repeat(...)`，外掛停用/重新載入會自動關閉。
- 外掛自己建立的執行緒要在 `onDisable` 裡停止，否則重新載入會累積。

## 儲存與資料目錄

`ctx.storage()` 對應 `.tcl/plugins/.data/<外掛 id>/storage.properties`：

```java
ctx.storage().set("lastLaunch", System.currentTimeMillis());
ctx.storage().save();
ctx.storage().set("limit", 120);
ctx.storage().save();
int limit = ctx.storage().getInt("limit", 20);
long last = ctx.storage().getLong("lastLaunch", 0L);
```

- 儲存按外掛 id 隔離；覆蓋安裝會保留，刪除外掛也不會自動清空。
- 值按字串儲存，`getInt/getLong/getDouble/getBool` 會自動轉換。
- 不要把大檔案塞進 properties；圖片、快取、資料庫放外掛自己的資料目錄，並在清單或文件中說明。
- 寫入後呼叫 `save()`；高頻寫入建議合併，避免每次點選都落盤。

## 介面約定

- 優先使用 `Widgets`（`Widgets.card`、`Widgets.label`、`Widgets.button`、`Widgets.row`）保持與啟動器一致的圓角、間距和配色。
- 頁面根節點會被放進滾動容器；不要給根節點設定固定超大高度，列表多時使用分頁或懶載入。
- 主題色、字型、陰影會隨淺色/深色模式變化；不要硬編碼只適合一種背景的顏色。
- 需要自訂 JavaFX 控制項時，可以直接使用 `ctx.stage()` / `ctx.scene()`，但要避免替換啟動器核心節點。
- 外掛頁面按需構建：重頁面在第一次開啟時再建立內容，避免拖慢啟動。

## 打包與縮圖

推薦目錄結構：

```text
plugins/com.example.stats/
├── plugin.json
├── stats.jar
├── icon.png          # 列表小圖示 建議 1:1 64×64 或 128×128
├── thumbnail.png     # 詳情頁大圖 建議 16:9 或 1:1 不小於 512×512
└── lib/
    └── gson-2.10.1.jar
```

清單中可顯式指定：

```json
{
  "icon": "icon.png",
  "thumbnail": "thumbnail.png"
}
```

也接受 `preview` 作為 `thumbnail` 的別名。沒有宣告時，啟動器會依次尋找
`icon.png`、`icon.jpg`、`logo.png` 作為小圖示，以及 `thumbnail.png`、`preview.png`、
`cover.png`、`icon.png`、`logo.png` 作為詳情縮圖。支援 PNG / JPG / GIF / BMP / WebP；
WebP 解碼庫由啟動器首次啟動時自動補齊。

匯入限制：

- 最多 4096 個檔案，解壓後不超過 512 MB。
- 禁止 `../` 路徑穿越；清單或圖片路徑不允許跳出外掛目錄。
- 同一個 `id` 只允許一個外掛；重複 id 會標記為載入失敗。
- `.zip` / `.jar` 匯入後會展開為 `plugins/<id>/`，之後按目錄外掛載入。

## 除錯清單

| 現象 | 優先檢查 |
| --- | --- |
| 外掛頁顯示「載入失敗」 | 詳情裡的錯誤、`plugin.json` 的 `main` 與 `api` |
| 日誌沒有「已載入」 | 入口類是否實現 `TcraftPlugin`、建構函式是否能訪問 |
| 頁面或按鈕不出現 | 是否在 `onLoad` 中註冊、外掛是否處於啟用狀態 |
| 點重新整理後列表異常 | 更新到目前客戶端；舊版本存在重複追加問題 |
| 指令找不到 | 指令名是否重複、是否在外掛載入完成前呼叫 |
| 圖片不顯示 | 路徑是否相對外掛根目錄、格式是否受支援、檔案是否超過 8 MB |

日誌位置：`.tcl/log/launcher.log`。開發時可以保留一個測試外掛目錄，修改後點「重新整理」或
在詳情裡「重新載入」，不必重啟整個啟動器。

## 效能建議

- 長列表每頁 10–20 項，分頁或懶載入；不要一次建立上千個 JavaFX 節點。
- 圖片按顯示尺寸解碼並快取，列表小圖不要載入原圖。
- 避免在 `onLoad`、頁面構建、按鈕回呼裡同步訪問網路或磁碟。
- 事件監聽、執行緒池和定時任務在外掛停用時清理；`ctx.scheduler()` 會自動關閉。
- 大量文字使用 `Label.setWrapText(true)` 並限制最大寬度，避免反覆觸釋出局。
- 需要動畫時使用 `Timeline` / `Transition`，不要用忙迴圈。

## 相容性基線

| 專案 | 版本 |
| --- | --- |
| Java | 17（`javac --release 17`） |
| JavaFX | 17.0.x |
| 外掛 API | `PluginContext.API_VERSION = 1` |
| 客戶端 | TCraft Launcher 1.3.97 |

API 只做向後相容的增量時不會提升版本號；刪除或改變已有簽名會提升 `api`，舊外掛會被拒絕載入。

## 外部參考資料

- [JavaFX 17 API 文件](https://openjfx.io/javadoc/17/) —— 控制項、佈局、動畫、屬性和事件。
- [JavaFX CSS Reference](https://openjfx.io/javadoc/17/javafx.graphics/javafx/scene/doc-files/cssref.html) —— 選擇器、顏色、背景與字型。
- [VitePress 文件](https://vitepress.dev/zh/) —— 本站使用的靜態文件框架。
- [Minecraft Wiki：版本清單](https://minecraft.wiki/w/Version_manifest.json) —— 原版版本 JSON 與資源索引說明。
- [Fabric 文件](https://docs.fabricmc.net/) —— Fabric Loader / API 的官方開發文件。
- [NeoForge 文件](https://docs.neoforged.net/) —— NeoForge 模組開發與版本資訊。
- [Lucide 圖示](https://lucide.dev/icons/) —— 啟動器內建圖示名對應的圖示集。
- [jwebp](https://github.com/Glavo/jwebp) —— JavaFX 的 WebP 解碼支援。
- [EasyTier](https://github.com/EasyTier/EasyTier) —— 啟動器聯機功能使用的網路元件。

## 第三方授權與來源

### Lucide 圖示（ISC）

啟動器內建圖示來自 [Lucide](https://lucide.dev/icons/)，打包的 SVG 位於 `res/icons/lucide/`。Lucide 以 ISC 授權條款發布，文本如下：

```text
ISC License

Copyright (c) 2022 Lucide contributors

Permission to use, copy, modify, and/or distribute this software for any
purpose with or without fee is hereby granted, provided that the above
copyright notice and this permission notice appear in all copies.

THE SOFTWARE IS PROVIDED "AS IS" AND THE AUTHOR DISCLAIMS ALL WARRANTIES
WITH REGARD TO THIS SOFTWARE INCLUDING ALL IMPLIED WARRANTIES OF
MERCHANTABILITY AND FITNESS. IN NO EVENT SHALL THE AUTHOR BE LIABLE FOR
ANY SPECIAL, DIRECT, INDIRECT, OR CONSEQUENTIAL DAMAGES OR ANY DAMAGES
WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS, WHETHER IN AN ACTION
OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION, ARISING OUT OF OR IN
CONNECTION WITH THE USE OR PERFORMANCE OF THIS SOFTWARE.
```

### jwebp（Apache-2.0）

WebP 解碼使用 [jwebp](https://github.com/Glavo/jwebp)，依 Apache License 2.0 發布，完整文本見 `res/licenses/jwebp-LICENSE.txt`。Apache 授權附錄提供了套用授權條款的範本占位說明：再發布時保留版權與授權聲明；修改過的檔案需標註變更內容。

### EasyTier

連機網路元件使用 [EasyTier](https://github.com/EasyTier/EasyTier)，授權以其上遊儲存庫所列為準。

### 字體來源

啟動器與文件站均未內建打包字體，介面使用作業系統自帶的系統字體棧（SF Pro Text、Segoe UI、PingFang SC、Microsoft YaHei、Noto Sans SC 等）；各字體權利歸各自權利人所有。

## 文件站維護

文件原始碼在倉庫 `plugin-docs/`，使用 VitePress + Teek：

```bash
cd plugin-docs
npm install
npm run docs:dev
npm run docs:build
```

`docs:build` 輸出到專案裡的 `website/wiki/`。部署到 GitHub Pages 時設定 `BASE_PATH=/TCraft-Launcher/wiki/`；
如果獨立部署到網站根路徑，設定 `BASE_PATH=/wiki/`，然後正常構建即可。
