---
title: 介面與版面設定
description: 在 TCraft Launcher 加入頁面、標題列按鈕、首頁卡片、工具按鈕、懸浮按鈕或自訂 JavaFX 版面。
---

# 介面與佈局擴充套件

外掛可以把介面元素放到啟動器的五個位置，也可以完全自己畫一整頁。
如果想要更自由的效果，還能直接拿到 `Stage` / `Scene` 修改任意節點。

## 五個放置位置

| 位置 | API | 出現位置 | 適合放什麼 |
| --- | --- | --- | --- |
| 完整頁面 | `ui.page(...)` | 「更多」左欄 + 右側內容區 | 設定面板、資料看板、工具頁、教程 |
| 標題欄 | `ui.titleButton(...)` | 視窗右上角，搜尋和最小化之間 | 快捷入口、狀態燈、帳號相關 |
| 首頁 | `ui.launchButton(...)` | 首頁「外掛擴充套件」卡片 | 一鍵操作、活動入口、公告 |
| 工具按鈕 | `ui.toolButton(...)` | 「更多 → 實用工具」 | 小工具、批處理、診斷 |
| 懸浮按鈕 | `ui.floatButton(...)` | 視窗右下角 | 常駐助手、快捷選單 |

### 完整頁面

```java
ctx.ui().page("dashboard", "資料看板", "chart-column", view -> {
    view.header("資料看板", "統計本啟動器的使用情況。");

    var card = Widgets.card("今天");
    card.add(Widgets.title("3 次啟動"));
    card.add(Widgets.text("最近一次是 2 分鐘前。"));
    view.add(card);

    return null;
});
```

- 頁面會自動出現在「更多」左欄，標題就是 `title`。
- `icon` 可以是內建圖示名；目錄外掛也可以寫 `icon.png` 這樣的相對圖片路徑。
- 每次開啟頁面都會重新呼叫 builder，不要在 builder 外快取帶父節點的 Node。

### 標題欄按鈕

```java
ctx.ui().titleButton("star", "開啟收藏", () -> {
    ctx.ui().openPage("other");
});
```

圖示名來自啟動器內建圖示集，常用：`star`、`puzzle`、`package`、`download`、`folder-open`、
`power`、`info`、`refresh-cw`、`trash-2`、`triangle-alert`、`settings`、`music`、`play`。

### 首頁按鈕

```java
ctx.ui().launchButton("一鍵簽到", () -> {
    ctx.dialogs().message("簽到", "今天已經簽到過了。");
});
```

首頁的按鈕會收進一張標題為「外掛擴充套件」的卡片。沒有外掛按鈕時這張卡片不會顯示。

### 工具按鈕

```java
ctx.ui().toolButton("清理外掛快取", () -> {
    ctx.dialogs().confirm("清理", "確定清理本外掛快取嗎？", () -> {
        // 清理邏輯
    });
});
```

它會和「清理垃圾」「今日人品」並排出現在「更多 → 實用工具」。

### 懸浮按鈕

```java
ctx.ui().floatButton("headset", "聯絡客服", () -> {
    ctx.ui().openPage("link");
});
```

懸浮按鈕固定在右下角，和任務管理、背景音樂等按鈕同一列。

## 自訂完整頁面

`PageView.root()` 是一個 `VBox`，可以放任何 JavaFX 節點。下面是一個表單加表格的完整例子：

```java
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import tcraft.api.*;

ctx.ui().page("servers", "伺服器列表", "globe", view -> {
    view.header("伺服器列表", "管理你常用的聯機地址。");

    TextField name = Widgets.field("名稱");
    TextField address = Widgets.field("地址，例如 example.com:25565");
    TableView<String[]> table = new TableView<>();
    table.setPrefHeight(260);

    TableColumn<String[], String> c1 = new TableColumn<>("名稱");
    c1.setCellValueFactory(row -> new javafx.beans.property.SimpleStringProperty(row.getValue()[0]));
    TableColumn<String[], String> c2 = new TableColumn<>("地址");
    c2.setCellValueFactory(row -> new javafx.beans.property.SimpleStringProperty(row.getValue()[1]));
    table.getColumns().addAll(c1, c2);

    GridPane form = new GridPane();
    form.setHgap(10);
    form.setVgap(10);
    form.add(new Label("名稱"), 0, 0);
    form.add(name, 1, 0);
    form.add(new Label("地址"), 0, 1);
    form.add(address, 1, 1);
    GridPane.setHgrow(address, Priority.ALWAYS);

    var add = Widgets.primaryButton("新增", () -> {
        if (address.getText().isBlank()) return;
        table.getItems().add(new String[]{name.getText(), address.getText()});
        name.clear();
        address.clear();
    });
    HBox actions = Widgets.row(10, add, Widgets.button("清空", table.getItems()::clear));

    var card = Widgets.card("新增伺服器");
    card.add(form);
    card.add(actions);
    view.add(card);
    view.add(table);
    return null;
});
```

::: tip 寬度
頁面根節點已經填滿可用寬度。卡片、表格預設會拉伸；如果不想拉伸，給節點設定
`setMaxWidth(Region.USE_PREF_SIZE)`。
:::

## 用 Widgets 保持啟動器風格

推薦優先使用 `Widgets`，它會跟隨啟動器主題、圓角和字號：

```java
var card = Widgets.card("示例卡片");
card.add(Widgets.title("標題"));
card.add(Widgets.text("正文說明"));
card.add(Widgets.row(10,
        Widgets.primaryButton("主要操作", () -> {}),
        Widgets.button("次要操作", () -> {})));
view.add(card);
```

| 需求 | 用法 |
| --- | --- |
| 大標題 | `Widgets.title("...")` |
| 正文 | `Widgets.text("...")` |
| 普通 / 主題 / 危險按鈕 | `Widgets.button` / `primaryButton` / `dangerButton` |
| 卡片 | `Widgets.card("標題")`，再 `.add(...)` |
| 水平 / 垂直排列 | `Widgets.row(10, a, b)` / `Widgets.column(10, a, b)` |
| 輸入框 | `Widgets.field("提示")` |
| 核取方塊 | `Widgets.check("文字", true).isSelected()` |
| 下拉框 | `Widgets.combo(new String[]{"A","B"}, 0)` |
| 圖片 | `Widgets.image("path.png", 64, 64)` |

## 使用任意 JavaFX 控制項

啟動器已經載入 JavaFX 17 的 `javafx.controls`、`javafx.graphics`、`javafx.media`。
下面這些都能直接用：

- 佈局：`VBox`、`HBox`、`GridPane`、`BorderPane`、`FlowPane`、`TilePane`、`StackPane`、`ScrollPane`
- 控制項：`Label`、`Button`、`TextField`、`TextArea`、`CheckBox`、`ComboBox`、`Slider`、`ProgressBar`、
  `TableView`、`ListView`、`TreeView`、`TabPane`、`Accordion`、`DatePicker`、`ColorPicker`
- 圖形：`Canvas`、`ImageView`、`WebView`（需要 `javafx.web`，預設未載入）
- 動畫：`Timeline`、`Transition`、`FadeTransition`、`TranslateTransition`

::: warning javafx.web / javafx.fxml
預設只載入 `javafx.controls`、`javafx.media`。需要 WebView 或 FXML 時，請向 TCraftLauncher 開發組申請加入模組，
或者使用 `javafx.scene.web` 之外的替代方案。
:::

## 直接修改啟動器佈局（高階）

拿到 Scene 根節點後，可以把任何節點加到啟動器上：

```java
StackPane root = (StackPane) ctx.stage().getScene().getRoot();

Label badge = new Label("外掛執行中");
badge.setStyle("-fx-background-color: rgba(47,111,235,.92); -fx-text-fill: white;"
        + "-fx-padding: 4 10; -fx-background-radius: 6;");
badge.setId("demo-badge");

StackPane.setAlignment(badge, javafx.geometry.Pos.TOP_RIGHT);
StackPane.setMargin(badge, new javafx.geometry.Insets(70, 18, 0, 0));
root.getChildren().add(badge);
```

在 `onDisable()` 裡移除自己加的節點：

```java
StackPane root = (StackPane) ctx.stage().getScene().getRoot();
root.getChildren().removeIf(n -> "demo-badge".equals(n.getId()));
```

::: danger
直接改根節點可能覆蓋或遮擋啟動器內建介面。請給節點設定唯一 `id` 或 style class，
只增刪自己的節點，不要清空或替換啟動器節點。
:::

## 佈局建議

- 頁面從 `view.header(...)` 開始，保持標題層級一致。
- 主要內容放進 `Widgets.card(...)`，視覺上和內建頁面一致。
- 一屏內容過多時，頁面外層已經是 `ScrollPane`，直接繼續新增節點即可。
- 使用 `Widgets.row` / `column` 控制間距，不要寫死畫素寬度。
- 需要主題色時優先用 `Widgets.primaryButton`；自訂顏色請考慮深色模式。
- 不要在 JavaFX 執行緒裡做長任務；用背景執行緒 + `Platform.runLater`。
