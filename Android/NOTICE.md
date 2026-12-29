# 第三方组件与来源说明

TCraft Launcher 安卓版包含以下第三方代码与二进制，相关版权归原作者所有。

## Fold Craft Launcher

- 组件：`com.tungsten.fclauncher.bridge.FCLBridge`、`com.tungsten.fclauncher.bridge.FCLBridgeCallback`、`com.tungsten.fclauncher.keycodes` 下的按键映射，以及 `app/src/main/jniLibs/arm64-v8a/libfcl.so`、`app/src/main/jniLibs/arm64-v8a/libjsound.so`
- 上游：https://github.com/FCL-Team/FoldCraftLauncher
- 许可证：GNU GPLv3
- 说明：安卓版的启动桥与输入映射基于该项目修改，`libfcl.so` 与音频 JNI 原生库 `libjsound.so` 取自该项目 arm64 发行版

## PojavLauncher

- 组件：`org.lwjgl.glfw.CallbackBridge`、`com.oracle.dalvik.VMLauncher`，以及原生库 `jniLibs/arm64-v8a/libpojavexec.so`、`jniLibs/arm64-v8a/libpojavexec_awt.so`
- 上游：https://github.com/PojavLauncherTeam/PojavLauncher
- 许可证：GNU GPLv3
- 说明：安卓版的 GLFW 回调、Dalvik 启动入口与 pojavexec 原生运行时来自该项目及其衍生项目

## 其他运行库

- MobileGlues：LGPLv2.1，许可证文本见 `app/src/main/assets/licenses/mobileglues-lgplv2.1-license.txt`
- LWJGL：BSD 3-Clause
- OpenJDK 运行时：GPLv2 with Classpath Exception
- AndroidX、Kotlin、Jetpack Compose：Apache License 2.0

## 组件明细

### LWJGL 3.3.3 与图形绑定

- LWJGL 核心：BSD-3-Clause，上游 https://github.com/LWJGL/lwjgl3 ；包内位置 `app/src/main/assets/runtime/lwjgl/lwjgl.jar`、`lwjgl-3.3.3-merged-modules.jar`
- GLFW：zlib/libpng 许可证，原作者 Marcus Geelnard、Camilla Löwy；绑定代码随 LWJGL 核心提供，GLFW 键位映射见 `LwjglGlfwKeycode` 相关类
- NanoVG：zlib/libpng；位置 `lwjgl-nanovg.jar`、`natives/liblwjgl_nanovg.so`
- stb：public domain / MIT；位置 `lwjgl-stb.jar`、`natives/liblwjgl_stb.so`
- tinyfd：zlib；位置 `lwjgl-tinyfd.jar`、`natives/liblwjgl_tinyfd.so`
- FreeType：FTL / GPLv2 双许可；位置 `lwjgl-freetype.jar`、`natives/libfreetype.so`
- lwjglx（LWJGL2 兼容层）：BSD-3-Clause；位置 `lwjgl-lwjglx.jar`
- OpenAL 绑定：BSD-3-Clause（随 LWJGL）；原生 OpenAL Soft 见下条

### 音频与原生库

- OpenAL Soft：LGPLv2.1+，上游 https://openal-soft.org/ ；位置 `app/src/main/jniLibs/arm64-v8a/libopenal.so`
- GL4ES：MIT，上游 https://github.com/ptitSeb/GL4ES ；位置 `libgl4es_114.so`
- ANGLE：BSD-3-Clause，上游 https://chromium.googlesource.com/angle/angle ；位置 `libEGL_angle.so`、`libGLESv2_angle.so`
- ByteHook：MIT，上游 https://github.com/bytedance/bytehook ；内嵌的 queue.h、linux-syscall-support 为 BSD-3-Clause；位置 `libbytehook.so`
- JNA：Apache-2.0 / LGPL-2.1 双许可，上游 https://github.com/java-native-access/jna ；位置 `libjnidispatch.so`
- LLVM libc++：Apache-2.0 with LLVM Exception；位置 `libc++_shared.so`
- libwebp / jwebp：BSD-3-Clause，图片解码随对应原生库打包（UI 文案若标注 Apache-2.0，许可证口径以后续核实为准）
- SDL3：zlib，上游 https://github.com/libsdl-org/SDL ；位置 `app/src/main/jniLibs/arm64-v8a/libSDL3.so`
- pack200（libunpack200）：GPLv2 with Classpath Exception（OpenJDK）；位置 `app/src/main/jniLibs/arm64-v8a/libunpack200.so`

### 界面与启动组件

- Caciocavallo / caciocavallo17：GPLv2 + Classpath Exception。包含两套包：`net.java.openjdk.cacio`（`runtime/caciocavallo/` 下 `cacio-androidnw-1.10-SNAPSHOT.jar`、`cacio-shared-1.10-SNAPSHOT.jar`、`ResConfHack.jar`）与 `com.github.caciocavallosilano`（`runtime/caciocavallo17/` 下 `cacio-agent.jar`、`cacio-shared-1.19.1-SNAPSHOT.jar`、`cacio-tta-1.19.1-SNAPSHOT.jar`）；配套原生库 `libawt_headless.so`、`libawt_xawt.so`
- authlib-injector 1.2.7：GNU AGPLv3，上游 https://github.com/yushijinhun/authlib-injector ；位置 `runtime/authlib-injector.jar`
- ForgeInstallerBridge：本项目自建，随客户端 GPLv3；位置 `runtime/forge/ForgeInstallerBridge.jar`
- Javassist 3.29.2-GA：MPL 1.1 / LGPL 2.1（pom 另列 Apache-2.0），相关类 shade 在 `runtime/game/MioLibPatcher.jar` 内；上游 http://www.javassist.org/
- Lucide 图标：ISC，上游 https://lucide.dev/ ；位置 `app/src/main/res/drawable/` 矢量图标
- Apache Commons Compress 1.26.2：Apache-2.0，Maven 依赖见 `app/build.gradle.kts`
- XZ for Java 1.10：LGPL-2.1+ / CDDL 双许可，Maven 依赖见 `app/build.gradle.kts`

## 许可证范围

- `Android/` 目录下的安卓客户端整体按 GNU GPLv3 发布，完整许可证见本目录 `LICENSE`
- 仓库其余部分（桌面版、文档站、官网）仍按根目录 `LICENSE` 的 MIT 许可证发布
- 对应源码随本仓库 `android` 分支提供；`libfcl.so` 的对应源码见上述上游仓库

## 免责声明

本项目与 Mojang、Microsoft、FCL-Team、PojavLauncherTeam 均无隶属关系。Minecraft 是 Mojang / Microsoft 的商标。软件按现状提供，不附带任何担保。
