**简体中文** · [English](README.en.md) · [繁體中文](README.zh-TW.md)

# TCraft Launcher 安卓版

## 简介

TCraft Launcher 的 Android 客户端，使用 Kotlin 与 Jetpack Compose 编写，面向 Android 8.0 及以上、arm64 设备。版本安装、实例管理、资源下载、账户与设置等主流程可用，少量页面与机型兼容性会在后续测试版补齐。

## 构建

需要 Gradle 8.9、JDK 17 及以上、Android SDK 35：

```bash
./gradlew :app:assembleDebug
```

Windows 使用 `gradlew.bat`。产物位于 `app/build/outputs/apk/debug/app-debug.apk`。

- 只打包 `arm64-v8a`，x86 模拟器无法安装。
- `assets` 内含渲染运行库；JRE 不随包，首次启动按需下载到应用私有目录。
- `local.properties` 不入库；debug 与 release 当前均使用调试签名。

## 目录

```
app/src/main/java/top/tcraft/launcher/    Kotlin 源码
app/src/main/res/                         图标、布局与字符串
app/src/main/assets/                      LWJGL、Caciocavallo 与游戏运行库
app/src/main/jniLibs/                     native 预编译库
```

## 插件支持

支持 api=2 便携插件，插件包与桌面版共用同一套规范。

## 许可

安卓客户端整体按 [GNU GPLv3](LICENSE) 发布，必须保留 `LICENSE` 与 `NOTICE.md`；第三方组件与来源见 [NOTICE.md](NOTICE.md)。

Minecraft 是 Mojang / Microsoft 的商标，本项目与其无关。
