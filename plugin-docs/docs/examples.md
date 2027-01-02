---
title: 完整示例与模板
description: 可导入的 TCraft Launcher 插件示例、便携插件示例与可复制代码。
---

# 完整示例与模板

## 直接导入的示例插件

[下载 hello-plugin.zip](https://damianjiang.github.io/TCraft-Launcher/wiki/examples/hello-plugin.zip){target="_blank"}

包内含 `plugin.json` 和一个 `hello.jar`，导入后可以看到：「更多」新增「Hello 页面」，标题栏星形按钮，「实用工具」「首页插件扩展」卡片、右下角悬浮按钮，命令 `hello.say` 出现在全局搜索和插件详情中。

源码：[HelloPlugin.java](https://damianjiang.github.io/TCraft-Launcher/wiki/examples/HelloPlugin.java){target="_blank"} ·
清单：[plugin.json](https://damianjiang.github.io/TCraft-Launcher/wiki/examples/plugin.json){target="_blank"}

## 便携示例（TPS 声明式）

[下载 portable-plugin.zip](/examples/portable-plugin.zip){target="_blank"}

源码位于 `docs/public/examples/portable/`，离线可渲染，不请求外部网络。

```text
portable/
├── plugin.json
├── pages/home.json
└── assets/icon.png
```

包内包含命令 `demo.hello`（toast）；页面有计数写入存储、复制文案、打开官网、提示、输入框提交写存储。首次使用这些动作时会弹出 TCL 授权框。字段、限额与动作见 [便携插件](/portable)，事件声明见 [启动器事件](/events)。

## 模板一：Hello 插件（最小可运行）

`plugin.json`

```json
{
  "id": "demo.hello",
  "name": "Hello 插件",
  "version": "1.0.0",
  "author": "TCraftLauncher 开发组",
  "description": "插件系统联调示例：页面、按钮、命令、弹窗、存储与事件。",
  "icon": "puzzle",
  "main": "HelloPlugin",
  "standard": "tps-2027.1",
  "permissions": ["storage"]
}
```

调用 `ctx.storage()`、`ctx.network()` 等受限 API 时，要先把对应权限写进 `permissions`，详见 [权限声明](/manifest#权限声明)。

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

        ctx.ui().titleButton("puzzle", "Hello 插件", () -> ctx.commands().run("hello.say", "标题栏"));
        ctx.ui().toolButton("Hello 按钮", () -> ctx.commands().run("hello.say", "实用工具"));
        ctx.ui().launchButton("Hello 首页按钮", () -> ctx.commands().run("hello.say", "首页"));
        ctx.ui().floatButton("star", "Hello 悬浮按钮", () -> ctx.commands().run("hello.say", "悬浮按钮"));

        ctx.ui().page("main", "Hello 页面", "puzzle", view -> {
            view.header("Hello 插件", "这个页面完全由插件绘制。");

            Label intro = Widgets.text("插件可以使用 JavaFX 任意控件，也可以用 Widgets 保持启动器风格。");
            intro.setWrapText(true);
            view.add(intro);

            var card = Widgets.card("交互测试");
            Label status = Widgets.label("还没点过按钮。", 12.5);

            HBox row = Widgets.row(10,
                    Widgets.primaryButton("弹出问候", () -> {
                        ctx.commands().run("hello.say", "页面按钮");
                        status.setText("刚才弹出了一个问候窗口。");
                    }),
                    Widgets.button("写配置", () -> {
                        ctx.storage().set("lastClick", System.currentTimeMillis());
                        ctx.storage().save();
                        status.setText("已写入 storage：" + ctx.storage().get("lastClick"));
                    }));

            card.add(row);
            card.add(status);
            VBox.setMargin(card, new Insets(14, 0, 0, 0));
            view.add(card);
            return null;
        });

        ctx.commands().register("hello.say", "弹出一个问候窗口，参数为名字", this::say);
        ctx.events().on("page.open", e -> ctx.log("页面打开：" + e.string("page")));
    }

    private void say(CommandContext c) {
        String name = c.args.isBlank() ? "世界" : c.args;
        ctx.dialogs().message("来自插件", "你好，" + name + "！");
        c.reply("已问候 " + name);
    }
}
```

## 模板二：四个位置各放一个按钮

```java
@Override
public void onLoad(PluginContext ctx) {
    Runnable action = () -> ctx.dialogs().message("快捷入口", "这个按钮来自插件。");

    ctx.ui().titleButton("star", "快捷入口", action);
    ctx.ui().toolButton("快捷入口", action);
    ctx.ui().launchButton("快捷入口", action);
    ctx.ui().floatButton("rocket", "快捷入口", action);
}
```

四个按钮调用同一个动作，可按需替换成打开页面、执行命令或启动实例。

## 模板三：带实时数据的页面

```java
import javafx.animation.*;
import javafx.scene.control.Label;
import javafx.util.Duration;

@Override
public void onLoad(PluginContext ctx) {
    ctx.ui().page("clock", "运行时长", "clock", view -> {
        view.header("运行时长", "演示 JavaFX 动画与页面生命周期。");

        Label time = Widgets.title("0 秒");
        var card = Widgets.card("本次启动");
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

## 模板四：命令 + 存储 + 事件

```java
@Override
public void onLoad(PluginContext ctx) {
    ctx.commands().register("stats.launch", "记录一次启动", c -> {
        int n = ctx.storage().getInt("launches", 0) + 1;
        ctx.storage().set("launches", n);
        ctx.storage().save();
        c.reply("累计启动 " + n + " 次");
    });

    ctx.events().on("game.launch", e -> {
        int n = ctx.storage().getInt("launches", 0) + 1;
        ctx.storage().set("launches", n);
        ctx.storage().save();
        ctx.log("记录启动：" + e.string("instance"));
    });

    ctx.events().on("app.start", e -> {
        ctx.log("启动器版本 " + e.string("version")
                + "，历史启动 " + ctx.storage().getInt("launches", 0) + " 次");
    });
}
```

配合清单里的自动命令：

```json
{
  "id": "demo.stats",
  "name": "启动统计",
  "version": "1.0.0",
  "main": "StatsPlugin",
  "standard": "tps-2027.1",
  "permissions": ["storage"],
  "onInstall": ["stats.launch"]
}
```

## 模板五：自定义弹窗

```java
@Override
public void onLoad(PluginContext ctx) {
    ctx.ui().toolButton("打开自定义窗口", () -> {
        var card = Widgets.card("自定义窗口");
        card.setPrefWidth(420);
        card.add(Widgets.text("可放任意 JavaFX 内容。"));
        card.add(Widgets.row(10,
                Widgets.primaryButton("关闭", ctx.dialogs()::close)));
        ctx.dialogs().custom(card);
    });
}
```

## 打包与安装

```text
my-plugin/
├── plugin.json
└── my-plugin.jar
```

压缩成 zip 后在「更多 → 插件 → 导入插件」选择，或把目录复制到 `.tcl/plugins/<id>/` 后点「刷新」。编译命令见[新手入门](/guide#_3-编译)。

## 调试清单

- [ ] `.tcl/log/launcher.log` 有 `[插件][<id>] 已加载 ...`
- [ ] 「更多」左栏出现插件页面，点开不报错
- [ ] 「更多 → 插件」状态为「已启用」
- [ ] 标题栏 / 工具 / 首页 / 悬浮按钮出现在预期位置
- [ ] 全局搜索里能搜到命令，执行有反馈
- [ ] 禁用再启用后，页面和按钮正常重建
- [ ] 删除后文件进入回收站，无残留文件锁
