#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Build self-contained desktop releases with an explicit pair of media tools.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
rid="${1:?Use osx-arm64 or win-x64}"
tools="$(cd "${2:?Supply a folder containing ffmpeg and ffprobe for the target platform}" && pwd)"
out="$root/artifacts/$rid"
args=()
case "$rid" in
  osx-arm64) test -x "$tools/ffmpeg" && test -x "$tools/ffprobe" ;;
  win-x64) test -f "$tools/ffmpeg.exe" && test -f "$tools/ffprobe.exe"
           args+=(-p:IncludeNativeLibrariesForSelfExtract=true) ;;
  *) echo "Expected osx-arm64 or win-x64" >&2; exit 2 ;;
esac
mkdir -p "$out"
cd "$root"
dotnet publish App/AwaMaru.csproj -c Release -r "$rid" --self-contained -m:1 \
  -p:PublishSingleFile=true -p:EnableSingleFileAnalyzer=false -p:DebugType=None \
  ${args[@]+"${args[@]}"} -o "$out/bin"
if [[ "$rid" = osx-arm64 ]]; then
    "$root/scripts/bundle-mac.sh" "$out/bin" "$tools" "$out/AwA丸子头.app"
else
    release="$out/AwA丸子头"
    test ! -e "$release"
    mkdir -p "$release/tools"
    cp "$out/bin/AwaMaru.exe" "$release/AwA丸子头.exe"
    cp "$tools/ffmpeg.exe" "$tools/ffprobe.exe" "$release/tools/"
    cp -R "$root/licenses" "$release/"
    (cd "$out" && python3 -m zipfile -c AwAMaru-win-x64.zip AwA丸子头)
fi
