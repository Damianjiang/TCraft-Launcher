# TCraft Launcher 安卓版

TCraft Launcher 的 Android 客户端，使用 Kotlin 与 Jetpack Compose 编写，面向 Android 8.0 及以上、arm64 设备。

> 当前为 **1.0.25 测试版**：启动、版本安装、实例管理、资源下载、账户与设置等主流程可用，实例详情、文件管理、外观与备份能力持续补齐。遇到问题请附版本号、设备型号、Android 版本和日志提交 Issue。

## 功能

| 模块 | 状态 |
| --- | --- |
| 版本安装 | 原版、Forge、NeoForge、Fabric、Quilt、LegacyFabric |
| 启动链 | JRE 8 / 17 / 21 / 25 按需下载，自动识别运行时布局 |
| 实例 | 多实例、网格/列表视图、4 种排序、版本隔离、内存与 JVM 参数、渲染器选择 |
| 实例详情 | 概览、诊断、游戏选项、设置、历史、Mod、资源包、光影、更新、存档、数据包、截图、原理图、服务器、嵌套依赖、整合包清单、导出 |
| 整合包 | Modrinth / CurseForge / 标准整合包 / 实例包 / MCBBS / 服务端识别，zip / mrpack / MCBBS / CurseForge / 服务端导出 |
| 下载 | 原版游戏、Mod、整合包、资源包、光影、世界 |
| 账户 | 微软登录、离线账户、外置登录、3D 皮肤与披风预览、本地皮肤库 |
| 外观 | 31 套主题、亮色/暗色/跟随系统、背景图片/视频、背景轮播与自适应、自定义字体、自定义 Logo |
| 游戏内 | 6 标签菜单（仪表、触控、鼠标、手柄、旋转、终端）、控件编辑、截图与日志 |
| 其他 | 背景音乐、多任务队列、整机备份、文件浏览器、日志上传与崩溃分析、网络代理与超时、更新日志 |

尚未完成的部分会在后续测试版继续补齐，包括部分页面的桌面版对齐、少量设置项和个别机型的兼容性。

## 构建

需要 JDK 17 及以上、Android SDK 35。仓库自带 Gradle Wrapper：

```bash
./gradlew :app:assembleDebug
```

Windows 使用 `gradlew.bat`。产物位于 `app/build/outputs/apk/debug/app-debug.apk`。

- 只打包 `arm64-v8a`，x86 模拟器无法安装。
- `app/src/main/assets` 内含渲染运行库（LWJGL、Caciocavallo、联机与桥接组件等）；JRE 不随包，首次启动按需下载到应用私有目录。
- 当前 debug 与 release 均使用调试签名；正式签名在发布正式版前单独配置。
- 本机 SDK 路径写在 `local.properties`，该文件不入库。

## 目录

```
app/src/main/java/top/tcraft/launcher/    Kotlin 源码
app/src/main/res/                         图标、布局与字符串
app/src/main/assets/                      LWJGL、Caciocavallo 与游戏运行库
app/src/main/jniLibs/                    native 预编译库
gradle/                                   Gradle Wrapper
```

## 分支与提交

- `main` 维护桌面版，`android` 维护安卓版。
- 安卓相关改动提交到 `android` 分支，或从 `android` 切出功能分支后发起 Pull Request。
- 不直接向 `main` 合并安卓代码，也不要在 `android` 上提交桌面版构建产物。
- 提交信息使用 `模块：中文短句`，例如 `下载：修复加载器版本列表`。
- 构建产物、日志、截图、本机配置和签名文件不提交，规则见仓库根目录的贡献指南。

## 版本与发布

- 安卓版使用独立版本号，测试版以 `vX.Y.Z-android` 作为标签，并标记为预发布。
- Release 资产为 APK 与对应 `.sha256`。
- 版本号、标签和 Release 由维护者统一处理，贡献者不要自行发版。

## 许可

安卓客户端整体按 [GNU GPLv3](LICENSE) 发布，第三方组件与来源见 [NOTICE.md](NOTICE.md)。仓库根目录的桌面版、文档站与官网仍按 MIT 许可证发布；MIT 部分指仓库根目录与桌面/文档/官网，不在本 Android 树内。

Minecraft 是 Mojang / Microsoft 的商标，本项目与其无关。
