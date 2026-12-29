---
title: 指令、對話框與事件
description: 在 TCraft Launcher 外掛註冊指令、顯示對話框、儲存資料與處理啟動器事件。
---

# 指令、對話框與事件

指令接入搜尋與快捷執行，對話框用於反饋，事件跟隨啟動器狀態。

## 指令

```java
ctx.commands().register("demo.say", "彈出一個問候視窗", c -> {
    String name = c.args.isBlank() ? "世界" : c.args;
    ctx.dialogs().message("來自外掛", "你好，" + name + "！");
    c.reply("已問候 " + name);
});
```

執行指令有三種方式：

1. 全域性搜尋（`Ctrl+K`）裡輸入指令名。
2. 「更多 → 外掛 → 詳情」裡的指令列表。
3. 外掛自己的按鈕：`ctx.commands().run("demo.say", "引數")`。

指令名全域唯一，建議使用 `<外掛id>.<動作>`；重複註冊會覆蓋同名舊指令。

### 引數

`c.args` 是指令名後的整串文字，`c.argv()` 是按下空格切分後的列表：

```java
ctx.commands().register("demo.sum", "求和", c -> {
    int total = 0;
    for (String s : c.argv()) {
        try { total += Integer.parseInt(s); } catch (NumberFormatException ignored) { }
    }
    c.reply("結果：" + total);
});
```

### 從清單觸發

`plugin.json` 的 `onInstall` 可以列出首次匯入後自動執行的指令：

```json
{
  "onInstall": ["demo.welcome"]
}
```

## 對話框

```java
// Message
ctx.dialogs().message("標題", "內容");
// Error style
ctx.dialogs().error("出錯了", "檔案不存在。");
// Confirm
ctx.dialogs().confirm("繼續", "確定要刪除嗎？", () -> {
    // Runs after the user confirms
});
// Danger confirm, red
ctx.dialogs().confirmDanger("刪除實例", "此操作不可撤銷。", this::deleteInstance);
// Input
String name = ctx.dialogs().input("重新命名", "新的名稱", "預設值");
if (name != null) { /* 使用者點了確定 */ }
```

### 自訂對話框

`custom(Node)` 會把節點放進啟動器的模態遮罩。節點需要自己設定背景、圓角和尺寸：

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
        Widgets.title("自訂視窗"),
        Widgets.text("可放任意 JavaFX 內容。"),
        Widgets.primaryButton("關閉", ctx.dialogs()::close));

ctx.dialogs().custom(card);
```

::: tip
自訂對話框不會自動關閉，用 `ctx.dialogs().close()` 關閉即可。
:::

## 儲存

```java
int count = ctx.storage().getInt("count", 0);
ctx.storage().set("count", count + 1);
ctx.storage().save();
```

- 位置：`.tcl/plugins/.data/<id>/storage.properties`，字串鍵值；數字和布林用 `getInt` / `getLong` / `getDouble` / `getBool` 轉換
- 停用、重新載入、解除安裝時啟動器自動呼叫 `save()`；刪除外掛不會刪除資料目錄

## 事件

```java
ctx.events().on("game.launch", e -> {
    ctx.log("準備啟動：" + e.string("instance") + " / " + e.string("version"));
});

ctx.events().on("page.open", e -> {
    ctx.log("目前頁面：" + e.string("page"));
});

ctx.events().on("app.start", e -> {
    ctx.log("啟動器版本：" + e.string("version"));
});

ctx.events().on("plugin.install", e -> {
    ctx.log("安裝完成：" + e.string("id"));
});
```

| 事件 | data | 說明 |
| --- | --- | --- |
| `app.start` | `version` | 外掛載入完成、主介面就緒 |
| `page.open` | `page` | 每次頁面顯示；外掛頁面為 `plugin:<id>:<page>` |
| `game.launch` | `instance`、`version` | 點選啟動、真正開始流程前 |
| `plugin.install` | `id` | 外掛匯入並載入完成 |

所有監聽在外掛解除安裝時自動取消。

### 外掛間廣播

```java
ctx.events().emit("demo.status", Map.of("ready", true, "count", 3));
ctx.events().on("demo.status", e -> {
    ctx.log(e.string("ready") + " / " + e.integer("count", 0));
});
```

自訂事件廣播給所有啟用外掛（包括髮送者自己）；事件名建議加外掛 id 字首。

## 背景任務

生命週期與事件回呼都在 JavaFX 執行緒。下載、解壓、網路請求請用外掛自己的排程器：

```java
ctx.scheduler().async(() -> {
    try {
        String result = doHeavyWork();
        ctx.scheduler().ui(() -> ctx.dialogs().message("完成", result));
    } catch (Exception e) {
        ctx.log("失敗：" + e);
    }
});
```

週期任務：

```java
ctx.scheduler().repeat(java.time.Duration.ofSeconds(30), () -> {
    // Poll an endpoint, check a file
});
```

外掛停用或重新載入時排程器自動關閉；外掛自己建立的執行緒仍需在 `onDisable` 中停止。

::: warning
不要在 JavaFX 執行緒裡 `Thread.sleep`、同步網路請求或解壓大檔案，否則介面會卡住。
:::

## 安裝與解除安裝鉤子

```java
@Override
public void onInstall(PluginContext ctx) {
    ctx.dialogs().message("歡迎", "感謝安裝！在「更多」裡可以找到本外掛。");
}

@Override
public void onUninstall(PluginContext ctx) {
    // Clean files the plugin created outside; its data dir stays
}
```

`onInstall` 只在首次匯入後呼叫；覆蓋安裝不會重複觸發。
`onUninstall` 在使用者確認刪除、檔案被移入回收站前呼叫。
