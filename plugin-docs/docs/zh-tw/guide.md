---
title: 新手入門：做出第一個外掛
description: 從零開始做第一個 TCraft Launcher 外掛。可攜外掛不用寫 Java，程式外掛使用 JavaFX。
---

# 新手入門：做出第一個外掛

第一次做外掛不用怕，只要三步：**寫清單 `plugin.json` → 寫內容 → 壓縮匯入**。
先依自己會不會 Java 選一條路線：

| 路線 | 要會什麼 | 能做什麼 | 電腦版 | Android 版 |
| --- | --- | --- | --- | --- |
| A 可攜外掛 | 只寫 JSON，不用寫程式 | 頁面、按鈕、提示、開啟連結、讀寫儲存、網路請求 | ✅ | ✅ |
| B 程式外掛 | 會一點 Java | 路線 A 的全部能力，外加任意 JavaFX 介面、檔案、程序、桌面控制 | ✅ | ❌ |

## 路線 A：可攜外掛（不用寫 Java）

1. 建立資料夾 `my-plugin`，在裡面建立 `plugin.json`：

```json
{
  "id": "demo.first",
  "name": "我的第一個外掛",
  "version": "1.0.0",
  "standard": "tps-2027.1",
  "permissions": ["toast"],
  "pages": [
    { "id": "home", "title": "我的頁面", "file": "pages/home.json" }
  ]
}
```

2. 在 `my-plugin` 裡建立 `pages/home.json`：

```json
{
  "title": "我的頁面",
  "subtitle": "這是我自己做的第一個頁面",
  "widgets": [
    { "type": "heading", "text": "你好，TCraft Launcher" },
    { "type": "text", "text": "點下面的按鈕試試看。" },
    { "type": "buttons", "items": [
      { "label": "打個招呼", "style": "primary", "action": { "type": "toast", "text": "你好！" } }
    ]}
  ]
}
```

3. 把 `my-plugin` 資料夾壓縮成 `my-plugin.zip`，壓縮檔裡要能直接看到 `plugin.json`（或只多套一層資料夾）。
4. 開啟啟動器「更多 → 外掛」，按「匯入外掛」，選這個 zip，確認後「更多」左欄就會出現「我的頁面」。
5. 開啟頁面按按鈕，第一次會彈出權限確認，按「允許」，就會看到「你好！」的提示。

頁面還能放輸入框、統計卡片、外部資料等，欄位與動作見 [可攜外掛](/zh-tw/portable)。

## 路線 B：程式外掛（會 Java）

### 準備

- JDK 17 或更新版本（命令列輸入 `javac -version` 能看到版本號）。
- JavaFX 17 SDK：[openjfx.io](https://openjfx.io/) 下載；也可直接用啟動器執行後下載到 `.tcl/dependencies/` 的 JavaFX jar。
- 啟動器 jar：Release 裡的 `TCraftLauncher-<版本>.jar`（例如 `TCraftLauncher-1.4.10.jar`），或自己建置出的 `發佈包/<版本>/TCraftLauncher-<版本>.jar`。

### 1. 寫 plugin.json

```json
{
  "id": "demo.hello",
  "name": "Hello 外掛",
  "version": "1.0.0",
  "author": "你的名字",
  "description": "我的第一個 TCraft Launcher 外掛",
  "icon": "puzzle",
  "main": "HelloPlugin",
  "standard": "tps-2027.1"
}
```

`main` 是入口類別全名，沒有套件就直接寫類別名。用到儲存、網路、檔案等受限功能時，在 `permissions` 裡寫明需要的權限，見 [權限宣告](/zh-tw/manifest#權限宣告)。

### 2. 寫 HelloPlugin.java

```java
import javafx.scene.control.Label;
import tcraft.api.CommandContext;
import tcraft.api.PluginContext;
import tcraft.api.TcraftPlugin;
import tcraft.api.Widgets;

public class HelloPlugin implements TcraftPlugin {

    private PluginContext ctx;

    @Override
    public void onLoad(PluginContext ctx) throws Exception {
        this.ctx = ctx;

        ctx.ui().page("main", "Hello 頁面", "puzzle", view -> {
            view.header("Hello 外掛", "這個頁面完全由外掛繪製。");
            Label text = Widgets.text("可放任意 JavaFX 控制項，也可用 Widgets 保持啟動器風格。");
            text.setWrapText(true);
            view.add(text);

            var card = Widgets.card("試試看");
            card.add(Widgets.primaryButton("顯示對話框", () -> ctx.commands().run("hello.say", "頁面按鈕")));
            view.add(card);
            return null;
        });

        ctx.ui().titleButton("star", "Hello 外掛", () -> ctx.commands().run("hello.say", "標題列"));

        ctx.commands().register("hello.say", "顯示招呼", this::say);
    }

    private void say(CommandContext c) {
        String name = c.args.isBlank() ? "世界" : c.args;
        ctx.dialogs().message("來自外掛", "你好，" + name + "！");
        c.reply("已招呼 " + name);
    }
}
```

::: tip 頁面回傳值
builder 可以回傳節點，也可以回傳 `null` 後自行呼叫 `view.add(...)`。
:::

### 3. 編譯

把啟動器 jar 和 JavaFX 的 `lib` 目錄加入 classpath。**Windows 用分號 `;`，macOS / Linux 用冒號 `:`。**

#### Windows PowerShell

```powershell
$JFX = "C:\path\to\javafx-sdk-17\lib"
$LAUNCHER = "C:\path\to\TCraftLauncher-1.4.10.jar"
New-Item -ItemType Directory -Force out | Out-Null

javac --release 17 -encoding UTF-8 `
  -cp "$LAUNCHER;$JFX\*" `
  -d out src\HelloPlugin.java

jar --create --file hello.jar -C out .
```

#### macOS / Linux

```bash
JFX=/path/to/javafx-sdk-17/lib
LAUNCHER=/path/to/TCraftLauncher-1.4.10.jar
mkdir -p out
javac --release 17 -encoding UTF-8 \
  -cp "$LAUNCHER:$JFX/*" \
  -d out src/HelloPlugin.java
jar --create --file hello.jar -C out .
```

::: tip 不想單獨下載 JavaFX SDK？
啟動器首次執行後會把 JavaFX 下載到 `.tcl/dependencies/<platform>/openjfx/`（`win` / `mac` / `mac-aarch64` / `linux` / `linux-aarch64`），把裡面的 `javafx-*.jar` 加進 classpath 即可。
:::

### 4. 壓縮、匯入並確認

目錄結構：

```text
demo-hello/
├── plugin.json
└── hello.jar
```

壓成 `demo-hello.zip`，或把整個資料夾複製到 `.tcl/plugins/demo.hello/`。

1. 開啟「更多 → 外掛」；手動複製進去的資料夾要按一下「重新整理」。
2. 按「匯入外掛」，選 `demo-hello.zip`，確認安全提示。
3. 「更多」左欄出現「Hello 頁面」，右上角星形按鈕點一下會彈出招呼對話框。
4. 日誌 `.tcl/log/launcher.log` 裡能看到：

```text
[插件][demo.hello] 已加载 Hello 插件 1.0.0
```

## 看不到外掛？先檢查這幾項

- 外掛列顯示「載入失敗」：點開外掛詳情看原因，常見有：
  - `plugin.json` 不是合法 JSON（多了逗號、少了引號、用了全形標點）。
  - 缺少 `standard` 欄位，或值不是 `tps-2027.1`。
  - `main` 寫的類別名和實際類別名不一致。
  - 用了受限功能卻沒在 `permissions` 裡宣告，會提示「未宣告權限」。
  - 外掛 `id` 和已安裝的外掛重複。
- 直接把檔案放進 `.tcl/plugins/` 的，要在外掛頁按「重新整理」才會出現。
- 只有 `.jar` 沒有 `plugin.json` 不能當外掛用，會顯示「壓縮檔內沒有 plugin.json」。

## 下一步

- [plugin.json 清單](/zh-tw/manifest)：所有欄位說明
- [介面與版面](/zh-tw/ui)：頁面和按鈕能放在哪
- [能力手冊](/zh-tw/capabilities)：網路、檔案、程序、桌面
- [完整範例與範本](/zh-tw/examples)：可以直接複製的完整程式碼
- [API 參考](/zh-tw/api)：所有介面
