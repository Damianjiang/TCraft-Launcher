---
title: Portable plugins (TPS declarative)
description: Declarative plugin packages shared by TCraft Launcher desktop and Android, with a 2 MiB limit and declared permissions.
---

# Portable plugins (TPS declarative)

A portable plugin is a purely declarative package with no executable code. Desktop and Android render the same fields, limits and messages under the TCraft Plugin Standard (TPS, current `tps-2027.1`).

## Standard and package forms

Every manifest must declare `"standard": "tps-2027.1"`: packages with `main` load as code plugins, packages without `main` load as declarative portable plugins.

| Form | Detection | Supported clients |
| --- | --- | --- |
| Desktop JavaFX code plugin | `standard` + `main` | Desktop only; Android marks it Desktop only and cannot enable it |
| Portable declarative plugin | `standard` without `main` | Desktop and Android can install, enable, disable and delete |

Portable plugins may not contain `.jar`, `.class`, `.exe`, `.dll`, `.so`, `.bat`, `.sh` or other executable files, only declarative actions.

## Package layout and install paths

```text
<id>.zip
├── plugin.json          # required, UTF-8
├── pages/home.json      # page file, path declared in plugin.json
└── assets/icon.png      # optional image, relative path only
```

The installed layout is the same on both clients; only the root differs:

```text
plugins/<id>/plugin.json
plugins/<id>/pages/*.json
plugins/<id>/assets/*
plugins/.data/<id>/store.properties   # key-value store
```

- Desktop root is `<tcl>/plugins/`; Android root is `filesDir/plugins/`.
- Deleting a plugin removes `plugins/<id>` but keeps `.data/<id>`.
- Path traversal, absolute paths, `..`, symbolic links and duplicate entries are rejected.
- One wrapping directory inside the zip is allowed and stripped on import.

## Limits

| Item | Limit |
| --- | --- |
| Compressed zip size | ≤ 2 MiB (2,097,152 bytes) |
| Total uncompressed size | ≤ 2 MiB (2,097,152 bytes) |
| File count | ≤ 256 |

Both clients use the same constants and reject anything over the limit.

## plugin.json fields

```json
{
  "id": "dev.portable.demo",
  "name": { "zh_CN": "便携示例", "zh_TW": "可攜範例", "en": "Portable Demo" },
  "version": "1.0.0",
  "author": "TCraftLauncher Development Group",
  "description": { "zh_CN": "演示便携插件", "zh_TW": "示範可攜外掛", "en": "Portable plugin demo" },
  "standard": "tps-2027.1",
  "icon": "assets/icon.png",
  "permissions": ["storage", "clipboard", "openlink", "toast"],
  "pages": [
    { "id": "home", "title": { "zh_CN": "示例", "zh_TW": "範例", "en": "Demo" }, "file": "pages/home.json" }
  ],
  "commands": [
    { "name": "demo.hello", "description": { "zh_CN": "打招呼", "zh_TW": "問候", "en": "Say hello" }, "action": { "type": "toast", "text": "Hello" } }
  ],
  "events": [
    { "name": "game.crash", "action": { "type": "toast", "title": "Game crashed", "text": "{{event.instance}}: {{event.reason}}" } }
  ]
}
```

| Field | Required | Rule |
| --- | --- | --- |
| `id` | Yes | 2–64 chars, `[A-Za-z0-9][A-Za-z0-9._-]*`, globally unique |
| `name` | Yes | String or three-language object; without `zh_CN`, any non-empty column is used |
| `version` | Yes | Non-empty, semantic version recommended |
| `standard` | Yes | Must be `tps-2027.1` |
| `main` | Forbidden | Portable plugins must not contain `main`; with `main` they validate as code plugins |
| `author` | No | Defaults to the TCraftLauncher group name |
| `description` | No | Three-language object supported |
| `icon` | No | Relative image path (png/jpg/jpeg/webp/gif); desktop also accepts a built-in icon name |
| `permissions` | No | Values below; empty by default |
| `pages` | Yes | 1–8; `id` matches `[a-z0-9][a-z0-9._-]{0,31}`, `file` must exist in the package |
| `commands` | No | 0–16; `name` matches `[a-z0-9][a-z0-9._-]{0,63}`, globally unique |
| `events` | No | 0–64; `name` is an event name or `*`, `action` is a declarative action; see [Launcher events](/en/events) |

## Three-language object rules

Only `zh_CN`, `zh_TW` and `en` are recognised.

Resolution order: current language → `zh_CN` → any non-empty column → empty string.

Desktop language modes `0=Simplified Chinese 1=English 2=Traditional Chinese`; Android `Lang.activeMode()` works the same.

## Page JSON

```json
{
  "title": { "zh_CN": "服务器状态", "zh_TW": "伺服器狀態", "en": "Server status" },
  "subtitle": { "zh_CN": "来源：示例接口", "zh_TW": "來源：範例介面", "en": "Source: example endpoint" },
  "source": { "url": "https://example.com/status.json" },
  "refresh": 300,
  "widgets": [
    { "type": "heading", "text": { "zh_CN": "今天", "zh_TW": "今日", "en": "Today" }, "subtitle": { "zh_CN": "数据每 5 分钟刷新", "zh_TW": "資料每 5 分鐘重新整理", "en": "Data refreshes every 5 minutes" } },
    { "type": "text", "text": { "zh_CN": "在线人数：{{source.players.online}}", "zh_TW": "線上人數：{{source.players.online}}", "en": "Players online: {{source.players.online}}" }, "tone": "muted" },
    { "type": "stats", "items": [
      { "label": { "zh_CN": "在线", "zh_TW": "線上", "en": "Online" }, "value": "{{source.players.online}}" },
      { "label": { "zh_CN": "版本", "zh_TW": "版本", "en": "Version" }, "value": "{{source.version}}" }
    ]},
    { "type": "buttons", "items": [
      { "label": { "zh_CN": "刷新", "zh_TW": "重新整理", "en": "Refresh" }, "style": "primary", "action": { "type": "refresh" } },
      { "label": { "zh_CN": "打开官网", "zh_TW": "開啟官網", "en": "Open website" }, "action": { "type": "open", "url": "https://example.com" } }
    ]}
  ]
}
```

Page fields:

- `title` / `subtitle`: optional, three-language object or string.
- `source`: optional HTTP GET data source; a page with `source` must declare the `network` permission.
- `refresh`: optional auto-refresh seconds; `0` disables it, otherwise the minimum is `60`.
- `widgets`: 1–200, nesting depth ≤ 5.

### Widgets

| type | Fields | Description |
| --- | --- | --- |
| `heading` | `text`, `subtitle?` | Large page heading |
| `text` | `text`, `tone?` (`normal`/`muted`/`accent`/`danger`), `size?` (11–24) | Paragraph with wrapping |
| `card` | `title?`, `widgets` | Card container with nested widgets |
| `stats` | `items[{label, value}]` | Two-column metrics, up to 6 |
| `list` | `source`, `item{title, subtitle?, badge?}`, `empty?` | JSON array source, up to 50 items |
| `buttons` | `items[{label, style?, action}]` | `style`: `normal`/`primary`/`danger`; wraps per row |
| `image` | `src`, `height?` (40–240) | Relative image in the package; ≤ 512 KiB each |
| `input` | `id`, `hint?`, `initial?`, `submit?` (action) | Single-line input, `id` matches `[a-z0-9_]{1,32}` |
| `divider` | None | Separator |
| `space` | `height?` (4–40) | Vertical spacing |

## Template placeholders

String fields support <code v-pre>{{...}}</code> placeholders, replaced before rendering; unknown paths become empty strings.

- <code v-pre>{{source.a.b}}</code> / <code v-pre>{{source.0.name}}</code>: JSON returned by the page `source`, by dot path.
- <code v-pre>{{body}}</code>: raw `source` response text, truncated to 4096 characters.
- <code v-pre>{{store.key}}</code>: plugin store value.
- <code v-pre>{{input.id}}</code>: current page input value.
- <code v-pre>{{plugin.name}}</code>, <code v-pre>{{plugin.version}}</code>, <code v-pre>{{launcher.version}}</code>.
- <code v-pre>{{event.name}}</code>, <code v-pre>{{event.time}}</code>, <code v-pre>{{event.platform}}</code>, <code v-pre>{{event.standard}}</code>: only inside event actions.
- <code v-pre>{{event.key}}</code>: payload field of the triggering event, for example <code v-pre>{{event.instance}}</code> or <code v-pre>{{event.reason}}</code>.

Numbers and booleans are converted to strings; `null` and missing values become empty strings; a single replacement is capped at 2000 characters.

## Permissions and actions

Exactly five permissions: `network`, `storage`, `clipboard`, `openlink`, `toast`.

| Action type | Fields | Required permission |
| --- | --- | --- |
| `toast` | `title?`, `text`, `style?` (`info`/`error`) | `toast` |
| `copy` | `text` | `clipboard` |
| `open` | `url` | `openlink` |
| `goto` | `page` | None |
| `refresh` | `page?` (current page by default) | None |
| `store.set` | `key`, `value` | `storage` |
| `store.clear` | `key?` (all by default) | `storage` |
| `http` | `url`, `method?` (`GET`/`POST`), `body?`, `store?`, `refresh?`, `page?` | `network` (`storage` also for `store?`) |

Static validation: any action type used by page `source`, widgets, commands or events must have its permission declared in `permissions`, otherwise import is rejected with the permission name. Unknown action types are also rejected.

Runtime prompt: the first time desktop runs an action that needs a permission, or opens a page with `source`, a TCL permission card appears. Allow is remembered for the current plugin version, Deny skips the operation, and updating the version asks again. Details under More → Plugins show each status and offer Reset permissions. Without storage permission, <code v-pre>{{store.key}}</code> renders as an empty string; automatic refresh requests the network only after it is allowed.

## Event actions

Each `events` entry runs its `action` when the matching event arrives; action types are listed above and run on the UI thread. Failures are logged and emit `plugin.error` with `operation` set to `event.action`. See [Launcher events and the plugin standard](/en/events) for names, payloads and examples.

## Desktop vs Android

| Behaviour | Desktop | Android |
| --- | --- | --- |
| Code plugin detection | Has `standard` and `main` | Shows Desktop only, cannot enable |
| Portable plugin detection | Has `standard` without `main` | Same |
| Import zip | File picker / drag and drop | System file picker (`application/zip`, `application/octet-stream`) |
| Import preview | Name, version, ID, format, permissions, overwrite warning | Asks to overwrite when the `id` exists, without a detail preview |
| Management | Enable / disable / delete / view commands | Same |
| Page entry | More, left column, key `plugin:<pluginId>:<pageId>` | Plugins section, same key format |
| Commands | Global command table, run from details | Listed in details, Run executes the action |
| Storage | `.data/<id>/store.properties` | Same path (Properties format) |
| Language | `Lang.mode` 0/1/2 | `Lang.activeMode()` 0/1/2 |

Page keys use `plugin:<pluginId>:<pageId>`.

## Import, enable, disable and delete

- Import: one package at a time; on desktop the name, version, ID, format and permissions are previewed; an existing `id` asks to overwrite. Overwrite uninstalls the old plugin, then replaces its directory.
- Enable: toggle in plugin details; pages and commands are registered.
- Disable: unregister pages and commands, keep storage.
- Delete: remove `plugins/<id>`, keep storage under `.data/<id>`.

## Storage and network constraints

Runtime constraints are identical on both clients:

- `open` accepts only `https://` or `http://`; other schemes and URLs with credentials are rejected.
- `http`: http/https only, 8 s connect timeout, 15 s read timeout, response ≤ 512 KiB, at most 3 redirects; sends `User-Agent: TCraft-Launcher/<launcher version>`; never writes to disk.
- `store`: ≤ 64 KiB per plugin; over the limit reports Plugin storage full and does not overwrite the old value.
- `source` failure does not block rendering: widgets render their original text and a toast or status line reports Network request failed.

## Common errors

| Message | Cause |
| --- | --- |
| Package exceeds the 2 MiB limit | Compressed zip exceeds 2,097,152 bytes |
| Unpacked size exceeds the 2 MiB limit | Total uncompressed size exceeds 2,097,152 bytes |
| Too many files in the package | More than 256 files |
| Package contains a forbidden file type | Executable or forbidden extension present |
| Page file missing | `pages.file` does not exist in the package |
| Invalid page format | Invalid page JSON structure or field |
| Permission not declared: | Action permission missing from `permissions` |
| Permission denied | The user denied the request, or this plugin version is not allowed to use it |
| Disallowed action: | Unknown action type |
| Plugin storage full | Store exceeds 64 KiB |
| Disallowed address | URL scheme or content rejected |
| Request timed out | Connect or read timeout |

Interfaces and limits follow the actual client version.
