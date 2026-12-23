#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Package a previously published osx-arm64 directory. Never overwrite an app.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
binary="${1:?Provide the NativeAOT executable}"
tools="${2:?Provide the ffmpeg and ffprobe directory}"
app="${3:?Provide a new path ending in .app}"
[[ -x "$binary" && -x "$tools/ffmpeg" && -x "$tools/ffprobe" ]]
[[ ! -e "$app" && "$app" == *.app ]]
mkdir -p "$app/Contents/MacOS/tools" "$app/Contents/Resources"
cp "$root/assets/Info.plist" "$app/Contents/Info.plist"
cp "$root/assets/AwaMaru.icns" "$app/Contents/Resources/"
cp -R "$root/licenses" "$app/Contents/Resources/"
cp "$root/LICENSE" "$app/Contents/Resources/"
cp "$tools/"{SOURCES.txt,FFmpeg-files.sha256,FFmpeg-notices.txt} "$app/Contents/Resources/licenses"/
cp "$binary" "$app/Contents/MacOS/AwaMaru"
cp "$tools/ffmpeg" "$tools/ffprobe" "$app/Contents/MacOS/tools/"
"${PYTHON:-python3}" "$root/scripts/ffmpeg_compliance.py" "$app/Contents/MacOS/tools" "$app/Contents/Resources/licenses"
plutil -lint "$app/Contents/Info.plist"
codesign --force --sign - --timestamp=none "$app"
codesign --verify --deep --strict --verbose=2 "$app"
