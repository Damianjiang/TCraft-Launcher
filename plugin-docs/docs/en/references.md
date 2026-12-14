---
title: Advanced reference
description: Lifecycle states, class loading, threading, storage, performance and external references for TCraft Launcher plugins.
---

# Advanced reference

This page collects the boundaries, performance advice and external links developers hit most. For a first plugin,
read [Quick start](/en/guide) and come back when needed.

## Lifecycle and states

| State | When | What works |
| --- | --- | --- |
| `disabled` | Plugin disabled, or manifest valid but not loaded | Re-enable on the plugin page; no pages or commands |
| `loaded` | `onLoad` finished; manual enable also runs `onEnable` | Pages, buttons, commands, events |
| `failed` | Manifest error, entry class exception, API too high, duplicate id | Read details; fix and reload or reinstall |
| `removed` | Deletion in progress | Files move to the recycle bin; the data directory is kept |

Disabling calls `onDisable()` and closes the plugin class loader; enabling creates a new loader and runs `onLoad` again.
**Do not keep long-lived state in static fields**; use `ctx.storage()`.

## Class loading and dependencies

- Each plugin has its own `URLClassLoader` with the launcher as parent; `tcraft.api` and JavaFX come from the launcher.
- A directory plugin's root and `lib/*.jar` join one class loader; a single-jar plugin loads only itself.
- Do not bundle `tcraft.api` or JavaFX; duplicate classes can cause `LinkageError`.
- Put third-party libraries in `lib/` instead of shading them into the entry jar; upgrades replace only the dependency files.
- Static singletons last for one load; reload produces new classes and instances.

## Thread model

Lifecycle callbacks, page building, button and command callbacks run on the **JavaFX Application Thread**.

```java
// Wrong: a synchronous download on the UI thread freezes the window.
String json = ctx.network().get(url);

// Right: do I/O in the background and update controls on the UI thread.
ctx.scheduler().async(() -> {
    try {
        String json = ctx.network().get(url);
        ctx.scheduler().ui(() -> label.setText(json));
    } catch (IOException e) {
        ctx.scheduler().ui(() -> ctx.dialogs().error("Request failed", e.getMessage()));
    }
});
```

- Do not block in `onLoad`; the launcher waits for it to return.
- Background threads must not modify JavaFX nodes; use `ctx.scheduler().ui(...)`.
- Use `ctx.scheduler().repeat(...)` for periodic work; disable/reload closes it automatically.
- Threads created by the plugin must stop in `onDisable`, or reloads accumulate them.

## Storage and data directory

`ctx.storage()` maps to `.tcl/plugins/.data/<plugin id>/storage.properties`:

```java
ctx.storage().set("lastLaunch", System.currentTimeMillis());
ctx.storage().save();
ctx.storage().set("limit", 120);
ctx.storage().save();
int limit = ctx.storage().getInt("limit", 20);
long last = ctx.storage().getLong("lastLaunch", 0L);
```

- Storage is isolated by plugin id; overwrite installs keep it, and uninstall does not clear it automatically.
- Values are strings; `getInt/getLong/getDouble/getBool` convert automatically.
- Do not put large files in properties; keep images, caches and databases in the plugin data directory and document them.
- Call `save()` after writes; batch high-frequency writes instead of writing on every click.

## UI conventions

- Prefer `Widgets` (`Widgets.card`, `Widgets.label`, `Widgets.button`, `Widgets.row`) for launcher-consistent radius, spacing and colours.
- The page root sits in a scroll container; do not set a huge fixed height. Paginate or lazy-load long lists.
- Theme colours, fonts and shadows follow light/dark mode; do not hard-code a colour that only works on one background.
- For custom JavaFX controls, use `ctx.stage()` / `ctx.scene()`, but never replace core launcher nodes.
- Build pages on demand: create heavy content on first open to keep startup fast.

## Packaging and thumbnails

Recommended layout:

```text
plugins/com.example.stats/
├── plugin.json
├── stats.jar
├── icon.png          # list icon, 1:1 64×64 or 128×128 recommended
├── thumbnail.png     # details image, 16:9 or 1:1, at least 512×512 recommended
└── lib/
    └── gson-2.10.1.jar
```

Declare explicitly if needed:

```json
{
  "icon": "icon.png",
  "thumbnail": "thumbnail.png"
}
```

`preview` is accepted as an alias for `thumbnail`. Without declarations, the launcher tries
`icon.png`, `icon.jpg`, `logo.png` for the list icon and `thumbnail.png`, `preview.png`, `cover.png`, `icon.png`,
`logo.png` for the details image. PNG / JPG / GIF / BMP / WebP are supported; the WebP decoder is installed on first launch.

Import limits:

- Up to 4096 files and 512 MB uncompressed.
- `../` traversal is rejected; manifest and image paths cannot escape the plugin directory.
- One plugin per `id`; duplicates are marked Load failed.
- `.zip` / `.jar` imports expand to `plugins/<id>/` and then load as directory plugins.

## Debug checklist

| Symptom | Check first |
| --- | --- |
| Load failed on the plugin page | Error details, `main` and `api` in `plugin.json` |
| No loaded line in the log | Entry class implements `TcraftPlugin`, constructor is accessible |
| Page or button missing | Registered in `onLoad`, plugin enabled |
| List breaks after Refresh | Update the client; older versions appended duplicates |
| Command not found | Duplicate name, or called before loading finished |
| Image missing | Relative to plugin root, supported format, under 8 MB |

Log: `.tcl/log/launcher.log`. During development keep one test plugin directory and use Refresh or Reload instead of restarting.

## Performance advice

- Paginate long lists at 10–20 items; never create thousands of JavaFX nodes at once.
- Decode images at display size and cache them; do not load originals for list icons.
- Avoid synchronous network or disk access in `onLoad`, page builders and button callbacks.
- Clean event listeners, thread pools and timers on disable; `ctx.scheduler()` closes automatically.
- Use `Label.setWrapText(true)` with a max width for large text to avoid repeated layout passes.
- Animate with `Timeline` / `Transition`, never a busy loop.

## Compatibility baseline

| Item | Version |
| --- | --- |
| Java | 17 (`javac --release 17`) |
| JavaFX | 17.0.x |
| Plugin API | `PluginContext.API_VERSION = 1` |
| Client | TCraft Launcher 1.3.97 |

API stays at the same version for backward-compatible additions; removing or changing an existing signature bumps `api` and rejects old plugins.

## External references

- [JavaFX 17 API documentation](https://openjfx.io/javadoc/17/) — controls, layout, animation, properties and events.
- [JavaFX CSS Reference](https://openjfx.io/javadoc/17/javafx.graphics/javafx/scene/doc-files/cssref.html) — selectors, colours, backgrounds and fonts.
- [VitePress documentation](https://vitepress.dev/) — the static documentation framework used here.
- [Minecraft Wiki: version manifest](https://minecraft.wiki/w/Version_manifest.json) — vanilla version JSON and asset index.
- [Fabric documentation](https://docs.fabricmc.net/) — Fabric Loader / API developer docs.
- [NeoForge documentation](https://docs.neoforged.net/) — NeoForge modding and versions.
- [Lucide icons](https://lucide.dev/icons/) — the icon set behind built-in names.
- [jwebp](https://github.com/Glavo/jwebp) — WebP decoding for JavaFX.
- [EasyTier](https://github.com/EasyTier/EasyTier) — networking used by launcher multiplayer.

## Third-party licenses and sources

### Lucide icons (ISC)

Built-in icons come from [Lucide](https://lucide.dev/icons/); the bundled SVGs live in `res/icons/lucide/`. Lucide is published under the ISC license:

```text
ISC License

Copyright (c) 2022 Lucide contributors

Permission to use, copy, modify, and/or distribute this software for any
purpose with or without fee is hereby granted, provided that the above
copyright notice and this permission notice appear in all copies.

THE SOFTWARE IS PROVIDED "AS IS" AND THE AUTHOR DISCLAIMS ALL WARRANTIES
WITH REGARD TO THIS SOFTWARE INCLUDING ALL IMPLIED WARRANTIES OF
MERCHANTABILITY AND FITNESS. IN NO EVENT SHALL THE AUTHOR BE LIABLE FOR
ANY SPECIAL, DIRECT, INDIRECT, OR CONSEQUENTIAL DAMAGES OR ANY DAMAGES
WHATSOEVER RESULTING FROM LOSS OF USE, DATA OR PROFITS, WHETHER IN AN ACTION
OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION, ARISING OUT OF OR IN
CONNECTION WITH THE USE OR PERFORMANCE OF THIS SOFTWARE.
```

### jwebp (Apache-2.0)

WebP decoding uses [jwebp](https://github.com/Glavo/jwebp), licensed under Apache License 2.0; the full text is in `res/licenses/jwebp-LICENSE.txt`. The Apache appendix provides a template placeholder for applying the license: keep the copyright and license notices on redistribution, and mark changed files.

### EasyTier

Multiplayer networking uses [EasyTier](https://github.com/EasyTier/EasyTier); see its upstream repository for the applicable license.

### Font sources

The launcher and documentation site bundle no fonts. The UI uses the operating system system font stack (SF Pro Text, Segoe UI, PingFang SC, Microsoft YaHei, Noto Sans SC, and others); each font remains the property of its respective owner.

## Documentation maintenance

Sources live in `plugin-docs/` and use VitePress + Teek:

```bash
cd plugin-docs
npm install
npm run docs:dev
npm run docs:build
```

`docs:build` outputs to `website/wiki/`. For GitHub Pages set `BASE_PATH=/TCraft-Launcher/wiki/`;
for a standalone site root set `BASE_PATH=/wiki/`, then build normally.
