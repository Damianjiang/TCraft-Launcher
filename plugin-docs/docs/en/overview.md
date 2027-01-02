---
title: Plugin system overview
description: What plugins are, the two plugin forms, where they live, how they load and how permissions work in TCraft Launcher.
---

# Plugin system overview

Read this page first to learn what a plugin is, where it lives and how to tell that it loaded; then follow [Getting started](/en/guide) to build one.

## What a plugin is

A plugin is a folder (or jar) with a `plugin.json` manifest. Once installed it can:

- add its own page to the left column of More
- add buttons to the title bar, home page, utilities page or bottom-right corner
- register commands that run from global search
- listen to launcher events (page switch, game launch, crash and more)
- access network, files, processes, clipboard and desktop after permission

Every plugin follows the TCraft Plugin Standard (TPS, current version `tps-2027.1`).

## Two kinds of plugins

| | Portable plugin | Code plugin |
| --- | --- | --- |
| `main` in the manifest | No | Yes |
| Written with | JSON only | Java + JavaFX |
| Runs on | Desktop and Android | Desktop only |
| Can do | Pages, buttons, toasts, copy, open links, storage, network requests | Everything portable does, plus any JavaFX UI, files, processes and desktop control |
| Best for | Complete beginners | Developers who know Java |

See [Portable plugins](/en/portable) and [API reference](/en/api) for details.

## Where plugins live

Plugins live in `.tcl/plugins/`:

```text
.tcl/plugins/
├── demo.hello/            # directory plugin: one folder per plugin
│   ├── plugin.json        # required manifest
│   ├── hello.jar          # code plugin jar, at least one
│   ├── lib/               # optional dependency jars
│   ├── icon.png           # optional list icon
│   └── thumbnail.png      # optional details cover
└── single.jar             # single-jar plugin: plugin.json at the jar root
```

Manage them in More → Plugins: refresh, import, enable or disable, details, run commands, open folder and delete.
Importing a `.zip` or `.jar` expands it to `.tcl/plugins/<id>/` automatically.

## Loading flow

1. After the launcher finishes starting, it scans `.tcl/plugins/` in name order.
2. It reads `plugin.json` and checks `id`, `standard`, `main` and, for portable plugins, the page files.
3. Code plugins get an isolated class loader, the `main` class is instantiated and `onLoad(ctx)` is called.
   Portable plugins register their declared pages, commands and events.
4. On disable or delete, the plugin's pages, commands and events are removed, and schedulers, network connections and child processes are cleaned up.

## How to confirm loading

- The plugin shows Enabled under More → Plugins.
- Its page appears in the left column of More, or its buttons appear in the title bar or home page.
- The log `.tcl/log/launcher.log` contains:

```text
[09:19:51] [插件][demo.hello] 已加载 Hello 插件 1.0.0
```

When loading fails, the row shows Load failed; open the details to see the reason, such as a malformed manifest, a wrong class name or a missing permission declaration.

::: tip Thread model
Callbacks and events run on the JavaFX thread. Put long work in `ctx.scheduler().async(...)` and update UI through `ctx.scheduler().ui(...)`.
:::

## Permissions and security

- Storage, network, files, running commands, clipboard, opening links, toasts, switching or launching instances, reading system info and desktop control each ask once with a TCL permission prompt.
- Allow is remembered for the current plugin version; Deny skips the operation; updating the plugin version asks again.
- Plugin details show each permission's state and offer Reset permissions.
- Code plugins share the launcher process and can bypass the prompt with native Java, so install trusted plugins only.

## Next steps

- [Getting started](/en/guide)
- [plugin.json manifest](/en/manifest)
- [API reference](/en/api)
- [FAQ](/en/faq)
