---
title: Plugin system overview
description: Plugin formats, capabilities, directory layout, loading flow and thread model for TCraft Launcher.
---

# Plugin system overview

A plugin is a Java directory or jar with a `plugin.json` manifest. It can add pages, buttons, commands, dialogs and events, or operate directly on the JavaFX scene graph.

Besides `api = 1` code plugins, `api = 2` portable plugins are declarative packages with no executable code. Desktop and Android render the same pages and commands natively. See [Portable plugins (API v2)](/en/portable).

## Capabilities

| Capability | Entry point | Location / notes |
| --- | --- | --- |
| Portable plugin | Page JSON, commands and declarative actions | Shared by desktop and Android, see [Portable plugins](/en/portable) |
| Full page | `ctx.ui().page(...)` | More, left column |
| Title-bar button | `ctx.ui().titleButton(...)` | Top-right of the window |
| Home button | `ctx.ui().launchButton(...)` | Home, plugin extensions |
| Tool button | `ctx.ui().toolButton(...)` | More → Utilities |
| Floating button | `ctx.ui().floatButton(...)` | Bottom-right |
| Command | `ctx.commands().register(...)` | Search, details, plugin buttons |
| Dialogs and file picker | `ctx.dialogs()` | Message, confirm, input, native picker |
| Network | `ctx.network()` | HTTP, downloads, WebSocket, TCP, UDP |
| Files | `ctx.files()` | Text/byte I/O, walk, copy, delete, zip |
| System | `ctx.system()` | Environment, clipboard, open file, notifications |
| Processes | `ctx.processes()` | Run commands, timeouts, stdout/stderr |
| Desktop | `ctx.desktop()` | Screenshots, mouse, keyboard, key combinations |
| Scheduler | `ctx.scheduler()` | Background tasks, delays, polling, UI callbacks |
| JSON | `ctx.json()` | Parse, serialize, safe access |
| Launcher | `ctx.launcher()` | Instance list, selection, launch |
| Events | `ctx.events()` | Lifecycle events, cross-plugin broadcast |
| Arbitrary layout | `ctx.stage()` | Direct access to `Stage` / `Scene` |

::: warning Security boundary
Plugins have full permissions. The launcher isolates class loaders only; it does not restrict behaviour. Install trusted plugins only.
:::

## Plugin directory

Plugins live in `.tcl/plugins/` and support two forms.

### Directory plugin

```text
.tcl/plugins/demo.hello/
├── plugin.json          # required
├── hello.jar            # at least one jar
├── lib/                 # optional dependencies
│   └── some-lib.jar
├── icon.png             # optional list icon
└── thumbnail.png        # optional details cover
```

### Single-jar plugin

The manifest sits at the jar root and is expanded into a directory on import:

```text
demo-hello.jar
├── plugin.json
└── demo/HelloPlugin.class
```

Open More → Plugins to refresh, import, enable or disable, inspect details, run commands, open the folder or delete.

## Loading flow

1. About 1.2 seconds after launch, scan `.tcl/plugins/` in directory-name order.
2. Read `plugin.json` and validate `id`, `main` and the API version.
3. Create an isolated `URLClassLoader` with the launcher as its parent.
4. Instantiate the `main` class and call `onLoad(ctx)`.
5. Call `onEnable()` only when the plugin is enabled manually.
6. On disable or unload, call `onDisable()` and close pages, commands, events, schedulers, network connections, child processes and the class loader.

::: tip Thread model
Callbacks and events run on the JavaFX thread. Put long work in `ctx.scheduler().async(...)` and update UI through `ctx.scheduler().ui(...)`.
:::

## Confirm loading

The plugin loaded successfully when `.tcl/log/launcher.log` contains:

```text
[09:19:51] [plugin][demo.hello] loaded Hello Plugin 1.0.0
```

The plugin page appears in the left column of More, and More → Plugins shows Enabled. Failures are reported as exceptions.

## Next steps

- [First plugin](/en/guide)
- [plugin.json](/en/manifest)
- [Portable plugins (API v2)](/en/portable)
- [Advanced reference](/en/references)
