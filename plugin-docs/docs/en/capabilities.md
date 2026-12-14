---
title: Network, system and desktop
description: Map plugin tasks to the TCraft Launcher API, with network, process, file, system and desktop examples.
---

# Network, system and desktop

A lookup table for "what should I call to do this?" All signatures are in the [API reference](/en/api).

::: danger Permission boundary
Plugins run inside the launcher process with the same file, network, process and desktop permissions; there is no sandbox.
Install trusted plugins only. A plugin must confirm before deleting files, running commands, controlling keyboard/mouse or uploading data.
:::

## Three rules

1. **UI thread does UI only.** `onLoad`, page builders, button and command callbacks run on the JavaFX thread; put network, file, process and screenshot work in `ctx.scheduler().async(...)`.
2. **Return to the main thread for UI.** Background threads must not touch controls; use `ctx.scheduler().ui(...)`.
3. **Plugin resources are reclaimed.** Schedulers, WebSocket, TCP, UDP and child processes close on disable/reload; threads the plugin created itself must still stop in `onDisable`.

## Task to API

| Goal | API |
| --- | --- |
| Call OpenAI or a self-hosted model | `ctx.network().post(url, json, headers)` |
| Download a file with progress | `ctx.network().download(url, path, (read, total) -> ...)` |
| Realtime service | `ctx.network().websocket(...)` / `ctx.network().tcp(...)` |
| Read/write config, logs, screenshots | `ctx.files()`, `ctx.dataDir()` |
| Run `ipconfig` (Windows), `uname` (macOS/Linux), `git` or a script | `ctx.processes().run(command, Duration.ofSeconds(30))` |
| Start an external program | `ctx.processes().start(command)` |
| Read system, Java and memory info | `ctx.system()` |
| Copy/paste text | `ctx.system().clipboard()` / `ctx.system().clipboard(text)` |
| Open a URL, folder or file | `ctx.system().openUrl(url)` / `ctx.system().open(path)` |
| Screenshot | `ctx.desktop().screenshot(path)` |
| Move, click, type | `ctx.desktop().mouseMove/click/typeText/combo` |
| Timers, polling, background tasks | `ctx.scheduler().delay/repeat/async` |
| Parse model JSON | `ctx.json().parse(text)` |
| Select and launch a Minecraft instance | `ctx.launcher().select(...)` / `ctx.launcher().launch()` |
| Broadcast state between plugins | `ctx.events().emit(name, map)` |

## Network requests

```java
ctx.scheduler().async(() -> {
    try {
        String body = ctx.json().stringify(Map.of(
                "model", "gpt-4o-mini",
                "messages", List.of(Map.of("role", "user", "content", "hello"))));
        Map<String, String> headers = Map.of(
                "Authorization", "Bearer " + key,
                "Content-Type", "application/json");
        String response = ctx.network().post(endpoint, body, headers);
        Object json = ctx.json().parse(response);
        ctx.scheduler().ui(() -> output.setText(response));
    } catch (Exception e) {
        ctx.scheduler().ui(() -> ctx.dialogs().error("Request failed", e.getMessage()));
    }
});
```

`post` times out after 30 s by default; downloads after 5 minutes. `request` supports any HTTP method, but URLs must be `http/https`.
WebSocket allows only `ws/wss`.

## Run a command and capture output

```java
ctx.scheduler().async(() -> {
    String command = ctx.system().isWindows() ? "ipconfig" : "uname";
    var result = ctx.processes().run(command, Duration.ofSeconds(20));
    String text = result.stdout + result.stderr;
    ctx.scheduler().ui(() -> output.setText(text));
});
```

`run(String)` uses `cmd.exe /c` on Windows and `/bin/sh -c` on macOS/Linux; `run(List<String>)` skips the shell.
`Result` exposes `exitCode`, `stdout`, `stderr`, `timedOut`, `durationMs` and `success()`.
Output decodes as UTF-8 on macOS/Linux and `native.encoding` on Windows.

::: warning
Never concatenate user input into a shell command. Use command lists such as `start(List.of("git", "status"))`,
or validate against an allow-list first. Plugins have full process permissions; command injection affects the whole computer.
:::

## Files and data directory

```java
Path data = ctx.dataDir();                  // .tcl/plugins/.data/<id>
ctx.files().createDirectories(data);
ctx.files().writeText(data.resolve("config.json"), json);
String saved = ctx.files().readText(data.resolve("config.json"));
```

`ctx.files().deleteRecursive(path)` deletes a whole tree without following symlinks; before calling it, make sure
the path is inside `ctx.dataDir()` or a location the user explicitly chose.

`ctx.dialogs().chooseFile(...)`, `chooseFiles(...)`, `saveFile(...)` and `chooseFolder(...)`
open native pickers; cancel returns `null` or an empty list.

## System information and clipboard

```java
String info = ctx.system().osName() + " " + ctx.system().arch()
        + " / Java " + ctx.system().javaVersion()
        + " / " + ctx.system().cpuCores() + " cores";
ctx.system().clipboard(info);
ctx.system().notify("System info", "Copied to clipboard");
```

`SystemInfo` also provides `env()`, `property()`, `home()`, `workingDir()`, `tempDir()`, `maxMemory()`,
`freeMemory()`, `openUrl()`, `open()`, `openFolder()` and `beep()`.

## Screenshots, mouse and keyboard

Desktop control depends on a graphical session; headless machines, some Linux X11 sessions without XTEST and
restricted Wayland sessions may fail immediately. Wrap calls in `try/catch` and tell the user to use a desktop session.

```java
ctx.dialogs().confirmDanger("Desktop control", "The mouse will move and text will be typed. Continue?", () -> {
    ctx.scheduler().async(() -> {
        ctx.desktop().screenshot(ctx.dataDir().resolve("screen.png"));
        ctx.desktop().click(400, 300);
        ctx.desktop().typeText("hello");
        ctx.desktop().combo(ctx.system().isMac() ? "META" : "CTRL", "S");
        ctx.scheduler().ui(() -> ctx.toast("Done", "Desktop action completed"));
    });
});
```

Key names include `ENTER`, `TAB`, `ESC`, `SPACE`, `BACKSPACE`, `DELETE`, arrow keys, `HOME`, `END`,
`PAGEUP`, `PAGEDOWN`, `CTRL`, `SHIFT`, `ALT`, `META`, `F1`–`F12`, and single characters.
Use `META` for Command on macOS; do not hard-code `CTRL` for copy/paste shortcuts.
`typeText` presses lowercase letters, digits, space, Tab and newline directly; uppercase, punctuation and CJK
use clipboard paste and restore the previous clipboard text afterwards.

## Background tasks and polling

```java
ctx.scheduler().delay(Duration.ofSeconds(2), () -> ctx.log("run after two seconds"));
ctx.scheduler().repeat(Duration.ofSeconds(30), () -> {
    // poll an endpoint or check a file
});
ctx.scheduler().ui(() -> label.setText("back on the UI thread"));
```

The scheduler calls `shutdownNow` on disable/reload, so repeating tasks need no manual cancel.

## Instances and launch

```java
for (var instance : ctx.launcher().instances()) {
    ctx.log(instance.index() + " " + instance.name() + " / " + instance.version());
}
ctx.launcher().select("1.20.1");
ctx.scheduler().ui(() -> ctx.launcher().launch());
```

`select` saves the choice and refreshes the UI; `launch` uses the normal login, memory check and progress flow.

## Cross-plugin events

```java
ctx.events().emit("aidesk.status", Map.of("state", "ready", "count", 3));
ctx.events().on("aidesk.status", event -> {
    ctx.log(event.string("state") + " " + event.integer("count", 0));
});
```

Custom events broadcast to every enabled plugin, including the sender. Prefix event names with the plugin id.

## Not available

- No sandbox, permission prompt or network domain allow-list; plugins share the launcher's permissions.
- No FXML or WebView modules; only `javafx.controls`, `javafx.graphics` and `javafx.media` load by default.
- No privilege escalation API; a plugin must start its own system process for administrator operations.
- No online plugin marketplace protocol; installs use zip import or directory copy.
