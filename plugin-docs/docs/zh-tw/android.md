---
title: Android 版
description: TCraft Launcher Android 版：Kotlin 與 Jetpack Compose、Android 8.0+、arm64、可攜外掛。
---

# 安卓版

TCraft Launcher 安卓版使用 Kotlin 與 Jetpack Compose 編寫，面向 Android 8.0 及以上、arm64 裝置。原始碼位於倉庫的 `android` 分支。

## 目前狀態

目前版本為 **1.0.26 測試版**。啟動、版本安裝、實例管理、資源下載、帳戶與設定等主流程已經可用，部分介面細節和功能仍在補齊。

| 模組 | 狀態 |
| --- | --- |
| 版本安裝 | 原版、Forge、NeoForge、Fabric、Quilt |
| 啟動鏈 | 內建 JRE 8 / 17 / 21，自動辨識執行時佈局 |
| 實例 | 多實例、版本隔離、記憶體與 JVM 引數、渲染器選擇 |
| 下載 | 原版遊戲、Mod、整合包、資源包、光影、世界 |
| 帳戶 | 微軟登入、離線帳戶、外接登入 |
| 其他 | 桌布與主題、下載任務、日誌檢視、崩潰分析 |
| 外掛 | 支援 `api=2` 可攜外掛；`api=1` 程式碼外掛僅桌面版 |

測試版可能存在問題，反饋時請附版本號、裝置型號、Android 版本和日誌。

## 外掛

- `api = 2` 可攜外掛：電腦版與安卓版均可匯入、啟用、停用、刪除，頁面與指令由原生渲染，只使用宣告過的權限。
- `api = 1` 程式碼外掛：僅桌面版，安卓端辨識為「僅桌面」，不可啟用。

可攜外掛的欄位、限額與動作見 [可攜外掛（API v2）](/zh-tw/portable)。介面與限制以客戶端實際版本為準。

## 分支

| 分支 | 用途 |
| --- | --- |
| `main` | 桌面版（Windows / macOS / Linux） |
| `android` | 安卓版 |
| `android/<主題>` | 安卓功能分支，向 `android` 發起 PR |

安卓程式碼不合併到 `main`，桌面程式碼也不合併到 `android`。

## 構建

需要 JDK 17 及以上與 Android SDK 35，在倉庫 `Android/` 目錄執行：

```bash
./gradlew :app:assembleDebug
```

Windows 使用 `gradlew.bat`。產物位於 `app/build/outputs/apk/debug/app-debug.apk`。

- 只打包 `arm64-v8a`，x86 模擬器無法安裝
- `app/src/main/assets` 內含 JRE 與渲染執行庫，體積較大，屬於執行必需資源
- 測試版使用除錯簽名，正式簽名在釋出正式版時單獨設定
- 本機 SDK 路徑寫在 `local.properties`，該檔案不入庫

## 請求標識與分端說明

外掛 `http` 動作發出的請求，依端別使用不同的 User-Agent：

- 電腦版：`TCraft-Launcher/<version>`
- Android 版：`TCraft-Launcher-Android/<version>`

其中 `<version>` 為目前用戶端版本號。

## 版本與釋出

- 安卓版使用獨立版本號，測試版標籤為 `vX.Y.Z-android`，在 Release 中標記為預釋出
- Release 資產為 APK 與對應 `.sha256`
- 首個測試版為 `v1.0.0-android`，桌面版的 `v1.0.0` 標籤不受影響

## 許可證

安卓客戶端整體按 GNU GPLv3 釋出，完整文字見 `Android/LICENSE`，第三方元件與來源見 `Android/NOTICE.md`。

倉庫根目錄的桌面版、文件站與官網仍按 MIT 許可證釋出。

## 參與開發

- 提交資訊使用 `模組：中文短句`，例如 `安卓：補齊實例名稱輸入`
- 不提交構建產物、日誌、截圖、`local.properties`、簽名檔案和 APK
- 新增或修改的註釋使用精簡英文 `//` 單行
- 完整規則見 [貢獻指南](https://github.com/Damianjiang/TCraft-Launcher/blob/android/CONTRIBUTING.md)，下載見 [Releases](https://github.com/Damianjiang/TCraft-Launcher/releases)
