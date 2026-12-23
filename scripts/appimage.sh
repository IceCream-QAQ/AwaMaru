#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
case "$1" in
  linux-x64)
    export ARCH=x86_64
    tool_sha=ed4ce84f0d9caff66f50bcca6ff6f35aae54ce8135408b3fa33abfc3cb384eb0
    runtime_sha=2fca8b443c92510f1483a883f60061ad09b46b978b2631c807cd873a47ec260d ;;
  linux-arm64)
    export ARCH=aarch64
    tool_sha=f0837e7448a0c1e4e650a93bb3e85802546e60654ef287576f46c71c126a9158
    runtime_sha=00cbdfcf917cc6c0ff6d3347d59e0ca1f7f45a6df1a428a0d6d8a78664d87444 ;;
  *) echo "Unsupported AppImage architecture: $1" >&2; exit 2 ;;
esac
release="$2"
dest="$3"
work="$(mktemp -d "${TMPDIR:-/tmp}/awamaru-appimage.XXXXXXXX")"
cd "$work"
download() {
    curl -fsSL --retry 3 --max-time 120 --proto '=https' "$1" -o "$2"
    printf '%s  %s\n' "$3" "$2" | sha256sum -c -
    chmod 755 "$2"
}
download "https://github.com/AppImage/appimagetool/releases/download/1.9.1/appimagetool-$ARCH.AppImage" appimagetool "$tool_sha"
download "https://github.com/AppImage/type2-runtime/releases/download/20251108/runtime-$ARCH" runtime "$runtime_sha"

mkdir -p AppDir/usr/bin
cp -a "$release/." AppDir/usr/bin/
cp "$root/assets/awamaru.desktop" AppDir/
cp "$root/assets/AwaMaru.png" AppDir/awamaru.png
ln -s awamaru.png AppDir/.DirIcon
ln -s usr/bin/AwaMaru AppDir/AppRun
desktop-file-validate AppDir/awamaru.desktop
# Hosted runners don't have to expose /dev/fuse.
./appimagetool --appimage-extract-and-run --runtime-file "$work/runtime" AppDir "$dest"
chmod 755 "$dest"
