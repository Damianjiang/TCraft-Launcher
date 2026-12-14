**繁體中文** · [简体中文](README.md) · [English](README.en.md)

# TCraft Launcher 安卓版

## 簡介

TCraft Launcher 的 Android 客戶端，使用 Kotlin 與 Jetpack Compose 編寫，面向 Android 8.0 以上、arm64 裝置。版本安裝、實例管理、資源下載、帳戶與設定等主流程可用，少量頁面與機型相容性會在後續測試版補齊。

## 建構

需要 Gradle 8.9、JDK 17 及以上、Android SDK 35：

```bash
./gradlew :app:assembleDebug
```

Windows 使用 `gradlew.bat`。產物位於 `app/build/outputs/apk/debug/app-debug.apk`。

- 只打包 `arm64-v8a`，x86 模擬器無法安裝。
- `assets` 內含渲染執行庫；JRE 不隨包，首次啟動按需下載到應用私有目錄。
- `local.properties` 不入庫；debug 與 release 當前均使用除錯簽名。

## 目錄

```
app/src/main/java/top/tcraft/launcher/    Kotlin 原始碼
app/src/main/res/                         圖示、版面與字串
app/src/main/assets/                      LWJGL、Caciocavallo 與遊戲執行庫
app/src/main/jniLibs/                     native 預編譯庫
```

## 外掛支援

支援 api=2 可攜外掛，外掛套件與桌面版共用同一套規範。

## 授權

安卓客戶端整體按 [GNU GPLv3](LICENSE) 發布，必須保留 `LICENSE` 與 `NOTICE.md`；第三方元件與來源見 [NOTICE.md](NOTICE.md)。

Minecraft 是 Mojang / Microsoft 的商標，本專案與其無關。
