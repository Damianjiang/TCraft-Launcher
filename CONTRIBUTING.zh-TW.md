**繁體中文** · [简体中文](CONTRIBUTING.md) · [English](CONTRIBUTING.en.md)

# TCraft Launcher 貢獻指南

維護者：TCraftLauncher 开发组 · 倉庫：`Damianjiang/TCraft-Launcher`

## 分支模型

| 分支 | 用途 |
| --- | --- |
| `main` | 桌面版（Windows / macOS / Linux），保持可發布狀態 |
| `android` | 安卓版，安卓功能與修復都合入這裡 |
| `<主題>` | 功能分支，從 `main` 或 `android` 切出，完成後向對應分支發起 PR |

- 安卓程式碼不合入 `main`，桌面程式碼也不合入 `android`；通用改動兩邊按需單獨同步。
- 安卓測試版從 `android` 打包，標籤為 `vX.Y.Z-android`，在 Release 中標記預發布。

## 提交流程

- 缺陷與建議走 Issue，寫清版本號、平台、復現步驟和相關日誌。
- 程式碼改動走 Pull Request：fork 倉庫，在功能分支上修改，再向目標分支發起 PR。
- 一個 PR 只做一件事；描述寫清改了什麼、為什麼改、怎麼驗證的。
- 不直接向 `main` 或 `android` 推送，不對已有提交做 force push。

## 編譯需求

- 桌面版：JDK 17 及以上，`--release 17`，要求 0 error、0 warning；`lib/` 提供 JavaFX 編譯 jar。
- 安卓版：JDK 17 及以上、Android SDK 35，在 `Android/` 執行 `./gradlew :app:assembleDebug`（Windows 用 `gradlew.bat`），產物在 `app/build/outputs/apk/debug/app-debug.apk`。
- 只打包 `arm64-v8a`；編譯輸出、下載快取、截圖和日誌放在倉庫外。

## 程式碼與註解

- 跟隨文件現有結構和命名，只改與本次改動相關的行，不整文件重排。
- 註解寫實際行為、約束、副作用和原因；新增或改動的註解用英文 `//` 單行，兩句寫兩行 `//`。
- 不新增 `/* */`、`/** */`、`///` 多行塊或文件塊；不復述方法名，不寫變更史。
- 待辦項必須帶 issue 編號或明確負責人；新增第三方依賴先確認授權條款並評估包體積。

## 文案與隱私

- 使用者可見文案保持簡中、English、繁中三列完整；中文用中文標點，不用英文句點分隔中文短語（URL、版本號、檔名除外）。
- 術語統一：實例、整合包、資源包、光影、啟動器；不寫「本次更新」「感謝支持」「敬請期待」套話。
- 不提交 token、私鑰、`.env`、憑證、帳號密碼、Cookie；截圖中的絕對路徑、使用者名稱、聊天視窗、測試帳號一律遮擋，使用者目錄路徑寫成 `<使用者名稱>` 占位形式。
- 不在 `gradle.properties`、原始碼或文件裡寫本機 SDK、JDK 絕對路徑；貼日誌前刪除帳號、UUID、伺服器位址等敏感部分。

## 授權邊界

- 桌面版、文件站與官網按 [MIT License](LICENSE) 發布。
- GPL 元件只留在 `Android/`；向 `android` 提交即同意安卓端貢獻以 GPLv3 發布，向 `main` 提交即同意以 MIT 發布。
- 第三方元件與來源見 [Android/NOTICE.md](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/NOTICE.md)；不把 GPL 程式碼挪到桌面版或文件站。
