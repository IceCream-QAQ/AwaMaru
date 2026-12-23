#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Build one self-contained application with an explicit pair of native tools.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
rid="${1:?Use win-x64, linux-x64, linux-arm64 or osx-arm64}"
tools="$(cd "${2:?Supply a folder containing ffmpeg and ffprobe for the target platform}" && pwd)"
out="$root/artifacts/$rid"
suffix=""
case "$rid" in
  win-x64) suffix=".exe"; release="$out/AwA丸子头"; archive="AwaMaru-windows-amd64.zip" ;;
  linux-x64) release="$out/AwaMaru"; archive="AwaMaru-linux-amd64.tar.gz" ;;
  linux-arm64) release="$out/AwaMaru"; archive="AwaMaru-linux-aarch64.tar.gz" ;;
  osx-arm64) release="$out/AwA丸子头.app"; archive="AwaMaru-macos-aarch64.zip" ;;
  *) echo "Unsupported runtime: $rid" >&2; exit 2 ;;
esac
for tool in ffmpeg ffprobe; do
    test -s "$tools/$tool$suffix" || { echo "Missing $tools/$tool$suffix" >&2; exit 1; }
done
if [[ -e "$release" || -e "$out/$archive" ]]; then
    echo "Please move the previous package out of $out first." >&2
    exit 1
fi
mkdir -p "$out"
cd "$root"
# RID-specific restores add a target to the lock file. Keep it under obj/.
dotnet publish App/AwaMaru.csproj -c Release -r "$rid" --self-contained -m:1 \
    -p:PublishSingleFile=true -p:EnableSingleFileAnalyzer=false -p:DebugType=None \
    -p:IncludeNativeLibrariesForSelfExtract=true -p:NuGetLockFilePath="obj/packages.$rid.lock.json" \
    -o "$out/bin"

if [[ "$rid" == osx-arm64 ]]; then
    "$root/scripts/bundle-mac.sh" "$out/bin" "$tools" "$release"
    ditto -c -k --norsrc --keepParent "$release" "$out/$archive"
else
    mkdir -p "$release/tools"
    cp "$tools/ffmpeg$suffix" "$tools/ffprobe$suffix" "$release/tools/"
    cp -R "$root/licenses" "$release/"
    cp "$root/LICENSE" "$release/"
    if [[ -f "$tools/SOURCES.txt" ]]; then cp "$tools/SOURCES.txt" "$release/licenses/"; fi
    if [[ "$rid" == win-x64 ]]; then
        cp "$out/bin/AwaMaru.exe" "$release/AwA丸子头.exe"
        (cd "$out" && "${PYTHON:-python3}" -m zipfile -c "$archive" AwA丸子头)
    else
        cp "$out/bin/AwaMaru" "$release/"
        chmod 755 "$release/AwaMaru" "$release/tools/ffmpeg" "$release/tools/ffprobe"
        tar -czf "$out/$archive" -C "$out" AwaMaru
    fi
fi
test -s "$out/$archive"
echo "Packaged $out/$archive"
