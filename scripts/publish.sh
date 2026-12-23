#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Publish on a native runner. Never silently fall back to a JIT build.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
rid="${1:?Use win-x64, linux-x64, linux-arm64 or osx-arm64}"
tools="$(cd "${2:?Supply a folder containing ffmpeg and ffprobe for the target platform}" && pwd)"
out="$root/artifacts/$rid"
suffix=""
case "$rid" in
  win-x64)     suffix=".exe"; name=windows-amd64; folder="AwA丸子头" ;;
  linux-x64)   name=linux-amd64; folder=AwaMaru ;;
  linux-arm64) name=linux-aarch64; folder=AwaMaru ;;
  osx-arm64)   name=macos-aarch64; folder="AwA丸子头.app" ;;
  *) echo "Unsupported runtime: $rid" >&2; exit 2 ;;
esac
release="$out/$folder"
base="$out/AwaMaru-$name"
for tool in ffmpeg ffprobe; do
    test -s "$tools/$tool$suffix" || { echo "Missing $tools/$tool$suffix" >&2; exit 1; }
done
for notice in SOURCES.txt FFmpeg-files.sha256 FFmpeg-notices.txt; do
    test -s "$tools/$notice" || { echo "Missing $notice. Prepare sources and tools as documented in docs/guide.md." >&2; exit 1; }
done
if [[ -e "$release" ]] || compgen -G "$base.*" >/dev/null; then
    echo "Please move the previous package out of $out first." >&2
    exit 1
fi
mkdir -p "$out"
cd "$root"

# The platform lock lives under obj/ so ordinary development keeps its portable lock.
dotnet publish Native/Native.csproj -c Release -r "$rid" -m:1 \
    -p:NuGetLockFilePath="obj/packages.$rid.lock.json" -o "$out/bin"
binary="$out/bin/AwaMaru.Native$suffix"
test -s "$binary"
# Copy only the native executable, not debug symbols or the intermediate managed build.
if [[ "$rid" == osx-arm64 ]]; then
    "$root/scripts/bundle-mac.sh" "$binary" "$tools" "$release"
    "$root/scripts/dmg.sh" "$release" "$base.dmg"
    exit 0
fi

mkdir -p "$release/tools"
cp -R "$root/licenses" "$release/"
cp "$root/LICENSE" "$release/"
cp "$tools/"{SOURCES.txt,FFmpeg-files.sha256,FFmpeg-notices.txt} "$release/licenses"/
if [[ "$rid" == win-x64 ]]; then
    cp "$binary" "$release/AwA丸子头.exe"
    cp "$tools/ffmpeg.exe" "$tools/ffprobe.exe" "$release/tools/"
    for dll in "$tools"/{avcodec,avdevice,avfilter,avformat,avutil,swresample,swscale}-*.dll; do
        if [[ -f "$dll" ]]; then cp "$dll" "$release/tools/"; fi
    done
    "${PYTHON:-python3}" scripts/ffmpeg_compliance.py "$release/tools" "$release/licenses"
    (cd "$out" && "${PYTHON:-python3}" -m zipfile -c "$base.zip" "$folder")
    pwsh -NoProfile -NonInteractive -File scripts/windows-msi.ps1
else
    cp "$binary" "$release/AwaMaru"
    chmod 755 "$release/AwaMaru"
    if [[ -d "$tools/bin" && -d "$tools/lib" ]]; then
        # The packaged ELF files use a relative RPATH of $ORIGIN/../lib.
        mkdir -p "$release/tools/bin" "$release/tools/lib"
        cp "$tools/bin/"{ffmpeg,ffprobe} "$release/tools/bin/"
        cp -P "$tools/lib/"lib{avcodec,avdevice,avfilter,avformat,avutil,swresample,swscale}.so.* "$release/tools/lib/"
        ln -s bin/ffmpeg "$release/tools/ffmpeg"
        ln -s bin/ffprobe "$release/tools/ffprobe"
    else
        cp "$tools/ffmpeg" "$tools/ffprobe" "$release/tools/"
    fi
    "${PYTHON:-python3}" scripts/ffmpeg_compliance.py "$release/tools" "$release/licenses"
    tar -czf "$base.tar.gz" -C "$out" "$folder"
    "$root/scripts/appimage.sh" "$rid" "$release" "$base.AppImage"
fi
