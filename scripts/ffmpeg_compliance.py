#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Record and check the actual FFmpeg payload, including all shipped DLLs and SOs."""

import argparse
import os
from pathlib import Path
import re
import shutil
import subprocess
import tarfile
from ffmpeg_sources import LICENSES, LOCK, ROOT, pins, sha256, source_url

REPORT = "SOURCES.txt"
HASHES = "FFmpeg-files.sha256"
THIRD_PARTY = "FFmpeg-notices.txt"
INDEX = "FFmpeg-dependencies.tsv"
GENERATED = (REPORT, HASHES, THIRD_PARTY)


def require(condition, message):
    if not condition:
        raise ValueError(message)


def normalize(path):
    return path.read_text(encoding="utf-8").replace("\r\n", "\n")


def media_files(tools):
    files = []
    for f in sorted(tools.rglob("*")):
        if f.is_file() and f.name not in GENERATED:
            require(f.resolve().is_relative_to(tools.resolve()), f"External media file: {f}")
            files.append(f"{sha256(f)}  {f.relative_to(tools).as_posix()}\n")
    return "".join(files)


def tool_output(exe, option):
    return subprocess.check_output([exe, option], stderr=subprocess.STDOUT, timeout=45,
                                   text=True, encoding="utf-8").strip()


def validate_sources(folder, commit):
    require(normalize(folder / LOCK.name) == normalize(LOCK), "Wrong source bundle for this build")
    required = {"AwaMaru.tar.gz", "README.md", "get-source.py", LOCK.name,
                f"notices/{THIRD_PARTY}", f"notices/{INDEX}"}
    required.update(row.split("\t")[-1] for row in normalize(LICENSES / INDEX).splitlines()[1:]
                    if not row.endswith("\t-"))
    checksums = {}
    for line in normalize(folder / "SHA256SUMS").splitlines():
        checksum, rel = line.split("  ", 1)
        target = (folder / rel).resolve()
        require(rel not in checksums and target.is_relative_to(folder.resolve()) and sha256(target) == checksum,
                f"Source bundle integrity check failed: {rel}")
        checksums[rel] = checksum
    require(required <= checksums.keys(), f"Missing sources: {required - checksums.keys()}")
    for name, (_, checksum, _) in pins().items():
        require(checksums.get(f"{name}.tar.gz") == checksum, f"Missing or incorrect source: {name}")
    with tarfile.open(folder / "AwaMaru.tar.gz") as app:
        require(app.pax_headers.get("comment") == commit, "Sources for a different app revision")
    require(normalize(folder / "notices" / INDEX) == normalize(LICENSES / INDEX), "Stale dependency index")


def describe(folder, rid, url, digest, sources):
    repo = "https://github.com/" + os.environ.get("GITHUB_REPOSITORY", "IceCream-QAQ/AwaMaru")
    commit = os.getenv("GITHUB_SHA") or subprocess.check_output(
        ["git", "rev-parse", "HEAD"], cwd=ROOT, text=True).strip()
    validate_sources(sources, commit)
    guide = f"{repo}/blob/{commit}/docs/ffmpeg-sources.md"
    artifact = os.getenv("FFMPEG_SOURCE_URL", guide)
    expected = "8.1.3-Jellyfin" if rid == "osx-arm64" else "n8.1.3-1018-g945159fc5b-20261130"
    if rid == "osx-arm64":
        src = builder = "jellyfin"
        build = "Jellyfin v8.1.3-2: builder/buildmac.sh arm64; see debian/patches/series."
    else:
        src, builder = "ffmpeg", "btb-build"
        target = {"win-x64": "win64", "linux-x64": "linux64", "linux-arm64": "linuxarm64"}[rid]
        build = f"FFmpeg-Builds: ./build.sh {target} gpl-shared 8.1 (use the pinned source below)."
    sections = [f"""AwA丸子头  /  FFmpeg 与 ffprobe 的许可及对应源码  /  {rid}

本包包含由 FFmpeg 开发者及其他贡献者提供的 FFmpeg 和 ffprobe。
二者均以 GNU GPL 第 3 版或更新版本提供。你可以按许可条款复制、修改和再分发。
本项目未修改上游工具或媒体库的代码，仅选取文件并调整分发目录和库文件名。
软件不提供担保。请参阅同目录 GPL-3.0.txt、FFmpeg-LICENSE.md、FFmpeg-CREDITS.txt
和 FFmpeg-notices.txt。外部组件保留各自许可。FFmpeg 官网 https://ffmpeg.org/

对应源码 / Corresponding Source — no additional charge
下载页的同一 Actions 运行记录中，选择 AwaMaru-FFmpeg-Sources-{commit}。
{artifact}
源码下载、外部依赖获取及重建说明 / Source access and rebuild instructions
{guide}
应用源码 / Application
{repo}/tree/{commit}

FFmpeg, ffprobe and bundled libav*/libsw* components: GNU GPL v3 or later.
Unmodified upstream binaries, provided WITHOUT ANY WARRANTY.
This software is based in part on the work of the Independent JPEG Group.
AwA丸子头 made no changes to jfdctfst.c, jfdctint_template.c or jrevdct.c.

Binary archive: {url}
Binary archive SHA-256: {digest}
Source: {source_url(src)}
Builder, patches and dependency recipes: {source_url(builder)}
{build}
See {INDEX} for exact third-party repository URLs and revisions.
See {HASHES} for the distributed binaries and shared libraries."""]
    for name in ("ffmpeg", "ffprobe"):
        exe = folder / (name + (".exe" if rid == "win-x64" else ""))
        version = tool_output(exe, "-version")
        license_text = tool_output(exe, "-L")
        require(version.startswith(f"{name} version {expected} "), f"Unmapped version: {version[:110]}")
        flags = set(version.split())
        require({"--enable-gpl", "--enable-version3"}.issubset(flags)
                and not any(f.startswith(("--enable-nonfree", "--enable-libfdk-aac")) for f in flags),
                f"Unexpected licensing flags in {name}")
        require("GNU General Public License" in license_text and "version 3" in license_text,
                f"Unexpected license from {name} -L")
        print(version.splitlines()[0])
        sections.extend([f"=== {name} -version ===\n{version}", f"=== {name} -L ===\n{license_text}"])
    (folder / REPORT).write_bytes(("\n\n".join(sections) + "\n").encode("utf-8"))
    (folder / HASHES).write_bytes(media_files(folder).encode("utf-8"))
    shutil.copyfile(sources / "notices" / THIRD_PARTY, folder / THIRD_PARTY)


def verify(tools, licenses):
    for path in (*GENERATED, INDEX, "GPL-3.0.txt", "FFmpeg-LICENSE.md", "FFmpeg-CREDITS.txt"):
        require((licenses / path).stat().st_size > 0, f"Empty license file: {path}")
    for name in (INDEX, "GPL-3.0.txt", "FFmpeg-LICENSE.md", "FFmpeg-CREDITS.txt"):
        require(normalize(licenses / name) == normalize(LICENSES / name), f"Inconsistent {name}")
    report = normalize(licenses / REPORT)
    notices = normalize(licenses / THIRD_PARTY)
    require("\ufffd" not in notices, "Invalid Unicode in third-party notices")
    if os.getenv("GITHUB_ACTIONS") == "true":
        location = os.environ["FFMPEG_SOURCE_URL"]
        require(re.fullmatch(r"https://github\.com/[^/]+/[^/]+/actions/runs/\d+/artifacts/\d+", location)
                and location in report and os.environ["GITHUB_SHA"] in report, "Missing CI source link")
    for text in ("ffmpeg -version", "ffprobe -version", "ffmpeg -L", "ffprobe -L",
                 "GNU General Public License", "Independent JPEG Group", "https://"):
        require(text in report, f"Missing distribution notice: {text}")
    require(normalize(licenses / HASHES) == media_files(tools), "FFmpeg payload differs from its manifest")
    print("PASS FFmpeg license, source directions and binary inventory")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("tools", type=Path)
    parser.add_argument("licenses", type=Path)
    args = parser.parse_args()
    verify(args.tools, args.licenses)
