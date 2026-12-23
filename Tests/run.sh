#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Exercise the real UI, FFmpeg and ffprobe with generated local media.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
if [[ $# -gt 0 ]]; then
    exe="$1"
    [[ -x "$exe" ]] || exit 2
    app=("$(cd "$(dirname "$exe")" && pwd)/$(basename "$exe")")
else
    dotnet build "$root/App/AwaMaru.csproj" -m:1
    app=(dotnet "$root/App/bin/Debug/net10.0/AwaMaru.dll")
fi
dir="$(mktemp -d "${TMPDIR:-/tmp}/awamaru.XXXXXXXX")"
echo "Test files in $dir"
cd "$dir"
mkdir -p clips more exports ui
name="丸子头 字幕 [1],it's"
# Native Windows tools do not understand Git Bash's /tmp. MSYS can also
# skip automatic argument conversion when the filename contains a quote.
native_path() {
    if command -v cygpath >/dev/null; then
        cygpath -aw "$1"
    else
        printf '%s\n' "$PWD/$1"
    fi
}
source_clip="$(native_path "clips/$name.mp4")"
second="$(native_path "more/$name.mp4")"
ffmpeg -hide_banner -v error -nostdin -n -f lavfi -i testsrc2=size=640x360:rate=24 \
    -f lavfi -i sine=frequency=440:sample_rate=48000 -f lavfi -i sine=frequency=260:sample_rate=44100 \
    -map 0:v -map 1:a -map 2:a -metadata:s:a:0 language=zho -metadata:s:a:1 language=eng \
    -t 4 -c:v libx264 -preset ultrafast -c:a aac "clips/$name.mp4"
printf '1\n00:00:00,200 --> 00:00:03,500\nAwA丸子头  字幕  01\n' > "clips/$name.srt"
cp "clips/$name.mp4" "more/$name.mp4"
cp "clips/$name.srt" "more/$name.srt"
"${app[@]}" --test "$source_clip" "$(native_path exports)" "$second"
probe() {
    ffprobe -v error -select_streams "$2" -show_entries "stream=$3" -of default=nw=1:nk=1 "$1" | tr -d '\r'
}
test "$(probe "exports/${name}_压制.mp4" v:0 codec_name)" = h264
test "$(probe "exports/${name}_压制 (1).mp4" v:0 codec_name)" = hevc
test "$(probe "exports/${name}_压制 (1).mp4" v:0 r_frame_rate)" = 30/1
test "$(probe "exports/${name}_抽取.mka" a:0 sample_rate)" = 44100
test "$(probe "exports/${name}_音频.mp3" a:0 codec_name)" = mp3
test "$(probe "exports/${name}_字幕.mkv" s:0 codec_name)" = subrip
test -z "$(probe "exports/${name}_字幕.mp4" s codec_name)"
test "$(probe "exports/${name}_封装.mkv" a codec_name | grep -c aac)" -eq 3
cmp "clips/$name.mp4" "exports/${name}_字幕 (1).mp4"
test -z "$(find exports -name '*.partial.*' -print)"
echo 'PASS independent output stream and file checks'
"${app[@]}" --frames "$source_clip" "$(native_path ui)"
test -s home.png && test -s queue.png
