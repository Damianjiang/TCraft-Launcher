---
title: Launcher events and the plugin standard
description: Event names, payload fields, subscriptions and the built-in event list in the TCraft Plugin Standard.
---

# Launcher events and the plugin standard

TCraft Launcher plugin events use the **TCraft Plugin Standard** (**TPS**). The same event names, envelope and payload fields apply to both the desktop and Android launchers; plugins are not split by launcher generations.

Current standard version: `tps-2027.1`.

## Standard and platforms

- `standard` identifies the standard version. Currently only `tps-2027.1` is accepted; the envelope `standard` field matches the `standard` field in the manifest.
- `platform` identifies where the event came from: `desktop` or `android`.
- Event names use lowercase dot-separated segments (`game.crash`, `instance.content.change`) and stay identical across platforms.
- Payloads are language-neutral key/value maps using strings, numbers, booleans, lists, maps and `null`.
- Manifests must declare `"standard": "tps-2027.1"`, and the standard version must be supported by the running launcher.
- The desktop launcher emits every event in this page. Android shares the same standard and event contract; event emission will be connected on Android in a later update. Declarative portable plugins can reuse the same manifest on both platforms.

## Event envelope

Every callback receives the same `Event` envelope:

| Field | Type | Description |
| --- | --- | --- |
| `name` | string | Event name |
| `standard` | string | Standard version, currently `tps-2027.1` |
| `platform` | string | `desktop` or `android` |
| `time` | number | Unix timestamp in milliseconds |
| `data` | object | Read-only payload map |

Java accessors:

```java
ctx.events().on(LauncherEvents.GAME_CRASH, e -> {
    String instance = e.string("instance");
    int code = e.integer("exitCode", -1);
    long time = e.time();
    String report = e.string("crashReport");
    ctx.log("Crash: " + instance + ", exit " + code + ", report " + report);
});
```

`Event` exposes `string(key)`, `bool(key)`, `integer(key, def)`, `longValue(key, def)`, `number(key, def)`, `list(key)`, `data()`, `envelope()`. Missing keys return an empty string, `false`, the supplied default or an empty list.

## Subscriptions and dispatch

```java
Consumer<Event> handler = e -> ctx.log("Exit code " + e.integer("exitCode", -1));

ctx.events().on(LauncherEvents.GAME_EXIT, handler);
ctx.events().once(LauncherEvents.APP_START, e -> ctx.log("Ready"));
ctx.events().onAny(e -> ctx.log("Event: " + e.name));
ctx.events().off(LauncherEvents.GAME_EXIT, handler);
ctx.events().off(LauncherEvents.APP_START);
ctx.events().offAny(handler);
List<String> names = ctx.events().names();
```

- Callbacks run on the UI thread: the JavaFX thread on desktop and the main thread on Android. Move blocking work to a plugin scheduler or background thread.
- `onAny` subscribes to `*` and receives every built-in and custom event.
- Events are delivered to enabled plugins in subscription order; an exception in one callback is logged and does not stop other plugins.
- Disabling, reloading or unloading a plugin removes all of its listeners.
- Plugins can broadcast custom events with `ctx.events().emit("myplugin.refresh", data)`. Custom events use the same envelope; prefix the name with the plugin id.
- Built-in payloads never include account passwords, access tokens, refresh tokens or client tokens.

## Event reference

### Application, pages and settings

| Event | Payload | When it fires |
| --- | --- | --- |
| `app.start` | `version`, `standard`, `platform` | Plugins are loaded and the main window is ready; plugin lifecycle events may have fired earlier |
| `app.exit` | `version`, `standard`, `platform` | Before the window closes, auto-closes after launch, or closes after the game exits |
| `settings.change` | `key`, `value`, `previous` | A launcher setting actually changes |
| `data.export` | `path`, `files`, `bytes` | Launcher data archive has been written successfully |
| `data.import` | `path`, `files`, `bytes` | Import archive is validated and unpacked into staging; the launcher then restarts |
| `page.open` | `page`, `previous` | A page is committed; `previous` is the prior key or an empty string; a same-page rebuild reports the same key |
| `page.close` | `page`, `next` | Switching to a different page |
| `engine.installed` | `version`, `terms`, `projects` | The Chinese engine finished installing and reloading its dictionary |

### Instances

| Event | Payload | When it fires |
| --- | --- | --- |
| `instance.select` | `index`, `previousIndex`, `name`, `version`, `loader` | The selected instance changes |
| `instance.create` | `name`, `version`, `loader`, `loaderVersion`, `folder`, optional `source`, `action` | A new, copied or scanned instance is added; `action` is `copy` or `import` |
| `instance.update` | `name`, `version`, `loader`, `loaderVersion`, `folder` | An existing same-name instance is updated or replaced by a modpack |
| `instance.delete` | `name`, `version`, `folder`, optional `reason` | An instance is deleted; rollback after a failed install sets `reason` to `install_failed` |
| `instance.rename` | `name`, `oldName` | An instance was renamed; `name` is the new name |
| `instance.favorite` | `name`, `favorite` | Favorite state toggled |
| `instance.upgrade` | `name`, `fromVersion`, `toVersion`, `loader`, `loaderVersion`, `folder` | Upgrading the game version or loader succeeded |
| `instance.export` | `name`, `version`, `path`, `format` | Modpack export succeeded; `format` is `zip` or `mrpack` |
| `instance.settings.change` | `instance`, `key`, `value`, `previous` | An instance-scoped setting actually changes |
| `instance.content.change` | `instance`, `kind`, `action`, `file`, `count`, `enabled` | Resource manager toggles, enables, disables or deletes files; `action` is `toggle`, `enable`, `disable` or `delete`; batch actions use an empty `file` and `enabled` is the target state |

### Game launch and crashes

| Event | Payload | When it fires |
| --- | --- | --- |
| `game.launch` | `instance`, `version`, `folder`, `loader`, `loaderVersion`, `server` | After login checks pass and before the launch workflow starts; empty `server` means single-player |
| `game.launch.cancelled` | `instance`, `stoppedProcess` | The user cancels during launch; `stoppedProcess` reports whether a process was terminated |
| `game.launch.failed` | `instance`, `version`, `stage`, `exitCode`, `message` | Launch threw, or the process exited before a window appeared; `stage` is `launch` or `before_window` |
| `game.started` | `instance`, `version`, `loader`, `loaderVersion`, `folder`, `pid` | The game process is running and its window is ready |
| `game.exit` | `instance`, `version`, `exitCode`, `normal`, `stoppedByUser`, `durationMs` | Leaving the running state; `normal` is exit code 0 or user stop, `durationMs` starts at launch |
| `game.crash` | `instance`, `version`, `stage`, `exitCode`, `reason`, `advice`, `evidence`, `crashReport`, `log`, `message` | Before the crash log window opens; see below |
| `game.stop` | `instance`, `pid` | The user confirms force-stopping a running game, or cancels a launch after the process was created |

`game.crash` payload details:

- `stage` describes the phase, such as abnormal exit or exit before the window appeared.
- `exitCode` is the process exit code, or `-1` when unavailable.
- `reason` is the first matched crash cause; when crash analysis is disabled or nothing matched, it falls back to `stage`.
- `advice` and `evidence` are the matching advice and evidence, possibly empty.
- `crashReport` is the absolute path to the newest file in the instance `crash-reports` directory, or an empty string.
- `log` holds the most recent 500 captured raw game output lines, truncated to the last 12000 characters.
- `message` is the crash dialog headline; the full report is still shown in the launcher crash window.
- For an abnormal exit after the window appeared, `game.exit` fires first and then `game.crash`. For an exit before the window appeared, `game.launch.failed` fires first and then `game.crash`, without `game.exit`. A launch exception fires only `game.launch.failed`.

### Accounts

No account payload contains a password, access token, refresh token or client token. `type` values: `offline`, `msa` (Microsoft), `legacy` (third-party authlib), `nide` (unified pass).

| Event | Payload | When it fires |
| --- | --- | --- |
| `account.select` | `name`, `uuid`, `type`, `index` | Active account switched or auto-selected after login |
| `account.add` | `name`, `uuid`, `type`, `online` | After adding an account; re-login of an existing Microsoft or skin-site role updates it without adding |
| `account.remove` | `name`, `uuid`, `type`, `index` | After removing an account; removing the active account also fires `account.select` |
| `account.login.start` | `type`, `account`, `server` | Before an online login starts; `account` is the login name, `server` is the auth URL or `microsoft`; offline add skips this event |
| `account.login.success` | `name`, `uuid`, `type`, `online`, optional `server`, `added` | Login succeeded and the account was saved; `name` is the game profile name |
| `account.login.failed` | `type`, `account`, `reason` | An online login failed; active cancellation does not emit it |
| `account.refresh` | `name`, `success`, `error` | Online skin refresh finished; `error` explains failures |

### Tasks

Task events are dispatched on the next UI frame after the state changes, so `stage` and `error` already contain the final values written by the caller.

| Event | Payload | When it fires |
| --- | --- | --- |
| `task.added` | `id`, `title`, `state`, `progress`, `stage` | Task added to the queue |
| `task.cancel.requested` | `id`, `title` | First cancel request for a task, at most once per task |
| `task.complete` | `id`, `title`, `state`, `progress`, `stage`, `error` | Task completed; `state` is `done` |
| `task.failed` | `id`, `title`, `state`, `progress`, `stage`, `error` | Task failed; `state` is `failed` |
| `task.canceled` | `id`, `title`, `state`, `progress`, `stage`, `error` | Task finished canceling; `state` is `canceled` |

### Backups

| Event | Payload | When it fires |
| --- | --- | --- |
| `backup.create` | `instance`, `name`, `id`, `path`, `files`, `servers`, `remark` | Instance backup archive and metadata are ready |
| `backup.restore` | `instance`, `name`, `id`, `files`, `servers`, `serversOk`, `serverCount` | Backup restore finished; `serversOk` reports server list restoration |
| `backup.update` | `instance`, `name`, `id`, `remark` | Backup name or remark changed |
| `backup.delete` | `instance`, `name`, `id`, `path` | A managed backup was deleted |

### Plugin lifecycle and errors

| Event | Payload | When it fires |
| --- | --- | --- |
| `plugin.install` | `id`, `name`, `version` | Plugin imported and first-run install completed |
| `plugin.loaded` | `id`, `name`, `version`, `standard`, `portable` | Plugin loaded and entered the enabled state; `portable` is true for declarative portable plugins |
| `plugin.enabled` | `id`, `name`, `standard` | Plugin switched from disabled to enabled |
| `plugin.disabled` | `id`, `name` | Plugin switched from enabled to disabled |
| `plugin.unloaded` | `id`, `name` | Plugin cleanup finished |
| `plugin.failed` | `id`, `name`, `error` | Plugin load or enable failed |
| `plugin.reload` | `id`, `name`, `state`, `error` | Plugin reload finished; `state` is the resulting state |
| `plugin.uninstall` | `id`, `name`, `version` | Before a plugin is uninstalled |
| `plugin.error` | `id`, `operation`, `message`, plus `page`/`command`/`event` when relevant | Page render failed, command execution failed, or a portable event action failed |

### Engine

| Event | Payload | When it fires |
| --- | --- | --- |
| `engine.installed` | `version`, `terms`, `projects` | Chinese engine installed and dictionary reload finished; `terms` and `projects` are counts |

## Portable plugin events

Declarative portable plugins listen through an `events` array in `plugin.json`. Each entry has a `name` and an `action`; up to 64 entries are allowed and `name` accepts an exact event name or `*`. Action types, fields and permissions are identical to commands and page buttons; missing permissions fail validation on import.

```json
{
  "events": [
    {
      "name": "game.crash",
      "action": {
        "type": "toast",
        "title": "Game crashed",
        "text": "{{event.instance}}: {{event.reason}} (exit {{event.exitCode}})"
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

- Templates inside event actions support <code v-pre>{{event.name}}</code>, <code v-pre>{{event.time}}</code>, <code v-pre>{{event.platform}}</code>, <code v-pre>{{event.standard}}</code> and any payload key as <code v-pre>{{event.&lt;key&gt;}}</code>.
- The example requires `toast` permission for `toast` and `storage` permission for `store.set`; the first run shows a TCL permission card, and denial skips this action.
- Portable event actions run on the UI thread; `http` uses the launcher's bounded network implementation.
- See [Portable plugins](/en/portable) for all fields, limits and actions.

## Cross-platform rules

- Event names, payload keys and boolean/number meanings are identical on desktop and Android. Platform differences are exposed through `platform` and platform capability tables.
- Android currently shares the standard and event list; event emission will be connected in a later Android update. Portable plugins do not receive events that the Android launcher does not emit yet.
- Ignore unknown additional payload keys instead of depending on serialization order.
- Path fields are local path strings on desktop; Android will return paths accessible to the app.
- Check the standard through `PluginContext.STANDARD`, `ctx.standardVersion()` or `e.standard()`.
