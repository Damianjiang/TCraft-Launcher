---
title: plugin.json manifest
description: Fields, validation rules, icons and package forms for the TCraft Launcher plugin manifest.
---

# plugin.json manifest

`plugin.json` is the only required entry file. It is UTF-8 and lives at the plugin root, or at the root of a single jar / zip (optionally inside one subdirectory).

::: warning Two API versions
- `api = 1`: desktop JavaFX code plugin, desktop only; Android marks it Desktop only and cannot enable it.
- `api = 2`: portable declarative plugin, runs on desktop and Android; fields, limits and actions are in [Portable plugins (API v2)](/en/portable).

The fields, validation and import limits below describe `api = 1` code plugins.
:::

## Fields (API v1)

| Field | Type | Required | Description |
| --- | --- | --- | --- |
| `id` | string | Yes | Globally unique ID, 2–64 chars, letters, digits, `.`, `_`, `-`, starts with a letter or digit |
| `name` | string | Yes | Display name in the plugin list and the More sidebar |
| `version` | string | Yes | Version, semantic version recommended (`1.0.0`) |
| `main` | string | Yes | Fully qualified entry class implementing `tcraft.api.TcraftPlugin` |
| `api` | number | No | Target API version, default `1`; versions above the client are rejected |
| `author` | string | No | Author shown in the list and details |
| `description` | string | No | One-line description in details |
| `icon` | string | No | Built-in icon name (`puzzle`, `star`, `package`) or a relative image path in the plugin root |
| `thumbnail` | string | No | Details thumbnail, relative path in the plugin root; `preview` is an alias |
| `website` | string | No | Project homepage, reserved and shown in details |
| `onInstall` | string[] | No | Commands run after the first import; they must already be registered in `onLoad` |

Unknown fields are ignored for future extension.

## Minimal manifest

```json
{
  "id": "demo.hello",
  "name": "Hello Plugin",
  "version": "1.0.0",
  "main": "HelloPlugin",
  "api": 1
}
```

## Full manifest

```json
{
  "id": "com.example.stats",
  "name": "Playtime statistics",
  "version": "2.1.0",
  "author": "Example",
  "description": "Records launch time per instance and shows a leaderboard on the plugin page.",
  "icon": "assets/icon.png",
  "thumbnail": "assets/cover.png",
  "main": "com.example.stats.StatsPlugin",
  "website": "https://example.com/tcl-stats",
  "api": 1,
  "onInstall": ["stats.welcome"]
}
```

## Validation (API v1)

The launcher checks before loading:

- `id` is non-empty and follows the naming rule; one plugin per `id`, later duplicates are marked Load failed.
- `name`, `version` and `main` are non-empty.
- `api` does not exceed the client version (currently `1`).
- The `main` class can be instantiated and implements `TcraftPlugin`.

Any failure still shows the plugin under More → Plugins as Load failed, with the reason in details.

For `api = 2`, see [Portable plugins (API v2)](/en/portable) and [Permissions and actions](/en/portable#permissions-and-actions).

## Icons and thumbnails

`icon` accepts two forms:

1. **Built-in name**: `puzzle`, `star`, `package`, `folder-open`, `power`, `info`, `refresh-cw`, `trash-2`, `triangle-alert`, and more.
2. **Relative image path**: relative to the plugin root, such as `icon.png` or `assets/logo.jpg`; supported in directory and single-jar plugins.
   `.png`, `.jpg`, `.jpeg`, `.gif`, `.bmp` and `.webp` are supported, up to 8 MB per image.

```json
{
  "icon": "assets/icon.png",
  "thumbnail": "assets/cover.png"
}
```

Without an explicit value, the launcher tries:

| Purpose | File names |
| --- | --- |
| List icon | `icon.png`, `icon.jpg`, `icon.jpeg`, `icon.gif`, `icon.webp`, `logo.png` |
| Details thumbnail | `thumbnail.png`, `preview.png`, `cover.png`, `icon.png`, `logo.png` |

`thumbnail` also accepts `preview`. Image paths cannot start with `/` or contain `..`; thumbnails appear only in details and do not increase list row height.

## Directory plugin and single jar (API v1)

| Form | Loading | Description |
| --- | --- | --- |
| `plugins/<id>/plugin.json` | Reads the directory manifest; classpath contains root `*.jar` and `lib/*.jar` | Recommended, convenient for reloading and resources |
| `plugins/<name>.jar` | Reads `plugin.json` inside the jar; classpath is that jar only | Suits code-only plugins |
| `.zip` / `.jar` import | Expands to `plugins/<id>/`, writes `plugin.json` | One-click install for users |

### Import limits

API v1 code plugins:

- Up to 4096 files and 512 MB uncompressed.
- `../` path traversal is rejected.
- An existing `id` prompts to overwrite, which uninstalls the old plugin and removes its directory first.

API v2 portable plugins: zip and uncompressed size ≤ 2 MiB each, ≤ 256 files, no executables or path traversal. See [Portable plugins (API v2)](/en/portable#package-layout-and-install-paths).

## Dependency jars

A directory plugin can put dependencies at its root or in `lib/`; the launcher adds all of them to one class loader:

```text
plugins/com.example.stats/
├── plugin.json
├── stats.jar
└── lib/
    ├── gson-2.10.1.jar
    └── commons-lang3.jar
```

::: warning
Do not bundle the launcher's `tcraft.api` or JavaFX. The class loader prefers the launcher versions.
Same-name classes can conflict. Put third-party libraries in `lib/` instead of shading them into the entry jar.
:::

## Manifest versions and updates

Increase `version` when updating; the launcher identifies plugins by `id`. After an overwrite install, configuration and storage under `.tcl/plugins/.data/<id>/` are kept, and they are not deleted automatically on uninstall either.
