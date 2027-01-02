---
title: 便携插件（TPS 声明式）
description: TCraft Launcher 电脑版与安卓版共用的声明式插件包，2 MiB 上限、权限声明。
---

# 便携插件（TPS 声明式）

便携插件是纯声明式包，不含可执行代码，电脑版与安卓版按同一套 TCraft 插件通用标准（TPS，当前 `tps-2027.1`）的字段、限额和文案渲染。

## 标准与包形态

清单必须声明 `"standard": "tps-2027.1"`：含 `main` 的包按代码插件加载，不含 `main` 的包按声明式便携插件加载。

| 形态 | 识别方式 | 可用端 |
| --- | --- | --- |
| 桌面 JavaFX 代码插件 | `standard` + `main` | 仅电脑版，安卓端识别为「仅桌面」，不可启用 |
| 便携声明式插件 | `standard` 且无 `main` | 电脑版与安卓版均可安装、启用、停用、删除 |

便携插件不允许出现 `.jar`、`.class`、`.exe`、`.dll`、`.so`、`.bat`、`.sh` 等可执行文件，只允许声明式动作。

## 包结构与安装位置

```text
<id>.zip
├── plugin.json          # 必需，UTF-8
├── pages/home.json      # 页面文件，路径由 plugin.json 指定
└── assets/icon.png      # 可选图片，只允许相对路径
```

安装后的目录结构双端一致，根目录位置不同：

```text
plugins/<id>/plugin.json
plugins/<id>/pages/*.json
plugins/<id>/assets/*
plugins/.data/<id>/store.properties   # 键值存储
```

- 桌面根目录为 `<tcl>/plugins/`，安卓根目录为 `filesDir/plugins/`。
- 删除插件时删除 `plugins/<id>`，保留 `.data/<id>`。
- 禁止路径穿越、绝对路径、`..`、符号链接、重名条目。
- zip 内允许一层前缀目录，导入时自动剥掉。

## 限额

| 项目 | 上限 |
| --- | --- |
| zip 压缩后体积 | ≤ 2 MiB（2,097,152 字节） |
| 解压后总体积 | ≤ 2 MiB（2,097,152 字节） |
| 文件数 | ≤ 256 |

双端使用同一组常量，超出即拒绝导入。

## plugin.json 字段

```json
{
  "id": "dev.portable.demo",
  "name": { "zh_CN": "便携示例", "zh_TW": "可攜範例", "en": "Portable Demo" },
  "version": "1.0.0",
  "author": "TCraftLauncher 开发组",
  "description": { "zh_CN": "演示便携插件", "zh_TW": "示範可攜外掛", "en": "Portable plugin demo" },
  "standard": "tps-2027.1",
  "icon": "assets/icon.png",
  "permissions": ["storage", "clipboard", "openlink", "toast"],
  "pages": [
    { "id": "home", "title": { "zh_CN": "示例", "zh_TW": "範例", "en": "Demo" }, "file": "pages/home.json" }
  ],
  "commands": [
    { "name": "demo.hello", "description": { "zh_CN": "打招呼", "zh_TW": "問候", "en": "Say hello" }, "action": { "type": "toast", "text": "Hello" } }
  ],
  "events": [
    { "name": "game.crash", "action": { "type": "toast", "title": "游戏崩溃", "text": "{{event.instance}}：{{event.reason}}" } }
  ]
}
```

| 字段 | 必需 | 规则 |
| --- | --- | --- |
| `id` | 是 | 2–64 位，`[A-Za-z0-9][A-Za-z0-9._-]*`，全局唯一 |
| `name` | 是 | 字符串或三语对象；对象缺少 `zh_CN` 时取任意一列 |
| `version` | 是 | 非空，建议语义化版本 |
| `standard` | 是 | 必须为 `tps-2027.1` |
| `main` | 禁止 | 便携插件不得出现 `main`，出现即按代码插件校验 |
| `author` | 否 | 默认 `TCraftLauncher 开发组` |
| `description` | 否 | 支持三语对象 |
| `icon` | 否 | 相对图片路径（png/jpg/jpeg/webp/gif）；桌面额外接受内置图标名 |
| `permissions` | 否 | 取值见下文，缺省为空 |
| `pages` | 是 | 1–8 个，`id` 匹配 `[a-z0-9][a-z0-9._-]{0,31}`，`file` 必须在包内 |
| `commands` | 否 | 0–16 个，`name` 匹配 `[a-z0-9][a-z0-9._-]{0,63}`，全局唯一 |
| `events` | 否 | 0–64 个，`name` 为事件名或 `*`，`action` 为声明式动作；完整事件表见 [启动器事件](/events) |

## 三语对象规则

三语对象只认 `zh_CN`、`zh_TW`、`en` 三个键。

解析顺序：当前语言 → `zh_CN` → 任一非空列 → 空串。

桌面语言模式 `0=简中 1=英文 2=繁中`，安卓 `Lang.activeMode()` 同义。

## 页面 JSON

```json
{
  "title": { "zh_CN": "服务器状态", "zh_TW": "伺服器狀態", "en": "Server status" },
  "subtitle": { "zh_CN": "来源：示例接口", "zh_TW": "來源：範例介面", "en": "Source: example endpoint" },
  "source": { "url": "https://example.com/status.json" },
  "refresh": 300,
  "widgets": [
    { "type": "heading", "text": { "zh_CN": "今天", "zh_TW": "今日", "en": "Today" }, "subtitle": { "zh_CN": "数据每 5 分钟刷新", "zh_TW": "資料每 5 分鐘重新整理", "en": "Data refreshes every 5 minutes" } },
    { "type": "text", "text": { "zh_CN": "在线人数：{{source.players.online}}", "zh_TW": "線上人數：{{source.players.online}}", "en": "Players online: {{source.players.online}}" }, "tone": "muted" },
    { "type": "stats", "items": [
      { "label": { "zh_CN": "在线", "zh_TW": "線上", "en": "Online" }, "value": "{{source.players.online}}" },
      { "label": { "zh_CN": "版本", "zh_TW": "版本", "en": "Version" }, "value": "{{source.version}}" }
    ]},
    { "type": "buttons", "items": [
      { "label": { "zh_CN": "刷新", "zh_TW": "重新整理", "en": "Refresh" }, "style": "primary", "action": { "type": "refresh" } },
      { "label": { "zh_CN": "打开官网", "zh_TW": "開啟官網", "en": "Open website" }, "action": { "type": "open", "url": "https://example.com" } }
    ]}
  ]
}
```

页面字段：

- `title` / `subtitle`：可选，三语对象或字符串。
- `source`：可选，HTTP GET 数据源；有 `source` 时页面必须声明 `network` 权限。
- `refresh`：可选，自动刷新秒数；`0` 表示关闭，非 0 时最小 `60`。
- `widgets`：1–200 个，嵌套深度 ≤ 5。

### 控件表

| type | 字段 | 说明 |
| --- | --- | --- |
| `heading` | `text`、`subtitle?` | 页内大标题 |
| `text` | `text`、`tone?`（`normal`/`muted`/`accent`/`danger`）、`size?`（11–24） | 段落，自动换行 |
| `card` | `title?`、`widgets` | 卡片容器，内嵌控件 |
| `stats` | `items[{label, value}]` | 两列指标，最多 6 项 |
| `list` | `source`、`item{title, subtitle?, badge?}`、`empty?` | `source` 指向 JSON 数组，最多显示 50 项 |
| `buttons` | `items[{label, style?, action}]` | `style`：`normal`/`primary`/`danger`；一行内自动换行 |
| `image` | `src`、`height?`（40–240） | 包内相对图片；单张 ≤ 512 KiB |
| `input` | `id`、`hint?`、`initial?`、`submit?`（动作） | 单行输入，`id` 匹配 `[a-z0-9_]{1,32}` |
| `divider` | 无 | 分隔线 |
| `space` | `height?`（4–40） | 垂直留白 |

## 模板占位

字符串字段支持 <code v-pre>{{...}}</code> 占位，渲染前替换；未知路径替换为空串。

- <code v-pre>{{source.a.b}}</code> / <code v-pre>{{source.0.name}}</code>：页面 `source` 返回的 JSON，按点路径取值。
- <code v-pre>{{body}}</code>：`source` 原始响应文本，截断 4096 字符。
- <code v-pre>{{store.key}}</code>：插件存储值。
- <code v-pre>{{input.id}}</code>：当前页面输入框的值。
- <code v-pre>{{plugin.name}}</code>、<code v-pre>{{plugin.version}}</code>、<code v-pre>{{launcher.version}}</code>。
- <code v-pre>{{event.name}}</code>、<code v-pre>{{event.time}}</code>、<code v-pre>{{event.platform}}</code>、<code v-pre>{{event.standard}}</code>：仅事件动作内可用，表示触发事件的信息。
- <code v-pre>{{event.键名}}</code>：事件酬载中的对应字段，例如 <code v-pre>{{event.instance}}</code>、<code v-pre>{{event.reason}}</code>。

数字、布尔按原样转字符串，`null` 与缺失为空串；单字段替换结果最长 2000 字符。

## 权限与动作

权限固定五种：`network`、`storage`、`clipboard`、`openlink`、`toast`。

| 动作 type | 字段 | 必需权限 |
| --- | --- | --- |
| `toast` | `title?`、`text`、`style?`（`info`/`error`） | `toast` |
| `copy` | `text` | `clipboard` |
| `open` | `url` | `openlink` |
| `goto` | `page` | 无 |
| `refresh` | `page?`（缺省当前页） | 无 |
| `store.set` | `key`、`value` | `storage` |
| `store.clear` | `key?`（缺省清空） | `storage` |
| `http` | `url`、`method?`（`GET`/`POST`）、`body?`、`store?`、`refresh?`、`page?` | `network`（`store?` 另需 `storage`） |

静态校验：页面 `source`、控件动作、命令动作与事件动作里出现的动作类型，所需权限必须已在 `permissions` 声明；缺少即拒绝导入，错误文案带权限名。动作类型未知也拒绝导入。

运行授权：电脑版第一次执行需要权限的动作，或打开带 `source` 的页面时，会弹出 TCL 授权框；选「允许」记住当前插件版本，选「拒绝」阻断该操作，更新版本后会重新询问。可在「更多 → 插件」详情查看各权限状态并「重置权限」。未授权的 <code v-pre>{{store.key}}</code> 显示为空串；自动刷新只在已授权时请求网络。

## 事件动作

`events` 数组中的每一项在匹配事件到来时执行 `action`，动作类型与上表一致。事件动作同样在界面线程执行；执行失败会写入日志并触发 `plugin.error`（`operation` 为 `event.action`）。完整事件名、酬载字段与示例见 [启动器事件与通用插件标准](/events)。

## 双端行为差异

| 行为 | 电脑版 | 安卓版 |
| --- | --- | --- |
| 识别代码插件 | 声明 `standard` 且含 `main` | 显示「仅桌面」，禁止启用 |
| 识别便携插件 | 声明 `standard` 且无 `main` | 同左 |
| 导入 `zip` | 文件选择器 / 拖入 | 系统文件选择器（`application/zip`、`application/octet-stream`） |
| 导入前预览 | 名称、版本、标识、标准、格式、权限、覆盖提示 | 同 `id` 已存在时提示覆盖，不展示详细信息 |
| 管理操作 | 启用 / 禁用 / 删除 / 查看命令 | 同左 |
| 页面入口 | 「更多」左栏，键 `plugin:<pluginId>:<pageId>` | 「插件」分区左栏，同一键格式 |
| 命令 | 全局命令表，插件详情可运行 | 插件详情列出，点击「运行」执行动作 |
| 存储 | `.data/<id>/store.properties` | 同路径（Properties 格式） |
| 语言 | `Lang.mode` 0/1/2 | `Lang.activeMode()` 0/1/2 |

页面键为 `plugin:<pluginId>:<pageId>`。

## 导入、启用、停用、删除

- 导入：每次最多导入一个插件包；桌面导入前预览名称、版本、标识、标准、格式与权限；同 `id` 已存在时提示覆盖。覆盖安装先卸载旧插件，再替换插件目录。
- 启用：在插件详情切换为启用，注册页面与命令。
- 停用：卸载页面与命令，保留存储。
- 删除：删除 `plugins/<id>`，保留 `.data/<id>` 中的存储。

## 存储与网络约束

运行期约束双端一致：

- `open` 只接受 `https://` 或 `http://`；其它协议、含账号密码的 URL 拒绝。
- `http`：只允许 http/https，连接超时 8 秒，读取超时 15 秒，响应 ≤ 512 KiB，最多跟随 3 次重定向；请求头 `User-Agent: TCraft-Launcher/<launcher version>`；不落盘。
- `store` 单插件总量 ≤ 64 KiB，超出时抛出「插件存储已满」，不覆盖旧值。
- `source` 失败不阻断页面渲染：页面显示控件原样文本，错误以 toast 或状态行提示「网络请求失败」。

## 常见错误

| 提示 | 原因 |
| --- | --- |
| 插件包超过 2MB 上限 | zip 压缩后超过 2,097,152 字节 |
| 解压后超过 2MB 上限 | 解压后总体积超过 2,097,152 字节 |
| 插件包文件过多 | 文件数超过 256 |
| 插件包包含不允许的文件类型 | 出现可执行文件或禁止的后缀 |
| 页面文件缺失 | `pages.file` 指向的文件不在包内 |
| 页面格式无效 | 页面 JSON 结构或字段不合法 |
| 未声明权限： | 动作所需权限未写入 `permissions` |
| 权限被拒绝 | 用户拒绝授权，或当前插件版本未授权该权限 |
| 不允许的动作： | 动作类型未知 |
| 插件存储已满 | 存储总量超过 64 KiB |
| 不允许的地址 | URL 协议或内容被拒绝 |
| 请求超时 | 连接或读取超时 |

接口与限制以客户端实际版本为准。
