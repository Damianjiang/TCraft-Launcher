# TCraft Launcher 安卓版

TCraft Launcher 的 Android 客户端，使用 Kotlin 与 Jetpack Compose 编写，面向 Android 8.0 及以上、arm64 设备。

> 当前为 **1.0.25 测试版**：启动、版本安装、实例管理、资源下载、账户与设置等主流程可用。遇到问题请附版本号、设备型号、Android 版本和日志提交 Issue。

## 功能

| 模块 | 状态 |
| --- | --- |
| 版本与启动 | 原版、Forge、NeoForge、Fabric、Quilt、LegacyFabric；JRE 8 / 17 / 21 / 25 按需下载 |
| 实例 | 多实例、版本隔离、内存与 JVM 参数、渲染器；概览、文件、存档、截图与导出 |
| 下载 | 原版游戏、Mod、整合包、资源包、光影、世界；支持多种整合包导入与导出 |
| 账户 | 微软登录、离线账户、外置登录、皮肤与披风预览、本地皮肤库 |
| 外观 | 31 套主题、亮暗跟随、图片/视频背景、自定义字体与 Logo |
| 游戏内 | 6 标签菜单、触控/鼠标/手柄、控件编辑、截图与日志 |
| 工具 | 背景音乐、任务队列、整机备份、文件浏览、日志上传、网络代理与更新 |

部分页面与桌面版仍有差异，少量设置项和个别机型兼容性会在后续测试版补齐。

## 构建

需要 JDK 17 及以上、Android SDK 35：

```bash
./gradlew :app:assembleDebug
```

产物位于 `app/build/outputs/apk/debug/app-debug.apk`，Windows 使用 `gradlew.bat`。

- 只打包 `arm64-v8a`，x86 模拟器无法安装。
- `assets` 内含渲染运行库，JRE 不随包，首次启动按需下载到应用私有目录。
- debug 与 release 当前均使用调试签名；`local.properties` 不入库。

## 目录

```
app/src/main/java/top/tcraft/launcher/    Kotlin 源码
app/src/main/res/                         图标、布局与字符串
app/src/main/assets/                      LWJGL、Caciocavallo 与游戏运行库
app/src/main/jniLibs/                     native 预编译库
```

## 分支与发布

- `main` 维护桌面版，`android` 维护安卓版；安卓改动提交到 `android` 或从中切出的功能分支。
- 提交信息使用 `模块：中文短句`；构建产物、日志、本机配置和签名文件不提交，详见仓库根目录的贡献指南。
- 安卓版使用独立版本号，测试版标签为 `vX.Y.Z-android` 并标记预发布；版本、标签和 Release 由维护者统一处理。

## 许可

安卓客户端整体按 [GNU GPLv3](LICENSE) 发布，第三方组件与来源见 [NOTICE.md](NOTICE.md)。

Minecraft 是 Mojang / Microsoft 的商标，本项目与其无关。
