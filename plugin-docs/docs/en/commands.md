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

Command names are globally unique; `<plugin id>.<action>` is recommended; registering the same name replaces the old command.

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

`onInstall` in `plugin.json` lists commands to run after the first import:

```json
{
  "onInstall": ["demo.welcome"]
}
```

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

`custom(Node)` places a node inside the launcher's modal overlay; the node sets its own background, radius and size:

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
        Widgets.text("Any JavaFX content."),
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

- Location: `.tcl/plugins/.data/<id>/storage.properties`, string keys and values; convert numbers and booleans with `getInt` / `getLong` / `getDouble` / `getBool`
- The launcher calls `save()` on disable, reload and uninstall; deleting a plugin keeps the data directory

## Events

Launcher events use the **TCraft Plugin Standard** (**TPS**, current `tps-2027.1`); desktop and Android share the same names and envelope. See [Launcher events and the plugin standard](/en/events) for every event, payload field and trigger point.

```java
import tcraft.api.LauncherEvents;

// Crash listener: reason, exit code, report path and log tail before the crash dialog opens
ctx.events().on(LauncherEvents.GAME_CRASH, e -> {
    ctx.log("Crash: " + e.string("instance")
            + ", exit " + e.integer("exitCode", -1)
            + ", reason " + e.string("reason")
            + ", report " + e.string("crashReport"));
});

ctx.events().once(LauncherEvents.APP_START, e -> ctx.log("Ready: " + e.standard()));
ctx.events().onAny(e -> ctx.log("Event " + e.name + " from " + e.platform()));
```

`Event` exposes `name`, `standard`, `platform`, `time` and read-only `data`, plus `string(key)`, `bool(key)`, `integer(key, def)`, `longValue(key, def)`, `number(key, def)` and `list(key)`. Subscription methods: `on`, `once`, `onAny`, `off`, `offAny`, `names`. Callbacks run on the UI thread, listeners are removed on disable or unload, and payloads never contain passwords or tokens.

### Cross-plugin broadcast

```java
ctx.events().emit("demo.status", Map.of("ready", true, "count", 3));
ctx.events().on("demo.status", e -> {
    ctx.log(e.string("ready") + " / " + e.integer("count", 0));
});
```

Custom events use the same envelope and broadcast to every enabled plugin (including the sender); prefix names with the plugin id. Portable plugins declare listened events and actions in the `events` array of `plugin.json`; see [Portable plugin events](/en/events#portable-plugin-events).

## Background tasks

Lifecycle and event callbacks run on the JavaFX thread; downloads, extraction and network requests use the plugin scheduler:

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

`onInstall` runs only after the first import; overwrite installs do not trigger it again. `onUninstall` runs after the user confirms deletion and before files move to the recycle bin.
