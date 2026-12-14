---
title: 五分鐘寫出第一個外掛
description: 用 TCraft Launcher 的 JavaFX 外掛 API 建立頁面、標題列按鈕與指令。
---

# 五分鐘寫出第一個外掛

範例會加一個頁面、一個標題列按鈕和一條指令。

## 準備

- JDK 17 以上（`javac -version`）。
- JavaFX 17 SDK，編譯需要 JavaFX 型別：[openjfx.io](https://openjfx.io/)。
  也可直接用啟動器首次啟動後下載到 `.tcl/dependencies/` 的 JavaFX jar。
- `TCraftLauncher.jar`（Releases 的 jar，或本地 `dist/TCraftLauncher.jar`）。

## 一、寫 plugin.json

```json
{
  "id": "demo.hello",
  "name": "Hello 外掛",
  "version": "1.0.0",
  "author": "你的名字",
  "description": "我的第一個 TCraft Launcher 外掛",
  "icon": "puzzle",
  "main": "HelloPlugin",
  "api": 1
}
```

`main` 是入口類別全名；沒有套件時不寫套件前綴。

## 二、寫入口類別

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
builder 可回傳節點，也可回傳 `null` 後自行 `view.add(...)`。
:::

## 三、編譯

把 `TCraftLauncher.jar` 和 JavaFX SDK 的 `lib` 目錄放進 classpath。
**Windows 用分號，macOS / Linux 用冒號。**

### Windows PowerShell

```powershell
$JFX = "C:\path\to\javafx-sdk-17\lib"
$LAUNCHER = "C:\path\to\TCraftLauncher.jar"
New-Item -ItemType Directory -Force out | Out-Null

javac --release 17 -encoding UTF-8 `
  -cp "$LAUNCHER;$JFX\*" `
  -d out src\HelloPlugin.java

jar --create --file hello.jar -C out .
```

### macOS / Linux

```bash
JFX=/path/to/javafx-sdk-17/lib
LAUNCHER=/path/to/TCraftLauncher.jar
mkdir -p out
javac --release 17 -encoding UTF-8 \
  -cp "$LAUNCHER:$JFX/*" \
  -d out src/HelloPlugin.java
jar --create --file hello.jar -C out .
```

::: tip 不想下載 JavaFX SDK
啟動器首次啟動後會把 JavaFX 下載到 `.tcl/dependencies/<平臺>/openjfx/`：
Windows 為 `win`、Intel macOS 為 `mac`、Apple Silicon 為 `mac-aarch64`、
Linux x64 為 `linux`、Linux ARM64 為 `linux-aarch64`。
把該目錄所有 `javafx-*.jar` 加入 classpath 即可。
:::

## 四、打包成可匯入外掛

建立目錄，放入清單和 jar：

```text
demo-hello/
├── plugin.json
└── hello.jar
```

壓縮成 `demo-hello.zip`，或把目錄複製到 `.tcl/plugins/demo.hello/`。

## 五、匯入並確認

1. 開啟「更多 → 外掛」。手動複製的外掛先按「重新整理」。
2. 按「匯入外掛」，選 `demo-hello.zip`，確認安全提示。成功會顯示「外掛已匯入」。
3. 「更多」左欄出現「Hello 頁面」，點開即可看到外掛介面。
4. 右上角出現星形按鈕，點擊會開啟招呼對話框。

日誌 `.tcl/log/launcher.log` 應出現：

```text
[外掛][demo.hello] 已載入 Hello 外掛 1.0.0
```

## 三種封裝形態

目錄外掛、單一 jar、zip 匯入的差異見 [plugin.json 清單](/zh-tw/manifest)。

## 下一步

- [plugin.json 清單](/zh-tw/manifest)
- [介面與版面](/zh-tw/ui)
- [網路、系統與桌面能力](/zh-tw/capabilities)
- [完整 API](/zh-tw/api)
