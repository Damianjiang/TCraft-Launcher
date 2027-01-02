---
title: Examples and templates
description: Importable TCraft Launcher plugin examples, portable plugin sample and copyable templates.
---

# Examples and templates

## Importable example plugin

[Download hello-plugin.zip](https://damianjiang.github.io/TCraft-Launcher/wiki/examples/hello-plugin.zip){target="_blank"}

The package contains `plugin.json` and `hello.jar`. After import you get a Hello Page under More, a title-bar star button, the Utilities and Home plugin-extension cards, a bottom-right floating button, and the `hello.say` command in global search and plugin details.

Source: [HelloPlugin.java](https://damianjiang.github.io/TCraft-Launcher/wiki/examples/HelloPlugin.java){target="_blank"} ·
Manifest: [plugin.json](https://damianjiang.github.io/TCraft-Launcher/wiki/examples/plugin.json){target="_blank"}

## Portable example (TPS declarative)

[Download portable-plugin.zip](/examples/portable-plugin.zip){target="_blank"}

Sources live in `docs/public/examples/portable/` and render offline without external requests.

```text
portable/
├── plugin.json
├── pages/home.json
└── assets/icon.png
```

The package contains the `demo.hello` command (toast); the page writes a counter to storage, copies text, opens a website, shows a toast and saves an input value. Each feature asks for permission with a TCL prompt on first use. Fields, limits and actions are in [Portable plugins](/en/portable); event declarations are in [Launcher events](/en/events).

## Template 1: Hello plugin (minimal runnable)

`plugin.json`

```json
{
  "id": "demo.hello",
  "name": "Hello Plugin",
  "version": "1.0.0",
  "author": "TCraftLauncher Development Group",
  "description": "Plugin integration demo: page, buttons, command, dialogs, storage and events.",
  "icon": "puzzle",
  "main": "HelloPlugin",
  "standard": "tps-2027.1",
  "permissions": ["storage"]
}
```

Declare permissions in `permissions` before calling restricted APIs such as `ctx.storage()` or `ctx.network()`; see [Permissions](/en/manifest#permissions).

`HelloPlugin.java`

```java
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import tcraft.api.CommandContext;
import tcraft.api.PluginContext;
import tcraft.api.TcraftPlugin;
import tcraft.api.Widgets;

public class HelloPlugin implements TcraftPlugin {

    private PluginContext ctx;

    @Override
    public void onLoad(PluginContext ctx) {
        this.ctx = ctx;

        ctx.ui().titleButton("puzzle", "Hello Plugin", () -> ctx.commands().run("hello.say", "Title bar"));
        ctx.ui().toolButton("Hello button", () -> ctx.commands().run("hello.say", "Utilities"));
        ctx.ui().launchButton("Hello home button", () -> ctx.commands().run("hello.say", "Home"));
        ctx.ui().floatButton("star", "Hello floating button", () -> ctx.commands().run("hello.say", "Floating button"));

        ctx.ui().page("main", "Hello Page", "puzzle", view -> {
            view.header("Hello Plugin", "This page is drawn entirely by the plugin.");

            Label intro = Widgets.text("Plugins can use any JavaFX control, or Widgets to keep the launcher style.");
            intro.setWrapText(true);
            view.add(intro);

            var card = Widgets.card("Interaction test");
            Label status = Widgets.label("No button clicked yet.", 12.5);

            HBox row = Widgets.row(10,
                    Widgets.primaryButton("Show greeting", () -> {
                        ctx.commands().run("hello.say", "Page button");
                        status.setText("A greeting dialog was shown.");
                    }),
                    Widgets.button("Write config", () -> {
                        ctx.storage().set("lastClick", System.currentTimeMillis());
                        ctx.storage().save();
                        status.setText("Wrote to storage: " + ctx.storage().get("lastClick"));
                    }));

            card.add(row);
            card.add(status);
            VBox.setMargin(card, new Insets(14, 0, 0, 0));
            view.add(card);
            return null;
        });

        ctx.commands().register("hello.say", "Show a greeting; the argument is the name", this::say);
        ctx.events().on("page.open", e -> ctx.log("page opened: " + e.string("page")));
    }

    private void say(CommandContext c) {
        String name = c.args.isBlank() ? "world" : c.args;
        ctx.dialogs().message("From the plugin", "Hello, " + name + "!");
        c.reply("Greeted " + name);
    }
}
```

## Template 2: One button in four locations

```java
@Override
public void onLoad(PluginContext ctx) {
    Runnable action = () -> ctx.dialogs().message("Shortcut", "This button comes from a plugin.");

    ctx.ui().titleButton("star", "Shortcut", action);
    ctx.ui().toolButton("Shortcut", action);
    ctx.ui().launchButton("Shortcut", action);
    ctx.ui().floatButton("rocket", "Shortcut", action);
}
```

All four call the same action; replace it with opening a page, running a command or launching an instance.

## Template 3: Page with live data

```java
import javafx.animation.*;
import javafx.scene.control.Label;
import javafx.util.Duration;

@Override
public void onLoad(PluginContext ctx) {
    ctx.ui().page("clock", "Uptime", "clock", view -> {
        view.header("Uptime", "Demonstrates JavaFX animation and page lifecycle.");

        Label time = Widgets.title("0 seconds");
        var card = Widgets.card("This launch");
        card.add(time);
        view.add(card);

        long start = System.currentTimeMillis();
        Timeline timer = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            long s = (System.currentTimeMillis() - start) / 1000;
            time.setText(s + " seconds");
        }));
        timer.setCycleCount(Animation.INDEFINITE);
        timer.play();

        // Stop the animation when the page closes so it does not run in the background.
        view.root().sceneProperty().addListener((obs, old, scene) -> {
            if (scene == null) timer.stop();
        });
        return null;
    });
}
```

## Template 4: Command + storage + events

```java
@Override
public void onLoad(PluginContext ctx) {
    ctx.commands().register("stats.launch", "Record a launch", c -> {
        int n = ctx.storage().getInt("launches", 0) + 1;
        ctx.storage().set("launches", n);
        ctx.storage().save();
        c.reply("Total launches: " + n);
    });

    ctx.events().on("game.launch", e -> {
        int n = ctx.storage().getInt("launches", 0) + 1;
        ctx.storage().set("launches", n);
        ctx.storage().save();
        ctx.log("launch recorded: " + e.string("instance"));
    });

    ctx.events().on("app.start", e -> {
        ctx.log("launcher version " + e.string("version")
                + ", previous launches " + ctx.storage().getInt("launches", 0));
    });
}
```

With the manifest auto-command:

```json
{
  "id": "demo.stats",
  "name": "Launch statistics",
  "version": "1.0.0",
  "main": "StatsPlugin",
  "standard": "tps-2027.1",
  "permissions": ["storage"],
  "onInstall": ["stats.launch"]
}
```

## Template 5: Custom dialog

```java
@Override
public void onLoad(PluginContext ctx) {
    ctx.ui().toolButton("Open custom window", () -> {
        var card = Widgets.card("Custom window");
        card.setPrefWidth(420);
        card.add(Widgets.text("Any JavaFX content."));
        card.add(Widgets.row(10,
                Widgets.primaryButton("Close", ctx.dialogs()::close)));
        ctx.dialogs().custom(card);
    });
}
```

## Package and install

```text
my-plugin/
├── plugin.json
└── my-plugin.jar
```

Compress to a zip and choose it under More → Plugins → Import plugin, or copy the directory to `.tcl/plugins/<id>/` and click Refresh. Compilation commands are in [Getting started](/en/guide).

## Debug checklist

- [ ] `.tcl/log/launcher.log` contains `[插件][<id>] 已加载 ...`
- [ ] The plugin page appears in the More sidebar and opens without errors
- [ ] More → Plugins shows Enabled
- [ ] Title bar / tool / home / floating buttons appear where expected
- [ ] Global search finds the command and execution gives feedback
- [ ] Disable and re-enable rebuilds pages and buttons
- [ ] Deletion moves files to the recycle bin with no lingering file locks
