---
title: 完整範例與範本
description: 可匯入的 TCraft Launcher 外掛範例、可攜外掛範本與可複製的程式碼。
---

# 完整示例與模板

## 直接匯入的示例外掛

[下載 hello-plugin.zip](https://damianjiang.github.io/TCraft-Launcher/wiki/examples/hello-plugin.zip){target="_blank"}

包內含 `plugin.json` 和一個 `hello.jar`，匯入後可以看到：「更多」新增「Hello 頁面」，標題欄星形按鈕，「實用工具」「首頁外掛擴充」卡片、右下角懸浮按鈕，指令 `hello.say` 出現在全域搜尋和外掛詳情中。

原始碼：[HelloPlugin.java](https://damianjiang.github.io/TCraft-Launcher/wiki/examples/HelloPlugin.java){target="_blank"} ·
清單：[plugin.json](https://damianjiang.github.io/TCraft-Launcher/wiki/examples/plugin.json){target="_blank"}

## 可攜示例（TPS 宣告式）

[下載 portable-plugin.zip](/examples/portable-plugin.zip){target="_blank"}

原始碼位於 `docs/public/examples/portable/`，離線可渲染，不請求外部網路。

```text
portable/
├── plugin.json
├── pages/home.json
└── assets/icon.png
```

包內包含：指令 `demo.hello`（toast）；頁面有計數寫入儲存、複製文案、開啟官網、提示、輸入框提交寫儲存。首次使用這些動作時會彈出 TCL 授權框。欄位、限額與動作見 [可攜外掛](/zh-tw/portable)，事件宣告見 [啟動器事件](/zh-tw/events)。

## 模板一：Hello 外掛（最小可執行）

`plugin.json`

```json
{
  "id": "demo.hello",
  "name": "Hello 外掛",
  "version": "1.0.0",
  "author": "TCraftLauncher 開發組",
  "description": "外掛系統聯調示例：頁面、按鈕、指令、對話框、儲存與事件。",
  "icon": "puzzle",
  "main": "HelloPlugin",
  "standard": "tps-2027.1",
  "permissions": ["storage"]
}
```

呼叫 `ctx.storage()`、`ctx.network()` 等受限 API 時，要先把對應權限寫進 `permissions`，詳見 [權限宣告](/zh-tw/manifest#權限宣告)。

`HelloPlugin.java`

```java
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import tcraft.api.CommandContext;
import tcraft.api.PluginContext;
import tcraft.api.TcraftPlugin;
import tcraft.api.Widgets;

public class HelloPlugin implements TcraftPlugin {

    private PluginContext ctx;

    @Override
    public void onLoad(PluginContext ctx) {
        this.ctx = ctx;

        ctx.ui().titleButton("puzzle", "Hello 外掛", () -> ctx.commands().run("hello.say", "標題欄"));
        ctx.ui().toolButton("Hello 按鈕", () -> ctx.commands().run("hello.say", "實用工具"));
        ctx.ui().launchButton("Hello 首頁按鈕", () -> ctx.commands().run("hello.say", "首頁"));
        ctx.ui().floatButton("star", "Hello 懸浮按鈕", () -> ctx.commands().run("hello.say", "懸浮按鈕"));

        ctx.ui().page("main", "Hello 頁面", "puzzle", view -> {
            view.header("Hello 外掛", "這個頁面完全由外掛繪製。");

            Label intro = Widgets.text("外掛可以使用 JavaFX 任意控制項，也可以用 Widgets 保持啟動器風格。");
            intro.setWrapText(true);
            view.add(intro);

            var card = Widgets.card("互動測試");
            Label status = Widgets.label("還沒點過按鈕。", 12.5);

            HBox row = Widgets.row(10,
                    Widgets.primaryButton("彈出問候", () -> {
                        ctx.commands().run("hello.say", "頁面按鈕");
                        status.setText("剛才彈出了一個問候視窗。");
                    }),
                    Widgets.button("寫設定", () -> {
                        ctx.storage().set("lastClick", System.currentTimeMillis());
                        ctx.storage().save();
                        status.setText("已寫入 storage：" + ctx.storage().get("lastClick"));
                    }));

            card.add(row);
            card.add(status);
            VBox.setMargin(card, new Insets(14, 0, 0, 0));
            view.add(card);
            return null;
        });

        ctx.commands().register("hello.say", "彈出一個問候視窗，引數為名字", this::say);
        ctx.events().on("page.open", e -> ctx.log("頁面開啟：" + e.string("page")));
    }

    private void say(CommandContext c) {
        String name = c.args.isBlank() ? "世界" : c.args;
        ctx.dialogs().message("來自外掛", "你好，" + name + "！");
        c.reply("已問候 " + name);
    }
}
```

## 模板二：四個位置各放一個按鈕

```java
@Override
public void onLoad(PluginContext ctx) {
    Runnable action = () -> ctx.dialogs().message("快捷入口", "這個按鈕來自外掛。");

    ctx.ui().titleButton("star", "快捷入口", action);
    ctx.ui().toolButton("快捷入口", action);
    ctx.ui().launchButton("快捷入口", action);
    ctx.ui().floatButton("rocket", "快捷入口", action);
}
```

四個按鈕都呼叫同一個動作，可以按需替換成開啟頁面、執行指令或啟動實例。

## 模板三：帶即時資料的頁面

```java
import javafx.animation.*;
import javafx.scene.control.Label;
import javafx.util.Duration;

@Override
public void onLoad(PluginContext ctx) {
    ctx.ui().page("clock", "執行時長", "clock", view -> {
        view.header("執行時長", "演示 JavaFX 動畫與頁面生命週期。");

        Label time = Widgets.title("0 秒");
        var card = Widgets.card("本次啟動");
        card.add(time);
        view.add(card);

        long start = System.currentTimeMillis();
        Timeline timer = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            long s = (System.currentTimeMillis() - start) / 1000;
            time.setText(s + " 秒");
        }));
        timer.setCycleCount(Animation.INDEFINITE);
        timer.play();

        // Stop the animation when the page closes so it does not run in background
        view.root().sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) timer.stop();
        });
        return null;
    });
}
```

## 模板四：指令 + 儲存 + 事件

```java
@Override
public void onLoad(PluginContext ctx) {
    ctx.commands().register("stats.launch", "記錄一次啟動", c -> {
        int n = ctx.storage().getInt("launches", 0) + 1;
        ctx.storage().set("launches", n);
        ctx.storage().save();
        c.reply("累計啟動 " + n + " 次");
    });

    ctx.events().on("game.launch", e -> {
        int n = ctx.storage().getInt("launches", 0) + 1;
        ctx.storage().set("launches", n);
        ctx.storage().save();
        ctx.log("記錄啟動：" + e.string("instance"));
    });

    ctx.events().on("app.start", e -> {
        ctx.log("啟動器版本 " + e.string("version")
                + "，歷史啟動 " + ctx.storage().getInt("launches", 0) + " 次");
    });
}
```

配合清單裡的自動指令：

```json
{
  "id": "demo.stats",
  "name": "啟動統計",
  "version": "1.0.0",
  "main": "StatsPlugin",
  "standard": "tps-2027.1",
  "permissions": ["storage"],
  "onInstall": ["stats.launch"]
}
```

## 模板五：自訂對話框

```java
@Override
public void onLoad(PluginContext ctx) {
    ctx.ui().toolButton("開啟自訂視窗", () -> {
        var card = Widgets.card("自訂視窗");
        card.setPrefWidth(420);
        card.add(Widgets.text("可放任意 JavaFX 內容。"));
        card.add(Widgets.row(10,
                Widgets.primaryButton("關閉", ctx.dialogs()::close)));
        ctx.dialogs().custom(card);
    });
}
```

## 打包與安裝

```text
my-plugin/
├── plugin.json
└── my-plugin.jar
```

壓縮成 zip 後在「更多 → 外掛 → 匯入外掛」選擇，或把目錄複製到 `.tcl/plugins/<id>/` 後點「重新整理」。編譯指令見[新手入門](/zh-tw/guide)。

## 除錯清單

- [ ] `.tcl/log/launcher.log` 有 `[插件][<id>] 已加载 ...`
- [ ] 「更多」左欄出現外掛頁面，點開不報錯
- [ ] 「更多 → 外掛」狀態為「已啟用」
- [ ] 標題欄 / 工具 / 首頁 / 懸浮按鈕出現在預期位置
- [ ] 全域性搜尋裡能搜到指令，執行有反饋
- [ ] 停用再啟用後，頁面和按鈕正常重建
- [ ] 刪除後檔案進入回收站，無殘留檔案鎖
