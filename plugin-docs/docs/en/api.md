---
title: API reference
description: TCraft Launcher JavaFX code plugin API under the TCraft Plugin Standard — pages, commands, networking, files, processes, desktop and launcher integration.
---

# API reference

::: warning TCraft Plugin Standard (TPS)
This page describes the JavaFX code plugin interface under the TCraft Plugin Standard (`tps-2027.1`). Code plugins are desktop only; Android marks them Desktop only. See [Portable plugins](/en/portable) for the declarative format shared by both clients and [Launcher events](/en/events) for every event.
:::

The plugin API lives in the `tcraft.api` package. The standard version constant is `Protocol.VERSION` (`tps-2027.1`); plugins can read the current standard through `PluginContext.STANDARD` or `ctx.standardVersion()`. Compiling a plugin needs only `TCraftLauncher-<version>.jar` (for example `TCraftLauncher-1.4.10.jar`) and JavaFX 17.

```java
import tcraft.api.*;
```

::: tip Stability
Classes under `tcraft.api` are stable interfaces. Other classes in `tcraft` are launcher internals that plugins may read but are not guaranteed to stay unchanged; prefer methods exposed by `ctx` for long-term features.
:::

::: warning Thread model
Lifecycle, page, button, command, dialog and event callbacks run on the **JavaFX Application Thread**.
Do not call blocking methods in `network()`, `files()`, `processes()` or `desktop()` from those callbacks; use `ctx.scheduler().async(...)` for background work and `ctx.scheduler().ui(...)` to return to the UI thread.
:::

## Capability map

| Entry point | Return type | Purpose |
| --- | --- | --- |
| `ctx.ui()` | `Ui` | Pages, title-bar / home / tool / floating buttons, built-in pages |
| `ctx.commands()` | `Commands` | Register, run and list commands |
| `ctx.dialogs()` | `Dialogs` | Messages, confirms, input, file and folder pickers |
| `ctx.storage()` | `Storage` | Plugin-private key-value storage |
| `ctx.events()` | `Events` | Launcher events and cross-plugin broadcast |
| `ctx.network()` | `Network` | HTTP, WebSocket, TCP, UDP |
| `ctx.files()` | `Files` | Text/byte I/O, walk, copy, move, delete, zip |
| `ctx.system()` | `SystemInfo` | System info, environment, clipboard, open file/URL |
| `ctx.processes()` | `Processes` | Run commands, capture stdout/stderr, timeouts |
| `ctx.desktop()` | `Desktop` | Screenshots, mouse, keyboard, key combinations |
| `ctx.scheduler()` | `Scheduler` | Background, delayed and repeating tasks, UI dispatch |
| `ctx.json()` | `Json` | Parse, serialize, read values |
| `ctx.launcher()` | `Launcher` | Instance list, selection, launch |
| `ctx.stage()` | `Stage` | Main window stage |
| `ctx.log()` / `ctx.toast()` | `void` | Log / launcher notification |

## Lifecycle

The entry class implements `tcraft.api.TcraftPlugin`.

| Method | When | Description |
| --- | --- | --- |
| `onLoad(PluginContext ctx)` | Plugin load | Register pages, buttons, commands, events; an exception fails the load |
| `onEnable()` | Manual switch from disabled to enabled | Not called during launcher startup |
| `onDisable()` | Disable, reload, delete, before exit | Release resources; the class loader closes afterwards |
| `onInstall(PluginContext ctx)` | After first import | Write defaults, show a welcome page |
| `onUninstall(PluginContext ctx)` | Before deletion | Clean external data; `.data/<id>` is kept |

```java
public class MyPlugin implements TcraftPlugin {
    private PluginContext ctx;

    @Override
    public void onLoad(PluginContext ctx) throws Exception {
        this.ctx = ctx;
        ctx.log("loaded");
    }

    @Override
    public void onDisable() {
        // Only clean up the plugin's own external resources; the launcher closes schedulers, connections and child processes.
    }
}
```

## PluginContext

| Member | Returns | Description |
| --- | --- | --- |
| `info()` | `PluginInfo` | Manifest snapshot |
| `id()` / `name()` / `version()` | `String` | Manifest fields |
| `launcherVersion()` | `String` | Current launcher version |
| `standardVersion()` | `String` | Current plugin standard `tps-2027.1`; same as `PluginContext.STANDARD` |
| `dataDir()` | `Path` | `.tcl/plugins/.data/<id>/` |
| `ui()` | `Ui` | UI extensions |
| `commands()` | `Commands` | Command registration and execution |
| `dialogs()` | `Dialogs` | Dialogs, input, file pickers |
| `storage()` | `Storage` | Key-value storage |
| `events()` | `Events` | Subscriptions and broadcast |
| `network()` | `Network` | Networking |
| `files()` | `Files` | File operations |
| `system()` | `SystemInfo` | System operations |
| `processes()` | `Processes` | Process operations |
| `desktop()` | `Desktop` | Desktop control |
| `scheduler()` | `Scheduler` | Background scheduling |
| `json()` | `Json` | JSON helpers |
| `launcher()` | `Launcher` | Instances and launch |
| `stage()` | `Stage` | Main window |
| `log(String)` | `void` | Writes `.tcl/log/launcher.log` |
| `toast(title, message)` | `void` | Launcher notification |
| `run(command, args)` | `void` | Run a command as this plugin |
| `close()` | `void` | Called by the launcher; plugins usually do not call it |

## Network

`ctx.network()` provides HTTP, WebSocket, TCP and UDP. All methods block unless noted.

| Method | Returns | Description |
| --- | --- | --- |
| `get(url)` | `String` | GET, UTF-8 text, 30 s timeout |
| `get(url, headers)` | `String` | GET with headers |
| `post(url, body)` | `String` | POST, JSON by default |
| `post(url, body, headers)` | `String` | POST with headers |
| `postForm(url, fields)` | `String` | Form POST, URL-encoded |
| `request(method, url, headers, body)` | `String` | Any method, JSON Content-Type by default |
| `request(method, url, headers, body, contentType)` | `String` | Any method with a custom Content-Type |
| `download(url, target)` | `Path` | Download to a file, creating parents |
| `download(url, target, progress)` | `Path` | Progress callback `(read, total)` |
| `bytes(url)` | `byte[]` | Binary read, up to 64 MiB |
| `websocket(url, onText, onError)` | `WebSocketSession` | Open a WebSocket |
| `websocket(url, onText, onError, onClose)` | `WebSocketSession` | Also receives the close reason |
| `tcp(host, port)` / `tcp(host, port, timeoutMs)` | `TcpConnection` | TCP client |
| `udp()` / `udp(localPort)` | `UdpSocket` | UDP socket |
| `close()` | `void` | Close all connections opened by this plugin |

```java
String json = ctx.network().get("https://example.com/api");
String reply = ctx.network().post(
        "https://api.example.com/chat",
        "{\"message\":\"hello\"}",
        java.util.Map.of("Authorization", "Bearer " + token));
ctx.network().download(
        "https://example.com/file.zip",
        ctx.dataDir().resolve("file.zip"),
        (read, total) -> ctx.log("download " + read + "/" + total));
```

### WebSocketSession / TcpConnection / UdpSocket

`WebSocketSession`: `send(String)`, `isOpen()`, `close()`.

`TcpConnection`: `readLine()`, `readAll(maxBytes)`, `write(String)`, `writeLine(String)`,
`setReadTimeout(ms)`, `isOpen()`, `close()`.

`UdpSocket`: `send(host, port, text)`, `receive(timeoutMs)`, `localPort()`, `close()`;
`receive` returns `Network.Packet` with `host`, `port`, `text`.

```java
var ws = ctx.network().websocket("wss://example.com/ws",
        text -> ctx.log("received " + text),
        error -> ctx.log("WebSocket error " + error));
ws.send("hello");
```

## Files

`ctx.files()` wraps `java.nio.file` and uses `Path`.

| Method | Returns | Description |
| --- | --- | --- |
| `readText(path)` / `readText(path, charset)` | `String` | Read text |
| `readLines(path)` | `List<String>` | Read all lines |
| `writeText(path, text)` | `void` | Write UTF-8, creating parents |
| `writeLines(path, lines)` | `void` | Write lines |
| `appendText(path, text)` | `void` | Append text |
| `readBytes(path)` / `writeBytes(path, data)` | `byte[]` / `void` | Binary I/O |
| `exists(path)` / `isDirectory(path)` / `isRegularFile(path)` | `boolean` | Type checks |
| `list(directory)` | `List<Path>` | One level, sorted by name |
| `walk(directory, maxDepth)` | `List<Path>` | Recursive walk |
| `createDirectories(path)` / `createFile(path)` | `Path` | Create directories/files |
| `size(path)` | `long` | File size |
| `lastModified(path)` / `setLastModified(path, instant)` | `Instant` / `void` | Modification time |
| `copy(source, target, replace)` | `void` | Copy file or directory |
| `move(source, target, replace)` | `void` | Move |
| `delete(path)` | `boolean` | Delete a file or empty directory |
| `deleteRecursive(path)` | `void` | Delete a tree without following symlinks |
| `tempFile(prefix, suffix)` / `tempDirectory(prefix)` | `Path` | System temp directory |
| `zip(source, zipFile)` / `unzip(zipFile, target)` | `void` | Compress/extract; extraction checks traversal and a 2 GiB limit |

## SystemInfo

| Method | Returns | Description |
| --- | --- | --- |
| `osName()` / `osVersion()` / `arch()` | `String` | Operating system |
| `javaVersion()` / `javaVendor()` | `String` | Java |
| `launcherVersion()` | `String` | Launcher version |
| `userName()` / `hostName()` | `String` | Current user/host |
| `home()` / `workingDir()` / `tempDir()` / `dataDir()` | `Path` | Common directories |
| `cpuCores()` | `int` | CPU cores |
| `maxMemory()` / `totalMemory()` / `freeMemory()` | `long` | Heap memory |
| `env(name)` / `env()` | `String` / `Map` | Environment |
| `property(key)` | `String` | JVM property |
| `isWindows()` / `isMac()` / `isLinux()` | `boolean` | Platform checks |
| `openUrl(url)` | `boolean` | Open http(s) in a browser |
| `open(path)` / `openFolder(path)` | `boolean` | Open with the default app |
| `clipboard()` / `clipboard(text)` | `String` / `void` | Read/write the clipboard |
| `notify(title, message)` / `beep()` | `void` | Notification/sound |

## Processes

`ctx.processes()` runs external programs. `run` blocks, so put it in `ctx.scheduler().async(...)`.

| Method | Returns | Description |
| --- | --- | --- |
| `start(commandLine)` | `Process` | Start via `cmd.exe /c` or `/bin/sh -c` |
| `start(command)` | `Process` | Start a command list without a shell |
| `start(command, workDir, env)` | `Process` | With working directory and environment |
| `run(commandLine)` | `Result` | Run and wait up to 60 s |
| `run(commandLine, timeout)` | `Result` | Custom timeout |
| `run(command, timeout)` | `Result` | Command-list variant |
| `close()` | `void` | Kill all processes started by this plugin |

`Processes.Result` fields: `exitCode`, `stdout`, `stderr`, `timedOut`, `durationMs`; `success()` means not timed out and exit code 0. `stdout`/`stderr` decode as UTF-8 on macOS/Linux and `native.encoding` on Windows.

```java
ctx.scheduler().async(() -> {
    String command = ctx.system().isWindows() ? "ipconfig" : "uname";
    var result = ctx.processes().run(command, java.time.Duration.ofSeconds(20));
    ctx.scheduler().ui(() -> {
        if (result.success()) ctx.dialogs().message("Output", result.stdout);
        else ctx.dialogs().error("Failed", result.stderr);
    });
});
```

## Desktop

`ctx.desktop()` uses `java.awt.Robot` on the real desktop. Mouse and keyboard methods can affect the user; call `ctx.dialogs().confirmDanger(...)` first. Headless servers, some Linux X11 sessions without XTEST and restricted Wayland sessions may throw on the first call; plugins must allow failure and tell the user.

| Method | Description |
| --- | --- |
| `screenSize()` | Primary screen size |
| `screenshot(path)` | Capture the primary screen as PNG |
| `pixelColor(x, y)` | Read a screen pixel |
| `mouseMove(x, y)` | Move to absolute coordinates |
| `click()` / `click(buttonMask)` / `click(x, y)` | Click |
| `doubleClick()` | Double click |
| `mousePress(mask)` / `mouseRelease(mask)` | Press/release a button |
| `mouseWheel(notches)` | Wheel |
| `typeText(text)` | Type into the focused window; uppercase, punctuation and CJK use clipboard paste |
| `tapKey(key)` / `keyPress(key)` / `keyRelease(key)` | Single key |
| `combo(keys...)` | Combination; `CTRL` on Windows/Linux, `META` (Command) on macOS |
| `autoDelay(duration)` | Delay after each event |

Key names: `ENTER`, `TAB`, `ESC`, `SPACE`, `BACKSPACE`, `DELETE`, `UP`, `DOWN`, `LEFT`, `RIGHT`,
`HOME`, `END`, `PAGEUP`, `PAGEDOWN`, `CTRL`, `SHIFT`, `ALT`, `META`, `F1`–`F12`, and single characters.

```java
ctx.desktop().screenshot(ctx.dataDir().resolve("screen.png"));
ctx.desktop().click(400, 300);
ctx.desktop().combo(ctx.system().isMac() ? "META" : "CTRL", "S");
```

## Scheduler

| Method | Returns | Description |
| --- | --- | --- |
| `async(task)` | `Task` | Run once in the background |
| `delay(duration, task)` | `Task` | Delayed run |
| `repeat(duration, task)` | `Task` | Fixed-interval repeat |
| `ui(task)` | `void` | Return to the JavaFX thread |
| `close()` | `void` | Stop all tasks for this plugin |
| `Task.cancel()` / `Task.cancel(interrupt)` | `void` | Cancel a task |

`Task.isCancelled()` reports state. The scheduler closes automatically on disable, reload or uninstall.

## Json

| Method | Returns | Description |
| --- | --- | --- |
| `parse(text)` | `Object` | Parse to `Map` / `List` / string / number / boolean / `null` |
| `stringify(value)` | `String` | Serialize maps, lists, arrays, strings, numbers, booleans |
| `object(value)` / `object(value, key)` | `Map` | Read an object |
| `array(value)` / `array(value, key)` | `List` | Read an array |
| `string(value, key, def)` / `integer(...)` / `number(...)` / `bool(...)` | Matching type | Safe reads |

## Launcher

| Method | Returns | Description |
| --- | --- | --- |
| `instances()` | `List<Launcher.Instance>` | All instance snapshots |
| `selected()` | `Launcher.Instance` | Current instance, or `null` |
| `select(index)` / `select(nameOrVersion)` | `Launcher.Instance` | Select, save and refresh UI |
| `launch()` | `void` | Launch the current instance through the normal login/progress flow |
| `launch(nameOrVersion)` | `void` | Select then launch |
| `gameDir()` / `baseDir()` / `pluginsDir()` | `Path` | Game/config/plugin directories |
| `openPage(key)` | `void` | Open a built-in page |
| `toast(title, message)` | `void` | Launcher notification |

`Launcher.Instance` is a record: `index`, `name`, `version`, `loader`, `loaderVersion`, `folder`, `favorite`.

::: warning
`launch()` must run on the JavaFX thread because it uses the normal launch flow and login checks.
From a background thread use `ctx.scheduler().ui(() -> ctx.launcher().launch())`.
:::

## Ui / PageView / Widgets

### Ui

| Method | Description |
| --- | --- |
| `page(id, title, icon, builder)` | Add a full page under More |
| `page(id, title, builder)` | Same, icon defaults to `puzzle` |
| `titleButton(icon, tooltip, action)` | Title-bar right icon button |
| `toolButton(text, action)` / `toolButton(Node)` | More → Utilities button |
| `launchButton(text, action)` / `launchButton(Node)` | Home plugin-extension card button |
| `floatButton(icon, tooltip, action)` | Bottom-right floating button |
| `refresh()` | Rebuild plugin UI |
| `stage()` / `scene()` | Main window Stage / Scene |
| `openPage(key)` | Open a built-in page: `launch`, `instance`, `download`, `link`, `other`, etc. |

### PageView

The builder argument of `page(...)`. `root()` already has padding and a scroll container.

| Method | Description |
| --- | --- |
| `root()` | Page root `VBox` |
| `header(title, subtitle)` | Title and subtitle |
| `add(Node...)` | Append nodes |
| `text(String)` | Append body text |
| `space(double)` | Append vertical space |
| `context()` | Current `PluginContext` |

### Widgets

`title`, `text`, `label`, `button`, `primaryButton`, `dangerButton`, `card`, `row`, `column`,
`header`, `spacer`, `field`, `check`, `combo`, `image`, `grow`.
Any JavaFX control can also be added directly.

## Commands / CommandContext

```java
ctx.commands().register("demo.hello", "Description", c -> {
    String name = c.args.isBlank() ? "world" : c.args;
    c.reply("Hello " + name);
});
ctx.commands().run("demo.hello", "argument");
```

`CommandContext` fields: `name`, `args`, `pluginId`; methods: `argv()`, `reply(String)`,
`run(command, args)`, `log(String)`. Command names are globally unique; `<plugin id>.<action>` is recommended.

## Events

```java
ctx.events().on(LauncherEvents.GAME_CRASH, e -> {
    ctx.log("Crash: " + e.string("instance") + " / " + e.string("reason"));
});
ctx.events().once(LauncherEvents.APP_START, e -> ctx.log("Ready"));
ctx.events().onAny(e -> ctx.log("Event " + e.name + " from " + e.platform()));
ctx.events().emit("myplugin.refresh", java.util.Map.of("reason", "manual"));
```

| Member | Description |
| --- | --- |
| `on(name, handler)` | Subscribe; runs on the UI thread, removed on disable or unload |
| `once(name, handler)` | Receive once; removes itself before invoking |
| `onAny(handler)` | Subscribe to `*` for every built-in and custom event |
| `off(name, handler)` / `off(name)` | Remove one or all subscriptions for an event |
| `offAny(handler)` | Remove wildcard subscriptions |
| `names()` | List built-in event names in the current standard |
| `emit(name, data)` / `emit(name)` | Broadcast a custom event to all enabled plugins |

`Event` exposes `name`, `standard()`, `platform()`, `time()`, `data()`, `envelope()`, plus `string(key)`, `bool(key)`, `integer(key, def)`, `longValue(key, def)`, `number(key, def)` and `list(key)`. `platform()` is `desktop` on desktop and `android` on Android.

See [Launcher events and the plugin standard](/en/events) for every event name, payload field, trigger point, portable syntax and crash-listener example. Listeners are removed automatically on uninstall, and payloads never contain passwords or tokens.

## Dialogs

`message`, `error`, `confirm`, `confirmDanger`, `custom(Node)`, `close()`, `input(...)`.

Native file pickers:

| Method | Returns | Description |
| --- | --- | --- |
| `chooseFile(title, extensions...)` | `Path` | Pick one file |
| `chooseFiles(title, extensions...)` | `List<Path>` | Pick multiple files |
| `saveFile(title, defaultName, extensions...)` | `Path` | Save dialog |
| `chooseFolder(title)` | `Path` | Pick a directory |

Extensions can be `txt` or `*.txt`. Cancel returns `null` or an empty list.

## Storage

`get`, `getInt`, `getLong`, `getDouble`, `getBool`, `set`, `save`.
On disk at `.tcl/plugins/.data/<id>/storage.properties`; deleting the plugin does not clear it.

## Direct JavaFX access

`ctx.stage()` returns the main window, from which you can reach the `Scene` and root node:

```java
StackPane root = (StackPane) ctx.stage().getScene().getRoot();
Label badge = new Label("Plugin running");
StackPane.setAlignment(badge, Pos.BOTTOM_LEFT);
root.getChildren().add(badge);
```

This can change any layout, style or interaction, and may also affect launcher UI. Give added nodes unique
style classes or IDs and remove them in `onDisable()`.

## Permissions

Restricted APIs must first be declared in `plugin.json` under `permissions`, then declared again at runtime when first used; a TCL permission card appears. When denied, the call throws `tcraft.api.PermissionDeniedException` (`permission()` returns the permission id) and does not run.

| API | Permission |
| --- | --- |
| `ctx.storage()` | `storage` |
| `ctx.network()` | `network` (`download` also needs `files`) |
| `ctx.files()` | `files` |
| `ctx.processes()` | `processes` |
| `ctx.desktop()` | `desktop` (`screenshot` also needs `files`) |
| `ctx.system().clipboard()` / `clipboard(text)` | `clipboard` |
| `ctx.system().openUrl` / `open` / `openFolder` | `openlink` |
| `ctx.toast()`, `ctx.launcher().toast()`, `ctx.system().notify()` | `toast` |
| `ctx.launcher().select` / `launch` | `launcher` |
| `ctx.system()` username, host name, paths, env vars, system properties | `system` |

You usually do not need to build your own permission UI: calling the API asks automatically. To check or request ahead of time, use `ctx.permissions().has("storage")`, `request("storage")` or `require("storage")`; `declared()` lists manifest permissions. Decisions are saved per plugin version and asked again after a version change; Reset permissions in plugin details clears them.

## Security boundary

The permission prompt only guards `tcraft.api` calls and portable actions; it is not a full sandbox. Code plugins still run in the launcher process and can bypass it with native Java APIs. Verify the source before installing. For deleting files, running commands, controlling mouse/keyboard or uploading data, the plugin should still confirm itself and keep dangerous operations within what the user explicitly chose.
