---
title: Commands, dialogs and events
description: Register commands, show dialogs, store data and handle launcher events in TCraft Launcher plugins.
---

# Commands, dialogs and events

Commands connect to search and quick execution, dialogs provide feedback, and events follow launcher state.

## Commands

```java
ctx.commands().register("demo.say", "Show a greeting", c -> {
    String name = c.args.isBlank() ? "world" : c.args;
    ctx.dialogs().message("From the plugin", "Hello, " + name + "!");
    c.reply("Greeted " + name);
});
```

Run a command in three ways:

1. Type the name in global search (`Ctrl+K`).
2. Use the command list under More → Plugins → Details.
3. Call it from a plugin button: `ctx.commands().run("demo.say", "argument")`.

Command names are globally unique; `<plugin id>.<action>` is recommended. Registering the same name replaces the old command.

### Arguments

`c.args` is the whole text after the command name; `c.argv()` splits it on spaces:

```java
ctx.commands().register("demo.sum", "Sum numbers", c -> {
    int total = 0;
    for (String s : c.argv()) {
        try { total += Integer.parseInt(s); } catch (NumberFormatException ignored) { }
    }
    c.reply("Result: " + total);
});
```

### Trigger from the manifest

`onInstall` in `plugin.json` can list commands to run after the first import:

```json
{
  "onInstall": ["demo.welcome"]
}
```

The launcher runs them in order after the plugin loads successfully.

## Dialogs

```java
// message
ctx.dialogs().message("Title", "Content");
// error style
ctx.dialogs().error("Something went wrong", "The file does not exist.");
// confirm
ctx.dialogs().confirm("Continue", "Delete it?", () -> {
    // runs after the user confirms
});
// danger confirm, red
ctx.dialogs().confirmDanger("Delete instance", "This cannot be undone.", this::deleteInstance);
// input
String name = ctx.dialogs().input("Rename", "New name", "Default");
if (name != null) { /* the user confirmed */ }
```

### Custom dialogs

`custom(Node)` places a node inside the launcher's modal overlay. The node must set its own background, radius and size:

```java
VBox card = new VBox(12);
card.setPadding(new javafx.geometry.Insets(22));
card.setPrefWidth(420);
card.setBackground(new javafx.scene.layout.Background(
        new javafx.scene.layout.BackgroundFill(javafx.scene.paint.Color.WHITE,
                new javafx.scene.layout.CornerRadii(10), javafx.geometry.Insets.EMPTY)));
card.setEffect(new javafx.scene.effect.DropShadow(18, 0, 4,
        new javafx.scene.paint.Color(0, 0, 0, 0.22)));

card.getChildren().addAll(
        Widgets.title("Custom window"),
        Widgets.text("Any JavaFX content can go here."),
        Widgets.primaryButton("Close", ctx.dialogs()::close));

ctx.dialogs().custom(card);
```

::: tip
Custom dialogs do not close automatically; call `ctx.dialogs().close()`.
:::

## Storage

```java
int count = ctx.storage().getInt("count", 0);
ctx.storage().set("count", count + 1);
ctx.storage().save();
```

- Location: `.tcl/plugins/.data/<id>/storage.properties`
- Type: string keys and values; convert numbers and booleans with `getInt` / `getLong` / `getDouble` / `getBool`
- Auto-save: the launcher calls `save()` on disable, reload and uninstall
- Independent data: deleting a plugin keeps the data directory so reinstalling restores it

## Events

```java
ctx.events().on("game.launch", e -> {
    ctx.log("launching: " + e.string("instance") + " / " + e.string("version"));
});

ctx.events().on("page.open", e -> {
    ctx.log("current page: " + e.string("page"));
});

ctx.events().on("app.start", e -> {
    ctx.log("launcher version: " + e.string("version"));
});

ctx.events().on("plugin.install", e -> {
    ctx.log("installed: " + e.string("id"));
});
```

| Event | Data | Description |
| --- | --- | --- |
| `app.start` | `version` | Plugins loaded and the main UI is ready |
| `page.open` | `page` | Every page display; plugin pages use `plugin:<id>:<page>` |
| `game.launch` | `instance`, `version` | Launch clicked, before the flow starts |
| `plugin.install` | `id` | Plugin imported and loaded |

All listeners unsubscribe automatically on uninstall.

### Cross-plugin broadcast

```java
ctx.events().emit("demo.status", Map.of("ready", true, "count", 3));
ctx.events().on("demo.status", e -> {
    ctx.log(e.string("ready") + " / " + e.integer("count", 0));
});
```

Custom events broadcast to every enabled plugin, including the sender. Prefix names with the plugin id to avoid collisions.

## Background tasks

Lifecycle and event callbacks run on the JavaFX thread. For downloads, extraction and network requests, use the plugin scheduler:

```java
ctx.scheduler().async(() -> {
    try {
        String result = doHeavyWork();
        ctx.scheduler().ui(() -> ctx.dialogs().message("Done", result));
    } catch (Exception e) {
        ctx.log("failed: " + e);
    }
});
```

Repeating task:

```java
ctx.scheduler().repeat(java.time.Duration.ofSeconds(30), () -> {
    // poll an endpoint or check a file
});
```

The scheduler closes on disable or reload; threads the plugin created itself must still stop in `onDisable`.

::: warning
Never call `Thread.sleep`, blocking network requests or large extraction on the JavaFX thread; the UI will freeze.
:::

## Install and uninstall hooks

```java
@Override
public void onInstall(PluginContext ctx) {
    ctx.dialogs().message("Welcome", "Thanks for installing. Find this plugin under More.");
}

@Override
public void onUninstall(PluginContext ctx) {
    // Clean external files created by the plugin; the plugin data directory is kept.
}
```

`onInstall` runs only after the first import; overwrite installs do not trigger it again.
`onUninstall` runs after the user confirms deletion and before files move to the recycle bin.
