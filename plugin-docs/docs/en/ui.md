---
title: UI and layout
description: Add pages, title-bar buttons, home cards, tool buttons, floating buttons or custom JavaFX layouts to TCraft Launcher.
---

# UI and layout

Plugins can place UI in five launcher locations, or draw a whole page. For more freedom, access the `Stage` / `Scene` and modify any node.

## Five locations

| Location | API | Where | Good for |
| --- | --- | --- | --- |
| Full page | `ui.page(...)` | More left column + content area | Settings, dashboards, tools, guides |
| Title bar | `ui.titleButton(...)` | Top-right, between search and minimise | Shortcuts, status, account actions |
| Home | `ui.launchButton(...)` | Home plugin-extension card | One-click actions, events, notices |
| Tool button | `ui.toolButton(...)` | More → Utilities | Small tools, batch jobs, diagnostics |
| Floating button | `ui.floatButton(...)` | Bottom-right of the window | Persistent assistant, quick menu |

### Full page

```java
ctx.ui().page("dashboard", "Dashboard", "chart-column", view -> {
    view.header("Dashboard", "Usage statistics for this launcher.");

    var card = Widgets.card("Today");
    card.add(Widgets.title("3 launches"));
    card.add(Widgets.text("The latest was 2 minutes ago."));
    view.add(card);

    return null;
});
```

- The page appears in the More left column with `title` as its label.
- `icon` can be a built-in name, or a relative image path such as `icon.png` in a directory plugin.
- The builder runs on every open; do not cache nodes that have a parent outside the builder.

### Title-bar button

```java
ctx.ui().titleButton("star", "Open favourites", () -> {
    ctx.ui().openPage("other");
});
```

Built-in icon names include `star`, `puzzle`, `package`, `download`, `folder-open`, `power`, `info`,
`refresh-cw`, `trash-2`, `triangle-alert`, `settings`, `music` and `play`.

### Home button

```java
ctx.ui().launchButton("Daily check-in", () -> {
    ctx.dialogs().message("Check-in", "You already checked in today.");
});
```

Home buttons collect into a card titled Plugin extensions. The card is hidden when no plugin adds a button.

### Tool button

```java
ctx.ui().toolButton("Clear plugin cache", () -> {
    ctx.dialogs().confirm("Clear", "Clear this plugin's cache?", () -> {
        // clear logic
    });
});
```

It appears next to Clean junk and Daily fortune under More → Utilities.

### Floating button

```java
ctx.ui().floatButton("headset", "Contact support", () -> {
    ctx.ui().openPage("link");
});
```

Floating buttons sit at the bottom-right, in the same column as Task manager and Background music.

## Custom full pages

`PageView.root()` is a `VBox` and accepts any JavaFX node. A form plus table example:

```java
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import tcraft.api.*;

ctx.ui().page("servers", "Server list", "globe", view -> {
    view.header("Server list", "Manage your frequently used multiplayer addresses.");

    TextField name = Widgets.field("Name");
    TextField address = Widgets.field("Address, for example example.com:25565");
    TableView<String[]> table = new TableView<>();
    table.setPrefHeight(260);

    TableColumn<String[], String> c1 = new TableColumn<>("Name");
    c1.setCellValueFactory(row -> new javafx.beans.property.SimpleStringProperty(row.getValue()[0]));
    TableColumn<String[], String> c2 = new TableColumn<>("Address");
    c2.setCellValueFactory(row -> new javafx.beans.property.SimpleStringProperty(row.getValue()[1]));
    table.getColumns().addAll(c1, c2);

    GridPane form = new GridPane();
    form.setHgap(10);
    form.setVgap(10);
    form.add(new Label("Name"), 0, 0);
    form.add(name, 1, 0);
    form.add(new Label("Address"), 0, 1);
    form.add(address, 1, 1);
    GridPane.setHgrow(address, Priority.ALWAYS);

    var add = Widgets.primaryButton("Add", () -> {
        if (address.getText().isBlank()) return;
        table.getItems().add(new String[]{name.getText(), address.getText()});
        name.clear();
        address.clear();
    });
    HBox actions = Widgets.row(10, add, Widgets.button("Clear", table.getItems()::clear));

    var card = Widgets.card("New server");
    card.add(form);
    card.add(actions);
    view.add(card);
    view.add(table);
    return null;
});
```

::: tip Width
The page root already fills the available width. Cards and tables stretch by default; to prevent it, set
`setMaxWidth(Region.USE_PREF_SIZE)`.
:::

## Keep the launcher style with Widgets

Prefer `Widgets`; it follows the launcher theme, corner radius and font sizes:

```java
var card = Widgets.card("Example card");
card.add(Widgets.title("Title"));
card.add(Widgets.text("Body text"));
card.add(Widgets.row(10,
        Widgets.primaryButton("Primary action", () -> {}),
        Widgets.button("Secondary action", () -> {})));
view.add(card);
```

| Need | Usage |
| --- | --- |
| Heading | `Widgets.title("...")` |
| Body | `Widgets.text("...")` |
| Normal / primary / danger button | `Widgets.button` / `primaryButton` / `dangerButton` |
| Card | `Widgets.card("Title")`, then `.add(...)` |
| Horizontal / vertical row | `Widgets.row(10, a, b)` / `Widgets.column(10, a, b)` |
| Text field | `Widgets.field("Hint")` |
| Checkbox | `Widgets.check("Text", true).isSelected()` |
| Combo box | `Widgets.combo(new String[]{"A","B"}, 0)` |
| Image | `Widgets.image("path.png", 64, 64)` |

## Any JavaFX control

The launcher loads JavaFX 17 `javafx.controls`, `javafx.graphics` and `javafx.media`. These work directly:

- Layouts: `VBox`, `HBox`, `GridPane`, `BorderPane`, `FlowPane`, `TilePane`, `StackPane`, `ScrollPane`
- Controls: `Label`, `Button`, `TextField`, `TextArea`, `CheckBox`, `ComboBox`, `Slider`, `ProgressBar`,
  `TableView`, `ListView`, `TreeView`, `TabPane`, `Accordion`, `DatePicker`, `ColorPicker`
- Graphics: `Canvas`, `ImageView`, `WebView` (requires `javafx.web`, not loaded by default)
- Animation: `Timeline`, `Transition`, `FadeTransition`, `TranslateTransition`

::: warning javafx.web / javafx.fxml
Only `javafx.controls` and `javafx.media` load by default. To use WebView or FXML, ask the TCraftLauncher Development Group to add the module,
or use an alternative outside `javafx.scene.web`.
:::

## Modify the launcher layout directly (advanced)

With the Scene root you can add any node to the launcher:

```java
StackPane root = (StackPane) ctx.stage().getScene().getRoot();

Label badge = new Label("Plugin running");
badge.setStyle("-fx-background-color: rgba(47,111,235,.92); -fx-text-fill: white;"
        + "-fx-padding: 4 10; -fx-background-radius: 6;");
badge.setId("demo-badge");

StackPane.setAlignment(badge, javafx.geometry.Pos.TOP_RIGHT);
StackPane.setMargin(badge, new javafx.geometry.Insets(70, 18, 0, 0));
root.getChildren().add(badge);
```

Remove your nodes in `onDisable()`:

```java
StackPane root = (StackPane) ctx.stage().getScene().getRoot();
root.getChildren().removeIf(n -> "demo-badge".equals(n.getId()));
```

::: danger
Changing the root may cover or overlap launcher UI. Give nodes unique `id` or style classes, add and remove only your own nodes,
and never clear or replace launcher nodes.
:::

## Layout tips

- Start a page with `view.header(...)` and keep heading levels consistent.
- Put main content in `Widgets.card(...)` to match built-in pages.
- The page is already inside a `ScrollPane`; keep adding nodes when content grows.
- Use `Widgets.row` / `column` for spacing instead of hard-coded pixel widths.
- Prefer `Widgets.primaryButton` for theme colours; consider dark mode when choosing custom colours.
- Do not run long tasks on the JavaFX thread; use a background thread + `Platform.runLater`.
