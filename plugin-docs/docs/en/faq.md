---
title: FAQ
description: Common TCraft Launcher plugin questions about loading, imports, Java versions, blank pages, permissions and publishing.
---

# FAQ

## The plugin is missing from More

1. Open More → Plugins and make sure the state is not Disabled.
2. Confirm the directory is `.tcl/plugins/<id>/` and contains `plugin.json` plus the jar referenced by `main`.
3. Check `.tcl/log/launcher.log` for `[plugin][<id>] load failed` and a stack trace.
4. Click Refresh to rescan. Plugins load asynchronously after the launcher appears, so the first visit may be early.

## Zip import fails

- The zip root must contain `plugin.json` directly, without another directory layer.
- One plugin may contain up to 4096 files and 512 MB uncompressed.
- Paths containing `..` are rejected.
- `id` may use only letters, digits, dots, underscores and hyphens.

## Missing main class

`main` in `plugin.json` is a fully qualified class name, not a file name:

```json
{ "main": "com.example.MyPlugin" }
```

The class must `implements TcraftPlugin`, be `public` and have a no-argument constructor.

## Java version incompatible

The plugin jar must be compiled for Java 17:

```bash
javac --release 17 -cp TCraftLauncher.jar -d out src/com/example/MyPlugin.java
```

Compiling with JDK 21/25 and `--release 17` is fine; do not use `--release 21`.

## Plugin loads but the page is blank

- Returning `null` from the builder is normal; content is added with `view.add(...)`.
- Make sure the builder does not throw; exceptions appear in the log.
- Do not reuse a Node that already belongs to another parent; JavaFX throws `IllegalArgumentException`.
- Pages rebuild on every open; keep state in fields or `Storage`.

## Code changes have no effect

Click Reload under More → Plugins, or disable and enable. Reloading creates a new class loader,
so static fields reset.

## Deleting a plugin reports files in use

On Windows a jar held by the class loader cannot be deleted. Disable the plugin first, then delete;
the launcher moves files to the recycle bin and names the failing file.

## Can plugins use the network, run commands or control the mouse?

Yes. `ctx.network()` supports HTTP/downloads/WebSocket/TCP/UDP, `ctx.processes()` runs commands and reads output,
and `ctx.desktop()` takes screenshots and controls mouse and keyboard. Connections and child processes are reclaimed on disable/reload.

These capabilities have no sandbox; the plugin must confirm its own actions. Use `ctx.dialogs().confirmDanger(...)`
for deletion, uploads and keyboard/mouse control.

## Why does networking freeze the UI?

`onLoad`, page builders, button and command callbacks run on the JavaFX thread. Network, file, process and screenshot work
must go in `ctx.scheduler().async(...)`, and UI updates through `ctx.scheduler().ui(...)`.

## Which files can plugins access?

Plugins run inside the launcher process with the same file permissions; there is no sandbox.
Read and write only your own data directory and files the user explicitly chose; do not modify launcher files.
Verify third-party plugins before installing; the plugin page shows a security warning.

## Can plugins depend on other libraries?

Yes. Bundle dependencies into the plugin jar (fat jar), or place separate jars at the plugin root or `lib/`.
Each plugin gets its own class loader, so different versions of the same library do not conflict.
JavaFX is provided by the launcher; do not bundle it.

## Are FXML and WebView supported?

Only `javafx.controls`, `javafx.graphics` and `javafx.media` load by default; `javafx.fxml` and `javafx.web` are excluded.
Ask the TCraftLauncher Development Group to add these modules, or build the UI in pure Java.

## The icon is missing

- A built-in name must exist in the launcher's `res/icons/lucide`, such as `puzzle`, `star` or `package`.
- Directory plugins can use a relative image path, such as `"icon": "icon.png"`; jar plugins should use built-in icons.
- A misspelled name falls back to the default icon and does not fail loading.

## Do plugins increase the launcher size?

No. Plugins are external files and are not part of the launcher package. The launcher stays around 1 MB;
plugins install and load on demand.

## How do I publish a plugin?

Distribute it as a zip:

1. Provide `xxx-plugin.zip` in a repository release.
2. Include `plugin.json`, the version, compatible launcher versions and screenshots.
3. Tag the repository README with `tcraft-plugin` for discoverability.

A plugin marketplace and online index are planned; this page will be updated when they are ready.

## Do the examples run directly?

Yes. Every example uses the public `tcraft.api` API; compile it as described in [Quick start](/en/guide).
If documentation and launcher differ, the `tcraft.api` classes in `TCraftLauncher.jar` are authoritative.
