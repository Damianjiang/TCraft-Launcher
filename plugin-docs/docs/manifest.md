---
title: plugin.json 清单
description: TCraft Launcher 插件清单的字段、校验规则、图标与封装形态。
---

# plugin.json 清单

`plugin.json` 是插件的唯一必需入口文件，UTF-8 编码，放在插件目录根部，或放在单 jar / zip 的根目录（也可以在一层子目录内）。

::: warning TCraft 插件通用标准（TPS）
插件清单统一使用 TCraft 插件通用标准（TPS），当前标准版本为 `tps-2027.1`。所有插件清单都必须声明 `"standard": "tps-2027.1"`：含 `main` 的包按桌面代码插件加载，不含 `main` 的包按便携声明式插件加载。

- 代码插件：桌面 JavaFX 插件，仅电脑版；安卓端识别为「仅桌面」，不可启用。
- 便携插件：声明式包，电脑版与安卓版共用，字段、限额与动作见 [便携插件](/portable)。

缺少 `standard` 或填写不受支持的标准版本时会在校验阶段拒绝加载。本页后续字段、校验规则与导入限制以代码插件为主。
:::

## 字段（代码插件）

| 字段 | 类型 | 必需 | 说明 |
| --- | --- | --- | --- |
| `id` | string | 是 | 插件唯一标识，2–64 位，只允许字母、数字、`.`、`_`、`-`，必须以字母或数字开头 |
| `name` | string | 是 | 显示名称，会出现在插件列表和「更多」左栏 |
| `version` | string | 是 | 版本号，建议语义化版本，如 `1.0.0` |
| `standard` | string | 是 | TCraft 插件通用标准版本，当前仅支持 `tps-2027.1` |
| `main` | string | 是 | 入口类完整类名，必须实现 `tcraft.api.TcraftPlugin` |
| `author` | string | 否 | 作者名，显示在插件列表与详情 |
| `description` | string | 否 | 一句话描述，显示在插件详情 |
| `icon` | string | 否 | 内置图标名（如 `puzzle`、`star`、`package`），或插件根目录内的相对图片路径 |
| `thumbnail` | string | 否 | 插件详情页缩略图，插件根目录内的相对图片路径；也可写 `preview` |
| `website` | string | 否 | 项目主页，保留字段，显示在详情里 |
| `permissions` | string[] | 否 | 要使用的受限 API 权限，只写需要的；缺省为空。可用值见下文「权限声明」 |
| `onInstall` | string[] | 否 | 首次导入后自动执行的命令名列表，命令必须已在 `onLoad` 中注册 |

未知字段会被忽略，方便以后扩展。

## 最小清单

```json
{
  "id": "demo.hello",
  "name": "Hello 插件",
  "version": "1.0.0",
  "standard": "tps-2027.1",
  "main": "HelloPlugin"
}
```

## 完整清单

```json
{
  "id": "com.example.stats",
  "name": "游戏时长统计",
  "version": "2.1.0",
  "author": "Example",
  "description": "记录每个实例的启动时长，并在插件页面展示排行榜。",
  "icon": "assets/icon.png",
  "thumbnail": "assets/cover.png",
  "main": "com.example.stats.StatsPlugin",
  "website": "https://example.com/stats",
  "standard": "tps-2027.1",
  "permissions": ["network", "storage"],
  "onInstall": ["stats.welcome"]
}
```

## 校验规则（代码插件）

加载前检查：

- `id` 非空且符合命名规则；同一个 `id` 只允许一个插件，重复时后发现的标记为「加载失败」。
- `name`、`version`、`standard`、`main` 不能为空。
- `standard` 必须为受支持的标准版本（当前 `tps-2027.1`）；填写其他值会提示不支持的插件标准。
- `main` 类必须能被实例化，并且实现 `TcraftPlugin`。
- `permissions` 里的每一项都必须是受支持的权限标识，未知值会拒绝加载。

任何一项失败，插件在「更多 → 插件」里标记为「加载失败」，详情给出具体原因。便携插件的校验规则见 [便携插件](/portable#限额) 与 [权限与动作](/portable#权限与动作)。完整事件清单与监听方式见 [启动器事件](/events)。

## 权限声明

`permissions` 只写实际需要的权限。未声明的权限不会弹窗，直接拒绝；首次使用已声明权限时会弹出 TCL 授权框，允许后记住当前插件版本，拒绝则跳过该操作，升级版本后会重新询问。可在插件详情查看状态并「重置权限」。

| 权限 | 能做什么 |
| --- | --- |
| `storage` | 读写插件自己的配置与存储 |
| `network` | 发网络请求、下载、WebSocket、TCP、UDP |
| `files` | 读写、移动或删除本机文件（下载与截图写入文件也需要） |
| `processes` | 启动命令行或其他本机程序 |
| `desktop` | 截屏、移动鼠标、模拟键盘输入 |
| `clipboard` | 读写系统剪贴板 |
| `openlink` | 用系统浏览器或默认程序打开链接、文件、文件夹 |
| `toast` | 在启动器内显示提示消息 |
| `launcher` | 切换实例或启动游戏 |
| `system` | 读取用户名、主机名、路径、环境变量或系统属性 |

被拒绝时受限 API 抛出 `tcraft.api.PermissionDeniedException`，不会执行操作。便携插件只能使用其中五种，见 [便携插件](/portable#权限与动作)。

::: warning
权限弹窗只拦截 `tcraft.api` 接口，不是完整沙箱：代码插件仍在启动器进程内，可以直接调用原生 Java API 绕过。只安装可信来源的代码插件。
:::

## 图标与缩略图

`icon` 支持两种写法：

1. **内置图标名**：`puzzle`、`star`、`package`、`folder-open`、`power`、`info`、`refresh-cw`、`trash-2`、`triangle-alert` 等。
2. **相对图片路径**：相对于插件根目录，例如 `icon.png`、`assets/logo.jpg`；目录插件和单 jar 插件都支持。支持 `.png`、`.jpg`、`.jpeg`、`.gif`、`.bmp`、`.webp`，单张图片不超过 8 MB。

```json
{
  "icon": "assets/icon.png",
  "thumbnail": "assets/cover.png"
}
```

没有显式声明时，启动器会自动寻找：

| 用途 | 自动尝试的文件名 |
| --- | --- |
| 列表小图标 | `icon.png`、`icon.jpg`、`icon.jpeg`、`icon.gif`、`icon.webp`、`logo.png` |
| 详情缩略图 | `thumbnail.png`、`preview.png`、`cover.png`、`icon.png`、`logo.png` |

`thumbnail` 也接受别名 `preview`。图片路径不能以 `/` 开头，也不能包含 `..`；缩略图只在详情里展示，不占用列表行高度。

## 目录插件与单 jar（代码插件）

| 形态 | 加载方式 | 说明 |
| --- | --- | --- |
| `plugins/<id>/plugin.json` | 读取目录清单，classpath 包含根目录 `*.jar` 与 `lib/*.jar` | 推荐，方便热重载与资源文件 |
| `plugins/<name>.jar` | 从 jar 内读取 `plugin.json`，classpath 只有这个 jar | 适合纯代码插件 |
| `.zip` / `.jar` 导入 | 启动器展开到 `plugins/<id>/`，写入 `plugin.json` | 用户一键安装 |

### 导入限制

代码插件：

- 最多 4096 个文件，解压后不超过 512 MB。
- 禁止 `../` 路径穿越。
- 同 `id` 已存在时提示覆盖；覆盖安装先卸载旧插件再删除旧目录。

便携插件：zip 压缩后 ≤ 2 MiB，解压后 ≤ 2 MiB，文件数 ≤ 256；禁止可执行文件与路径穿越。完整规则见 [便携插件](/portable#包结构与安装位置)。

## 依赖 jar

目录插件可以把依赖放在插件根目录或 `lib/`，启动器把它们全部加入同一个类加载器：

```text
plugins/com.example.stats/
├── plugin.json
├── stats.jar
└── lib/
    ├── gson-2.10.1.jar
    └── commons-lang3.jar
```

::: warning
不要把启动器自带的 `tcraft.api` 或 JavaFX 打包进插件，类加载器会优先使用启动器提供的版本。
如果插件自带同名类，可能产生冲突。第三方库建议放到 `lib/`，不要 shaded 进入口 jar。
:::

## 清单版本与更新

插件更新时递增 `version`；启动器按 `id` 判断是否为同一个插件。覆盖安装后，`.tcl/plugins/.data/<id>/` 中的配置与存储会保留，卸载插件时数据目录也不会自动删除。
