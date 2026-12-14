**简体中文** · [English](CONTRIBUTING.en.md) · [繁體中文](CONTRIBUTING.zh-TW.md)

# TCraft Launcher 贡献指南

维护者：TCraftLauncher 开发组 · 仓库：`Damianjiang/TCraft-Launcher`

## 分支模型

| 分支 | 用途 |
| --- | --- |
| `main` | 桌面版（Windows / macOS / Linux），保持可发布状态 |
| `android` | 安卓版，安卓功能与修复都合入这里 |
| `<主题>` | 功能分支，从 `main` 或 `android` 切出，完成后向对应分支发起 PR |

- 安卓代码不合入 `main`，桌面代码也不合入 `android`；通用改动两边按需单独同步。
- 安卓测试版从 `android` 打包，标签为 `vX.Y.Z-android`，在 Release 中标记预发布。

## 提交流程

- 缺陷与建议走 Issue，写清版本号、平台、复现步骤和相关日志。
- 代码改动走 Pull Request：fork 仓库，在功能分支上修改，再向目标分支发起 PR。
- 一个 PR 只做一件事；描述写清改了什么、为什么改、怎么验证的。
- 不直接向 `main` 或 `android` 推送，不对已有提交做 force push。

## 编译要求

- 桌面版：JDK 17 及以上，`--release 17`，要求 0 error、0 warning；`lib/` 提供 JavaFX 编译 jar。
- 安卓版：JDK 17 及以上、Android SDK 35，在 `Android/` 执行 `./gradlew :app:assembleDebug`（Windows 用 `gradlew.bat`），产物在 `app/build/outputs/apk/debug/app-debug.apk`。
- 只打包 `arm64-v8a`；编译输出、下载缓存、截图和日志放在仓库外。

## 代码与注释

- 跟随文件现有结构和命名，只改与本次改动相关的行，不整文件重排。
- 注释写实际行为、约束、副作用和原因；新增或改动的注释用英文 `//` 单行，两句写两行 `//`。
- 不新增 `/* */`、`/** */`、`///` 多行块或文档块；不复述方法名，不写变更史。
- 待办项必须带 issue 编号或明确负责人；新增第三方依赖先确认许可证并评估包体积。

## 文案与隐私

- 用户可见文案保持简中、English、繁中三列完整；中文用中文标点，不用英文句点分隔中文短语（URL、版本号、文件名除外）。
- 术语统一：实例、整合包、资源包、光影、启动器；不写“本次更新”“感谢支持”“敬请期待”套话。
- 不提交 token、私钥、`.env`、证书、账号密码、Cookie；截图中的绝对路径、用户名、聊天窗口、测试账号一律遮挡，用户目录路径写成 `<用户名>` 占位形式。
- 不在 `gradle.properties`、源码或文档里写本机 SDK、JDK 绝对路径；贴日志前删除账号、UUID、服务器地址等敏感部分。

## 许可边界

- 桌面版、文档站与官网按 [MIT License](LICENSE) 发布。
- GPL 组件只留在 `Android/`；向 `android` 提交即同意安卓端贡献以 GPLv3 发布，向 `main` 提交即同意以 MIT 发布。
- 第三方组件与来源见 [Android/NOTICE.md](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/NOTICE.md)；不把 GPL 代码挪到桌面版或文档站。
