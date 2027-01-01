# Elipse Launcher

**A lightweight (i guess... xd) Minecraft Java Edition launcher written in Java.**

Elipse is an experimental Minecraft Java Edition launcher. Give it a try and send me your feedback (this message is for you Dax, Chebas or Renato lol).

> [!WARNING]
> Elipse is currently in **Alpha**. Features, compatibility, and stability are still under development.

<div align="center">
  <img src="docs/images/perito.jpg" width="180" alt="Elipse Launcher Logo">

  <h1>this is the logo for now...</h1>

  <p>i dont know what to put here... hewoooo</p>
</div>

## Features

- Offline player profiles
- Multiple player profile management
- Local profile avatar customization and automatic Minecraft account avatar detection
- First-run onboarding with username and initial version selection
- Minecraft version selection and release/snapshot browser
- Automatic Minecraft client download
- Automatic library and asset downloads
- Minecraft installation management
- Persistent launcher configuration
- Custom Java runtime path configuration
- Java runtime detection
- Minimum and maximum RAM allocation configuration
- Custom JVM arguments
- Modern and legacy Minecraft launch argument handling
- Improved support for legacy Minecraft library and asset metadata
- Download verification and reuse of valid cached files
- JavaFX desktop interface
- Command-line interface (CLI, still available)
- Windows and Linux support

## Requirements

- Java 25 to run Elipse itself
- A compatible Java runtime for the Minecraft version you want to launch
- Internet connection for downloading Minecraft files
- [Eclipse Temurin](https://adoptium.net/es/temurin/releases/) is a recommended Java distribution

**Note:** Minecraft versions may require different Java versions. Elipse detects installed Java runtimes and, when no custom path is configured, automatically selects the best compatible Java for each version. You can still select a specific executable in Ajustes.

## Run from source

The desktop interface is the default entry point. From the project folder, run:

```powershell
.\gradlew.bat run
```

To open the existing command-line interface instead:

```powershell
.\gradlew.bat run --args="--cli"
```

The current UI uses the existing offline profile, version manifest, vanilla installer, Java runtime, configuration, and launch services. The Mods screen is informational until a real mod-management backend is added. Profile avatars can be customized with any PNG, JPG, GIF, or BMP image; they are stored locally in Elipse and only affect the launcher UI, not the in-game player skin.

## Build packages (.exe / AppImage)

Packaged builds bundle their own Java runtime, so players do not need Java 25 installed to open Elipse. They still need a compatible Java runtime for the Minecraft version they launch.

### Windows (.exe)

Requirements: JDK 25 (with `jpackage`) and PowerShell. WiX Toolset 3.14 is downloaded automatically into `build/package/tools` if it is not installed.

```powershell
.\gradlew.bat packageWindows
```

Generated files in `dist/`:

- `Elipse-<version>-windows-x64.exe` — Windows installer with Start Menu entry and directory chooser.
- `Elipse-<version>-windows-x64-portable.zip` — portable app image; extract it and run `Elipse.exe`.

### Linux (AppImage)

Build on Linux (or WSL Ubuntu) with JDK 25 installed. The Gradle wrapper downloads `appimagetool` automatically if needed; `squashfs-tools` is required (`sudo apt install squashfs-tools`).

```bash
chmod +x gradlew scripts/package-appimage.sh
./gradlew packageAppImage
```

Generated file in `dist/`:

- `Elipse-<version>-x86_64.AppImage`

Run it with:

```bash
chmod +x dist/Elipse-*-x86_64.AppImage
./dist/Elipse-*-x86_64.AppImage
```

If FUSE 2 is not available on your distribution, run it with `APPIMAGE_EXTRACT_AND_RUN=1 ./dist/Elipse-*-x86_64.AppImage`.

### GitHub Actions

The `Package Elipse` workflow (`.github/workflows/package.yml`) builds both packages on GitHub's Windows and Linux runners:

- Run it manually from the **Actions** tab to download the artifacts from the workflow run.
- Push a new version tag (for example `git tag v1.0.0` and `git push origin v1.0.0`) to build and attach the EXE, portable ZIP and AppImage to a GitHub Release automatically.

## Installation

Download the latest release from the [GitHub Releases](https://github.com/R3tr0DNF/Elipse/releases) page.

### Windows

1. Run the Windows installer (`Elipse-<version>-windows-x64.exe`), or extract the portable ZIP.
2. Open Elipse from the Start Menu, or run `Elipse.exe` from the extracted folder.

### Linux

1. Download `Elipse-<version>-x86_64.AppImage`.
2. Make it executable and run it:

```bash
chmod +x Elipse-<version>-x86_64.AppImage
./Elipse-<version>-x86_64.AppImage
```

## Project Status

Elipse is currently under active development, i hope lol.

### 1.0.0

- Real download progress bar with live percentage, byte counts and current phase for Minecraft installation and repair
- Complete session console: launcher services, downloads, verification, authentication, classpath, Java checks, launch command and Minecraft process output
- Improved Java runtime detection (environment variables, PATH, Windows registry and common JDK/JRE directories) with automatic selection of the best compatible Java per Minecraft version and safe fallback for invalid configured paths
- Windows EXE installer/portable package and Linux AppImage packaging

### Alpha 0.2.0

- Configurable Java runtime path
- Java runtime detection
- Minimum and maximum RAM allocation settings
- Custom JVM arguments management
- Improved handling of modern and legacy Minecraft launch arguments
- Better compatibility with legacy library metadata and asset layouts
- Improved download verification, caching, and recovery
- Safer file path handling during downloads
- Improved Java version requirement checking
- JavaFX desktop interface connected to the launcher services
- First-run onboarding with username and initial version selection
- Local profile avatar customization and automatic Minecraft account avatar detection
- Minecraft release and snapshot browser

## What i want to do

- Microsoft account authentication
- Improved Minecraft version compatibility
- Mod and installation management
- Per-installation game directories
- More extensive cross-platform testing

## Disclaimer

Elipse is an independent Minecraft launcher and is not affiliated with, endorsed by, or associated with Mojang Studios or Microsoft.

Minecraft is a trademark of Mojang Studios.

## License

License information will be added when the project license is selected.
