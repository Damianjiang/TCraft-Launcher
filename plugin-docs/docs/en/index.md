---
layout: home

hero:
  name: "TCraft Launcher "
  text: Documentation
  tagline: Launcher guides, plugin development, API reference and policies, all in one place.
  image:
    src: /logo.png
    alt: TCraft Launcher
  actions:
    - theme: brand
      text: Getting started
      link: /en/guide
    - theme: alt
      text: API reference
      link: /en/api

features:
  - icon: 🚀
    title: Your first plugin
    details: Start with Getting started, pick one of the two paths and follow the steps.
  - icon: 🧩
    title: No Java required
    details: Portable plugins are pure JSON and run on both desktop and Android.
  - icon: ☕
    title: Java gives you more
    details: Code plugins use JavaFX directly for pages, buttons, commands, networking and desktop control.
  - icon: 📚
    title: Look things up
    details: Manifest fields, API, events, permissions and complete examples, one page at a time.
---

## Pick a path

- **Just want to install plugins**: open More → Plugins in the launcher and click Import plugin to pick a `.zip` or `.jar`. To build your own, read [Getting started](/en/guide).
- **Do not write Java**: take the portable plugin path, pure JSON that works on desktop and Android. See [Portable plugins](/en/portable).
- **Know Java**: take the code plugin path and draw pages with JavaFX. See [Getting started](/en/guide).

## Docs map

| I want to | Read |
| --- | --- |
| Understand plugins in three minutes | [Plugin system overview](/en/overview) |
| Build my first plugin | [Getting started](/en/guide) |
| Write a portable plugin (no Java) | [Portable plugins](/en/portable) |
| Look up manifest fields | [plugin.json manifest](/en/manifest) |
| Look up APIs, events and permissions | [API reference](/en/api) · [Launcher events](/en/events) · [Capabilities](/en/capabilities) |
| Copy a complete example | [Examples and templates](/en/examples) |
| Troubleshoot | [FAQ](/en/faq) |
| License and policies | [License and terms](/en/license) · [Terms](/en/legal/terms) · [Privacy policy](/en/legal/privacy) |

## Official links

- [TCraft website](https://damianjiang.github.io/TCraft-Launcher/)
- [TCWiki](https://tcwiki.pages.dev)
- [Launcher releases](https://github.com/Damianjiang/TCraft-Launcher/releases/latest)
- [Advanced reference](/en/references)

::: warning Security boundary
Restricted features (storage, network, files, running commands and more) show a TCL permission prompt on first use, and Deny blocks the call. Code plugins still share the launcher process and can bypass the prompt with native Java, so install trusted plugins only.
:::
