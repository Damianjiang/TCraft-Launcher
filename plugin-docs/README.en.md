**English** · [简体中文](README.md) · [繁體中文](README.zh-TW.md)

# TCraft Launcher Documentation

## Layout

- `docs/` Simplified Chinese · `docs/en/` English · `docs/zh-tw/` Traditional Chinese; `docs/public/` shared static assets, legal pages live per language: `docs/legal/` Chinese, `docs/en/legal/` English, `docs/zh-tw/legal/` Traditional Chinese.

## Local Build

```bash
npm install
npm run docs:dev
npm run docs:build
```

Dev server: `http://localhost:5173/TCraft-Launcher/wiki/`; output goes to `../../website/wiki` (outDir relative to `docs/`), and this directory is not committed.

## New Page Rules

- Add one Markdown file under each of the three language directories, and register the sidebar entry in `docs/.vitepress/config.ts`.
- Internal links (including license and legal pages) use `/`, `/en/` and `/zh-tw/` respectively.
- When the API changes, sync the three sets of `api.md`, `examples.md` and `faq.md`; examples go to `docs/public/examples/`.
