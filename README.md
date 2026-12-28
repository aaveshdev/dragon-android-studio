# Dragon for Android Studio

Write [Dragon](https://github.com/aaveshdev/dragon) in Android Studio, and build and run apps without leaving it. The plugin
uses nothing that only Android Studio has, so it also installs in IntelliJ IDEA.

## What it does

- Colours, matching brackets, comments and formatting for `.dgn` files
- Completion for the language, its modules, the app framework, your own names and imports
- Compiler errors in the editor, and argument mistakes while you type, with fixes on Alt+Enter
- Go to declaration
- A new-project window
- Run on an Android device, Windows, Linux or in the browser, and run a single file
- Hot reload with Ctrl+\ or when you save, and hot restart with Ctrl+Shift+\
- A live preview and an inspector for the screen of your app
- Packages, signing keys and release builds from the Dragon menu

## Install

You need [Dragon](https://dragon-lang.org/downloads) 1.0.9 and Android Studio 2024.2 or newer.

1. Download the ZIP from [Releases](https://github.com/aaveshdev/dragon-android-studio/releases). Do not unpack it.
2. In Android Studio, open *Settings > Plugins*, press the gear, and choose *Install Plugin from Disk*.
3. Choose the ZIP and restart.

If Dragon is not found, set its folder under *Settings > Tools > Dragon*. That is the folder with `dragon.exe` or `dragon`.

## Use

Open a folder that has a `package.json`, or start with *Tools > Dragon > New Dragon Project*. Choose a device in the toolbar and
press Run. To run a file on its own, right-click it and choose *Run*.

## Build

You need JDK 21.

```bash
./gradlew test buildPlugin      # gradlew.bat on Windows
```

The plugin is then in `build/distributions`. `./gradlew runIde` starts an IDE with it.

The first build downloads IntelliJ IDEA, which takes a while. To use your own Android Studio instead, set `studioDir` in
`gradle.properties`.

```
core/    reads Dragon source, compiler reports and packages; has the tests and needs no IDE
src/     connects that to the editor, menus and tool windows
```

What completion knows about the language is in `core/src/main/resources/dragon/language.txt`.

To publish a version, change `version` in `gradle.properties`, add it to `CHANGELOG.md` and to `change-notes` in `plugin.xml`,
and push a tag such as `v0.1.0`. The workflow builds the plugin and makes a draft release.

### JetBrains Marketplace

Make the signing key once. Keep `private.pem` safe and never commit it.

```bash
openssl genrsa -traditional -out private.pem 4096
openssl req -key private.pem -new -x509 -days 3650 -subj "/CN=Dragon" -out chain.crt
```

Then check and sign, and upload `build/distributions/dragon-android-studio-0.1.0-signed.zip`:

```bash
./gradlew test verifyPlugin signPlugin
```

## License

MIT. See [LICENSE](LICENSE). Created by Aavesh Jilani.
