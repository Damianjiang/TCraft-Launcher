---
title: 網路、系統與桌面能力
description: 把外掛需求對應到 TCraft Launcher API，含網路、程序、檔案、系統與桌面範例。
---

# 網路、系統與桌面能力

這一頁是“我想讓外掛做什麼，應該呼叫哪個 API”的速查表。所有方法簽名以 [API 參考](/zh-tw/api) 為準。

::: danger 權限邊界
外掛執行在啟動器程序內，擁有和啟動器相同的檔案、網路、子程序和桌面權限，沒有沙箱。
只安裝可信來源的外掛；外掛在執行刪除、指令、鍵鼠操作或上傳資料前必須自行確認。
:::

## 先記住三條規則

1. **UI 執行緒只做 UI。** `onLoad`、頁面 builder、按鈕和指令回呼都在 JavaFX 執行緒；網路、檔案、程序、截圖放 `ctx.scheduler().async(...)`。
2. **UI 更新回主執行緒。** 背景執行緒不能直接改控制項，統一用 `ctx.scheduler().ui(...)`。
3. **外掛資源自動回收。** 排程器、WebSocket、TCP、UDP 和子程序會在停用/重新載入時關閉；外掛自己建立的執行緒仍要在 `onDisable` 裡停止。

## 需求到 API 的對映

| 想做的事 | 呼叫的 API |
| --- | --- |
| 調 OpenAI / 自建大模型介面 | `ctx.network().post(url, json, headers)` |
| 下載檔案、顯示進度 | `ctx.network().download(url, path, (read, total) -> ...)` |
| 連線即時服務 | `ctx.network().websocket(...)` / `ctx.network().tcp(...)` |
| 讀寫設定、日誌、截圖 | `ctx.files()`、`ctx.dataDir()` |
| 執行 `ipconfig`（Windows）或 `uname`（macOS/Linux）、`git`、指令碼 | `ctx.processes().run(command, Duration.ofSeconds(30))` |
| 啟動外部程式 | `ctx.processes().start(command)` |
| 讀取系統、Java、記憶體資訊 | `ctx.system()` |
| 複製/貼上文字 | `ctx.system().clipboard()` / `ctx.system().clipboard(text)` |
| 開啟網頁/資料夾/檔案 | `ctx.system().openUrl(url)` / `ctx.system().open(path)` |
| 截圖 | `ctx.desktop().screenshot(path)` |
| 移動滑鼠、點選、輸入 | `ctx.desktop().mouseMove/click/typeText/combo` |
| 定時/輪詢/背景任務 | `ctx.scheduler().delay/repeat/async` |
| 解析模型傳回的 JSON | `ctx.json().parse(text)` |
| 選擇並啟動 Minecraft 實例 | `ctx.launcher().select(...)` / `ctx.launcher().launch()` |
| 在外掛之間廣播狀態 | `ctx.events().emit(name, map)` |

## 網路請求

```java
ctx.scheduler().async(() -> {
    try {
        String body = ctx.json().stringify(Map.of(
                "model", "gpt-4o-mini",
                "messages", List.of(Map.of("role", "user", "content", "你好"))));
        Map<String, String> headers = Map.of(
                "Authorization", "Bearer " + key,
                "Content-Type", "application/json");
        String response = ctx.network().post(endpoint, body, headers);
        Object json = ctx.json().parse(response);
        ctx.scheduler().ui(() -> output.setText(response));
    } catch (Exception e) {
        ctx.scheduler().ui(() -> ctx.dialogs().error("請求失敗", e.getMessage()));
    }
});
```

`post` 預設 30 秒逾時；下載預設 5 分鐘。`request` 支援任意 HTTP 方法，但 URL 只允許 `http/https`。
WebSocket 只允許 `ws/wss`。

## 執行指令並拿到輸出

```java
ctx.scheduler().async(() -> {
    String command = ctx.system().isWindows() ? "ipconfig" : "uname";
    var result = ctx.processes().run(command, Duration.ofSeconds(20));
    String text = result.stdout + result.stderr;
    ctx.scheduler().ui(() -> output.setText(text));
});
```

`run(String)` 在 Windows 走 `cmd.exe /c`，macOS/Linux 走 `/bin/sh -c`；`run(List<String>)` 不經過 shell。
`Result` 有 `exitCode`、`stdout`、`stderr`、`timedOut`、`durationMs` 和 `success()`。
輸出在 macOS/Linux 按 UTF-8 解碼，Windows 按 `native.encoding` 解碼。

::: warning
不要把使用者輸入直接拼進 shell 指令。需要引數化時用 `start(List.of("git", "status"))` 這類指令列表，
或先做白名單校驗。外掛擁有完整程序權限，指令注入會影響整臺電腦。
:::

## 檔案與資料目錄

```java
Path data = ctx.dataDir();                  // .tcl/plugins/.data/<id>
ctx.files().createDirectories(data);
ctx.files().writeText(data.resolve("config.json"), json);
String saved = ctx.files().readText(data.resolve("config.json"));
```

`ctx.files().deleteRecursive(path)` 會刪除整棵樹，不跟隨符號連結；執行前必須確認路徑在
`ctx.dataDir()` 或使用者明確選擇的位置內。

`ctx.dialogs().chooseFile(...)`、`chooseFiles(...)`、`saveFile(...)`、`chooseFolder(...)`
會開啟系統原生選擇器，取消傳回 `null` 或空列表。

## 系統資訊與剪貼簿

```java
String info = ctx.system().osName() + " " + ctx.system().arch()
        + " / Java " + ctx.system().javaVersion()
        + " / " + ctx.system().cpuCores() + " cores";
ctx.system().clipboard(info);
ctx.system().notify("系統資訊", "已複製到剪貼簿");
```

`SystemInfo` 還提供 `env()`、`property()`、`home()`、`workingDir()`、`tempDir()`、`maxMemory()`、
`freeMemory()`、`openUrl()`、`open()`、`openFolder()`、`beep()`。

## 截圖、滑鼠和鍵盤

桌面控制依賴圖形會話；無顯示器、部分 Linux X11（缺 XTEST）和受限 Wayland 會話可能直接失敗。
外掛應在 `try/catch` 中執行，並在失敗時提示使用者換到有桌面的環境。

```java
ctx.dialogs().confirmDanger("桌面操作", "將移動滑鼠並輸入文字，是否繼續？", () -> {
    ctx.scheduler().async(() -> {
        ctx.desktop().screenshot(ctx.dataDir().resolve("screen.png"));
        ctx.desktop().click(400, 300);
        ctx.desktop().typeText("hello");
        ctx.desktop().combo(ctx.system().isMac() ? "META" : "CTRL", "S");
        ctx.scheduler().ui(() -> ctx.toast("完成", "桌面操作已執行"));
    });
});
```

按鍵名支援 `ENTER`、`TAB`、`ESC`、`SPACE`、`BACKSPACE`、`DELETE`、方向鍵、`HOME`、`END`、
`PAGEUP`、`PAGEDOWN`、`CTRL`、`SHIFT`、`ALT`、`META`、`F1`–`F12`，以及單個字元。
macOS 的 Command 鍵用 `META`，複製/貼上等組合鍵不要固定寫 `CTRL`。
`typeText` 對小寫字母、數字、空格、Tab 和換行直接按鍵；大寫、標點、中文等走剪貼簿貼上，
並在完成後恢復原剪貼簿文字。

## 背景任務與輪詢

```java
ctx.scheduler().delay(Duration.ofSeconds(2), () -> ctx.log("兩秒後執行"));
ctx.scheduler().repeat(Duration.ofSeconds(30), () -> {
    // 輪詢介面或檢查檔案
});
ctx.scheduler().ui(() -> label.setText("回到 UI 執行緒"));
```

外掛停用/重新載入時排程器自動 `shutdownNow`，重複任務不需要手動取消。

## 啟動器實例與啟動

```java
for (var instance : ctx.launcher().instances()) {
    ctx.log(instance.index() + " " + instance.name() + " / " + instance.version());
}
ctx.launcher().select("1.20.1");
ctx.scheduler().ui(() -> ctx.launcher().launch());
```

`select` 會儲存選擇並重新整理介面；`launch` 會走正常登入、記憶體檢查和啟動進度流程。

## 外掛間事件

```java
ctx.events().emit("aidesk.status", Map.of("state", "ready", "count", 3));
ctx.events().on("aidesk.status", event -> {
    ctx.log(event.string("state") + " " + event.integer("count", 0));
});
```

自訂事件會廣播給所有已啟用外掛，包括髮送者自己。事件名建議加外掛 id 字首。

## 目前沒有開放的能力

- 沒有安全沙箱、權限對話框或網路域名白名單；外掛和啟動器同權限。
- 沒有 FXML / WebView 模組，預設只載入 `javafx.controls`、`javafx.graphics`、`javafx.media`。
- 沒有提權 API；需要管理員權限的操作由外掛啟動的系統程序自行處理。
- 沒有外掛市場線上安裝協議；目前透過 zip 匯入或目錄複製。
