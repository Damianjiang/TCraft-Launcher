# TCraft Launcher 插件开发者文档

与 [TCWiki](https://github.com/Damianjiang/TCWiki) 同架构：VitePress 1.6.4 + `vitepress-theme-teek`。构建输出到 `website/wiki/`，该目录已加入 `.gitignore`，由 GitHub Actions 部署时重新构建。

## 本地开发

```bash
npm install
npm run docs:dev
```

默认访问 `http://localhost:5173/TCraft-Launcher/wiki/`。

## 构建

```bash
npm run docs:build
```

产物在 `../website/wiki/`。GitHub Pages 构建时使用 `BASE_PATH=/TCraft-Launcher/wiki/ npm run docs:build`，随 `website/` 发布到站点根目录的 `/wiki/`。

## 目录

`docs/` 为简体中文，`docs/en/` 为英文，`docs/zh-tw/` 为繁体中文。三套页面共用 `public/` 资源。

法律页固定为 `docs/legal/terms.md` 与 `docs/legal/privacy.md`，单页内按简体中文、English、繁體中文混排，路径不变，供启动器直接链接。

插件页面从 `overview.md` 开始，完整清单见 `docs/.vitepress/config.ts` 的 sidebar。`docs/public/examples/` 放可下载源码与 zip。

## 约定

- 面向开发者，命令与代码必须可直接运行。
- API 变更时同步更新三套 `api.md`、`examples.md` 和 `faq.md`。
- 新增页面：三套目录各建一份 Markdown，并在 `config.ts` 对应 sidebar 增加条目；内部链接分别写 `/`、`/en/`、`/zh-tw/`，法律链接始终写 `/legal/...`。
