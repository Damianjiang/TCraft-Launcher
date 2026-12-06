# TCraft Launcher 安卓版

TCraft Launcher 的 Android 客户端，使用 Kotlin 与 Jetpack Compose 编写，面向 Android 8.0 及以上、arm64 设备。

> 当前为 **1.0.0 测试版**：启动、版本安装、实例管理、资源下载、账户与设置等主流程已经可用，部分界面细节和功能仍在补齐。遇到问题请附版本号、设备型号、Android 版本和日志提交 Issue。

## 功能

| 模块 | 状态 |
| --- | --- |
| 版本安装 | 原版、Forge、NeoForge、Fabric、Quilt |
| 启动链 | 内置 JRE 8 / 17 / 21，自动识别运行时布局 |
| 实例 | 多实例、版本隔离、内存与 JVM 参数、渲染器选择 |
| 下载 | 原版游戏、Mod、整合包、资源包、光影、世界 |
| 账户 | 微软登录、离线账户、外置登录 |
| 其他 | 壁纸与主题、下载任务、日志查看、崩溃分析 |

尚未完成的部分会在后续测试版继续补齐，包括部分页面的桌面版对齐、少量设置项和个别机型的兼容性。

## 构建

需要 JDK 17 及以上、Android SDK 35。仓库自带 Gradle Wrapper：

```bash
./gradlew :app:assembleRelease
```

Windows 使用 `gradlew.bat`。产物位于 `app/build/outputs/apk/release/app-release.apk`。

- 只打包 `arm64-v8a`，x86 模拟器无法安装。
- `app/src/main/assets` 内含 JRE 与渲染运行库，体积较大，属于运行必需资源。
- 测试版使用调试签名，正式签名在发布正式版时单独配置。
- 本机 SDK 路径写在 `local.properties`，该文件不入库。

## 目录

```
app/src/main/java/top/tcraft/launcher/    Kotlin 源码
app/src/main/res/                         图标、布局与字符串
app/src/main/assets/                      JRE、LWJGL 与游戏运行库
app/src/main/jniLibs/                    native 预编译库
gradle/                                   Gradle Wrapper
```

## 分支与提交

- `main` 维护桌面版，`android` 维护安卓版。
- 安卓相关改动提交到 `android` 分支，或从 `android` 切出功能分支后发起 Pull Request。
- 不直接向 `main` 合并安卓代码，也不要在 `android` 上提交桌面版构建产物。
- 提交信息使用 `模块：中文短句`，例如 `下载：修复加载器版本列表`。
- 构建产物、日志、截图、本机配置和签名文件不提交，规则见仓库根目录 `CONTRIBUTING.md`。

## 版本与发布

- 安卓版使用独立版本号，测试版以 `vX.Y.Z-android` 作为标签，并标记为预发布。
- Release 资产为 APK 与对应 `.sha256`。
- 版本号、标签和 Release 由维护者统一处理，贡献者不要自行发版。

## 许可

安卓客户端整体按 [GNU GPLv3](LICENSE) 发布，第三方组件与来源见 [NOTICE.md](NOTICE.md)。仓库根目录的桌面版、文档站与官网仍按 MIT 许可证发布。

Minecraft 是 Mojang / Microsoft 的商标，本项目与其无关。
