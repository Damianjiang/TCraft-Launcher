---
layout: home

hero:
  name: "TCraft Launcher "
  text: 开发文档站
  tagline: 启动器说明、插件开发、API 参考与政策条款，都在这一个站里。
  image:
    src: /logo.png
    alt: TCraft Launcher
  actions:
    - theme: brand
      text: 新手入门
      link: /guide
    - theme: alt
      text: API 参考
      link: /api

features:
  - icon: 🚀
    title: 第一次写插件
    details: 从「新手入门」开始，两条路线任选一条，照着做就能跑起来。
  - icon: 🧩
    title: 不会 Java 也能写
    details: 便携插件只写 JSON，电脑版和安卓版都能用。
  - icon: ☕
    title: 会 Java 更自由
    details: 代码插件直接写 JavaFX，页面、按钮、命令、网络与桌面控制都能用。
  - icon: 📚
    title: 查手册
    details: 清单字段、API、事件、权限和完整示例，用到哪页翻哪页。
---

## 先选一条路

- **只想装插件用**：在启动器「更多 → 插件」点「导入插件」，选 `.zip` 或 `.jar` 即可；想自己做一个，看 [新手入门](/guide)。
- **不会 Java**：走「便携插件」路线，只写 JSON，电脑版和安卓版通用，见 [便携插件](/portable)。
- **会 Java**：走「代码插件」路线，用 JavaFX 画页面、加按钮，见 [新手入门](/guide)。

## 文档地图

| 想做什么 | 看哪页 |
| --- | --- |
| 三分钟了解插件是什么 | [插件系统概览](/overview) |
| 做出第一个插件 | [新手入门](/guide) |
| 写便携插件（不用 Java） | [便携插件](/portable) |
| 查清单字段 | [plugin.json 清单](/manifest) |
| 查接口、事件、权限 | [API 参考](/api) · [启动器事件](/events) · [能力手册](/capabilities) |
| 抄一个完整例子 | [完整示例与模板](/examples) |
| 遇到问题 | [常见问题](/faq) |
| 许可与政策条款 | [许可与条款](/license) · [用户协议](/legal/terms) · [隐私政策](/legal/privacy) |

## 官方入口

- [TCraft 官网](https://damianjiang.github.io/TCraft-Launcher/)
- [TCWiki](https://tcwiki.pages.dev)
- [启动器 Releases](https://github.com/Damianjiang/TCraft-Launcher/releases/latest)
- [进阶参考](/references)

::: warning 安全边界
受限功能（存储、网络、文件、运行命令等）第一次使用时会弹出 TCL 权限确认，点「拒绝」就不会执行；但代码插件和启动器在同一个进程里，能绕过权限弹窗直接调用 Java，所以只安装可信来源的插件。
:::
