---
title: 命令、弹窗与事件
description: 在 TCraft Launcher 插件中注册命令、显示弹窗、存储数据与处理启动器事件。
---

# 命令、弹窗与事件

命令接入搜索与快捷执行，弹窗反馈结果，事件跟随启动器状态。

## 命令

```java
ctx.commands().register("demo.say", "弹出一个问候窗口", c -> {
    String name = c.args.isBlank() ? "世界" : c.args;
    ctx.dialogs().message("来自插件", "你好，" + name + "！");
    c.reply("已问候 " + name);
});
```

执行命令有三种方式：

1. 全局搜索（`Ctrl+K`）里输入命令名。
2. 「更多 → 插件 → 详情」里的命令列表。
3. 插件自己的按钮：`ctx.commands().run("demo.say", "参数")`。

命令名全局唯一，建议使用 `<插件id>.<动作>`；重复注册会覆盖同名旧命令。

### 参数

`c.args` 是命令名后的整串文本，`c.argv()` 是按下空格切分后的列表：

```java
ctx.commands().register("demo.sum", "求和", c -> {
    int total = 0;
    for (String s : c.argv()) {
        try { total += Integer.parseInt(s); } catch (NumberFormatException ignored) { }
    }
    c.reply("结果：" + total);
});
```

### 从清单触发

`plugin.json` 的 `onInstall` 列出首次导入后自动执行的命令：

```json
{
  "onInstall": ["demo.welcome"]
}
```

## 弹窗

```java
// Message
ctx.dialogs().message("标题", "内容");
// Error style
ctx.dialogs().error("出错了", "文件不存在。");
// Confirm
ctx.dialogs().confirm("继续", "确定要删除吗？", () -> {
    // Runs after the user confirms
});
// Danger confirm, red
ctx.dialogs().confirmDanger("删除实例", "此操作不可撤销。", this::deleteInstance);
// Input
String name = ctx.dialogs().input("重命名", "新的名称", "默认值");
if (name != null) { /* 用户点了确定 */ }
```

### 自定义弹窗

`custom(Node)` 把节点放进启动器的模态遮罩，节点需自行设置背景、圆角和尺寸：

```java
VBox card = new VBox(12);
card.setPadding(new javafx.geometry.Insets(22));
card.setPrefWidth(420);
card.setBackground(new javafx.scene.layout.Background(
        new javafx.scene.layout.BackgroundFill(javafx.scene.paint.Color.WHITE,
                new javafx.scene.layout.CornerRadii(10), javafx.geometry.Insets.EMPTY)));
card.setEffect(new javafx.scene.effect.DropShadow(18, 0, 4,
        new javafx.scene.paint.Color(0, 0, 0, 0.22)));

card.getChildren().addAll(
        Widgets.title("自定义窗口"),
        Widgets.text("可放任意 JavaFX 内容。"),
        Widgets.primaryButton("关闭", ctx.dialogs()::close));

ctx.dialogs().custom(card);
```

::: tip
自定义弹窗不会自动关闭，用 `ctx.dialogs().close()` 关闭即可。
:::

## 存储

```java
int count = ctx.storage().getInt("count", 0);
ctx.storage().set("count", count + 1);
ctx.storage().save();
```

- 位置：`.tcl/plugins/.data/<id>/storage.properties`，字符串键值；数字和布尔用 `getInt` / `getLong` / `getDouble` / `getBool` 转换
- 禁用、重载、卸载时启动器自动调用 `save()`；删除插件不会删除数据目录

## 事件

启动器事件统一使用 **TCraft 插件通用标准**（TPS，当前 `tps-2027.1`），电脑版与安卓版共用同一套事件名与封装。完整事件清单、全部负载字段与触发时机见 [启动器事件与通用插件标准](/events)。

```java
import tcraft.api.LauncherEvents;

// 游戏崩溃监听：在弹出崩溃日志窗口前收到原因、退出码、报告路径与日志末尾
ctx.events().on(LauncherEvents.GAME_CRASH, e -> {
    ctx.log("崩溃实例：" + e.string("instance")
            + "，退出码：" + e.integer("exitCode", -1)
            + "，原因：" + e.string("reason")
            + "，报告：" + e.string("crashReport"));
});

ctx.events().once(LauncherEvents.APP_START, e -> ctx.log("启动器就绪：" + e.standard()));
ctx.events().onAny(e -> ctx.log("事件 " + e.name + " 来自 " + e.platform()));
```

`Event` 封装字段：`name`、`standard`、`platform`、`time` 与只读 `data`；取值方法：`string(key)`、`bool(key)`、`integer(key, def)`、`longValue(key, def)`、`number(key, def)`、`list(key)`。订阅方式：`on`、`once`、`onAny`、`off`、`offAny`、`names`。回调在界面主线程执行，插件停用或卸载时监听自动取消；事件负载不包含密码与令牌。

### 插件间广播

```java
ctx.events().emit("demo.status", Map.of("ready", true, "count", 3));
ctx.events().on("demo.status", e -> {
    ctx.log(e.string("ready") + " / " + e.integer("count", 0));
});
```

自定义事件同样使用标准封装并广播给所有启用插件（包括发送者自己）；事件名建议加插件 id 前缀。便携插件可在 `plugin.json` 的 `events` 数组里声明要监听的事件与动作，写法见 [便携插件事件](/events#便携插件事件)。

## 后台任务

生命周期与事件回调都在 JavaFX 线程，下载、解压、网络请求请用插件自己的调度器：

```java
ctx.scheduler().async(() -> {
    try {
        String result = doHeavyWork();
        ctx.scheduler().ui(() -> ctx.dialogs().message("完成", result));
    } catch (Exception e) {
        ctx.log("失败：" + e);
    }
});
```

周期任务：

```java
ctx.scheduler().repeat(java.time.Duration.ofSeconds(30), () -> {
    // Poll an endpoint, check a file
});
```

插件禁用或重载时调度器自动关闭；插件自己创建的线程仍需在 `onDisable` 中停止。

::: warning
不要在 JavaFX 线程里 `Thread.sleep`、同步网络请求或解压大文件，否则界面会卡住。
:::

## 安装与卸载钩子

```java
@Override
public void onInstall(PluginContext ctx) {
    ctx.dialogs().message("欢迎", "感谢安装！在「更多」里可以找到本插件。");
}

@Override
public void onUninstall(PluginContext ctx) {
    // Clean files the plugin created outside; its data dir stays
}
```

`onInstall` 只在首次导入后调用，覆盖安装不会重复触发；`onUninstall` 在用户确认删除、文件被移入回收站前调用。
