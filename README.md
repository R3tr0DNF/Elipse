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

**Note:** Minecraft versions may require different Java versions. Elipse allows you to configure the Java executable used to launch the game.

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

## Installation

Download the latest release from the [GitHub Releases](https://github.com/R3tr0DNF/Elipse/releases) page.

### Windows

1. Download the Windows distribution.
2. Extract the archive.
3. Open the extracted folder.
4. Run `bin/Elipse.bat`.

### Linux

1. Download the Linux distribution.
2. Extract the archive.
3. Open a terminal in the extracted folder.
4. Run:

```bash
chmod +x bin/Elipse
./bin/Elipse
```

Make sure Java 25 is installed. On Fedora, you can install it with:

```bash
sudo dnf install java-25-openjdk
```

If you have multiple Java versions installed and need to explicitly run Elipse with Java 25, use:

```bash
JAVA_HOME=/usr/lib/jvm/java-25-openjdk PATH=/usr/lib/jvm/java-25-openjdk/bin:$PATH ./bin/Elipse
```

## Project Status

Elipse is currently under active development, i hope lol.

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
