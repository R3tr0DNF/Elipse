#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

VERSION=""
APP_VERSION=""
SKIP_BUILD=0

while [[ $# -gt 0 ]]; do
    case "$1" in
        --version)
            VERSION="${2:-}"
            shift 2
            ;;
        --app-version)
            APP_VERSION="${2:-}"
            shift 2
            ;;
        --skip-build)
            SKIP_BUILD=1
            shift
            ;;
        *)
            echo "Unknown option: $1" >&2
            exit 2
            ;;
    esac
done

if [[ -z "$VERSION" ]]; then
    VERSION="$(sed -n 's/^version = "\(.*\)"/\1/p' build.gradle.kts | head -n 1)"
fi
if [[ -z "$VERSION" ]]; then
    echo "Could not read the project version from build.gradle.kts. Pass --version explicitly." >&2
    exit 1
fi
if [[ -z "$APP_VERSION" ]]; then
    APP_VERSION="${VERSION%%-*}"
fi
if [[ ! "$APP_VERSION" =~ ^[0-9]+(\.[0-9]+){1,3}$ ]]; then
    echo "Invalid jpackage version '$APP_VERSION'. Expected numeric form like 0.2.0." >&2
    exit 1
fi

find_jpackage() {
    if [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/jpackage" ]]; then
        echo "$JAVA_HOME/bin/jpackage"
        return 0
    fi
    if command -v jpackage >/dev/null 2>&1; then
        command -v jpackage
        return 0
    fi
    return 1
}

JPACKAGE="$(find_jpackage || true)"
if [[ -z "$JPACKAGE" ]]; then
    echo "jpackage was not found. Install JDK 25 (not just a JRE) and set JAVA_HOME or PATH." >&2
    exit 1
fi

if [[ "$SKIP_BUILD" -eq 0 ]]; then
    echo "==> Building application distribution..."
    sh ./gradlew installDist --console=plain
fi

LIB_DIR="$ROOT/build/install/Elipse/lib"
MAIN_JAR="Elipse-$VERSION.jar"
if [[ ! -f "$LIB_DIR/$MAIN_JAR" ]]; then
    echo "Application JAR not found: $LIB_DIR/$MAIN_JAR. Run './gradlew installDist' first." >&2
    exit 1
fi

ICON="$ROOT/packaging/icons/elipse.png"
if [[ ! -f "$ICON" ]]; then
    echo "Icon not found: $ICON" >&2
    exit 1
fi

for tool in mksquashfs; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        echo "Missing '$tool'. On Debian/Ubuntu install it with: sudo apt install squashfs-tools" >&2
        exit 1
    fi
done

WORK_DIR="$ROOT/build/package/linux"
DIST_DIR="$ROOT/dist"
rm -rf "$WORK_DIR"
mkdir -p "$WORK_DIR/jpackage" "$DIST_DIR"

echo "==> Creating Linux app image..."
"$JPACKAGE" \
    --type app-image \
    --name Elipse \
    --app-version "$APP_VERSION" \
    --vendor "Elipse" \
    --description "Elipse Launcher - Minecraft Java Edition" \
    --copyright "Copyright (c) 2026 R3tr0DNF" \
    --input "$LIB_DIR" \
    --main-jar "$MAIN_JAR" \
    --main-class "io.github.r3tr0.elipse.Main" \
    --icon "$ICON" \
    --dest "$WORK_DIR/jpackage" \
    --java-options "-Dfile.encoding=UTF-8" \
    --java-options "--enable-native-access=ALL-UNNAMED"

APPDIR="$WORK_DIR/Elipse.AppDir"
mkdir -p "$APPDIR"
cp -a "$WORK_DIR/jpackage/Elipse/." "$APPDIR/"
cp "$ICON" "$APPDIR/elipse.png"
cp "$ICON" "$APPDIR/.DirIcon"

cat > "$APPDIR/elipse.desktop" <<'EOF'
[Desktop Entry]
Type=Application
Name=Elipse
Comment=Elipse Launcher - Minecraft Java Edition
Exec=Elipse
Icon=elipse
Terminal=false
Categories=Game;
StartupWMClass=Elipse
EOF

cat > "$APPDIR/AppRun" <<'EOF'
#!/bin/sh
HERE="$(dirname "$(readlink -f "$0")")"
exec "$HERE/bin/Elipse" "$@"
EOF
chmod +x "$APPDIR/AppRun"

mkdir -p "$APPDIR/usr/share/metainfo"
cat > "$APPDIR/usr/share/metainfo/io.github.r3tr0.elipse.metainfo.xml" <<'EOF'
<?xml version="1.0" encoding="UTF-8"?>
<component type="desktop-application">
  <id>io.github.r3tr0.elipse</id>
  <name>Elipse</name>
  <summary>Minecraft Java Edition launcher</summary>
  <metadata_license>CC0-1.0</metadata_license>
  <project_license>MIT</project_license>
  <description>
    <p>Elipse is a lightweight Minecraft Java Edition launcher with offline profiles, onboarding, profile avatars, version management and installation tools.</p>
  </description>
  <launchable type="desktop-id">elipse.desktop</launchable>
  <provides>
    <binary>Elipse</binary>
  </provides>
  <url type="homepage">https://github.com/R3tr0DNF/Elipse</url>
</component>
EOF

TOOLS_DIR="$ROOT/build/package/tools"
APPIMAGETOOL="${APPIMAGETOOL:-}"
if [[ -z "$APPIMAGETOOL" ]] && command -v appimagetool >/dev/null 2>&1; then
    APPIMAGETOOL="$(command -v appimagetool)"
fi
if [[ -z "$APPIMAGETOOL" ]]; then
    mkdir -p "$TOOLS_DIR"
    TOOL_APPIMAGE="$TOOLS_DIR/appimagetool-x86_64.AppImage"
    if [[ ! -x "$TOOL_APPIMAGE" ]]; then
        echo "==> Downloading appimagetool..."
        curl -fL --retry 3 -o "$TOOL_APPIMAGE" \
            "https://github.com/AppImage/appimagetool/releases/download/continuous/appimagetool-x86_64.AppImage"
        chmod +x "$TOOL_APPIMAGE"
    fi
    if "$TOOL_APPIMAGE" --version >/dev/null 2>&1; then
        APPIMAGETOOL="$TOOL_APPIMAGE"
    else
        if [[ ! -x "$TOOLS_DIR/squashfs-root/AppRun" ]]; then
            (cd "$TOOLS_DIR" && "$TOOL_APPIMAGE" --appimage-extract >/dev/null)
        fi
        APPIMAGETOOL="$TOOLS_DIR/squashfs-root/AppRun"
    fi
fi

OUTPUT="$DIST_DIR/Elipse-$VERSION-x86_64.AppImage"
rm -f "$OUTPUT"
echo "==> Packaging AppImage ($VERSION)..."
ARCH=x86_64 "$APPIMAGETOOL" --no-appstream "$APPDIR" "$OUTPUT"
chmod +x "$OUTPUT"

echo "==> Done. Artifact: $OUTPUT"
