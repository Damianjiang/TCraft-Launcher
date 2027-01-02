---
title: 进阶与参考资料
description: TCraft Launcher 插件的生命周期、类加载、线程、存储、性能与外部参考。
---

# 进阶与参考资料

## 生命周期与状态

| 状态 | 何时出现 | 可以做什么 |
| --- | --- | --- |
| `disabled` | 插件被禁用，或清单校验通过但还没加载 | 在插件页重新启用；不能贡献页面与命令 |
| `loaded` | `onLoad` 完成；手动启用时还会执行 `onEnable` | 页面、按钮、命令、事件全部可用 |
| `failed` | 清单错误、入口类异常、标准版本不受支持、id 重复 | 看详情里的错误；修正后重载或重装 |
| `removed` | 删除流程进行中 | 等待文件移入回收站，数据目录仍保留 |

禁用会调用 `onDisable()` 并关闭类加载器；重新启用会新建类加载器并再次执行 `onLoad`。长期保存的状态写进 `ctx.storage()`，不要放在静态字段。

## 类加载与依赖

- 每个插件有独立 `URLClassLoader`，父加载器是启动器，`tcraft.api` 与 JavaFX 由启动器提供。
- 目录插件的根目录、`lib/*.jar` 进入同一个类加载器；单 jar 插件只加载自身。
- 不要把 `tcraft.api`、JavaFX 打进插件，重复类可能造成 `LinkageError`；第三方库放 `lib/`，不要和入口 jar 一起 shaded。
- 插件的静态单例只在本次加载期间有效，重载后是新的类与新的实例。

## 线程模型

生命周期回调、页面构建、按钮与命令回调都在 **JavaFX Application Thread** 执行。

```java
// Wrong: a sync download on the UI thread freezes the window
String json = ctx.network().get(url);

// Right: IO in a background task, update widgets on the UI thread
ctx.scheduler().async(() -> {
    try {
        String json = ctx.network().get(url);
        ctx.scheduler().ui(() -> label.setText(json));
    } catch (IOException e) {
        ctx.scheduler().ui(() -> ctx.dialogs().error("请求失败", e.getMessage()));
    }
});
```

- 不要在 `onLoad` 里做耗时操作；启动器会等待它返回。
- 后台线程不要直接改 JavaFX 节点，改用 `ctx.scheduler().ui(...)`。
- 周期任务用 `ctx.scheduler().repeat(...)`，插件禁用/重载自动关闭；插件自己创建的线程要在 `onDisable` 里停止。

## 存储与数据目录

`ctx.storage()` 对应 `.tcl/plugins/.data/<插件 id>/storage.properties`：

```java
ctx.storage().set("lastLaunch", System.currentTimeMillis());
ctx.storage().save();
ctx.storage().set("limit", 120);
ctx.storage().save();
int limit = ctx.storage().getInt("limit", 20);
long last = ctx.storage().getLong("lastLaunch", 0L);
```

- 存储按插件 id 隔离；覆盖安装会保留，删除插件也不会自动清空。
- 值按字符串保存，`getInt/getLong/getDouble/getBool` 自动转换；写入后调用 `save()`，高频写入建议合并。
- 不要把大文件塞进 properties；图片、缓存、数据库放插件自己的数据目录。

## 界面约定

- 优先使用 `Widgets`（`card`、`label`、`button`、`row`）保持与启动器一致的圆角、间距和配色。
- 页面根节点放进滚动容器；不要给根节点设置固定超大高度，列表多时分页或懒加载。
- 主题色、字体、阴影随浅色/深色模式变化；不要硬编码只适合一种背景的颜色。
- 自定义控件可用 `ctx.stage()` / `ctx.scene()`，避免替换启动器核心节点；重页面在第一次打开时再创建内容。

## 打包与缩略图

推荐目录结构：

```text
plugins/com.example.stats/
├── plugin.json
├── stats.jar
├── icon.png          # 列表小图标 建议 1:1 64×64 或 128×128
├── thumbnail.png     # 详情页大图 建议 16:9 或 1:1 不小于 512×512
└── lib/
    └── gson-2.10.1.jar
```

清单中可显式指定：

```json
{
  "icon": "icon.png",
  "thumbnail": "thumbnail.png"
}
```

`preview` 是 `thumbnail` 的别名。未声明时，启动器依次寻找 `icon.png`、`icon.jpg`、`logo.png` 作为小图标，以及 `thumbnail.png`、`preview.png`、`cover.png`、`icon.png`、`logo.png` 作为详情缩略图。支持 PNG / JPG / GIF / BMP / WebP；WebP 解码库由启动器首次启动时自动补齐。

导入限制：

- 最多 4096 个文件，解压后不超过 512 MB。
- 禁止 `../` 路径穿越；清单或图片路径不允许跳出插件目录。
- 同一个 `id` 只允许一个插件；重复 id 标记为加载失败；`.zip` / `.jar` 导入后展开为 `plugins/<id>/`。

## 调试清单

| 现象 | 优先检查 |
| --- | --- |
| 插件页显示「加载失败」 | 详情里的错误、`plugin.json` 的 `standard`、`main` 与包形态 |
| 日志没有「已加载」 | 入口类是否实现 `TcraftPlugin`、构造函数是否能访问 |
| 页面或按钮不出现 | 是否在 `onLoad` 中注册、插件是否处于启用状态 |
| 命令找不到 | 命令名是否重复、是否在插件加载完成前调用 |
| 图片不显示 | 路径是否相对插件根目录、格式是否受支持、文件是否超过 8 MB |

日志位置：`.tcl/log/launcher.log`。开发时保留一个测试插件目录，修改后点「刷新」或在详情里「重新加载」，不必重启启动器。

## 性能建议

- 长列表每页 10–20 项，分页或懒加载；不要一次创建上千个 JavaFX 节点。
- 图片按显示尺寸解码并缓存，列表小图不要加载原图。
- 避免在 `onLoad`、页面构建、按钮回调里同步访问网络或磁盘。
- 事件监听、线程池和定时任务在插件禁用时清理；`ctx.scheduler()` 自动关闭。
- 大量文本用 `Label.setWrapText(true)` 并限制最大宽度；动画用 `Timeline` / `Transition`，不要忙循环。

## 兼容性基线

| 项目 | 版本 |
| --- | --- |
| Java | 17（`javac --release 17`） |
| JavaFX | 17.0.x |
| 插件标准 | `tps-2027.1` |
| 客户端 | TCraft Launcher 1.4.10 |

插件统一使用 TCraft 插件通用标准（TPS）；不兼容的签名变更会提升标准版本号，旧标准版本的插件会被拒绝加载。

## 外部参考资料

- [JavaFX 17 API 文档](https://openjfx.io/javadoc/17/) —— 控件、布局、动画、属性和事件。
- [JavaFX CSS Reference](https://openjfx.io/javadoc/17/javafx.graphics/javafx/scene/doc-files/cssref.html) —— 选择器、颜色、背景与字体。
- [VitePress 文档](https://vitepress.dev/zh/) —— 本站使用的静态文档框架。
- [Minecraft Wiki：版本清单](https://minecraft.wiki/w/Version_manifest.json) —— 原版版本 JSON 与资源索引说明。
- [Fabric 文档](https://docs.fabricmc.net/) —— Fabric Loader / API 的官方开发文档。
- [NeoForge 文档](https://docs.neoforged.net/) —— NeoForge 模组开发与版本信息。
- [Lucide 图标](https://lucide.dev/icons/) —— 启动器内置图标名对应的图标集。
- [jwebp](https://github.com/Glavo/jwebp) —— JavaFX 的 WebP 解码支持。
- [EasyTier](https://github.com/EasyTier/EasyTier) —— 启动器联机功能使用的网络组件。

## 第三方许可与来源

### Lucide 图标（ISC）

启动器内置图标来自 [Lucide](https://lucide.dev/icons/)，打包的 SVG 位于 `res/icons/lucide/`。Lucide 以 ISC 许可证发布，文本如下：

```text
ISC License

Copyright (c) 2022 Lucide contributors

Permission to use, copy, modify, and/or distribute this software for any
purpose with or without fee is hereby granted, provided that the above
copyright notice and this permission notice appear in all copies.

THE SOFTWARE IS PROVIDED "AS IS" AND THE AUTHOR DISCLAIMS ALL WARRANTIES
WITH REGARD TO THIS SOFTWARE INCLUDING ALL IMPLIED WARRANTIES OF
MERCHANTABILITY AND FITNESS. IN NO EVENT SHALL THE AUTHOR BE LIABLE FOR
ANY SPECIAL, DIRECT, INDIRECT, OR CONSEQUENTIAL DAMAGES OR ANY DAMAGES
WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS, WHETHER IN AN ACTION
OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION, ARISING OUT OF OR IN
CONNECTION WITH THE USE OR PERFORMANCE OF THIS SOFTWARE.
```

### jwebp（Apache-2.0）

WebP 解码使用 [jwebp](https://github.com/Glavo/jwebp)，按 Apache License 2.0 发布，完整文本见 `res/licenses/jwebp-LICENSE.txt`。

### EasyTier

联机网络组件使用 [EasyTier](https://github.com/EasyTier/EasyTier)，许可证以其上游仓库所列为准。

### 字体来源

启动器与文档站均未内置打包字体，界面使用操作系统自带的系统字体栈（SF Pro Text、Segoe UI、PingFang SC、Microsoft YaHei、Noto Sans SC 等）；各字体权利归各自权利人所有。

## 文档站维护

文档源码在仓库 `plugin-docs/`，使用 VitePress + Teek：

```bash
cd plugin-docs
npm install
npm run docs:dev
npm run docs:build
```

`docs:build` 输出到项目里的 `website/wiki/`。部署到 GitHub Pages 时设置 `BASE_PATH=/TCraft-Launcher/wiki/`；独立部署到网站根路径时设置 `BASE_PATH=/wiki/`，再正常构建。
