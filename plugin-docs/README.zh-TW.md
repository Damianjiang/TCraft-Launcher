**繁體中文** · [简体中文](README.md) · [English](README.en.md)

# TCraft Launcher 開發文件站

## 目錄結構

- `docs/` 簡中頁面 · `docs/en/` 英文頁面 · `docs/zh-tw/` 繁中頁面；`docs/public/` 共用靜態資源，法律頁按語言分目錄：`docs/legal/` 簡中、`docs/en/legal/` 英文、`docs/zh-tw/legal/` 繁中。

## 本地建構

```bash
npm install
npm run docs:dev
npm run docs:build
```

開發伺服器：`http://localhost:5173/TCraft-Launcher/wiki/`；產物輸出到 `../../website/wiki`（outDir 相對 `docs/`），該目錄不提交。

## 新增頁面約定

- 三套目錄各建一份 Markdown，並在 `docs/.vitepress/config.ts` 對應 sidebar 增加條目。
- 站內連結（含授權與法律頁）分別寫 `/`、`/en/`、`/zh-tw/`。
- API 變更時同步更新三套 `api.md`、`examples.md`、`faq.md`；範例包放 `docs/public/examples/`。
