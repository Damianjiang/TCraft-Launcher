**简体中文** · [English](README.en.md) · [繁體中文](README.zh-TW.md)

# TCraft Launcher 插件开发者文档

## 目录结构

- `docs/` 简中页面 · `docs/en/` 英文页面 · `docs/zh-tw/` 繁中页面；`docs/public/` 共用静态资源，`docs/legal/` 法律页三语混排。

## 本地构建

```bash
npm install
npm run docs:dev
npm run docs:build
```

开发服务器：`http://localhost:5173/TCraft-Launcher/wiki/`；产物输出到 `../../website/wiki`（outDir 相对 `docs/`），该目录不提交。

## 新增页面约定

- 三套目录各建一份 Markdown，并在 `docs/.vitepress/config.ts` 对应 sidebar 增加条目。
- 站内链接分别写 `/`、`/en/`、`/zh-tw/`；法律链接始终写 `/legal/...`。
- API 变更时同步更新三套 `api.md`、`examples.md`、`faq.md`；示例包放 `docs/public/examples/`。
