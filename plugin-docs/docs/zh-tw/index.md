---
layout: home

hero:
  name: "TCraft Launcher "
  text: 開發文件站
  tagline: 啟動器說明、外掛開發、API 參考與政策條款，都在這一個站裡。
  image:
    src: /logo.png
    alt: TCraft Launcher
  actions:
    - theme: brand
      text: 新手入門
      link: /zh-tw/guide
    - theme: alt
      text: API 參考
      link: /zh-tw/api

features:
  - icon: 🚀
    title: 第一次寫外掛
    details: 從「新手入門」開始，兩條路線任選一條，照著做就能跑起來。
  - icon: 🧩
    title: 不會 Java 也能寫
    details: 可攜外掛只寫 JSON，電腦版與 Android 版都能用。
  - icon: ☕
    title: 會 Java 更自由
    details: 程式外掛直接寫 JavaFX，頁面、按鈕、指令、網路與桌面控制都能用。
  - icon: 📚
    title: 查手冊
    details: 清單欄位、API、事件、權限與完整範例，用到哪頁翻哪頁。
---

## 先選一條路

- **只想裝外掛用**：在啟動器「更多 → 外掛」按「匯入外掛」，選 `.zip` 或 `.jar` 即可；想自己做一個，看 [新手入門](/zh-tw/guide)。
- **不會 Java**：走「可攜外掛」路線，只寫 JSON，電腦版與 Android 版通用，見 [可攜外掛](/zh-tw/portable)。
- **會 Java**：走「程式外掛」路線，用 JavaFX 畫頁面、加按鈕，見 [新手入門](/zh-tw/guide)。

## 文件地圖

| 想做什麼 | 看哪頁 |
| --- | --- |
| 三分鐘了解外掛是什麼 | [外掛系統概覽](/zh-tw/overview) |
| 做出第一個外掛 | [新手入門](/zh-tw/guide) |
| 寫可攜外掛（不用 Java） | [可攜外掛](/zh-tw/portable) |
| 查清單欄位 | [plugin.json 清單](/zh-tw/manifest) |
| 查介面、事件、權限 | [API 參考](/zh-tw/api) · [啟動器事件](/zh-tw/events) · [能力手冊](/zh-tw/capabilities) |
| 抄一個完整範例 | [完整範例與範本](/zh-tw/examples) |
| 遇到問題 | [常見問題](/zh-tw/faq) |
| 授權與政策條款 | [授權與條款](/zh-tw/license) · [使用者條款](/zh-tw/legal/terms) · [隱私權政策](/zh-tw/legal/privacy) |

## 官方入口

- [TCraft 官網](https://damianjiang.github.io/TCraft-Launcher/)
- [TCWiki](https://tcwiki.pages.dev)
- [啟動器 Releases](https://github.com/Damianjiang/TCraft-Launcher/releases/latest)
- [進階參考](/zh-tw/references)

::: warning 安全邊界
受限功能（儲存、網路、檔案、執行指令等）第一次使用時會彈出 TCL 權限確認，按「拒絕」就不會執行；但程式碼外掛與啟動器在同一個程序裡，能繞過權限彈窗直接呼叫 Java，所以只安裝可信來源的外掛。
:::
