**English** · [简体中文](CONTRIBUTING.md) · [繁體中文](CONTRIBUTING.zh-TW.md)

# Contributing to TCraft Launcher

## 1. How to Contribute

- Report bugs and suggestions through Issues, including the version, platform, reproduction steps and relevant logs.
- Code changes go through Pull Requests: fork the repository, work on your own branch, then open a PR against the target branch.
- Desktop changes target `main`; Android changes target `android`.
- Keep one PR to one task; do not mix bug fixes, features and documentation changes.
- The PR description should cover three parts: what changed, why it changed, and how it was verified. Redact private information before attaching screenshots.
- Do not push directly to `main` or `android`, and do not force push existing commits.

## 2. Branch Model

| Branch | Purpose |
| --- | --- |
| `main` | Desktop edition (Windows / macOS / Linux), kept in a releasable state |
| `android` | Android edition; all Android features and fixes land here |
| `android/<topic>` | Android feature branch, cut from `android`; open a PR to `android` when done |
| `<topic>` | Desktop feature branch, cut from `main`; open a PR to `main` when done |

- Do not merge Android code into `main`, and do not merge desktop code into `android`; sync shared changes separately as needed.
- Feature branches can be deleted after merging; keep only the long-lived `main` and `android` branches.
- Android prereleases are packaged from the `android` branch, tagged `vX.Y.Z-android`, and marked as prereleases in Releases.

## 3. Directory Scope

Desktop edition:

```
src/tcraft/     Launcher source (JavaFX)
res/            Icons, language tables, styles, wallpapers
lib/            JavaFX compile dependencies
tools/          Windows single-file launcher shell, WebP decoder library
plugin-docs/    Plugin documentation source (VitePress)
website/        Official website source
```

Android edition (on the `android` branch):

```
Android/app/src/main/java/      Kotlin source
Android/app/src/main/res/       Icons, layouts and strings
Android/app/src/main/assets/    JRE, LWJGL and game runtime libraries (required at runtime, committed)
Android/app/src/main/jniLibs/   Prebuilt native libraries
Android/gradle/                 Gradle Wrapper
```

All the directories above are in scope. The documentation site and website are source code, not build outputs.

The following are not committed:

- Build outputs and caches: `out/`, `build/`, `dist/`, `*.class`, `*.o`, `*.obj`, `*.pyc`, `__pycache__/`, `.cache/`
- Android build directories: `Android/app/build/`, `Android/.gradle/`, `Android/.kotlin/`
- Android local configuration and signing material: `local.properties`, `*.jks`, `*.keystore`
- Android install packages: `*.apk`, `*.aab`
- Runtime data: `.tcl/`, `config.properties`, `launcher.lock`, `hs_err_pid*`, `*.log`
- Editor and system files: `.idea/`, `.vscode/`, `*.iml`, `.DS_Store`, `Thumbs.db`
- Dependency directories: `plugin-docs/node_modules/`
- Documentation site output: `website/wiki/`, rebuilt by GitHub Actions
- Local scripts, test screenshots, debug packages, temporary directories and release packages

Compile outputs, download caches, screenshots and logs must stay outside the repository. Product code must not write runtime files into the repository directory; caches go to the user directory or the system temporary directory.

## 4. Build

The desktop edition requires JDK 17 or later; `lib/` ships the JavaFX compile jars:

```bash
javac --release 17 --module-path lib --add-modules javafx.controls,javafx.media \
      -cp 'lib/*:tools/webp-0.2.0.jar' \
      -encoding UTF-8 -d out src/tcraft/*.java src/tcraft/api/*.java
```

- On Windows, change the `-cp` separator to `;`.
- Keep `--release 17`; do not work around it with JDK 8 or 11 syntax.
- Require 0 errors and 0 warnings. Fix warnings; do not suppress them with `-nowarn`.
- Do not commit the `out/` build output.

When packaging the jar, include the classes and `res/` together; the entry point is `Main-Class: tcraft.Boot`. When changing platform-specific code, account for path separators, file permissions and default directories across Windows, Linux and macOS.

The Android edition requires Gradle 8.9, JDK 17 or later, and Android SDK 35. Run from the `Android/` directory:

```bash
./gradlew :app:assembleDebug
```

On Windows use `gradlew.bat`. The APK lands at `app/build/outputs/apk/debug/app-debug.apk`. Only `arm64-v8a` is packaged; x86 emulators cannot install it. Before submitting, complete at least one `:app:compileDebugKotlin` or `assembleDebug` run; do not treat “the code looks fine” as a successful build.

## 5. Code and Comments

- Follow the existing structure and naming of a file; do not reformat the whole file for style consistency, only change the lines relevant to your change.
- Comments describe actual behavior, constraints, side effects and reasons; they do not restate method names.
- New or changed comments are in English, single-line `//` comments. Use two `//` lines when two sentences are needed; do not pile them into a long block.
- Do not add multi-line or documentation blocks such as `/* */`, `/** */` or `///`.
- Do not write `This method...`, `Here we...` or `Note that...`.
- Do not use filler phrases such as “used to”, “unify”, “ensure” or “this method mainly”.
- Do not keep commented-out old code, rows of asterisks, decorative dividers or meaningless section headings.
- Do not write change history; that belongs in the commit message.
- A `TODO` must carry an issue number or a clear owner; otherwise leave it out.
- Before adding a third-party dependency, confirm its license and assess its package size; oversized dependencies need to be discussed first.

## 6. User-Visible Text

- Keep new or changed text consistent with existing resources; Android text lives in `Android/app/src/main/res/values/`.
- Chinese text uses Chinese punctuation: sentences end with “。”, parallel phrases use “；”, and an English period must not separate Chinese sentences. Keep English periods in URLs, version numbers and file names.
- Keep terms consistent: instance, modpack, resource pack, shader, launcher.
- Do not use filler such as “this update”, “thanks for your support” or “stay tuned”.

## 7. Assets and Privacy

- Icons, fonts and audio must be commercially usable or compatible with the project license; record the source in the PR description.
- Do not copy code, comments, icons or UI assets from other launchers; code and text must not name other launchers.
- Do not commit tokens, private keys, `.env` files, certificates, account passwords or cookies.
- Do not commit screenshots containing local information: redact absolute paths, user names, chat windows and test accounts; write paths as `C:\Users\*****`.
- Do not put local SDK or JDK absolute paths in `gradle.properties`, source code or documentation.
- Strip sensitive parts of accounts, UUIDs and server addresses before pasting logs.

## 8. Versioning and Release

- Version numbers, tags, Releases and Pages are handled by maintainers.
- Contributors must not change version numbers in `build.properties` or the Android `build.gradle.kts`, must not create or move tags, and must not publish Releases.
- Desktop version numbers, tags and release rules follow the project maintenance documentation.
- The Android edition uses an independent version number. Prerelease tags are `vX.Y.Z-android`; Release assets are the APK and its matching `.sha256`, marked as prereleases.
- Commit messages follow the format `module: short Chinese sentence`, for example `下载：修复 Forge 安装器路径识别` or `安卓：补齐实例名称输入`.
- Commit messages must not include debugging process, test environment details or unrelated history.

## 9. Pre-Submit Checklist

- [ ] The change stays within this task; no incidental whole-file reformatting
- [ ] Local build passes with 0 errors and 0 warnings
- [ ] New or changed comments are concise single-line English `//` comments
- [ ] Text matches existing resources; no `.` separating Chinese phrases
- [ ] The repository contains no `out/`, `build/`, `*.class`, `*.log`, `.tcl/`, `*.apk`, temporary scripts or test screenshots
- [ ] No `local.properties`, signing files, local absolute paths, user names, tokens or private keys
- [ ] No names, code or assets from other launchers
- [ ] The `git diff` has been reviewed line by line; no accidental deletions or unrelated changes
- [ ] The PR description states the change, reason and verification method
- [ ] No force push; no tags or Releases changed

## 10. License

- The desktop edition, documentation site and website are released under the [MIT License](LICENSE).
- The Android edition lives on the `android` branch and is released as a whole under [GNU GPLv3](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/LICENSE); third-party components and sources are listed in [Android/NOTICE.md](https://github.com/Damianjiang/TCraft-Launcher/blob/android/Android/NOTICE.md).
- Submitting to `android` means agreeing to release Android contributions under GPLv3; submitting to `main` means agreeing to release them under MIT.
