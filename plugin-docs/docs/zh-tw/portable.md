---
title: 可攜外掛（TPS 宣告式）
description: TCraft Launcher 電腦版與 Android 版共用的宣告式外掛套件，2 MiB 上限、權限宣告。
---

# 可攜外掛（TPS 宣告式）

可攜外掛是純宣告式套件，不含可執行程式碼，電腦版與 Android 版依同一套 TCraft 外掛通用標準（TPS，目前 `tps-2027.1`）的欄位、限額與文案渲染。

## 標準與套件形態

清單必須宣告 `"standard": "tps-2027.1"`：含 `main` 的套件按程式外掛載入，不含 `main` 的套件按宣告式可攜外掛載入。

| 形態 | 識別方式 | 可用端 |
| --- | --- | --- |
| 桌面 JavaFX 程式外掛 | `standard` + `main` | 僅電腦版，Android 版辨識為「僅桌面」，不可啟用 |
| 可攜宣告式外掛 | `standard` 且無 `main` | 電腦版與 Android 版均可安裝、啟用、停用、刪除 |

可攜外掛不得出現 `.jar`、`.class`、`.exe`、`.dll`、`.so`、`.bat`、`.sh` 等可執行檔案，只允許宣告式動作。

## 套件結構與安裝位置

```text
<id>.zip
├── plugin.json          # 必需，UTF-8
├── pages/home.json      # 頁面檔案，路徑由 plugin.json 指定
└── assets/icon.png      # 選用圖片，只允許相對路徑
```

安裝後目錄結構雙端一致，根目錄不同：

```text
plugins/<id>/plugin.json
plugins/<id>/pages/*.json
plugins/<id>/assets/*
plugins/.data/<id>/store.properties   # 鍵值儲存
```

- 電腦版根目錄為 `<tcl>/plugins/`，Android 版根目錄為 `filesDir/plugins/`。
- 刪除外掛時刪除 `plugins/<id>`，保留 `.data/<id>`。
- 禁止路徑穿越、絕對路徑、`..`、符號連結、重名項目。
- zip 內允許一層前綴目錄，匯入時自動剝除。

## 限額

| 項目 | 上限 |
| --- | --- |
| zip 壓縮後大小 | ≤ 2 MiB（2,097,152 位元組） |
| 解壓後總大小 | ≤ 2 MiB（2,097,152 位元組） |
| 檔案數 | ≤ 256 |

雙端使用同一組常數，超出即拒絕匯入。

## plugin.json 欄位

```json
{
  "id": "dev.portable.demo",
  "name": { "zh_CN": "便携示例", "zh_TW": "可攜範例", "en": "Portable Demo" },
  "version": "1.0.0",
  "author": "TCraftLauncher 開發組",
  "description": { "zh_CN": "演示便携插件", "zh_TW": "示範可攜外掛", "en": "Portable plugin demo" },
  "standard": "tps-2027.1",
  "icon": "assets/icon.png",
  "permissions": ["storage", "clipboard", "openlink", "toast"],
  "pages": [
    { "id": "home", "title": { "zh_CN": "示例", "zh_TW": "範例", "en": "Demo" }, "file": "pages/home.json" }
  ],
  "commands": [
    { "name": "demo.hello", "description": { "zh_CN": "打招呼", "zh_TW": "問候", "en": "Say hello" }, "action": { "type": "toast", "text": "Hello" } }
  ],
  "events": [
    { "name": "game.crash", "action": { "type": "toast", "title": "遊戲崩潰", "text": "{{event.instance}}：{{event.reason}}" } }
  ]
}
```

| 欄位 | 必需 | 規則 |
| --- | --- | --- |
| `id` | 是 | 2–64 位，`[A-Za-z0-9][A-Za-z0-9._-]*`，全域唯一 |
| `name` | 是 | 字串或三語物件；物件缺少 `zh_CN` 時取任一非空欄 |
| `version` | 是 | 非空，建議語意化版本 |
| `standard` | 是 | 必須為 `tps-2027.1` |
| `main` | 禁止 | 可攜外掛不得出現 `main`，出現即按程式外掛校驗 |
| `author` | 否 | 預設 `TCraftLauncher 開發組` |
| `description` | 否 | 支援三語物件 |
| `icon` | 否 | 相對圖片路徑（png/jpg/jpeg/webp/gif）；電腦版另接受內建圖示名 |
| `permissions` | 否 | 取值見下文，預設為空 |
| `pages` | 是 | 1–8 個，`id` 符合 `[a-z0-9][a-z0-9._-]{0,31}`，`file` 必須在套件內 |
| `commands` | 否 | 0–16 個，`name` 符合 `[a-z0-9][a-z0-9._-]{0,63}`，全域唯一 |
| `events` | 否 | 0–64 個，`name` 為事件名稱或 `*`，`action` 為宣告式動作；完整事件表見 [啟動器事件](/zh-tw/events) |

## 三語物件規則

三語物件只認 `zh_CN`、`zh_TW`、`en` 三個鍵。

解析順序：目前語言 → `zh_CN` → 任一非空欄 → 空字串。

電腦版語言模式 `0=簡中 1=英文 2=繁中`，Android 版 `Lang.activeMode()` 同義。

## 頁面 JSON

```json
{
  "title": { "zh_CN": "服务器状态", "zh_TW": "伺服器狀態", "en": "Server status" },
  "subtitle": { "zh_CN": "来源：示例接口", "zh_TW": "來源：範例介面", "en": "Source: example endpoint" },
  "source": { "url": "https://example.com/status.json" },
  "refresh": 300,
  "widgets": [
    { "type": "heading", "text": { "zh_CN": "今天", "zh_TW": "今日", "en": "Today" }, "subtitle": { "zh_CN": "数据每 5 分钟刷新", "zh_TW": "資料每 5 分鐘重新整理", "en": "Data refreshes every 5 minutes" } },
    { "type": "text", "text": { "zh_CN": "在线人数：{{source.players.online}}", "zh_TW": "線上人數：{{source.players.online}}", "en": "Players online: {{source.players.online}}" }, "tone": "muted" },
    { "type": "stats", "items": [
      { "label": { "zh_CN": "在线", "zh_TW": "線上", "en": "Online" }, "value": "{{source.players.online}}" },
      { "label": { "zh_CN": "版本", "zh_TW": "版本", "en": "Version" }, "value": "{{source.version}}" }
    ]},
    { "type": "buttons", "items": [
      { "label": { "zh_CN": "刷新", "zh_TW": "重新整理", "en": "Refresh" }, "style": "primary", "action": { "type": "refresh" } },
      { "label": { "zh_CN": "打开官网", "zh_TW": "開啟官網", "en": "Open website" }, "action": { "type": "open", "url": "https://example.com" } }
    ]}
  ]
}
```

頁面欄位：

- `title` / `subtitle`：選用，三語物件或字串。
- `source`：選用，HTTP GET 資料來源；有 `source` 時頁面必須宣告 `network` 權限。
- `refresh`：選用，自動重新整理秒數；`0` 表示關閉，非 0 時最小 `60`。
- `widgets`：1–200 個，巢狀深度 ≤ 5。

### 控制項表

| type | 欄位 | 說明 |
| --- | --- | --- |
| `heading` | `text`、`subtitle?` | 頁內大標題 |
| `text` | `text`、`tone?`（`normal`/`muted`/`accent`/`danger`）、`size?`（11–24） | 段落，自動換行 |
| `card` | `title?`、`widgets` | 卡片容器，內嵌控制項 |
| `stats` | `items[{label, value}]` | 兩欄指標，最多 6 項 |
| `list` | `source`、`item{title, subtitle?, badge?}`、`empty?` | `source` 指向 JSON 陣列，最多顯示 50 項 |
| `buttons` | `items[{label, style?, action}]` | `style`：`normal`/`primary`/`danger`；一行內自動換行 |
| `image` | `src`、`height?`（40–240） | 套件內相對圖片；單張 ≤ 512 KiB |
| `input` | `id`、`hint?`、`initial?`、`submit?`（動作） | 單行輸入，`id` 符合 `[a-z0-9_]{1,32}` |
| `divider` | 無 | 分隔線 |
| `space` | `height?`（4–40） | 垂直留白 |

## 模板佔位

字串欄位支援 <code v-pre>{{...}}</code> 佔位，渲染前替換；未知路徑替換為空字串。

- <code v-pre>{{source.a.b}}</code> / <code v-pre>{{source.0.name}}</code>：頁面 `source` 回傳的 JSON，按點路徑取值。
- <code v-pre>{{body}}</code>：`source` 原始回應文字，截斷 4096 字元。
- <code v-pre>{{store.key}}</code>：外掛儲存值。
- <code v-pre>{{input.id}}</code>：目前頁面輸入框的值。
- <code v-pre>{{plugin.name}}</code>、<code v-pre>{{plugin.version}}</code>、<code v-pre>{{launcher.version}}</code>。
- <code v-pre>{{event.name}}</code>、<code v-pre>{{event.time}}</code>、<code v-pre>{{event.platform}}</code>、<code v-pre>{{event.standard}}</code>：僅事件動作內可用。
- <code v-pre>{{event.鍵名}}</code>：事件酬載中的對應欄位，例如 <code v-pre>{{event.instance}}</code>、<code v-pre>{{event.reason}}</code>。

數字、布林按原樣轉字串，`null` 與缺失為空字串；單欄替換結果最長 2000 字元。

## 權限與動作

權限固定五種：`network`、`storage`、`clipboard`、`openlink`、`toast`。

| 動作 type | 欄位 | 必需權限 |
| --- | --- | --- |
| `toast` | `title?`、`text`、`style?`（`info`/`error`） | `toast` |
| `copy` | `text` | `clipboard` |
| `open` | `url` | `openlink` |
| `goto` | `page` | 無 |
| `refresh` | `page?`（預設目前頁） | 無 |
| `store.set` | `key`、`value` | `storage` |
| `store.clear` | `key?`（預設清空） | `storage` |
| `http` | `url`、`method?`（`GET`/`POST`）、`body?`、`store?`、`refresh?`、`page?` | `network`（`store?` 另需 `storage`） |

靜態校驗：頁面 `source`、控制項動作、指令動作與事件動作中出現的動作類型，所需權限必須已在 `permissions` 宣告；缺少即拒絕匯入，錯誤文案帶權限名。未知動作類型也拒絕匯入。

執行授權：電腦版第一次執行需要權限的動作，或開啟帶 `source` 的頁面時，會彈出 TCL 授權框；選「允許」記住目前外掛版本，選「拒絕」阻斷該操作，更新版本後會重新詢問。可在「更多 → 外掛」詳情查看各權限狀態並「重設權限」。未授權的 <code v-pre>{{store.key}}</code> 顯示為空字串；自動重新整理只在已授權時請求網路。

## 事件動作

`events` 陣列中的每一項在符合的事件到來時執行 `action`，動作類型與上表一致，在介面執行緒執行；失敗會寫入日誌並觸發 `plugin.error`（`operation` 為 `event.action`）。完整事件名稱、酬載欄位與範例見 [啟動器事件與通用外掛標準](/zh-tw/events)。

## 雙端行為差異

| 行為 | 電腦版 | Android 版 |
| --- | --- | --- |
| 辨識程式外掛 | 宣告 `standard` 且含 `main` | 顯示「僅桌面」，禁止啟用 |
| 辨識可攜外掛 | 宣告 `standard` 且無 `main` | 同左 |
| 匯入 `zip` | 檔案選擇器 / 拖入 | 系統檔案選擇器（`application/zip`、`application/octet-stream`） |
| 匯入前預覽 | 名稱、版本、辨識碼、格式、權限、覆蓋提示 | 同 `id` 已存在時提示覆蓋，不顯示詳細資訊 |
| 管理操作 | 啟用 / 停用 / 刪除 / 查看指令 | 同左 |
| 頁面入口 | 「更多」左欄，鍵 `plugin:<pluginId>:<pageId>` | 「外掛」分區左欄，同一鍵格式 |
| 指令 | 全域指令表，外掛詳情可執行 | 外掛詳情列出，點「執行」執行動作 |
| 儲存 | `.data/<id>/store.properties` | 同路徑（Properties 格式） |
| 語言 | `Lang.mode` 0/1/2 | `Lang.activeMode()` 0/1/2 |

頁面鍵為 `plugin:<pluginId>:<pageId>`。

## 匯入、啟用、停用、刪除

- 匯入：每次最多匯入一個外掛套件；桌面版匯入前預覽名稱、版本、辨識碼、格式與權限；同 `id` 已存在時提示覆蓋。覆蓋安裝先卸載舊外掛，再替換外掛目錄。
- 啟用：在外掛詳情切換為啟用，註冊頁面與指令。
- 停用：卸載頁面與指令，保留儲存。
- 刪除：刪除 `plugins/<id>`，保留 `.data/<id>` 中的儲存。

## 儲存與網路限制

執行期限制雙端一致：

- `open` 只接受 `https://` 或 `http://`；其它協定、含帳號密碼的 URL 拒絕。
- `http`：只允許 http/https，連線逾時 8 秒，讀取逾時 15 秒，回應 ≤ 512 KiB，最多跟隨 3 次重新導向；請求標頭 `User-Agent: TCraft-Launcher/<launcher version>`；不落盤。
- `store` 單外掛總量 ≤ 64 KiB，超出時顯示「外掛儲存已滿」，不覆蓋舊值。
- `source` 失敗不阻斷頁面渲染：頁面顯示控制項原樣文字，錯誤以 toast 或狀態列提示「網路請求失敗」。

## 常見錯誤

| 提示 | 原因 |
| --- | --- |
| 外掛套件超過 2MB 上限 | zip 壓縮後超過 2,097,152 位元組 |
| 解壓後超過 2MB 上限 | 解壓後總大小超過 2,097,152 位元組 |
| 外掛套件檔案過多 | 檔案數超過 256 |
| 外掛套件包含不允許的檔案類型 | 出現可執行檔或禁止的副檔名 |
| 頁面檔案缺失 | `pages.file` 指向的檔案不在套件內 |
| 頁面格式無效 | 頁面 JSON 結構或欄位不合法 |
| 未宣告權限： | 動作所需權限未寫入 `permissions` |
| 權限被拒絕 | 使用者拒絕授權，或目前外掛版本未授權該權限 |
| 不允許的動作： | 動作類型未知 |
| 外掛儲存已滿 | 儲存總量超過 64 KiB |
| 不允許的位址 | URL 協定或內容被拒絕 |
| 請求逾時 | 連線或讀取逾時 |

介面與限制以用戶端實際版本為準。
