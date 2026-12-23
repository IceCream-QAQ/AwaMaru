#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Test the archive that will actually be uploaded, including Unix mode bits.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
rid="${1:?Expected a .NET runtime identifier}"
dir="$(mktemp -d "${TMPDIR:-/tmp}/awamaru-unpack.XXXXXXXX")"
packages=("$root/artifacts/$rid"/AwaMaru-*)
[[ ${#packages[@]} == 1 && -s "${packages[0]}" ]]
case "$rid" in
  osx-arm64)
    ditto -x -k "${packages[0]}" "$dir"
    codesign --verify --deep --strict "$dir/AwA丸子头.app"
    app="$dir/AwA丸子头.app/Contents/MacOS/AwaMaru"
    licenses="$dir/AwA丸子头.app/Contents/Resources/licenses"
    ;;
  win-x64)
    "${PYTHON:-python3}" -m zipfile -e "${packages[0]}" "$dir"
    app="$dir/AwA丸子头/AwA丸子头.exe"
    licenses="$dir/AwA丸子头/licenses"
    ;;
  linux-x64|linux-arm64)
    tar -xzf "${packages[0]}" -C "$dir"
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
export PATH="$tools:$PATH"
"$root/Tests/run.sh" "$app"
