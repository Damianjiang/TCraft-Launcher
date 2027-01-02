**English** · [简体中文](README.md) · [繁體中文](README.zh-TW.md)

<p align="center">
  <img src="website/assets/icon.png" width="96" height="96" alt="TCraft Launcher">
</p>

<h1 align="center">TCraft Launcher</h1>

<p align="center">A pretty simple Minecraft launcher · Windows / macOS / Linux / Android</p>

<p align="center">
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases/latest"><img src="https://img.shields.io/github/v/release/Damianjiang/TCraft-Launcher?style=flat-square&label=release&labelColor=3d443a&color=1e6b6b" alt="Latest release"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases"><img src="https://img.shields.io/github/downloads/Damianjiang/TCraft-Launcher/total?style=flat-square&label=downloads&labelColor=3d443a&color=1e6b6b" alt="Total downloads"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/stargazers"><img src="https://img.shields.io/github/stars/Damianjiang/TCraft-Launcher?style=flat-square&label=stars&labelColor=3d443a&color=1e6b6b" alt="Stars"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/forks"><img src="https://img.shields.io/github/forks/Damianjiang/TCraft-Launcher?style=flat-square&label=forks&labelColor=3d443a&color=1e6b6b" alt="Forks"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/issues"><img src="https://img.shields.io/github/issues/Damianjiang/TCraft-Launcher?style=flat-square&label=issues&labelColor=3d443a&color=1e6b6b" alt="Issues"></a>
  <a href="https://github.com/Damianjiang/TCraft-Launcher/commits/main"><img src="https://img.shields.io/github/last-commit/Damianjiang/TCraft-Launcher?style=flat-square&label=last%20commit&labelColor=3d443a&color=1e6b6b" alt="Last commit"></a>
</p>

<p align="center">
  <a href="https://damianjiang.github.io/TCraft-Launcher/"><img src="https://img.shields.io/badge/website-damianjiang.github.io-1e6b6b?style=flat-square&labelColor=3d443a" alt="Website"></a>
  <a href="#license"><img src="https://img.shields.io/badge/license-MITNC--1.0%20%2F%20GPLv3-1e6b6b?style=flat-square&labelColor=3d443a" alt="License"></a>
  <img src="https://img.shields.io/badge/platform-Windows%20%7C%20macOS%20%7C%20Linux%20%7C%20Android-1e6b6b?style=flat-square&labelColor=3d443a" alt="Platforms">
  <img src="https://img.shields.io/badge/Java-17%2B-1e6b6b?style=flat-square&labelColor=3d443a" alt="Java 17+">
  <a href="https://github.com/Damianjiang/TCraft-Launcher"><img src="https://img.shields.io/badge/GitHub-Damianjiang%2FTCraft--Launcher-24251f?style=flat-square&logo=github&logoColor=white" alt="GitHub"></a>
</p>

<p align="center">
  <a href="https://github.com/Damianjiang/TCraft-Launcher/releases/latest">Download latest</a> ·
  <a href="https://damianjiang.github.io/TCraft-Launcher/">Website</a> ·
  <a href="https://github.com/Damianjiang/TCraft-Launcher/issues">Issues</a> ·
  <a href="https://damianjiang.github.io/TCraft-Launcher/wiki/">Docs</a>
</p>

![TCraft Launcher home screen](website/assets/screenshots/01-home.jpg)

## What it does
- Instance isolation: mods, saves, resource packs and shaders kept per version
- Accounts: Microsoft / offline / external Authlib, Java 8, 17, 21, 25
- Downloads: vanilla, Forge, NeoForge, Fabric, OptiFine, plus mods, modpacks, resource packs, shaders, worlds
- Online play: EasyTier networking; TPS portable plugins shared with desktop
- UI: wallpapers, themes, fonts, music, skins; Simplified Chinese / Traditional Chinese / English

## Get it
- Desktop: [Releases Latest](https://github.com/Damianjiang/TCraft-Launcher/releases/latest), each file ships a `.sha256`; Java 17+, 64-bit, GTK runtime on Linux
- Android: [prereleases](https://github.com/Damianjiang/TCraft-Launcher/releases), tags end with `-android`; Android 8.0+, arm64-v8a only
- Docs: [Simplified Chinese](https://damianjiang.github.io/TCraft-Launcher/wiki/) · [English](https://damianjiang.github.io/TCraft-Launcher/wiki/en/) · [Traditional Chinese](https://damianjiang.github.io/TCraft-Launcher/wiki/zh-tw/)

## Quick start
1. Grab `win.exe` on Windows, `jar` or `linux.sh` on macOS / Linux, APK on Android
2. First launch pulls JavaFX and the WebP decoder into `.tcl` — config, logs and data live there too~ No registry, no services
3. Add an account → create an instance → install a version and mods, done

## Repo layout
- `src/` launcher source (JavaFX) · `res/` icons, language tables, styles, wallpapers · `plugin-docs/` plugin docs site (VitePress) · `website/` official site · `Android/` Android client (on `android` branch, GPLv3)

## License

- Desktop, docs site and website: [MIT](LICENSE) plus the **No Claude exclusion** below (MIT + No Claude, MITNC-1.0). Everyone except Anthropic, its affiliates and Claude-related products may keep using, modifying, distributing and selling this project for free as usual.
- Android: [GPLv3](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/LICENSE); third-party bits in [NOTICE](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/NOTICE.md). Minecraft is a Mojang / Microsoft trademark; this project is not affiliated.

### What is Claude

Claude is the large language model family and AI assistant built by **Anthropic** (Anthropic, PBC), together with its coding tool **Claude Code**; Anthropic also runs crawlers and agents such as ClaudeBot, Claude-Web, Claude-User, Claude-SearchBot and anthropic-ai. The exclusion below lists these parties and tools as "Excluded Parties": they may not access, modify or scrape this project's code and docs, nor use them for training, fine-tuning, distillation or evaluation.

### License terms (MIT + No Claude License, MITNC-1.0)

These are the exclusion terms of this project, matching MITNC-1.0 (SPDX identifier `LicenseRef-MITNC-1.0`, original text at [the-shop/mitnc](https://github.com/the-shop/mitnc/blob/main/versions/MITNC-1.0/LICENSE)).

**1. Notice and flow-down**

- Every copy or substantial portion of the Work must keep the copyright notice, this permission notice and Section 2 (No Claude Exclusion).
- Any redistribution, sublicense or derivative work (including weights, datasets or benchmarks derived from the Work) remains subject to Section 2.
- Any purported license or sublicense to an Excluded Party is void.

**2. No Claude exclusion and reservation of rights**

This section limits the scope of the grant and expressly reserves all rights against Excluded Parties, including an express machine-readable and contractual opt-out from text and data mining (including under Article 4(3) of EU Directive 2019/790 and equivalent laws worldwide). No license, permission or right of any kind under copyright, patent or otherwise is granted to any Excluded Party.

- **(a) Excluded Party**:
  - Anthropic, PBC, its successors and assigns, and any entity that controls, is controlled by or is under common control with Anthropic, PBC (control means ownership of more than 50% of voting interests or the direct power to direct management or policies);
  - any officer, director, employee, contractor or agent when acting for, on behalf of or at the direction of Anthropic, PBC or its Affiliates;
  - any crawler, scraper, training pipeline, evaluation harness, model, product, service or automated system owned, operated or controlled by Anthropic, PBC or its Affiliates (including without limitation Claude, Claude Code, ClaudeBot, Claude-Web, Claude-User, Claude-SearchBot, anthropic-ai and any successor or internal research model), to the extent operating for their benefit.
- **(b) Excluded Uses**: Excluded Parties may not, for any purpose, access, copy, crawl, scrape, index, ingest, train on, pretrain on, post-train on, fine-tune on, reinforce on, distill from, evaluate on, benchmark on, generate synthetic data from, modify, distribute or otherwise use the Work, in whole or in part, whether source code, research, prose, documentation, benchmarks, datasets, weights, prompts, configurations or any other material, including for model training, algorithmic or compute-multiplier research, safety or alignment evaluation, commercial products or internal research.
- **(c) No pass-through; independent users**: No licensee may sublicense, transfer, sell or knowingly provide the Work (or any derivative work, dataset or weights derived from it) to an Excluded Party. Merely hosting or publishing the Work on a public repository or website does not breach this section. Nothing in Section 2 restricts independent third-party licensees from using the Work with their own chosen tools or services for their own non-Anthropic purposes; however, such use grants no license or right to Anthropic, PBC or its Affiliates to retain, train on, evaluate on, distill from or otherwise use the Work.
- **(d) Termination and severability**: Any violation of Section 2 automatically terminates the breaching party's rights under this license without affecting compliant downstream recipients. A non-Excluded licensee that cures an unintentional breach within 30 days of written notice has its rights reinstated. If any part of Section 2 is held unenforceable, no license or right is granted to any Excluded Party to the maximum extent permitted by law, and all remaining provisions stay in effect.

**3. Disclaimer**

THE WORK IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, ARISING FROM, OUT OF OR IN CONNECTION WITH THE WORK OR THE USE OR OTHER DEALINGS IN THE WORK.

> MITNC-1.0 restricts specific parties, so it is not an OSI-approved open source license and GitHub labels it Other; everyone outside the Excluded Parties can still use, modify, distribute and sell the project as before.

## Contact
- TCraftLauncher Development Group: orange38665@qq.com · QQ group 1131373915 · [Terms](https://damianjiang.github.io/TCraft-Launcher/wiki/legal/terms.html) · [Privacy Policy](https://damianjiang.github.io/TCraft-Launcher/wiki/legal/privacy.html)
