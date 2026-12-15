**繁體中文** · [简体中文](CONTRIBUTING.md) · [English](CONTRIBUTING.en.md)

# TCraft Launcher 貢獻指南

## 1. 參與方式

- 缺陷與建議走 Issue，寫清版本號、平台、重現步驟和相關日誌。
- 程式碼改動走 Pull Request：fork 倉庫，在自己的分支上修改，再向目標分支發起 PR。
- 桌面版改動提交到 `main`，安卓版改動提交到 `android`。
- 一個 PR 只做一件事，修缺陷、加功能、改文件不要混在一起。
- PR 描述寫清三部分：改了什麼、為什麼改、怎麼驗證的；附截圖前先處理隱私資訊。
- 不要直接向 `main` 或 `android` 推送，不要對已有提交做 force push。

## 2. 分支模型

| 分支 | 用途 |
| --- | --- |
| `main` | 桌面版（Windows / macOS / Linux），保持可發布狀態 |
| `android` | 安卓版，功能與修復都合入這裡 |
| `android/<主題>` | 安卓功能分支，從 `android` 切出，完成後向 `android` 發起 PR |
| `<主題>` | 桌面功能分支，從 `main` 切出，完成後向 `main` 發起 PR |

- 安卓程式碼不要合入 `main`，桌面程式碼也不要合入 `android`，通用改動按需單獨同步。
- 功能分支合併後可以刪除，長期分支只保留 `main` 與 `android`。
- 安卓測試版從 `android` 分支打包，標籤使用 `vX.Y.Z-android`，在 Release 中標記為預發布。

## 3. 目錄與提交範圍

桌面版：

```
src/tcraft/     啟動器原始碼（JavaFX）
res/            圖示、語言表、樣式、桌布
lib/            JavaFX 編譯依賴
tools/          Windows 單檔外殼、WebP 解碼庫
plugin-docs/    外掛文件站原始碼（VitePress）
website/        官網原始碼
```

安卓版（位於 `android` 分支）：

```
Android/app/src/main/java/      Kotlin 原始碼
Android/app/src/main/res/       圖示、版面與字串
Android/app/src/main/assets/    JRE、LWJGL 與遊戲執行庫（執行必需，需要提交）
Android/app/src/main/jniLibs/   native 預編譯庫
Android/gradle/                 Gradle Wrapper
```

以上目錄都在提交範圍內。文件站和官網是原始碼，不是建構產物。

以下內容不提交：

- 建構產物與快取：`out/`、`build/`、`dist/`、`*.class`、`*.o`、`*.obj`、`*.pyc`、`__pycache__/`、`.cache/`
- 安卓建構目錄：`Android/app/build/`、`Android/.gradle/`、`Android/.kotlin/`
- 安卓本機設定與簽名：`local.properties`、`*.jks`、`*.keystore`
- 安卓安裝包：`*.apk`、`*.aab`
- 執行資料：`.tcl/`、`config.properties`、`launcher.lock`、`hs_err_pid*`、`*.log`
- 編輯器與系統檔案：`.idea/`、`.vscode/`、`*.iml`、`.DS_Store`、`Thumbs.db`
- 依賴目錄：`plugin-docs/node_modules/`
- 文件站產物：`website/wiki/`，由 GitHub Actions 重新建構
- 本地指令碼、測試截圖、除錯包、臨時目錄、發布包

編譯輸出、下載快取、截圖和日誌一律放在倉庫外；產品程式碼不要往倉庫目錄寫執行期檔案，快取寫使用者目錄或系統臨時目錄。

## 4. 編譯

桌面版需要 JDK 17 及以上，`lib/` 已提供 JavaFX 編譯 jar：

```bash
javac --release 17 --module-path lib --add-modules javafx.controls,javafx.media \
      -cp 'lib/*:tools/webp-0.2.0.jar' \
      -encoding UTF-8 -d out src/tcraft/*.java src/tcraft/api/*.java
```

- Windows 下 `-cp` 的分隔符改成 `;`。
- `--release 17` 必須保留，不要用 JDK 8 或 11 的語法習慣繞過。
- 要求 0 error、0 warning；warning 需要修掉，不要用 `-nowarn` 壓掉。
- 編譯產物 `out/` 不要提交。

打包成 jar 時把 class 與 `res/` 一起打進去，入口為 `Main-Class: tcraft.Boot`；改動平台相關程式碼時，同時考慮 Windows、Linux、macOS 的路徑分隔符、檔案權限和預設目錄。

安卓版需要 Gradle 8.9、JDK 17 及以上與 Android SDK 35，在 `Android/` 目錄執行：

```bash
./gradlew :app:assembleDebug
```

Windows 使用 `gradlew.bat`。產部位於 `app/build/outputs/apk/debug/app-debug.apk`。只打包 `arm64-v8a`，x86 模擬器無法安裝。提交前至少完成一次 `:app:compileDebugKotlin` 或 `assembleDebug`，不要把「程式碼看起來沒問題」當成編譯通過。

## 5. 程式碼與註解

- 跟隨檔案現有的結構和命名，不要為了統一風格重排整個檔案，只改與本次改動相關的行。
- 註解只寫實際行為、約束、副作用和原因，不復述方法名。
- 新增或改動的註解用英文、用 `//` 單行；需要兩句就寫兩行 `//`，不要堆成長段。
- 不新增 `/* */`、`/** */`、`///` 這類多行塊或文件塊。
- 不寫 `This method...`、`Here we...`、`Note that...`。
- 不寫「用於」「統一」「確保」「本方法主要用於」這類填充話。
- 不保留被註解掉的舊程式碼、成排星號、裝飾性分隔線、無意義的分節標題。
- 不寫改動歷史，這些內容放提交訊息。
- `TODO` 必須帶 issue 編號或明確負責人，否則不要留。
- 新增第三方依賴前先確認許可證，並評估包體積，超預算的依賴需要先討論。

## 6. 使用者可見文案

- 新增或修改文案時保持與現有資源一致，安卓文案放在 `Android/app/src/main/res/values/`。
- 中文文案用中文標點，兩句之間用「。」，並列短語用「；」，不要用英文句點連接中文句子；URL、版本號、檔案名裡的英文句點保留。
- 術語保持統一：實例、整合包、資源包、光影、啟動器。
- 不寫「本次更新」「感謝支持」「敬請期待」這類套話。

## 7. 素材與隱私

- 圖示、字型、音訊必須可商用或與專案許可相容，來源寫進 PR 描述。
- 不複製其他啟動器的程式碼、註解、圖示或介面素材；程式碼和文案裡不出現其他啟動器的名稱。
- 不提交 token、私鑰、`.env`、憑證、帳號密碼、Cookie。
- 不提交含本機資訊的截圖：絕對路徑、使用者名稱、聊天視窗、測試帳號都要遮擋，路徑統一寫成 `C:\Users\*****`。
- 不在 `gradle.properties`、原始碼或文件裡寫本機 SDK、JDK 絕對路徑。
- 貼日誌前刪掉帳號、UUID、伺服器地址中的敏感部分。

## 8. 版本與發布

- 版本號、標籤、Release 和 Pages 由維護者統一處理。
- 貢獻者不要修改 `build.properties` 或安卓 `build.gradle.kts` 裡的版本號，不要建立或移動標籤，不要發 Release。
- 桌面版版本號、標籤和發布規則按專案維護文件執行。
- 安卓版使用獨立版本號，測試版標籤為 `vX.Y.Z-android`，Release 資產為 APK 與對應 `.sha256`，並標記為預發布。
- 提交訊息格式為 `模組：中文短句`，例如 `下載：修復 Forge 安裝器路徑辨識`、`安卓：補齊實例名稱輸入`。
- 提交訊息裡不寫除錯過程、測試環境細節和與改動無關的歷史。

## 9. 提交前自檢

- [ ] 改動只涉及本次目標，沒有順手格式化整個檔案
- [ ] 本地編譯通過，0 error、0 warning
- [ ] 新增或修改的註解是精簡的英文單行 `//`
- [ ] 文案與現有資源一致，中文裡沒有用 `.` 分隔短語
- [ ] 倉庫裡沒有 `out/`、`build/`、`*.class`、`*.log`、`.tcl/`、`*.apk`、臨時指令碼和測試截圖
- [ ] 沒有 `local.properties`、簽名檔案、本機絕對路徑、使用者名稱、token、私鑰
- [ ] 沒有其他啟動器的名稱、程式碼或素材
- [ ] `git diff` 逐行看過，沒有誤刪和無關改動
- [ ] PR 描述寫清了改動內容、原因和驗證方式
- [ ] 沒有 force push，沒有改動標籤和 Release

## 10. 授權

- 桌面版、文件站與官網按 [MIT License](LICENSE) 發布。
- 安卓版位於 `android` 分支，整體按 [GNU GPLv3](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/LICENSE) 發布，第三方元件與來源見 [Android/NOTICE.md](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/NOTICE.md)。
- 向 `android` 提交即表示同意安卓端貢獻以 GPLv3 發布；向 `main` 提交即表示同意以 MIT 發布。
