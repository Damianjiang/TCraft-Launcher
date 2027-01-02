---
title: API 參考
description: TCraft Launcher JavaFX 程式外掛 API（TCraft 外掛通用標準）：頁面、指令、網路、檔案、程序、桌面與啟動器整合。
---

# API 參考

::: warning TCraft 外掛通用標準（TPS）
本頁描述 TCraft 外掛通用標準 `tps-2027.1` 下的 JavaFX 程式外掛介面。程式外掛僅電腦版可用；Android 端辨識為「僅桌面」，不可啟用。電腦版與 Android 版共用的宣告式外掛見 [可攜外掛](/zh-tw/portable)，完整事件清單見 [啟動器事件](/zh-tw/events)。
:::

外掛 API 位於 `tcraft.api` 包，標準版本常數為 `Protocol.VERSION`（目前 `tps-2027.1`），外掛可透過 `PluginContext.STANDARD` 或 `ctx.standardVersion()` 取得目前標準版本。外掛編譯時只需要 `TCraftLauncher-<版本>.jar`（如 `TCraftLauncher-1.4.10.jar`）和 JavaFX 17。

```java
import tcraft.api.*;
```

::: tip 穩定性
`tcraft.api` 下的類是穩定介面。`tcraft` 包下的其他類屬於啟動器內部實現，外掛可以讀取但不保證長期不變；
長期功能請優先使用 `ctx` 暴露的方法。
:::

::: warning 執行緒模型
生命週期、頁面、按鈕、指令、對話框和事件回呼都在 **JavaFX Application Thread** 執行。
`network()`、`files()`、`processes()`、`desktop()` 中的阻塞方法不要直接放在這些回呼裡；
用 `ctx.scheduler().async(...)` 轉到背景，再用 `ctx.scheduler().ui(...)` 回到介面執行緒。
:::

## 能力總表

| 入口 | 傳回型別 | 用途 |
| --- | --- | --- |
| `ctx.ui()` | `Ui` | 頁面、標題欄/首頁/工具/懸浮按鈕、開啟內建頁 |
| `ctx.commands()` | `Commands` | 註冊指令、執行指令、列出指令 |
| `ctx.dialogs()` | `Dialogs` | 訊息、確認、輸入、檔案/目錄選擇 |
| `ctx.storage()` | `Storage` | 外掛私有鍵值儲存 |
| `ctx.events()` | `Events` | 啟動器事件、外掛間事件廣播 |
| `ctx.network()` | `Network` | HTTP、WebSocket、TCP、UDP |
| `ctx.files()` | `Files` | 文字/位元組讀寫、遍歷、複製、移動、刪除、zip |
| `ctx.system()` | `SystemInfo` | 系統資訊、環境變數、剪貼簿、開啟檔案/網址 |
| `ctx.processes()` | `Processes` | 執行指令、擷取 stdout/stderr、逾時 |
| `ctx.desktop()` | `Desktop` | 截圖、滑鼠、鍵盤、組合鍵 |
| `ctx.scheduler()` | `Scheduler` | 背景任務、延遲、週期任務、UI 執行緒排程 |
| `ctx.json()` | `Json` | JSON 解析、序列化、取值 |
| `ctx.launcher()` | `Launcher` | 實例列表、選擇實例、啟動遊戲 |
| `ctx.stage()` | `Stage` | 主視窗 Stage |
| `ctx.log()` / `ctx.toast()` | `void` | 寫日誌 / 彈啟動器通知 |

## 生命週期

入口類實現 `tcraft.api.TcraftPlugin`。

| 方法 | 呼叫時機 | 說明 |
| --- | --- | --- |
| `onLoad(PluginContext ctx)` | 外掛載入時 | 註冊頁面、按鈕、指令、事件；異常會導致載入失敗 |
| `onEnable()` | 手動從停用切到啟用 | 啟動器啟動時不會呼叫 |
| `onDisable()` | 停用、重新載入、刪除、退出前 | 釋放資源；之後類載入器關閉 |
| `onInstall(PluginContext ctx)` | 首次匯入後 | 寫預設設定、彈歡迎頁 |
| `onUninstall(PluginContext ctx)` | 刪除外掛前 | 清理外部資料；`.data/<id>` 保留 |

```java
public class MyPlugin implements TcraftPlugin {
    private PluginContext ctx;

    @Override
    public void onLoad(PluginContext ctx) throws Exception {
        this.ctx = ctx;
        ctx.log("loaded");
    }

    @Override
    public void onDisable() {
        // Only clean up the plugin's own external resources; the launcher stops schedulers, connections and child processes.
    }
}
```

## PluginContext

| 成員 | 傳回 | 說明 |
| --- | --- | --- |
| `info()` | `PluginInfo` | 清單資訊快照 |
| `id()` / `name()` / `version()` | `String` | 清單欄位 |
| `launcherVersion()` | `String` | 目前啟動器版本 |
| `standardVersion()` | `String` | 目前外掛標準 `tps-2027.1`，與 `PluginContext.STANDARD` 同值 |
| `dataDir()` | `Path` | `.tcl/plugins/.data/<id>/` |
| `ui()` | `Ui` | 介面擴充套件 |
| `commands()` | `Commands` | 指令註冊與執行 |
| `dialogs()` | `Dialogs` | 對話框、輸入、檔案選擇 |
| `storage()` | `Storage` | 鍵值儲存 |
| `events()` | `Events` | 事件訂閱與廣播 |
| `network()` | `Network` | 網路能力 |
| `files()` | `Files` | 檔案能力 |
| `system()` | `SystemInfo` | 系統能力 |
| `processes()` | `Processes` | 程序能力 |
| `desktop()` | `Desktop` | 桌面控制 |
| `scheduler()` | `Scheduler` | 背景排程 |
| `json()` | `Json` | JSON 工具 |
| `launcher()` | `Launcher` | 實例與啟動 |
| `stage()` | `Stage` | 主視窗 |
| `log(String)` | `void` | 寫 `.tcl/log/launcher.log` |
| `toast(title, message)` | `void` | 啟動器通知 |
| `run(command, args)` | `void` | 以目前外掛身份執行指令 |
| `close()` | `void` | 由啟動器呼叫；外掛通常不需要手動呼叫 |

## Network

`ctx.network()` 提供 HTTP、WebSocket、TCP 和 UDP。所有方法都是阻塞的，除非明確標註。

| 方法 | 傳回 | 說明 |
| --- | --- | --- |
| `get(url)` | `String` | GET，UTF-8 文字，30 秒逾時 |
| `get(url, headers)` | `String` | GET，帶請求頭 |
| `post(url, body)` | `String` | POST，預設 `application/json` |
| `post(url, body, headers)` | `String` | POST，帶請求頭 |
| `postForm(url, fields)` | `String` | 表單 POST，自動 URL 編碼 |
| `request(method, url, headers, body)` | `String` | 任意方法，預設 JSON Content-Type |
| `request(method, url, headers, body, contentType)` | `String` | 任意方法，自訂 Content-Type |
| `download(url, target)` | `Path` | 下載到檔案，自動建父目錄 |
| `download(url, target, progress)` | `Path` | 進度回呼 `(read, total)` |
| `bytes(url)` | `byte[]` | 讀取二進位制，最大 64 MiB |
| `websocket(url, onText, onError)` | `WebSocketSession` | 建立 WebSocket |
| `websocket(url, onText, onError, onClose)` | `WebSocketSession` | 額外接收關閉原因 |
| `tcp(host, port)` / `tcp(host, port, timeoutMs)` | `TcpConnection` | TCP 客戶端 |
| `udp()` / `udp(localPort)` | `UdpSocket` | UDP 套接字 |
| `close()` | `void` | 關閉該外掛開啟的全部連線 |

```java
String json = ctx.network().get("https://example.com/api");
String reply = ctx.network().post(
        "https://api.example.com/chat",
        "{\"message\":\"你好\"}",
        java.util.Map.of("Authorization", "Bearer " + token));
ctx.network().download(
        "https://example.com/file.zip",
        ctx.dataDir().resolve("file.zip"),
        (read, total) -> ctx.log("下載 " + read + "/" + total));
```

### WebSocketSession / TcpConnection / UdpSocket

`WebSocketSession`：`send(String)`、`isOpen()`、`close()`。

`TcpConnection`：`readLine()`、`readAll(maxBytes)`、`write(String)`、`writeLine(String)`、
`setReadTimeout(ms)`、`isOpen()`、`close()`。

`UdpSocket`：`send(host, port, text)`、`receive(timeoutMs)`、`localPort()`、`close()`；
`receive` 傳回 `Network.Packet`，欄位為 `host`、`port`、`text`。

```java
var ws = ctx.network().websocket("wss://example.com/ws",
        text -> ctx.log("收到 " + text),
        error -> ctx.log("WebSocket 錯誤 " + error));
ws.send("hello");
```

## Files

`ctx.files()` 封裝 `java.nio.file`，路徑使用 `Path`。

| 方法 | 傳回 | 說明 |
| --- | --- | --- |
| `readText(path)` / `readText(path, charset)` | `String` | 讀取文字 |
| `readLines(path)` | `List<String>` | 讀取所有行 |
| `writeText(path, text)` | `void` | 寫入 UTF-8，自動建父目錄 |
| `writeLines(path, lines)` | `void` | 寫入多行 |
| `appendText(path, text)` | `void` | 追加文字 |
| `readBytes(path)` / `writeBytes(path, data)` | `byte[]` / `void` | 二進位制讀寫 |
| `exists(path)` / `isDirectory(path)` / `isRegularFile(path)` | `boolean` | 型別判斷 |
| `list(directory)` | `List<Path>` | 列一層，按檔名排序 |
| `walk(directory, maxDepth)` | `List<Path>` | 遞迴遍歷 |
| `createDirectories(path)` / `createFile(path)` | `Path` | 建立目錄/檔案 |
| `size(path)` | `long` | 檔案大小 |
| `lastModified(path)` / `setLastModified(path, instant)` | `Instant` / `void` | 修改時間 |
| `copy(source, target, replace)` | `void` | 檔案或目錄複製 |
| `move(source, target, replace)` | `void` | 移動 |
| `delete(path)` | `boolean` | 刪除單檔案/空目錄 |
| `deleteRecursive(path)` | `void` | 刪除整棵樹，不跟隨符號連結 |
| `tempFile(prefix, suffix)` / `tempDirectory(prefix)` | `Path` | 系統臨時目錄 |
| `zip(source, zipFile)` / `unzip(zipFile, target)` | `void` | 壓縮/解壓；解壓有路徑穿越和 2 GiB 上限檢查 |

## SystemInfo

| 方法 | 傳回 | 說明 |
| --- | --- | --- |
| `osName()` / `osVersion()` / `arch()` | `String` | 作業系統資訊 |
| `javaVersion()` / `javaVendor()` | `String` | Java 資訊 |
| `launcherVersion()` | `String` | 啟動器版本 |
| `userName()` / `hostName()` | `String` | 目前使用者/主機名 |
| `home()` / `workingDir()` / `tempDir()` / `dataDir()` | `Path` | 常用目錄 |
| `cpuCores()` | `int` | CPU 核心數 |
| `maxMemory()` / `totalMemory()` / `freeMemory()` | `long` | 堆記憶體 |
| `env(name)` / `env()` | `String` / `Map` | 環境變數 |
| `property(key)` | `String` | JVM 屬性 |
| `isWindows()` / `isMac()` / `isLinux()` | `boolean` | 平臺判斷 |
| `openUrl(url)` | `boolean` | 瀏覽器開啟 http(s) |
| `open(path)` / `openFolder(path)` | `boolean` | 系統預設程式開啟 |
| `clipboard()` / `clipboard(text)` | `String` / `void` | 讀寫系統剪貼簿 |
| `notify(title, message)` / `beep()` | `void` | 通知/提示音 |

## Processes

`ctx.processes()` 用於執行外部程式。`run` 會阻塞，放在 `ctx.scheduler().async(...)` 裡。

| 方法 | 傳回 | 說明 |
| --- | --- | --- |
| `start(commandLine)` | `Process` | 透過 `cmd.exe /c` 或 `/bin/sh -c` 啟動 |
| `start(command)` | `Process` | 直接啟動指令列表，不經過 shell |
| `start(command, workDir, env)` | `Process` | 指定工作目錄和環境變數 |
| `run(commandLine)` | `Result` | 執行並等待最多 60 秒 |
| `run(commandLine, timeout)` | `Result` | 自訂逾時 |
| `run(command, timeout)` | `Result` | 指令列表版本 |
| `close()` | `void` | 終止該外掛啟動的全部程序 |

`Processes.Result` 欄位：`exitCode`、`stdout`、`stderr`、`timedOut`、`durationMs`；`success()` 表示未逾時且退出碼為 0。`stdout`/`stderr` 在 macOS/Linux 按 UTF-8 解碼，Windows 按 `native.encoding` 解碼。

```java
ctx.scheduler().async(() -> {
    String command = ctx.system().isWindows() ? "ipconfig" : "uname";
    var result = ctx.processes().run(command, java.time.Duration.ofSeconds(20));
    ctx.scheduler().ui(() -> {
        if (result.success()) ctx.dialogs().message("輸出", result.stdout);
        else ctx.dialogs().error("失敗", result.stderr);
    });
});
```

## Desktop

`ctx.desktop()` 透過 `java.awt.Robot` 操作真實桌面。滑鼠/鍵盤方法都可能影響使用者，執行前先 `ctx.dialogs().confirmDanger(...)`。無圖形環境的伺服器、部分未啟用 XTEST 的 Linux X11、Wayland 受限會話都可能讓第一次呼叫丟擲異常，外掛必須允許失敗並提示使用者。

| 方法 | 說明 |
| --- | --- |
| `screenSize()` | 主屏尺寸 |
| `screenshot(path)` | 擷取主屏並儲存 PNG |
| `pixelColor(x, y)` | 讀取螢幕畫素顏色 |
| `mouseMove(x, y)` | 絕對座標移動滑鼠 |
| `click()` / `click(buttonMask)` / `click(x, y)` | 單擊 |
| `doubleClick()` | 雙擊 |
| `mousePress(mask)` / `mouseRelease(mask)` | 按下/釋放滑鼠鍵 |
| `mouseWheel(notches)` | 滾輪 |
| `typeText(text)` | 向目前焦點視窗輸入文字；大寫、標點、中文等走剪貼簿貼上 |
| `tapKey(key)` / `keyPress(key)` / `keyRelease(key)` | 單鍵 |
| `combo(keys...)` | 組合鍵；Windows/Linux 用 `CTRL`，macOS 用 `META`（Command） |
| `autoDelay(duration)` | 設定每個事件後的延遲 |

按鍵名支援：`ENTER`、`TAB`、`ESC`、`SPACE`、`BACKSPACE`、`DELETE`、`UP`、`DOWN`、
`LEFT`、`RIGHT`、`HOME`、`END`、`PAGEUP`、`PAGEDOWN`、`CTRL`、`SHIFT`、`ALT`、
`META`、`F1`–`F12`，以及單個字元。

```java
ctx.desktop().screenshot(ctx.dataDir().resolve("screen.png"));
ctx.desktop().click(400, 300);
ctx.desktop().combo(ctx.system().isMac() ? "META" : "CTRL", "S");
```

## Scheduler

| 方法 | 傳回 | 說明 |
| --- | --- | --- |
| `async(task)` | `Task` | 背景執行一次 |
| `delay(duration, task)` | `Task` | 延遲執行 |
| `repeat(duration, task)` | `Task` | 固定間隔重複 |
| `ui(task)` | `void` | 回到 JavaFX 執行緒 |
| `close()` | `void` | 停止該外掛全部任務 |
| `Task.cancel()` / `Task.cancel(interrupt)` | `void` | 取消任務 |

`Task.isCancelled()` 可查詢狀態。外掛停用、重新載入或解除安裝時排程器會自動關閉。

## Json

| 方法 | 傳回 | 說明 |
| --- | --- | --- |
| `parse(text)` | `Object` | 解析為 `Map` / `List` / 字串 / 數字 / 布林 / `null` |
| `stringify(value)` | `String` | 序列化 Map、List、陣列、字串、數字、布林 |
| `object(value)` / `object(value, key)` | `Map` | 取物件 |
| `array(value)` / `array(value, key)` | `List` | 取陣列 |
| `string(value, key, def)` / `integer(...)` / `number(...)` / `bool(...)` | 對應型別 | 安全取值 |

## Launcher

| 方法 | 傳回 | 說明 |
| --- | --- | --- |
| `instances()` | `List<Launcher.Instance>` | 全部實例快照 |
| `selected()` | `Launcher.Instance` | 目前實例，沒有則為 `null` |
| `select(index)` / `select(nameOrVersion)` | `Launcher.Instance` | 選擇並儲存、重新整理介面 |
| `launch()` | `void` | 透過正常登入/進度流程啟動目前實例 |
| `launch(nameOrVersion)` | `void` | 選擇後啟動 |
| `gameDir()` / `baseDir()` / `pluginsDir()` | `Path` | 遊戲/設定/外掛目錄 |
| `openPage(key)` | `void` | 開啟內建頁 |
| `toast(title, message)` | `void` | 啟動器通知 |

`Launcher.Instance` 是 record：`index`、`name`、`version`、`loader`、`loaderVersion`、
`folder`、`favorite`。

::: warning
`launch()` 必須在 JavaFX 執行緒呼叫，因為它會使用正常啟動流程和登入校驗。
從背景執行緒呼叫時用 `ctx.scheduler().ui(() -> ctx.launcher().launch())`。
:::

## Ui / PageView / Widgets

### Ui

| 方法 | 說明 |
| --- | --- |
| `page(id, title, icon, builder)` | 在「更多」新增完整頁面 |
| `page(id, title, builder)` | 同上，圖示預設 `puzzle` |
| `titleButton(icon, tooltip, action)` | 標題欄右側圖示按鈕 |
| `toolButton(text, action)` / `toolButton(Node)` | 「更多 → 實用工具」按鈕 |
| `launchButton(text, action)` / `launchButton(Node)` | 首頁「外掛擴充套件」卡片按鈕 |
| `floatButton(icon, tooltip, action)` | 右下角懸浮按鈕 |
| `refresh()` | 重建外掛相關介面 |
| `stage()` / `scene()` | 主視窗 Stage / Scene |
| `openPage(key)` | 開啟內建頁：`launch`、`instance`、`download`、`link`、`other` 等 |

### PageView

`page(...)` 的 builder 引數。`root()` 已帶內邊距和滾動容器。

| 方法 | 說明 |
| --- | --- |
| `root()` | 頁面根 `VBox` |
| `header(title, subtitle)` | 標題與副標題 |
| `add(Node...)` | 追加節點 |
| `text(String)` | 追加正文 |
| `space(double)` | 追加垂直空白 |
| `context()` | 目前 `PluginContext` |

### Widgets

`title`、`text`、`label`、`button`、`primaryButton`、`dangerButton`、`card`、`row`、
`column`、`header`、`spacer`、`field`、`check`、`combo`、`image`、`grow`。
可以直接把任意 JavaFX 控制項放進頁面。

## Commands / CommandContext

```java
ctx.commands().register("demo.hello", "說明", c -> {
    String name = c.args.isBlank() ? "世界" : c.args;
    c.reply("你好 " + name);
});
ctx.commands().run("demo.hello", "引數");
```

`CommandContext` 欄位：`name`、`args`、`pluginId`；方法：`argv()`、`reply(String)`、
`run(command, args)`、`log(String)`。指令名全域性唯一，建議 `<外掛id>.<動作>`。

## Events

```java
ctx.events().on(LauncherEvents.GAME_CRASH, e -> {
    ctx.log("崩潰：" + e.string("instance") + " / " + e.string("reason"));
});
ctx.events().once(LauncherEvents.APP_START, e -> ctx.log("啟動完成"));
ctx.events().onAny(e -> ctx.log("事件：" + e.name + " @ " + e.platform()));
ctx.events().emit("myplugin.refresh", java.util.Map.of("reason", "manual"));
```

| 成員 | 說明 |
| --- | --- |
| `on(name, handler)` | 訂閱事件；回呼在介面主執行緒執行，停用或卸載時自動移除 |
| `once(name, handler)` | 只接收一次，觸發前自動移除 |
| `onAny(handler)` | 訂閱 `*`，接收所有內建與自訂事件 |
| `off(name, handler)` / `off(name)` | 移除單一或該事件的全部訂閱 |
| `offAny(handler)` | 移除萬用字元訂閱 |
| `names()` | 回傳目前標準的內建事件名稱清單 |
| `emit(name, data)` / `emit(name)` | 向所有啟用外掛廣播自訂事件 |

`Event` 封裝包含 `name`、`standard()`、`platform()`、`time()`、`data()`、`envelope()`，以及 `string(key)`、`bool(key)`、`integer(key, def)`、`longValue(key, def)`、`number(key, def)`、`list(key)`。電腦版 `platform()` 為 `desktop`，Android 版為 `android`。

事件名稱、全部酬載欄位、觸發時機、可攜外掛事件寫法與崩潰監聽範例統一列在 [啟動器事件與通用外掛標準](/zh-tw/events)。外掛卸載時監聽會自動取消，事件酬載不會包含帳號密碼或權杖。

## Dialogs

`message`、`error`、`confirm`、`confirmDanger`、`custom(Node)`、`close()`、`input(...)`。

新增原生檔案選擇：

| 方法 | 傳回 | 說明 |
| --- | --- | --- |
| `chooseFile(title, extensions...)` | `Path` | 開啟單個檔案 |
| `chooseFiles(title, extensions...)` | `List<Path>` | 多選 |
| `saveFile(title, defaultName, extensions...)` | `Path` | 儲存對話方塊 |
| `chooseFolder(title)` | `Path` | 選擇目錄 |

副檔名可以寫 `txt` 或 `*.txt`。取消時傳回 `null` 或空列表。

## Storage

`get`、`getInt`、`getLong`、`getDouble`、`getBool`、`set`、`save`。
落盤位置 `.tcl/plugins/.data/<id>/storage.properties`，刪除外掛不會清空。

## 直接操作 JavaFX

`ctx.stage()` 傳回主視窗，可以拿到 `Scene` 和根節點：

```java
StackPane root = (StackPane) ctx.stage().getScene().getRoot();
Label badge = new Label("外掛執行中");
StackPane.setAlignment(badge, Pos.BOTTOM_LEFT);
root.getChildren().add(badge);
```

這種方式可以改任何佈局、樣式和互動，但也可能影響啟動器內建介面。請給節點設定唯一的 style class 或 id，並在 `onDisable()` 中清理自己新增的節點。

## 權限與授權

受限 API 使用前要先在 `plugin.json` 的 `permissions` 宣告；首次呼叫會彈出 TCL 授權框，拒絕時拋出 `tcraft.api.PermissionDeniedException`（`permission()` 傳回權限名），操作不會執行。

| API | 權限 |
| --- | --- |
| `ctx.storage()` | `storage` |
| `ctx.network()` | `network`（`download` 另需 `files`） |
| `ctx.files()` | `files` |
| `ctx.processes()` | `processes` |
| `ctx.desktop()` | `desktop`（`screenshot` 另需 `files`） |
| `ctx.system().clipboard()` / `clipboard(text)` | `clipboard` |
| `ctx.system().openUrl` / `open` / `openFolder` | `openlink` |
| `ctx.toast()`、`ctx.launcher().toast()`、`ctx.system().notify()` | `toast` |
| `ctx.launcher().select` / `launch` | `launcher` |
| `ctx.system()` 使用者名稱、主機名稱、路徑、環境變數、系統屬性 | `system` |

一般不用自己寫授權 UI：直接呼叫 API 即可自動檢查並詢問。需要提前判斷或主動申請時，用 `ctx.permissions().has("storage")`、`request("storage")`、`require("storage")`；`declared()` 傳回清單宣告的權限。授權決定按外掛版本儲存，改版本後重新詢問；外掛詳情的「重設權限」可清除記錄。

## 安全邊界

權限彈窗只攔截 `tcraft.api` 介面與可攜動作，不是完整沙箱。程式碼外掛仍與啟動器同程序，可以直接呼叫原生 Java API 繞過；安裝前確認來源可信。涉及刪除檔案、執行指令、控制滑鼠鍵盤、上傳資料時，外掛仍應自行確認，並把危險操作限制在使用者明確選擇的範圍內。
