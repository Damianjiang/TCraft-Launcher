---
title: 啟動器事件與通用外掛標準
description: TCraft 外掛通用標準的事件名稱、酬載欄位、訂閱方式與內建事件清單。
---

# 啟動器事件與通用外掛標準

TCraft Launcher 的外掛事件統一採用 **TCraft 外掛通用標準**（TCraft Plugin Standard，簡稱 **TPS**）。同一套事件名稱、事件封裝與酬載欄位同時適用於電腦版與 Android 版，不再依客戶端世代區分版本。

目前標準識別碼：`tps-2027.1`。

## 標準與平台

- `standard` 識別標準版本，目前只接受 `tps-2027.1`；事件封裝的 `standard` 欄位與外掛清單中的 `standard` 一致。
- `platform` 識別事件來源平台：電腦版為 `desktop`，Android 版為 `android`。
- 事件名稱使用小寫點分隔命名（如 `game.crash`、`instance.content.change`），跨平台保持一致。
- 事件酬載是與語言無關的鍵值對應，只使用字串、數字、布林、清單、對應與 `null`。
- 外掛清單必須宣告 `"standard": "tps-2027.1"`，且標準版本必須受目前啟動器支援。
- 電腦版已實作本頁列出的全部事件。Android 版共用同一標準與事件契約，事件發射將於 Android 端後續版本接入；宣告式可攜外掛無須修改清單即可在兩端重用。

## 事件封裝

所有事件回呼收到的都是同一個 `Event` 封裝，包含下列欄位：

| 欄位 | 類型 | 說明 |
| --- | --- | --- |
| `name` | string | 事件名稱 |
| `standard` | string | 標準版本，目前為 `tps-2027.1` |
| `platform` | string | `desktop` 或 `android` |
| `time` | number | 事件產生時的 Unix 毫秒時間戳 |
| `data` | object | 唯讀資料對應 |

Java 可直接讀取欄位，也可使用輔助方法：

```java
ctx.events().on(LauncherEvents.GAME_CRASH, e -> {
    String instance = e.string("instance");
    int code = e.integer("exitCode", -1);
    long time = e.time();
    String report = e.string("crashReport");
    ctx.log("遊戲崩潰：" + instance + "，退出碼 " + code + "，報告 " + report);
});
```

`Event` 提供 `string(key)`、`bool(key)`、`integer(key, def)`、`longValue(key, def)`、`number(key, def)`、`list(key)`、`data()`、`envelope()`。不存在的鍵會回傳空字串、`false`、預設數字或空清單。

## 訂閱與派發

```java
Consumer<Event> handler = e -> ctx.log("退出碼 " + e.integer("exitCode", -1));

ctx.events().on(LauncherEvents.GAME_EXIT, handler);
ctx.events().once(LauncherEvents.APP_START, e -> ctx.log("啟動完成"));
ctx.events().onAny(e -> ctx.log("任意事件：" + e.name));
ctx.events().off(LauncherEvents.GAME_EXIT, handler);
ctx.events().off(LauncherEvents.APP_START);
ctx.events().offAny(handler);
List<String> names = ctx.events().names();
```

- 回呼在介面主執行緒執行：電腦版為 JavaFX 執行緒，Android 版為主執行緒；耗時或阻塞操作請放到外掛自己的排程器或背景執行緒。
- `onAny` 等同訂閱萬用字元 `*`，接收所有內建事件與外掛自訂事件。
- 事件依註冊順序派發給啟用中的外掛；單一回呼拋出例外只會寫入日誌，不中斷其他外掛。
- 外掛停用、重新載入或卸載時，啟動器自動移除該外掛的全部監聽。
- 外掛之間可用 `ctx.events().emit("myplugin.refresh", data)` 廣播自訂事件，自訂事件使用同一封裝；建議事件名稱帶外掛識別碼前綴。
- 任何內建事件都不包含帳號密碼、存取權杖、重新整理權杖或用戶端權杖。

## 事件清單

### 應用程式、頁面與設定

| 事件 | 酬載欄位 | 觸發時機與說明 |
| --- | --- | --- |
| `app.start` | `version`、`standard`、`platform` | 外掛載入完成、主介面就緒後觸發；外掛載入期間的事件早於它派發 |
| `app.exit` | `version`、`standard`、`platform` | 使用者關閉啟動器、啟動後自動關閉或遊戲結束後自動關閉前觸發 |
| `settings.change` | `key`、`value`、`previous` | 啟動器設定值實際變化時觸發 |
| `data.export` | `path`、`files`、`bytes` | 啟動器資料備份壓縮檔寫入成功後觸發；路徑為最終輸出檔案 |
| `data.import` | `path`、`files`、`bytes` | 匯入包校驗並解壓到待套用目錄後觸發；隨後啟動器會重新啟動套用資料 |
| `page.open` | `page`、`previous` | 頁面提交顯示時觸發；`page` 為頁面鍵，`previous` 為上一個頁面鍵或空字串；同頁重建時兩者相同 |
| `page.close` | `page`、`next` | 切換到不同頁面時觸發；`page` 為離開的頁面鍵，`next` 為目標頁面鍵 |
| `engine.installed` | `version`、`terms`、`projects` | 中文引擎安裝完成並重新載入詞庫後觸發 |

### 實例

| 事件 | 酬載欄位 | 觸發時機與說明 |
| --- | --- | --- |
| `instance.select` | `index`、`previousIndex`、`name`、`version`、`loader` | 目前選中實例發生變化時觸發 |
| `instance.create` | `name`、`version`、`loader`、`loaderVersion`、`folder`，選用 `source`、`action` | 建立、複製或掃描匯入實例後觸發；`action` 可為 `copy`、`import` |
| `instance.update` | `name`、`version`、`loader`、`loaderVersion`、`folder` | 同名實例被更新或整合包覆蓋原實例時觸發 |
| `instance.delete` | `name`、`version`、`folder`，選用 `reason` | 刪除實例時觸發；安裝失敗回滾清理時 `reason` 為 `install_failed` |
| `instance.rename` | `name`、`oldName` | 實例重新命名成功後觸發；`name` 為新名稱 |
| `instance.favorite` | `name`、`favorite` | 實例收藏狀態切換後觸發 |
| `instance.upgrade` | `name`、`fromVersion`、`toVersion`、`loader`、`loaderVersion`、`folder` | 實例升級遊戲版本或載入器成功後觸發 |
| `instance.export` | `name`、`version`、`path`、`format` | 整合包匯出成功後觸發；`format` 為 `zip` 或 `mrpack` |
| `instance.settings.change` | `instance`、`key`、`value`、`previous` | 目前實例的獨立設定值實際變化時觸發 |
| `instance.content.change` | `instance`、`kind`、`action`、`file`、`count`、`enabled` | 實例資源管理啟用、停用或刪除檔案後觸發；`kind` 為資源類型，`action` 為 `toggle`、`enable`、`disable`、`delete`；批次操作的 `file` 為空字串，`enabled` 為操作後的目標狀態 |

### 遊戲啟動與崩潰

| 事件 | 酬載欄位 | 觸發時機與說明 |
| --- | --- | --- |
| `game.launch` | `instance`、`version`、`folder`、`loader`、`loaderVersion`、`server` | 點擊啟動並通過帳戶要求後、真正建立啟動流程前觸發；`server` 為空字串表示單人遊玩 |
| `game.launch.cancelled` | `instance`、`stoppedProcess` | 啟動過程中使用者點擊取消時觸發；`stoppedProcess` 表示是否終止了已建立的程序 |
| `game.launch.failed` | `instance`、`version`、`stage`、`exitCode`、`message` | 啟動拋出例外或遊戲程序在視窗出現前退出時觸發；`stage` 為 `launch` 或 `before_window` |
| `game.started` | `instance`、`version`、`loader`、`loaderVersion`、`folder`、`pid` | 遊戲程序已啟動且視窗就緒，進入執行狀態後觸發 |
| `game.exit` | `instance`、`version`、`exitCode`、`normal`、`stoppedByUser`、`durationMs` | 從執行狀態退出時觸發；`normal` 為退出碼 0 或使用者主動停止，`durationMs` 為從啟動開始到退出的毫秒數 |
| `game.crash` | `instance`、`version`、`stage`、`exitCode`、`reason`、`advice`、`evidence`、`crashReport`、`log`、`message` | 偵測到遊戲異常退出或啟動失敗時觸發；在開啟崩潰日誌視窗前派發，詳見下文 |
| `game.stop` | `instance`、`pid` | 使用者確認強制關閉執行中的遊戲，或在啟動完成前取消並終止已建立的程序時觸發 |

`game.crash` 的酬載說明：

- `stage` 為觸發崩潰報告的階段，例如異常退出階段或視窗出現前退出階段。
- `exitCode` 為程序退出碼，無法取得時為 `-1`。
- `reason` 為崩潰分析命中的第一條原因；未開啟崩潰分析或未命中規則時回退為 `stage`。
- `advice`、`evidence` 為對應建議與證據，可能為空字串。
- `crashReport` 為實例執行目錄下最新 `crash-reports` 檔案的絕對路徑；沒有則為空字串。
- `log` 為啟動器擷取的最近 500 行遊戲原始輸出，總長度截斷到 12000 字元。
- `message` 為崩潰視窗標題文字；完整診斷內容仍由啟動器崩潰視窗顯示。
- 遊戲程序異常退出時，若已進入執行監看，會先觸發 `game.exit` 再觸發 `game.crash`；若在視窗出現前退出，則先觸發 `game.launch.failed` 再觸發 `game.crash`，不會觸發 `game.exit`；啟動階段直接拋出例外只會觸發 `game.launch.failed`。外掛監聽崩潰應優先使用 `game.crash`。

### 帳號

帳號事件皆不攜帶密碼、存取權杖、重新整理權杖或用戶端權杖。`type` 取值：`offline`（離線）、`msa`（微軟正版）、`legacy`（第三方面板站）、`nide`（統一通行證）。

| 事件 | 酬載欄位 | 觸發時機與說明 |
| --- | --- | --- |
| `account.select` | `name`、`uuid`、`type`、`index` | 切換啟動帳號或登入後自動選中帳號時觸發 |
| `account.add` | `name`、`uuid`、`type`、`online` | 新增帳號後觸發；微軟或面板站重複登入既有角色只會更新，不再觸發新增 |
| `account.remove` | `name`、`uuid`、`type`、`index` | 刪除帳號後觸發；若刪除的是目前帳號，隨後還會觸發一次新的 `account.select` |
| `account.login.start` | `type`、`account`、`server` | 線上帳號登入流程開始前觸發；`account` 為登入名稱，`server` 為認證伺服器位址或 `microsoft`；離線帳號直接新增，不觸發此事件 |
| `account.login.success` | `name`、`uuid`、`type`、`online`，選用 `server`、`added` | 登入成功並寫入帳號後觸發；`name` 為遊戲角色名稱，`added` 表示是否新增帳號 |
| `account.login.failed` | `type`、`account`、`reason` | 線上登入失敗時觸發；`reason` 為失敗原因，主動取消不觸發 |
| `account.refresh` | `name`、`success`、`error` | 線上帳號面板重新整理結束後觸發；失敗時 `error` 為錯誤原因 |

### 工作

工作事件在工作狀態寫入後延後到下一個介面影格派發，因此酬載中的 `stage` 與 `error` 已包含呼叫端隨後寫入的最終值。

| 事件 | 酬載欄位 | 觸發時機與說明 |
| --- | --- | --- |
| `task.added` | `id`、`title`、`state`、`progress`、`stage` | 工作加入佇列時觸發 |
| `task.cancel.requested` | `id`、`title` | 使用者或外掛首次請求取消工作時觸發；同一工作只觸發一次 |
| `task.complete` | `id`、`title`、`state`、`progress`、`stage`、`error` | 工作成功完成時觸發；`state` 為 `done` |
| `task.failed` | `id`、`title`、`state`、`progress`、`stage`、`error` | 工作失敗時觸發；`state` 為 `failed` |
| `task.canceled` | `id`、`title`、`state`、`progress`、`stage`、`error` | 工作取消結束時觸發；`state` 為 `canceled` |

### 備份與還原

| 事件 | 酬載欄位 | 觸發時機與說明 |
| --- | --- | --- |
| `backup.create` | `instance`、`name`、`id`、`path`、`files`、`servers`、`remark` | 實例備份壓縮檔建立並寫入中繼資料後觸發 |
| `backup.restore` | `instance`、`name`、`id`、`files`、`servers`、`serversOk`、`serverCount` | 備份還原作業結束後觸發；`serversOk` 表示伺服器清單是否還原成功 |
| `backup.update` | `instance`、`name`、`id`、`remark` | 修改備份名稱或備註後觸發 |
| `backup.delete` | `instance`、`name`、`id`、`path` | 刪除單一託管備份後觸發 |

### 外掛生命週期與錯誤

| 事件 | 酬載欄位 | 觸發時機與說明 |
| --- | --- | --- |
| `plugin.install` | `id`、`name`、`version` | 外掛匯入並完成首次安裝流程後觸發 |
| `plugin.loaded` | `id`、`name`、`version`、`standard`、`portable` | 外掛載入成功並進入啟用狀態後觸發；`portable` 表示是否為可攜外掛 |
| `plugin.enabled` | `id`、`name`、`standard` | 外掛從停用切換為啟用後觸發 |
| `plugin.disabled` | `id`、`name` | 外掛從啟用切換為停用後觸發 |
| `plugin.unloaded` | `id`、`name` | 外掛卸載清理完成後觸發 |
| `plugin.failed` | `id`、`name`、`error` | 外掛載入或啟用失敗時觸發；`error` 為失敗原因 |
| `plugin.reload` | `id`、`name`、`state`、`error` | 外掛重新載入結束後觸發；`state` 為重新載入後的狀態 |
| `plugin.uninstall` | `id`、`name`、`version` | 外掛卸載前觸發 |
| `plugin.error` | `id`、`operation`、`message`，視來源附帶 `page`/`command`/`event` | 外掛頁面渲染失敗、指令執行失敗或可攜外掛事件動作失敗時觸發 |

### 引擎

| 事件 | 酬載欄位 | 觸發時機與說明 |
| --- | --- | --- |
| `engine.installed` | `version`、`terms`、`projects` | 中文引擎安裝完成並完成詞庫載入後觸發；`terms` 為詞條數，`projects` 為專案數 |

## 可攜外掛事件

宣告式可攜外掛在 `plugin.json` 中增加 `events` 陣列即可監聽事件，不需要撰寫程式碼。每個項目包含 `name` 與 `action`，最多 64 條；`name` 支援精確事件名稱或萬用字元 `*`。動作類型、欄位與權限規則和指令、頁面按鈕相同，缺少對應權限會在匯入時被拒絕。

```json
{
  "events": [
    {
      "name": "game.crash",
      "action": {
        "type": "toast",
        "title": "遊戲崩潰",
        "text": "{{event.instance}}：{{event.reason}}（退出碼 {{event.exitCode}}）"
      }
    },
    {
      "name": "instance.content.change",
      "action": {
        "type": "store.set",
        "key": "lastChange",
        "value": "{{event.kind}} / {{event.action}}"
      }
    }
  ]
}
```

- 事件動作裡的範本可使用 <code v-pre>{{event.name}}</code>、<code v-pre>{{event.time}}</code>、<code v-pre>{{event.platform}}</code>、<code v-pre>{{event.standard}}</code>，以及任意酬載鍵 <code v-pre>{{event.&lt;鍵名&gt;}}</code>。
- 上例中的 `toast` 需要 `toast` 權限，`store.set` 需要 `storage` 權限；首次執行時會彈出 TCL 授權框，拒絕則本次動作不執行。
- 可攜外掛事件動作在介面執行緒執行；`http` 等網路動作由啟動器以受限參數請求。
- 完整欄位、限額與動作表見 [可攜外掛](/zh-tw/portable)。

## 跨平台約定

- 事件名稱、`data` 鍵名、布林與數字語意在電腦版與 Android 版保持一致；平台差異只透過 `platform` 欄位與平台能力表呈現。
- Android 版目前只定義並沿用同一標準與事件清單，事件發射將於 Android 端後續接入；接入前可攜外掛不會收到 Android 端尚未實作的事件。
- 外掛應依事件名稱與欄位名稱相容未知附加欄位，不要依賴酬載的序列化順序。
- 涉及本機路徑的欄位在桌面回傳本機路徑字串；Android 端將來回傳應用程式可存取路徑。
- 外掛檢查目前標準版本可使用 `PluginContext.STANDARD`、`ctx.standardVersion()` 或 `e.standard()`。
