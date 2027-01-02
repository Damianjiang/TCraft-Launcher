---
title: 启动器事件与通用插件标准
description: TCraft 插件通用标准的事件名称、负载字段、订阅方式与内置事件列表。
---

# 启动器事件与通用插件标准

TCraft Launcher 的插件事件统一采用 **TCraft 插件通用标准**（TCraft Plugin Standard，简称 **TPS**）。同一套事件名、事件封装和负载字段同时面向电脑版与安卓版，不再按客户端代际区分版本。

当前标准标识：`tps-2027.1`。

## 标准与平台

- `standard` 标识标准版本，当前只接受 `tps-2027.1`；事件封装的 `standard` 字段与插件清单里的 `standard` 一致。
- `platform` 标识事件来源平台：电脑版为 `desktop`，安卓版为 `android`。
- 事件名使用小写点分命名（如 `game.crash`、`instance.content.change`），跨平台保持一致。
- 事件负载是与语言无关的键值映射，只使用字符串、数字、布尔、列表、映射与 `null`。
- 插件清单必须声明 `"standard": "tps-2027.1"`，且标准版本必须受当前启动器支持。
- 电脑版已实现本文列出的全部事件。安卓版共用同一标准与事件契约，事件发射将在安卓端后续版本接入；声明式便携插件无需修改清单即可在两端复用。

## 事件封装

所有事件回调收到的都是同一个 `Event` 封装，包含以下字段：

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| `name` | string | 事件名 |
| `standard` | string | 标准版本，当前为 `tps-2027.1` |
| `platform` | string | `desktop` 或 `android` |
| `time` | number | 事件产生时的 Unix 毫秒时间戳 |
| `data` | object | 事件负载，只读映射 |

Java 中可以直接读取字段，也可以用辅助方法：

```java
ctx.events().on(LauncherEvents.GAME_CRASH, e -> {
    String instance = e.string("instance");
    int code = e.integer("exitCode", -1);
    long time = e.time();
    String report = e.string("crashReport");
    ctx.log("游戏崩溃：" + instance + "，退出码 " + code + "，报告 " + report);
});
```

`Event` 提供的取值方法：`string(key)`、`bool(key)`、`integer(key, def)`、`longValue(key, def)`、`number(key, def)`、`list(key)`、`data()`、`envelope()`。负载中不存在的键按空串、`false`、默认数字或空列表处理。

## 订阅与派发

```java
Consumer<Event> handler = e -> ctx.log("退出码 " + e.integer("exitCode", -1));

ctx.events().on(LauncherEvents.GAME_EXIT, handler);
ctx.events().once(LauncherEvents.APP_START, e -> ctx.log("启动完成"));
ctx.events().onAny(e -> ctx.log("任意事件：" + e.name));
ctx.events().off(LauncherEvents.GAME_EXIT, handler);
ctx.events().off(LauncherEvents.APP_START);
ctx.events().offAny(handler);
List<String> names = ctx.events().names();
```

- 回调在界面主线程执行：电脑版为 JavaFX 线程，安卓版为主线程；耗时或阻塞操作放到插件自己的调度器或后台线程。
- `onAny` 等价于订阅通配符 `*`，接收所有内置事件与插件自定义事件。
- 事件按注册顺序依次派发给启用中的插件；单个回调抛出异常只写入日志，不中断其他插件。
- 插件停用、重载或卸载时，启动器自动移除该插件的全部监听。
- 插件之间可以用 `ctx.events().emit("myplugin.refresh", data)` 广播自定义事件，自定义事件也使用同一封装；建议事件名带插件标识前缀。
- 任何内置事件都不会包含账户密码、访问令牌、刷新令牌或客户端令牌。

## 事件清单

### 应用、页面与配置

| 事件 | 负载字段 | 触发时机与说明 |
| --- | --- | --- |
| `app.start` | `version`、`standard`、`platform` | 插件加载完成、主界面就绪后触发；插件加载期间的事件早于它派发 |
| `app.exit` | `version`、`standard`、`platform` | 用户关闭启动器、启动后自动关闭或游戏退出后自动关闭前触发 |
| `settings.change` | `key`、`value`、`previous` | 启动器配置值发生实际变化时触发 |
| `data.export` | `path`、`files`、`bytes` | 启动器数据备份压缩包写入成功后触发；路径为最终输出文件 |
| `data.import` | `path`、`files`、`bytes` | 导入包校验并解压到待应用目录后触发；随后启动器会重启应用数据 |
| `page.open` | `page`、`previous` | 页面提交显示时触发；`page` 为页面键，`previous` 为上一个页面键或空串；同页重建时两者相同 |
| `page.close` | `page`、`next` | 切换到不同页面时触发；`page` 为离开的页面键，`next` 为目标页面键 |
| `engine.installed` | `version`、`terms`、`projects` | 中文引擎安装完成并重新加载词库后触发 |

### 实例

| 事件 | 负载字段 | 触发时机与说明 |
| --- | --- | --- |
| `instance.select` | `index`、`previousIndex`、`name`、`version`、`loader` | 当前选中实例发生变化时触发 |
| `instance.create` | `name`、`version`、`loader`、`loaderVersion`、`folder`，可选 `source`、`action` | 新建实例、复制实例或扫描导入实例后触发；`action` 可为 `copy`、`import` |
| `instance.update` | `name`、`version`、`loader`、`loaderVersion`、`folder` | 同名实例被更新或整合包覆盖原实例时触发 |
| `instance.delete` | `name`、`version`、`folder`，可选 `reason` | 删除实例时触发；安装失败回滚清理时 `reason` 为 `install_failed` |
| `instance.rename` | `name`、`oldName` | 实例重命名成功后触发；`name` 为新名称 |
| `instance.favorite` | `name`、`favorite` | 实例收藏状态切换后触发 |
| `instance.upgrade` | `name`、`fromVersion`、`toVersion`、`loader`、`loaderVersion`、`folder` | 实例升级游戏版本或加载器成功后触发 |
| `instance.export` | `name`、`version`、`path`、`format` | 整合包导出成功后触发；`format` 为 `zip` 或 `mrpack` |
| `instance.settings.change` | `instance`、`key`、`value`、`previous` | 当前实例的独立配置值发生实际变化时触发 |
| `instance.content.change` | `instance`、`kind`、`action`、`file`、`count`、`enabled` | 实例资源管理启用、禁用或删除文件后触发；`kind` 为资源类型，`action` 为 `toggle`、`enable`、`disable`、`delete`；批量操作的 `file` 为空串，`enabled` 为操作后的目标状态 |

### 游戏启动与崩溃

| 事件 | 负载字段 | 触发时机与说明 |
| --- | --- | --- |
| `game.launch` | `instance`、`version`、`folder`、`loader`、`loaderVersion`、`server` | 点击启动并通过账户要求后、真正创建启动流程前触发；`server` 为空串表示单机 |
| `game.launch.cancelled` | `instance`、`stoppedProcess` | 启动过程中用户点击取消时触发；`stoppedProcess` 表示是否终止了已创建的进程 |
| `game.launch.failed` | `instance`、`version`、`stage`、`exitCode`、`message` | 启动抛异常或游戏进程在窗口出现前退出时触发；`stage` 为 `launch` 或 `before_window` |
| `game.started` | `instance`、`version`、`loader`、`loaderVersion`、`folder`、`pid` | 游戏进程已启动且窗口就绪，进入运行状态后触发 |
| `game.exit` | `instance`、`version`、`exitCode`、`normal`、`stoppedByUser`、`durationMs` | 从运行状态退出时触发；`normal` 为退出码 0 或用户主动停止，`durationMs` 为从启动开始到退出的毫秒数 |
| `game.crash` | `instance`、`version`、`stage`、`exitCode`、`reason`、`advice`、`evidence`、`crashReport`、`log`、`message` | 检测到游戏异常退出或启动失败时触发；在弹出崩溃日志窗口前派发，详见下文 |
| `game.stop` | `instance`、`pid` | 用户确认强制关闭正在运行的游戏，或在启动完成前取消并终止已创建进程时触发 |

`game.crash` 的负载说明：

- `stage` 为触发崩溃报告的阶段，例如异常退出阶段或窗口出现前退出阶段。
- `exitCode` 为进程退出码，无法取得时为 `-1`。
- `reason` 为崩溃分析命中的首条原因；未开启崩溃分析或未命中规则时回退为 `stage`。
- `advice`、`evidence` 为对应建议与证据，可能为空串。
- `crashReport` 为实例运行目录下最新 `crash-reports` 文件的绝对路径；没有则为空串。
- `log` 为启动器捕获的最近 500 行游戏原始输出，总长截断到 12000 字符。
- `message` 为崩溃窗口标题文本；完整诊断内容仍通过启动器崩溃窗口展示。
- 游戏进程异常退出时，若已经进入运行监控，会先触发 `game.exit` 再触发 `game.crash`；若在窗口出现前退出，则先触发 `game.launch.failed` 再触发 `game.crash`，不会触发 `game.exit`；启动阶段直接抛异常只触发 `game.launch.failed`。插件监听崩溃应优先使用 `game.crash`。

### 账户

账户事件均不携带密码、访问令牌、刷新令牌或客户端令牌。`type` 取值：`offline`（离线）、`msa`（微软正版）、`legacy`（第三方皮肤站）、`nide`（统一通行证）。

| 事件 | 负载字段 | 触发时机与说明 |
| --- | --- | --- |
| `account.select` | `name`、`uuid`、`type`、`index` | 切换启动账户或登录后自动选中账户时触发 |
| `account.add` | `name`、`uuid`、`type`、`online` | 新增账户后触发；微软或皮肤站重复登录已有角色只更新，不再触发新增 |
| `account.remove` | `name`、`uuid`、`type`、`index` | 删除账户后触发；若删除的是当前账户，随后还会触发一次新的 `account.select` |
| `account.login.start` | `type`、`account`、`server` | 在线账户登录流程开始前触发；`account` 为登录名，`server` 为认证服务器地址或 `microsoft`；离线账户直接添加，不触发该事件 |
| `account.login.success` | `name`、`uuid`、`type`、`online`，可选 `server`、`added` | 登录成功并写入账户后触发；`name` 为游戏角色名，`added` 表示是否新增了账户 |
| `account.login.failed` | `type`、`account`、`reason` | 在线登录失败时触发；`reason` 为失败原因，主动取消不触发 |
| `account.refresh` | `name`、`success`、`error` | 在线账户皮肤刷新结束后触发；失败时 `error` 为错误原因 |

### 任务

任务事件在任务状态写入后延后到下一个界面帧派发，因此负载中的 `stage` 与 `error` 已包含调用方随后写入的最终值。

| 事件 | 负载字段 | 触发时机与说明 |
| --- | --- | --- |
| `task.added` | `id`、`title`、`state`、`progress`、`stage` | 任务加入任务队列时触发 |
| `task.cancel.requested` | `id`、`title` | 用户或插件首次请求取消任务时触发；同一任务只触发一次 |
| `task.complete` | `id`、`title`、`state`、`progress`、`stage`、`error` | 任务成功完成时触发；`state` 为 `done` |
| `task.failed` | `id`、`title`、`state`、`progress`、`stage`、`error` | 任务失败时触发；`state` 为 `failed` |
| `task.canceled` | `id`、`title`、`state`、`progress`、`stage`、`error` | 任务取消结束时触发；`state` 为 `canceled` |

### 备份与恢复

| 事件 | 负载字段 | 触发时机与说明 |
| --- | --- | --- |
| `backup.create` | `instance`、`name`、`id`、`path`、`files`、`servers`、`remark` | 实例备份压缩包创建并写入元数据后触发 |
| `backup.restore` | `instance`、`name`、`id`、`files`、`servers`、`serversOk`、`serverCount` | 备份还原操作结束后触发；`serversOk` 表示服务器列表是否还原成功 |
| `backup.update` | `instance`、`name`、`id`、`remark` | 修改备份名称或备注后触发 |
| `backup.delete` | `instance`、`name`、`id`、`path` | 删除单个托管备份后触发 |

### 插件生命周期与错误

| 事件 | 负载字段 | 触发时机与说明 |
| --- | --- | --- |
| `plugin.install` | `id`、`name`、`version` | 插件导入并完成首次安装流程后触发 |
| `plugin.loaded` | `id`、`name`、`version`、`standard`、`portable` | 插件加载成功并进入已启用状态后触发；`portable` 表示是否为便携插件 |
| `plugin.enabled` | `id`、`name`、`standard` | 插件从禁用切换为启用后触发 |
| `plugin.disabled` | `id`、`name` | 插件从启用切换为禁用后触发 |
| `plugin.unloaded` | `id`、`name` | 插件卸载清理完成后触发 |
| `plugin.failed` | `id`、`name`、`error` | 插件加载或启用失败时触发；`error` 为失败原因 |
| `plugin.reload` | `id`、`name`、`state`、`error` | 插件重载结束后触发；`state` 为重载后的状态 |
| `plugin.uninstall` | `id`、`name`、`version` | 插件卸载前触发 |
| `plugin.error` | `id`、`operation`、`message`，视来源附带 `page`/`command`/`event` | 插件页面渲染失败、命令执行失败或便携插件事件动作失败时触发 |

### 引擎

| 事件 | 负载字段 | 触发时机与说明 |
| --- | --- | --- |
| `engine.installed` | `version`、`terms`、`projects` | 中文引擎安装完成并完成词库加载后触发；`terms` 为词条数，`projects` 为项目数 |

## 便携插件事件

声明式便携插件在 `plugin.json` 中增加 `events` 数组即可监听事件，不需要编写代码。每个条目包含 `name` 与 `action`，最多 64 条；`name` 支持精确事件名或通配符 `*`。动作类型、字段与权限规则和命令、页面按钮一致，缺少对应权限会在导入时被拒绝。

```json
{
  "events": [
    {
      "name": "game.crash",
      "action": {
        "type": "toast",
        "title": "游戏崩溃",
        "text": "{{event.instance}}：{{event.reason}}（退出码 {{event.exitCode}}）"
      }
    },
    {
      "name": "instance.content.change",
      "action": {
        "type": "store.set",
        "key": "lastChange",
        "value": "{{event.kind}} / {{event.action}}"
      }
    }
  ]
}
```

- 事件动作里的模板可使用 <code v-pre>{{event.name}}</code>、<code v-pre>{{event.time}}</code>、<code v-pre>{{event.platform}}</code>、<code v-pre>{{event.standard}}</code>，以及任意负载键 <code v-pre>{{event.&lt;键名&gt;}}</code>。
- 上例中的 `toast` 需要 `toast` 权限，`store.set` 需要 `storage` 权限；首次执行时会弹出 TCL 授权框，拒绝则本次动作不执行。
- 便携插件事件动作在界面线程执行；`http` 等网络动作由启动器以受限参数请求。
- 完整字段、限额和动作表见 [便携插件](/portable)。

## 跨平台约定

- 事件名、`data` 键名、布尔与数字语义在电脑版与安卓版保持相同；平台差异只通过 `platform` 字段和平台能力表体现。
- 安卓版当前只定义并沿用同一标准与事件清单，事件发射将在安卓端后续接入；接入前便携插件不会收到安卓端尚未实现的事件。
- 插件应按事件名和字段名兼容未知附加字段，不要依赖负载的序列化顺序。
- 涉及本地路径的字段在桌面返回本地路径字符串；安卓端将来返回对应应用可访问路径。
- 插件检查当前标准版本可使用 `PluginContext.STANDARD`、`ctx.standardVersion()` 或 `e.standard()`。
