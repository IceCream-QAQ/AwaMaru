#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Fetch the pinned GPL command-line tools for the current CI target."""

import argparse
import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import tarfile
import tempfile
import zipfile

# The monthly snapshot is retained longer than daily FFmpeg-Builds releases.
BUILDS = "https://github.com/FFmpeg-Builds/FFmpeg-Builds"
SNAPSHOT = "autobuild-2026-11-30-12-45"
BUILD_URL = f"{BUILDS}/releases/download/{SNAPSHOT}/ffmpeg-n8.1.3-1018-g945159fc5b"
JELLYFIN = "https://github.com/jellyfin/jellyfin-ffmpeg"
PACKAGES = {
    "win-x64": (
        f"{BUILD_URL}-win64-gpl-8.1.zip",
        "69f58130894c67902d03a475cc3faec8ed621118f803b32a954d430035762264",
    ),
    "linux-x64": (
        f"{BUILD_URL}-linux64-gpl-8.1.tar.xz",
        "3bd3f0fbc19de29dc1ab395ca8539cd4f202d6a95be6a7ff7a8e2ddb966f92da",
    ),
    "linux-arm64": (
        f"{BUILD_URL}-linuxarm64-gpl-8.1.tar.xz",
        "ecc3b94e08441bbb1d1ed4e1d27c6000d8f8e7069a74661db639b8228fce6fdd",
    ),
    "osx-arm64": (
        f"{JELLYFIN}/releases/download/v8.1.3-2/jellyfin-ffmpeg_8.1.3-2_portable_macarm64-gpl.tar.xz",
        "d898cc819e7c4e9219d6410ddbdaada0838f14bec6ff89e283639915394cb43f",
    ),
}


def extract(archive, folder, wanted):
    # Copy regular files by basename only. Never unpack a path supplied by the archive.
    def copy(name, source):
        with source, (folder / name).open("xb") as dest:
            shutil.copyfileobj(source, dest)
        (folder / name).chmod(0o755)
        wanted.remove(name)

    if zipfile.is_zipfile(archive):
        with zipfile.ZipFile(archive) as package:
            for entry in package.infolist():
                name = Path(entry.filename).name
                if name in wanted and not entry.is_dir():
                    copy(name, package.open(entry))
    else:
        with tarfile.open(archive, "r|xz") as package:
            for entry in package:
                name = Path(entry.name).name
                if name in wanted and entry.isfile():
                    copy(name, package.extractfile(entry))
    if wanted:
        raise RuntimeError(f"Missing tools: {sorted(wanted)}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("rid", choices=PACKAGES)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    url, digest = PACKAGES[args.rid]
    suffix = ".exe" if args.rid == "win-x64" else ""
    tools = ["ffmpeg" + suffix, "ffprobe" + suffix]
    target = args.output.resolve()
    target.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=target.parent) as scratch:
        archive = Path(scratch) / "download"
        subprocess.run(["curl", "-fsSL", "--retry", "3", "--max-time", "240",
                        "--proto", "=https", "-o", str(archive), url], check=True)
        with archive.open("rb") as stream:
            if hashlib.file_digest(stream, "sha256").hexdigest() != digest:
                raise RuntimeError(f"SHA-256 mismatch: {url}")
        folder = Path(scratch) / "tools"
        folder.mkdir()
        extract(archive, folder, set(tools))
        # Run both binaries on the target runner before including them in an artifact.
        for name in tools:
            version = subprocess.check_output([folder / name, "-version"], text=True, timeout=30)
            print(version.splitlines()[0])
            if "--enable-gpl" not in version or "--enable-version3" not in version or any(
                flag in version for flag in ("--enable-nonfree", "--enable-libfdk-aac")
            ):
                raise RuntimeError(f"Unexpected FFmpeg build configuration: {name}")
        if args.rid == "osx-arm64":
            source = f"{JELLYFIN}/tree/v8.1.3-2"
            recipes = source
        else:
            source = "https://github.com/FFmpeg/FFmpeg/tree/945159fc5ba05803b630b64bfe62ace6d50b85ad"
            recipes = f"{BUILDS}/tree/{SNAPSHOT}"
        commit = os.environ.get("GITHUB_SHA", "master")
        (folder / "SOURCES.txt").write_text(
            f"AwA丸子头 (GPL-3.0-or-later)\nhttps://github.com/IceCream-QAQ/AwaMaru/tree/{commit}\n\n"
            f"FFmpeg and ffprobe (unmodified)\n{url}\nSHA-256: {digest}\n"
            f"Source: {source}\nBuild recipes and dependencies: {recipes}\n"
            "This software is based in part on the work of the Independent JPEG Group.\n\n"
            + version, encoding="utf-8")
        folder.rename(target)


if __name__ == "__main__":
    main()
