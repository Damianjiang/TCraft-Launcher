---
title: 新手入门：做出第一个插件
description: 从零开始做第一个 TCraft Launcher 插件。便携插件不用写 Java，代码插件使用 JavaFX。
---

# 新手入门：做出第一个插件

第一次做插件不用怕，只要三步：**写清单 `plugin.json` → 写内容 → 打包导入**。
先按自己会不会 Java 选一条路线：

| 路线 | 要会什么 | 能做什么 | 电脑版 | 安卓版 |
| --- | --- | --- | --- | --- |
| A 便携插件 | 只写 JSON，不用写代码 | 页面、按钮、提示、打开链接、读写存储、请求网络 | ✅ | ✅ |
| B 代码插件 | 会一点 Java | 路线 A 的全部能力，外加任意 JavaFX 界面、文件、进程、桌面控制 | ✅ | ❌ |

## 路线 A：便携插件（不用写 Java）

1. 新建文件夹 `my-plugin`，在里面创建 `plugin.json`：

```json
{
  "id": "demo.first",
  "name": "我的第一个插件",
  "version": "1.0.0",
  "standard": "tps-2027.1",
  "permissions": ["toast"],
  "pages": [
    { "id": "home", "title": "我的页面", "file": "pages/home.json" }
  ]
}
```

2. 在 `my-plugin` 里新建 `pages/home.json`：

```json
{
  "title": "我的页面",
  "subtitle": "这是我自己做的第一个页面",
  "widgets": [
    { "type": "heading", "text": "你好，TCraft Launcher" },
    { "type": "text", "text": "点下面的按钮试试看。" },
    { "type": "buttons", "items": [
      { "label": "打个招呼", "style": "primary", "action": { "type": "toast", "text": "你好！" } }
    ]}
  ]
}
```

3. 把 `my-plugin` 文件夹压缩成 `my-plugin.zip`，压缩包里要能直接看到 `plugin.json`（或者只多套一层文件夹）。
4. 打开启动器「更多 → 插件」，点「导入插件」，选这个 zip，确认后「更多」左栏就会出现「我的页面」。
5. 打开页面点按钮，第一次会弹出权限确认，点「允许」，就会看到「你好！」的提示。

页面还能放输入框、统计卡片、外部数据等，字段和动作见 [便携插件](/portable)。

## 路线 B：代码插件（会 Java）

### 准备

- JDK 17 或更新版本（命令行输入 `javac -version` 能看到版本号）。
- JavaFX 17 SDK：[openjfx.io](https://openjfx.io/) 下载；也可以直接用启动器运行后下载到 `.tcl/dependencies/` 的 JavaFX jar。
- 启动器 jar：Release 里的 `TCraftLauncher-<版本>.jar`（例如 `TCraftLauncher-1.4.10.jar`），或自己打包出的 `发布包/<版本>/TCraftLauncher-<版本>.jar`。

### 1. 写 plugin.json

```json
{
  "id": "demo.hello",
  "name": "Hello 插件",
  "version": "1.0.0",
  "author": "你的名字",
  "description": "我的第一个 TCraft Launcher 插件",
  "icon": "puzzle",
  "main": "HelloPlugin",
  "standard": "tps-2027.1"
}
```

`main` 是入口类的完整类名，没有 package 就直接写类名。用到存储、网络、文件等受限功能时，在 `permissions` 里写明需要的权限，见 [权限声明](/manifest#权限声明)。

### 2. 写 HelloPlugin.java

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

        ctx.ui().page("main", "Hello 页面", "puzzle", view -> {
            view.header("Hello 插件", "这个页面完全由插件绘制。");
            Label text = Widgets.text("可放任意 JavaFX 控件，也可以用 Widgets 保持启动器风格。");
            text.setWrapText(true);
            view.add(text);

            var card = Widgets.card("试试看");
            card.add(Widgets.primaryButton("弹一个窗口", () -> ctx.commands().run("hello.say", "页面按钮")));
            view.add(card);
            return null;
        });

        ctx.ui().titleButton("star", "Hello 插件", () -> ctx.commands().run("hello.say", "标题栏"));

        ctx.commands().register("hello.say", "弹出一个问候窗口", this::say);
    }

    private void say(CommandContext c) {
        String name = c.args.isBlank() ? "世界" : c.args;
        ctx.dialogs().message("来自插件", "你好，" + name + "！");
        c.reply("已问候 " + name);
    }
}
```

::: tip 页面返回值
builder 可以返回节点，也可以返回 `null` 后自己调用 `view.add(...)`。
:::

### 3. 编译

把启动器 jar 和 JavaFX 的 `lib` 目录加入 classpath。**Windows 用分号 `;`，macOS / Linux 用冒号 `:`。**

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

::: tip 不想单独下载 JavaFX SDK？
启动器首次运行后会把 JavaFX 下载到 `.tcl/dependencies/<platform>/openjfx/`（`win` / `mac` / `mac-aarch64` / `linux` / `linux-aarch64`），把里面的 `javafx-*.jar` 加进 classpath 即可。
:::

### 4. 打包、导入并验证

目录结构：

```text
demo-hello/
├── plugin.json
└── hello.jar
```

压成 `demo-hello.zip`，或者把整个文件夹复制到 `.tcl/plugins/demo.hello/`。

1. 打开「更多 → 插件」；手动复制进去的插件要点一下「刷新」。
2. 点「导入插件」，选 `demo-hello.zip`，确认安全提示。
3. 「更多」左栏出现「Hello 页面」，右上角星形按钮点一下会弹出问候窗口。
4. 日志 `.tcl/log/launcher.log` 里能看到：

```text
[插件][demo.hello] 已加载 Hello 插件 1.0.0
```

## 看不到插件？先检查这几项

- 插件行显示「加载失败」：点开插件详情看原因，常见有：
  - `plugin.json` 不是合法 JSON（多了逗号、少了引号、用了中文标点）。
  - 缺少 `standard` 字段，或值不是 `tps-2027.1`。
  - `main` 写的类名和实际类名不一致。
  - 用了受限功能却没在 `permissions` 里声明，会提示「未声明权限」。
  - 插件 `id` 和已安装的插件重复。
- 直接把文件放进 `.tcl/plugins/` 的，要在插件页点「刷新」才会出现。
- 只有 `.jar` 没有 `plugin.json` 不能当插件用，会显示「压缩包内没有 plugin.json」。

## 下一步

- [plugin.json 清单](/manifest)：全部字段说明
- [界面与布局](/ui)：页面和按钮能放在哪
- [能力手册](/capabilities)：网络、文件、进程、桌面
- [完整示例与模板](/examples)：可以直接复制的完整代码
- [API 参考](/api)：所有接口
