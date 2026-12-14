---
title: Write your first plugin in five minutes
description: Create a page, a title-bar button and a command with the TCraft Launcher JavaFX plugin API.
---

# Write your first plugin in five minutes

The example adds a page, a title-bar button and a command.

## Prepare

- JDK 17 or newer (`javac -version`).
- JavaFX 17 SDK, needed to compile against JavaFX types: [openjfx.io](https://openjfx.io/).
  You can also use the JavaFX jars that the launcher downloads to `.tcl/dependencies/` on first launch.
- A `TCraftLauncher.jar` (the jar from Releases, or a local `dist/TCraftLauncher.jar`).

## 1. Write plugin.json

```json
{
  "id": "demo.hello",
  "name": "Hello Plugin",
  "version": "1.0.0",
  "author": "Your name",
  "description": "My first TCraft Launcher plugin",
  "icon": "puzzle",
  "main": "HelloPlugin",
  "api": 1
}
```

`main` is the fully qualified entry class. Omit the package prefix when there is no package.

## 2. Write the entry class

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
            Label text = Widgets.text("Put any JavaFX control here, or use Widgets to keep the launcher style.");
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

## 3. Compile

Put `TCraftLauncher.jar` and the JavaFX SDK `lib` directory on the classpath.
**Use a semicolon on Windows and a colon on macOS / Linux.**

### Windows PowerShell

```powershell
$JFX = "C:\path\to\javafx-sdk-17\lib"
$LAUNCHER = "C:\path\to\TCraftLauncher.jar"
New-Item -ItemType Directory -Force out | Out-Null

javac --release 17 -encoding UTF-8 `
  -cp "$LAUNCHER;$JFX\*" `
  -d out src\HelloPlugin.java

jar --create --file hello.jar -C out .
```

### macOS / Linux

```bash
JFX=/path/to/javafx-sdk-17/lib
LAUNCHER=/path/to/TCraftLauncher.jar
mkdir -p out
javac --release 17 -encoding UTF-8 \
  -cp "$LAUNCHER:$JFX/*" \
  -d out src/HelloPlugin.java
jar --create --file hello.jar -C out .
```

::: tip Do not want to download the JavaFX SDK?
After the launcher's first run, JavaFX is downloaded to `.tcl/dependencies/<platform>/openjfx/`:
`win` on Windows, `mac` on Intel macOS, `mac-aarch64` on Apple Silicon,
`linux` on Linux x64 and `linux-aarch64` on Linux ARM64.
Adding every `javafx-*.jar` in that directory to the classpath works the same way.
:::

## 4. Pack an importable plugin

Create a directory and put the manifest and jar inside:

```text
demo-hello/
├── plugin.json
└── hello.jar
```

Compress it as `demo-hello.zip`, or copy the directory to `.tcl/plugins/demo.hello/`.

## 5. Import and verify

1. Open More → Plugins. For a manually copied plugin, click Refresh.
2. Click Import plugin, choose `demo-hello.zip` and confirm the security prompt. A successful import shows Plugin imported.
3. The Hello Page entry appears in the left column of More; open it to see the plugin UI.
4. A star button appears in the top-right; click it to open the greeting dialog.

The log `.tcl/log/launcher.log` should contain:

```text
[plugin][demo.hello] loaded Hello Plugin 1.0.0
```

## Three package forms

See [plugin.json manifest](/en/manifest) for the differences between a directory plugin, a single jar and a zip import.

## Next steps

- [plugin.json manifest](/en/manifest)
- [UI and layout](/en/ui)
- [Network, system and desktop capabilities](/en/capabilities)
- [Full API](/en/api)
