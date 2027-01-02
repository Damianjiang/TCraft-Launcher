---
title: "Getting started: build your first plugin"
description: Build your first TCraft Launcher plugin from scratch. Portable plugins need no Java; code plugins use JavaFX.
---

# Getting started: build your first plugin

Making a plugin takes three steps: **write `plugin.json` → write the content → pack and import**.
Pick the path that matches your skills:

| Path | You need | What you can do | Desktop | Android |
| --- | --- | --- | --- | --- |
| A Portable plugin | JSON only, no code | Pages, buttons, toasts, open links, storage, network requests | ✅ | ✅ |
| B Code plugin | A little Java | Everything in path A, plus any JavaFX UI, files, processes and desktop control | ✅ | ❌ |

## Path A: portable plugin (no Java)

1. Create a folder `my-plugin` and put `plugin.json` inside:

```json
{
  "id": "demo.first",
  "name": "My First Plugin",
  "version": "1.0.0",
  "standard": "tps-2027.1",
  "permissions": ["toast"],
  "pages": [
    { "id": "home", "title": "My Page", "file": "pages/home.json" }
  ]
}
```

2. Create `pages/home.json` inside `my-plugin`:

```json
{
  "title": "My Page",
  "subtitle": "My very first page",
  "widgets": [
    { "type": "heading", "text": "Hello, TCraft Launcher" },
    { "type": "text", "text": "Click the button below." },
    { "type": "buttons", "items": [
      { "label": "Say hi", "style": "primary", "action": { "type": "toast", "text": "Hello!" } }
    ]}
  ]
}
```

3. Zip the `my-plugin` folder as `my-plugin.zip`; `plugin.json` must sit at the zip root or one folder below it.
4. Open More → Plugins in the launcher, click Import plugin and choose the zip. A new "My Page" entry appears in the left column of More.
5. Open the page and click the button. The first time, a permission prompt appears; click Allow and the "Hello!" toast shows up.

Pages can also hold inputs, stat cards and remote data; see [Portable plugins](/en/portable) for every field and action.

## Path B: code plugin (Java)

### Prepare

- JDK 17 or newer (`javac -version` prints the version).
- JavaFX 17 SDK from [openjfx.io](https://openjfx.io/), or the JavaFX jars the launcher downloads to `.tcl/dependencies/` after its first run.
- A launcher jar: `TCraftLauncher-<version>.jar` from Releases (for example `TCraftLauncher-1.4.10.jar`), or your own local build.

### 1. Write plugin.json

```json
{
  "id": "demo.hello",
  "name": "Hello Plugin",
  "version": "1.0.0",
  "author": "Your name",
  "description": "My first TCraft Launcher plugin",
  "icon": "puzzle",
  "main": "HelloPlugin",
  "standard": "tps-2027.1"
}
```

`main` is the fully qualified entry class; omit the package prefix when there is no package. Restricted features such as storage, network and files must be listed in `permissions`; see [Permissions](/en/manifest#permissions).

### 2. Write HelloPlugin.java

```java
import javafx.scene.control.Label;
import tcraft.api.CommandContext;
import tcraft.api.PluginContext;
import tcraft.api.TcraftPlugin;
import tcraft.api.Widgets;

public class HelloPlugin implements TcraftPlugin {

    private PluginContext ctx;

    @Override
    public void onLoad(PluginContext ctx) throws Exception {
        this.ctx = ctx;

        ctx.ui().page("main", "Hello Page", "puzzle", view -> {
            view.header("Hello Plugin", "This page is drawn entirely by the plugin.");
            Label text = Widgets.text("Use any JavaFX control, or Widgets to keep the launcher style.");
            text.setWrapText(true);
            view.add(text);

            var card = Widgets.card("Try it");
            card.add(Widgets.primaryButton("Show a dialog", () -> ctx.commands().run("hello.say", "Page button")));
            view.add(card);
            return null;
        });

        ctx.ui().titleButton("star", "Hello Plugin", () -> ctx.commands().run("hello.say", "Title bar"));

        ctx.commands().register("hello.say", "Show a greeting", this::say);
    }

    private void say(CommandContext c) {
        String name = c.args.isBlank() ? "world" : c.args;
        ctx.dialogs().message("From the plugin", "Hello, " + name + "!");
        c.reply("Greeted " + name);
    }
}
```

::: tip Page return value
The builder may return a node, or return `null` and call `view.add(...)` itself.
:::

### 3. Compile

Put the launcher jar and the JavaFX `lib` directory on the classpath. **Use `;` on Windows and `:` on macOS / Linux.**

#### Windows PowerShell

```powershell
$JFX = "C:\path\to\javafx-sdk-17\lib"
$LAUNCHER = "C:\path\to\TCraftLauncher-1.4.10.jar"
New-Item -ItemType Directory -Force out | Out-Null

javac --release 17 -encoding UTF-8 `
  -cp "$LAUNCHER;$JFX\*" `
  -d out src\HelloPlugin.java

jar --create --file hello.jar -C out .
```

#### macOS / Linux

```bash
JFX=/path/to/javafx-sdk-17/lib
LAUNCHER=/path/to/TCraftLauncher-1.4.10.jar
mkdir -p out
javac --release 17 -encoding UTF-8 \
  -cp "$LAUNCHER:$JFX/*" \
  -d out src/HelloPlugin.java
jar --create --file hello.jar -C out .
```

::: tip Rather not download the JavaFX SDK separately?
After the launcher's first run, JavaFX lives in `.tcl/dependencies/<platform>/openjfx/` (`win` / `mac` / `mac-aarch64` / `linux` / `linux-aarch64`); add the `javafx-*.jar` files there to the classpath.
:::

### 4. Pack, import and verify

Folder layout:

```text
demo-hello/
├── plugin.json
└── hello.jar
```

Zip it as `demo-hello.zip`, or copy the whole folder to `.tcl/plugins/demo.hello/`.

1. Open More → Plugins; for a manually copied plugin, click Refresh.
2. Click Import plugin, pick `demo-hello.zip` and confirm the security prompt.
3. The "Hello Page" entry appears in the left column of More; the star button in the top-right shows the greeting dialog.
4. The log `.tcl/log/launcher.log` contains:

```text
[插件][demo.hello] 已加载 Hello 插件 1.0.0
```

## Plugin missing? Check these first

- The row says Load failed: open the plugin details for the reason. Common causes:
  - `plugin.json` is not valid JSON (extra comma, missing quote, full-width punctuation).
  - `standard` is missing or is not `tps-2027.1`.
  - `main` does not match the real class name.
  - A restricted feature is used without declaring it in `permissions`; the error mentions the permission.
  - The plugin `id` duplicates an installed plugin.
- Files copied straight into `.tcl/plugins/` appear only after clicking Refresh on the plugins page.
- A `.jar` without `plugin.json` is not a plugin; it shows "no plugin.json in archive".

## Next steps

- [plugin.json manifest](/en/manifest): every field
- [UI and layout](/en/ui): where pages and buttons appear
- [Capabilities](/en/capabilities): network, files, processes, desktop
- [Examples and templates](/en/examples): complete code to copy
- [API reference](/en/api): all interfaces
