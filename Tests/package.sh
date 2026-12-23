#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Test the shipped files after unpacking. Do not use the managed development build.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
rid="${1:?Expected a .NET runtime identifier}"
dir="$(mktemp -d "${TMPDIR:-/tmp}/awamaru-unpack.XXXXXXXX")"
out="$root/artifacts/$rid"
case "$rid" in
  osx-arm64)
    mkdir "$dir/volume"
    hdiutil attach -quiet -readonly -nobrowse -mountpoint "$dir/volume" "$out/AwaMaru-macos-aarch64.dmg"
    trap 'hdiutil detach -quiet "$dir/volume"' EXIT
    test "$(readlink "$dir/volume/Applications")" = /Applications
    ditto "$dir/volume/AwA丸子头.app" "$dir/AwA丸子头.app"
    codesign --verify --deep --strict "$dir/AwA丸子头.app"
    app="$dir/AwA丸子头.app/Contents/MacOS/AwaMaru"
    licenses="$dir/AwA丸子头.app/Contents/Resources/licenses"
    test -s "$dir/AwA丸子头.app/Contents/Resources/AwaMaru.icns"
    ;;
  win-x64)
    # windows-msi.ps1 has already verified the MSI file by file.
    test -s "$out/AwaMaru-windows-amd64.msi"
    "${PYTHON:-python3}" -m zipfile -e "$out/AwaMaru-windows-amd64.zip" "$dir"
    app="$dir/AwA丸子头/AwA丸子头.exe"
    licenses="$dir/AwA丸子头/licenses"
    ;;
  linux-x64|linux-arm64)
    archives=("$out"/AwaMaru-linux-*.tar.gz)
    tar -xzf "${archives[0]}" -C "$dir"
    app="$dir/AwaMaru/AwaMaru"
    licenses="$dir/AwaMaru/licenses"
    ;;
  *) echo "Unknown target $rid" >&2; exit 2 ;;
esac
test -s "$licenses/GPL-3.0.txt"
tools="$(dirname "$app")/tools"
suffix=""
if [[ "$rid" == win-x64 ]]; then suffix=".exe"; fi
test -x "$tools/ffmpeg$suffix"
test -x "$tools/ffprobe$suffix"
"${PYTHON:-python3}" "$root/scripts/ffmpeg_compliance.py" "$tools" "$licenses"
export PATH="$tools:$PATH"
"$root/Tests/run.sh" "$app"

if [[ "$rid" == linux-* ]]; then
    images=("$out"/AwaMaru-linux-*.AppImage)
    (cd "$dir" && "${images[0]}" --appimage-extract >/dev/null)
    "${PYTHON:-python3}" "$root/scripts/ffmpeg_compliance.py" \
        "$dir/squashfs-root/usr/bin/tools" "$dir/squashfs-root/usr/bin/licenses"
    # Run the same integration tests via the type-2 runtime without requiring FUSE.
    APPIMAGE_EXTRACT_AND_RUN=1 "$root/Tests/run.sh" "${images[0]}"
    echo "PASS AppImage on $rid"
fi
