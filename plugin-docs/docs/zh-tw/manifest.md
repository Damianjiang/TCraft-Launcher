---
title: plugin.json 清單
description: TCraft Launcher 外掛清單的欄位、校驗規則、圖示與封裝形態。
---

# plugin.json 清單

`plugin.json` 是外掛唯一必需的入口檔案，UTF-8 編碼，放在外掛目錄根部，或放在單一 jar / zip 的根目錄（也可在一層子目錄內）。

::: warning 兩種 API
- `api = 1`：桌面 JavaFX 程式外掛，僅電腦版；Android 版辨識為「僅桌面」，不可啟用。
- `api = 2`：可攜宣告式外掛，電腦版與 Android 版均可執行，欄位、限額與動作見 [可攜外掛（API v2）](/zh-tw/portable)。

本頁後續欄位、校驗規則與匯入限制均針對 `api = 1` 程式外掛。
:::

## 欄位（API v1）

| 欄位 | 類型 | 必需 | 說明 |
| --- | --- | --- | --- |
| `id` | string | 是 | 外掛唯一辨識碼，2–64 位，只允許字母、數字、`.`、`_`、`-`，必須以字母或數字開頭 |
| `name` | string | 是 | 顯示名稱，會出現在外掛清單與「更多」左欄 |
| `version` | string | 是 | 版本號，建議語意化版本，如 `1.0.0` |
| `main` | string | 是 | 入口類別完整類名，必須實作 `tcraft.api.TcraftPlugin` |
| `api` | number | 否 | 目標 API 版本，預設 `1`；大於用戶端支援的版本會被拒絕載入 |
| `author` | string | 否 | 作者名，顯示在外掛清單與詳情 |
| `description` | string | 否 | 一句話描述，顯示在外掛詳情 |
| `icon` | string | 否 | 內建圖示名（如 `puzzle`、`star`、`package`），或外掛根目錄內的相對圖片路徑 |
| `thumbnail` | string | 否 | 外掛詳情頁縮圖，外掛根目錄內的相對圖片路徑；也可寫 `preview` |
| `website` | string | 否 | 專案首頁，保留欄位，顯示在詳情 |
| `onInstall` | string[] | 否 | 首次匯入後自動執行的指令名清單，指令必須已在 `onLoad` 中註冊 |

未知欄位會被忽略，方便日後擴充。

## 最小清單

```json
{
  "id": "demo.hello",
  "name": "Hello 外掛",
  "version": "1.0.0",
  "main": "HelloPlugin",
  "api": 1
}
```

## 完整清單

```json
{
  "id": "com.example.stats",
  "name": "遊戲時長統計",
  "version": "2.1.0",
  "author": "Example",
  "description": "記錄每個實例的啟動時長，並在外掛頁面展示排行榜。",
  "icon": "assets/icon.png",
  "thumbnail": "assets/cover.png",
  "main": "com.example.stats.StatsPlugin",
  "website": "https://example.com/tcl-stats",
  "api": 1,
  "onInstall": ["stats.welcome"]
}
```

## 校驗規則（API v1）

啟動器會在載入前檢查：

- `id` 非空且符合命名規則；同一個 `id` 只允許一個外掛，重複時後發現的會標記為「載入失敗」。
- `name`、`version`、`main` 不能為空。
- `api` 不得超過用戶端支援版本（目前為 `1`）。
- `main` 類別必須能被實例化，並實作 `TcraftPlugin`。

任一項失敗，外掛會出現在「更多 → 外掛」並標記為「載入失敗」，詳情中給出具體原因。

`api = 2` 可攜外掛的校驗規則見 [可攜外掛（API v2）](/zh-tw/portable) 與 [權限與動作](/zh-tw/portable#權限與動作)。

## 圖示與縮圖

`icon` 支援兩種寫法：

1. **內建圖示名**：`puzzle`、`star`、`package`、`folder-open`、`power`、`info`、`refresh-cw`、`trash-2`、`triangle-alert` 等。
2. **相對圖片路徑**：相對於外掛根目錄，例如 `icon.png`、`assets/logo.jpg`；目錄外掛與單一 jar 外掛都支援。
   支援 `.png`、`.jpg`、`.jpeg`、`.gif`、`.bmp`、`.webp`，單張圖片不超過 8 MB。

```json
{
  "icon": "assets/icon.png",
  "thumbnail": "assets/cover.png"
}
```

沒有明確宣告時，啟動器會自動尋找：

| 用途 | 自動嘗試的檔名 |
| --- | --- |
| 清單小圖示 | `icon.png`、`icon.jpg`、`icon.jpeg`、`icon.gif`、`icon.webp`、`logo.png` |
| 詳情縮圖 | `thumbnail.png`、`preview.png`、`cover.png`、`icon.png`、`logo.png` |

`thumbnail` 也接受別名 `preview`。圖片路徑不能以 `/` 開頭，也不能包含 `..`；
縮圖只在詳情中展示，不佔用清單列高度。

## 目錄外掛與單一 jar（API v1）

| 形態 | 載入方式 | 說明 |
| --- | --- | --- |
| `plugins/<id>/plugin.json` | 讀取目錄清單，classpath 包含根目錄 `*.jar` 與 `lib/*.jar` | 推薦，方便熱重載與資源檔案 |
| `plugins/<name>.jar` | 從 jar 內讀取 `plugin.json`，classpath 只有這個 jar | 適合純程式外掛 |
| `.zip` / `.jar` 匯入 | 啟動器展開到 `plugins/<id>/`，寫入 `plugin.json` | 使用者一鍵安裝 |

### 匯入限制

API v1 程式外掛：

- 最多 4096 個檔案，解壓後不超過 512 MB。
- 禁止 `../` 路徑穿越。
- 同 `id` 已存在時會提示覆蓋；覆蓋安裝會先卸載舊外掛再刪除舊目錄。

API v2 可攜外掛：zip 壓縮後 ≤ 2 MiB，解壓後 ≤ 2 MiB，檔案數 ≤ 256；禁止可執行檔與路徑穿越。完整規則見 [可攜外掛（API v2）](/zh-tw/portable#套件結構與安裝位置)。

## 依賴 jar

目錄外掛可把依賴放在外掛根目錄或 `lib/`，啟動器會把它們全部加入同一個類別載入器：

```text
plugins/com.example.stats/
├── plugin.json
├── stats.jar
└── lib/
    ├── gson-2.10.1.jar
    └── commons-lang3.jar
```

::: warning
不要把啟動器自帶的 `tcraft.api` 或 JavaFX 打包進外掛，類別載入器會優先使用啟動器提供的版本。
若外掛自帶同名類別，可能產生衝突。依賴第三方函式庫時建議放到 `lib/`，不要 shaded 進入入口 jar。
:::

## 清單版本與更新

外掛更新時遞增 `version`；啟動器按 `id` 判斷是否為同一個外掛。覆蓋安裝後，`.tcl/plugins/.data/<id>/`
中的設定與儲存會保留，卸載外掛時資料目錄也不會自動刪除。
