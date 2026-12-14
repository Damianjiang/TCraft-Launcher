**English** · [简体中文](CONTRIBUTING.md) · [繁體中文](CONTRIBUTING.zh-TW.md)

# TCraft Launcher Contributing Guide

Maintainer: TCraftLauncher 开发组 · Repository: `Damianjiang/TCraft-Launcher`

## Branch Model

| Branch | Purpose |
| --- | --- |
| `main` | Desktop (Windows / macOS / Linux), kept releasable |
| `android` | Android client; all Android features and fixes land here |
| `<topic>` | Feature branch cut from `main` or `android`; open a PR against the matching branch |

- Android code is not merged into `main`, and desktop code is not merged into `android`; shared changes are synced on each side as needed.
- Android prereleases are packaged from `android`; tags follow `vX.Y.Z-android` and are marked prereleases in the Release.

## Pull Request Flow

- Bugs and suggestions go to Issues with the version, platform, reproduction steps and relevant logs.
- Code changes go through Pull Request: fork the repository, work on a feature branch, then open a PR against the target branch.
- One PR does one thing; the description states what changed, why, and how it was verified.
- Do not push directly to `main` or `android`, and do not force-push existing commits.

## Build Requirements

- Desktop: JDK 17 or later, `--release 17`; require 0 errors and 0 warnings. `lib/` provides the JavaFX compile jars.
- Android: JDK 17 or later and Android SDK 35. Run `./gradlew :app:assembleDebug` in `Android/` (use `gradlew.bat` on Windows); the APK lands at `app/build/outputs/apk/debug/app-debug.apk`.
- Only `arm64-v8a` is packaged; build outputs, download caches, screenshots and logs stay outside the repository.

## Code and Comments

- Follow the existing structure and naming; touch only the lines relevant to the change, and do not reformat the whole file.
- Comments describe actual behavior, constraints, side effects and reasons; added or changed comments are English `//` single lines, two lines for two sentences.
- Do not add `/* */`, `/** */` or `///` multi-line blocks or doc blocks; do not repeat method names or write change history.
- A pending item must carry an issue number or a named owner; confirm the license and estimate the package size before adding a third-party dependency.

## Copy and Privacy

- User-visible copy keeps the Simplified Chinese, English and Traditional Chinese columns complete; Chinese uses Chinese punctuation, with no English period separating Chinese phrases (URLs, version numbers and file names excepted).
- Keep terms consistent: instance, modpack, resource pack, shader, launcher; avoid boilerplate such as "this update", "thanks for support" or "stay tuned".
- Do not commit tokens, private keys, `.env`, certificates, account passwords or cookies; mask absolute paths, usernames, chat windows and test accounts in screenshots, using a `<username>` placeholder for the home directory.
- Do not write absolute local SDK or JDK paths in `gradle.properties`, source or docs; remove accounts, UUIDs and server addresses from logs before pasting.

## License Boundary

- Desktop, documentation site and website are released under the [MIT License](LICENSE).
- GPL components stay inside `Android/`; submitting to `android` means agreeing that Android contributions are released under GPLv3, and submitting to `main` means agreeing to release under MIT.
- Third-party components and sources are listed in [Android/NOTICE.md](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/NOTICE.md); do not move GPL code to the desktop or the documentation site.
