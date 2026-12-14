---
layout: home

hero:
  name: "TCraft Launcher "
  text: Plugin documentation
  tagline: Extend pages, commands, networking, files, processes and desktop control with Java + JavaFX.
  image:
    src: /logo.png
    alt: TCraft Launcher
  actions:
    - theme: brand
      text: Five-minute start
      link: /en/guide
    - theme: alt
      text: API reference
      link: /en/api

features:
  - icon: ▤
    title: Pages and buttons
    details: Add JavaFX pages under More, using the four button slots.
  - icon: ⇄
    title: Networking
    details: HTTP, downloads, WebSocket, TCP and UDP; connections close with the plugin.
  - icon: ⚙
    title: System and processes
    details: Files, environment variables, clipboard, child processes, timeouts and output capture.
  - icon: ⌨
    title: Desktop control
    details: Screenshots, mouse, keyboard and key combinations for automation.
  - icon: ⏱
    title: Background tasks
    details: One scheduler per plugin with async, delay, repeat and UI callbacks.
  - icon: ⌘
    title: Commands and events
    details: Commands, dialogs, custom events, cross-plugin broadcast and lifecycle cleanup.
  - icon: 🧩
    title: Portable plugins
    details: Declarative pages and commands shared by desktop and Android, limited to declared permissions.
---

## What it is

Plugins come in two kinds: API v1 is a desktop JavaFX code plugin, desktop only; API v2 is a portable declarative plugin shared by desktop and Android.

## Shortest path

1. Write `plugin.json` with `id`, `name`, `version` and `main`/`api`.
2. v1 implements `TcraftPlugin.onLoad(PluginContext ctx)`; v2 writes page JSON and command declarations.
3. Pack a zip and import under More → Plugins; when the log contains `[plugin][id] loaded`, the plugin is loaded.

## Capability overview

| Capability | API | Location |
| --- | --- | --- |
| Page | `ctx.ui().page(...)` | More, left column |
| Title-bar button | `ctx.ui().titleButton(...)` | Top-right of the window |
| Home button | `ctx.ui().launchButton(...)` | Home, plugin extensions |
| Tool button | `ctx.ui().toolButton(...)` | More → Utilities |
| Floating button | `ctx.ui().floatButton(...)` | Bottom-right of the window |
| Command | `ctx.commands().register(...)` | Global search, plugin details, buttons |
| Dialogs | `ctx.dialogs()` | Message, confirm, input, native file picker |
| Network | `ctx.network()` | HTTP, downloads, WebSocket, TCP, UDP |
| Files | `ctx.files()` | Read/write, walk, copy, delete, zip |
| System | `ctx.system()` | Environment, clipboard, open file, notifications |
| Processes | `ctx.processes()` | Run commands, timeouts, stdout/stderr |
| Desktop | `ctx.desktop()` | Screenshots, mouse, keyboard, key combinations |
| Scheduler | `ctx.scheduler()` | Background tasks, delays, polling, UI callbacks |
| Launcher | `ctx.launcher()` | Instance list, selection, launch |
| Events | `ctx.events()` | Lifecycle events, cross-plugin broadcast |
| Portable plugin | Page JSON and declarative actions | Shared by desktop and Android, see [Portable plugins](/en/portable) |

## Official links

- [TCraft website](https://tcraft.pages.dev)
- [TCWiki](https://tcwiki.pages.dev)
- [Launcher releases](https://github.com/Damianjiang/TCraft-Launcher/releases/latest)
- [Advanced reference](/en/references)

::: warning Security boundary
Plugins run in the launcher process with unrestricted permissions. Install only plugins from trusted sources.
:::
