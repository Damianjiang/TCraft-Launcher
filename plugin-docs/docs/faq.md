---
title: 常见问题
description: TCraft Launcher 插件常见问题：加载、导入、Java 版本、空白页面、权限与发布。
---

# 常见问题

## 插件没有出现在「更多」里

1. 打开「更多 → 插件」，确认状态不是「已禁用」。
2. 确认插件目录是 `.tcl/plugins/<id>/`，内含 `plugin.json` 和 `main` 指向的 jar。
3. 查看 `.tcl/log/launcher.log` 里的 `[插件][<id>] 加载失败` 与异常堆栈；点「刷新」重新扫描。插件异步加载，首次进入可能尚未完成。

## 导入 zip 失败

- zip 根目录必须直接包含 `plugin.json`，不能再套一层文件夹。
- 单个插件最多 4096 个文件、解压后不超过 512 MB。
- 路径中不能出现 `..`；清单 `id` 只能用字母、数字、点、下划线和短横线。

## 提示「缺少 main 类」

`plugin.json` 的 `main` 是完整类名，不是文件名：

```json
{ "main": "com.example.MyPlugin" }
```

类必须 `implements TcraftPlugin`，为 `public` 且有无参构造函数。

## 提示 Java 版本不兼容

插件 jar 必须用 Java 17 编译：

```bash
javac --release 17 -cp TCraftLauncher-1.4.10.jar -d out src/com/example/MyPlugin.java
```

JDK 21/25 编译时指定 `--release 17` 也可以；不要用 `--release 21`。

## 插件加载了但页面是空白

- builder 返回 `null` 是正常的，内容通过 `view.add(...)` 添加。
- 确认 builder 内未抛异常；异常记录在日志里。
- 不要复用已属于其他父节点的 Node；页面每次打开都会重建，状态放进字段或 `Storage`。

## 修改代码后没有生效

「更多 → 插件」里点「重载」，或禁用再启用。重载会创建新的类加载器，静态字段会被重置。

## 删除插件提示文件被占用

Windows 下 jar 被类加载器持有句柄时无法删除。先禁用插件再删除；启动器会把文件移入回收站，失败时提示具体文件。

## 插件能联网、执行命令、访问文件或控制鼠标吗

可以。`ctx.network()` 支持 HTTP/下载/WebSocket/TCP/UDP，`ctx.processes()` 执行命令并读取输出，`ctx.desktop()` 截图、移动鼠标、点击和输入。使用前要在清单 `permissions` 声明所需权限，首次调用会弹出 TCL 授权框，拒绝时抛出 `PermissionDeniedException`。权限弹窗只拦截 API 调用，代码插件仍同进程运行、没有完整沙箱；涉及删除、上传、键鼠操作时先用 `ctx.dialogs().confirmDanger(...)` 确认，只读写自己的数据目录和用户明确选择的文件。

## 为什么回调里直接联网会卡住界面

`onLoad`、页面 builder、按钮和命令回调都在 JavaFX 线程。网络、文件、进程和截图放进 `ctx.scheduler().async(...)`，更新控件再用 `ctx.scheduler().ui(...)`。

## 插件可以依赖其他库吗

可以。依赖一起打进插件 jar（fat jar），或作为独立 jar 放在插件目录根部 / `lib/`；类加载器按插件隔离，互不影响。JavaFX 由启动器提供，不要打进插件。

## 支持 FXML 和 WebView 吗

默认只加载 `javafx.controls`、`javafx.graphics`、`javafx.media`，不含 `javafx.fxml` 和 `javafx.web`。需要这些模块联系 TCraftLauncher 开发组，或在插件内用纯 Java 构建界面。

## 图标不显示

- 内置图标名必须存在于启动器 `res/icons/lucide`，例如 `puzzle`、`star`、`package`。
- 目录插件可用相对图片路径，例如 `"icon": "icon.png"`；jar 插件建议用内置图标。
- 名称拼错时回退到默认图标，不会导致加载失败。

## 插件会影响启动器体积吗

不会。插件是外部文件，不参与打包；启动器本身约 1 MB，插件按需安装、按需加载。

## 如何发布插件

1. 在仓库 Release 提供 `xxx-plugin.zip`，附上 `plugin.json`、版本号、兼容启动器版本和截图。
2. 建议在仓库 README 标注 `tcraft-plugin` 主题，方便检索。

插件市场与在线索引还在规划中。

## 文档里的示例能直接运行吗

可以。示例基于 `tcraft.api` 公开 API，按[快速开始](/guide)编译即可。文档与启动器不一致时，以启动器 JAR 中的 `tcraft.api` 类为准。
