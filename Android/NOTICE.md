# 第三方组件与来源说明

TCraft Launcher 安卓版包含以下第三方代码与二进制，相关版权归原作者所有。

## Fold Craft Launcher

- 组件：`com.tungsten.fclauncher.bridge.FCLBridge`、`com.tungsten.fclauncher.bridge.FCLBridgeCallback`、`com.tungsten.fclauncher.keycodes` 下的按键映射，以及 `app/src/main/jniLibs/arm64-v8a/libfcl.so`
- 上游：https://github.com/FCL-Team/FoldCraftLauncher
- 许可证：GNU GPLv3
- 说明：安卓版的启动桥与输入映射基于该项目修改，`libfcl.so` 为对应原生库

## PojavLauncher

- 组件：`org.lwjgl.glfw.CallbackBridge`、`com.oracle.dalvik.VMLauncher`
- 上游：https://github.com/PojavLauncherTeam/PojavLauncher
- 许可证：GNU GPLv3
- 说明：安卓版的 GLFW 回调与 Dalvik 启动入口来自该项目及其衍生项目

## 其他运行库

- MobileGlues：LGPLv2.1，许可证文本见 `app/src/main/assets/licenses/mobileglues-lgplv2.1-license.txt`
- LWJGL：BSD 3-Clause
- OpenJDK 运行时：GPLv2 with Classpath Exception
- AndroidX、Kotlin、Jetpack Compose：Apache License 2.0

## 许可证范围

- `Android/` 目录下的安卓客户端整体按 GNU GPLv3 发布，完整许可证见本目录 `LICENSE`
- 仓库其余部分（桌面版、文档站、官网）仍按根目录 `LICENSE` 的 MIT 许可证发布
- 对应源码随本仓库 `android` 分支提供；`libfcl.so` 的对应源码见上述上游仓库

## 免责声明

本项目与 Mojang、Microsoft、FCL-Team、PojavLauncherTeam 均无隶属关系。Minecraft 是 Mojang / Microsoft 的商标。软件按现状提供，不附带任何担保。
