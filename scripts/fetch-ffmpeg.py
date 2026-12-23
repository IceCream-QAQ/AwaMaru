#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Fetch the pinned GPL command-line tools for the current CI target."""

import argparse
import hashlib
import re
from pathlib import Path
import shutil
import subprocess
import tarfile
import tempfile
import zipfile

from ffmpeg_compliance import describe

# The monthly snapshot is retained longer than daily FFmpeg-Builds releases.
BUILDS = "https://github.com/FFmpeg-Builds/FFmpeg-Builds"
SNAPSHOT = "autobuild-2026-11-30-12-45"
BUILD_URL = f"{BUILDS}/releases/download/{SNAPSHOT}/ffmpeg-n8.1.3-1018-g945159fc5b"
JELLYFIN = "https://github.com/jellyfin/jellyfin-ffmpeg"
PACKAGES = {
    "win-x64": (
        f"{BUILD_URL}-win64-gpl-shared-8.1.zip",
        "c857d67074b27ebbe31f22aaffea840dbf471d199c141b7fa89f1f18c28c4022",
    ),
    "linux-x64": (
        f"{BUILD_URL}-linux64-gpl-shared-8.1.tar.xz",
        "e74164b65c9ea1487ace76af2c1ff7b3b1476bd4d62bd584b0fd986e0a8f3222",
    ),
    "linux-arm64": (
        f"{BUILD_URL}-linuxarm64-gpl-shared-8.1.tar.xz",
        "3cf9679bd93da40c3c0baa18ad2ecff319e9a2ebca69633aa4b6095340bf1171",
    ),
    "osx-arm64": (
        f"{JELLYFIN}/releases/download/v8.1.3-2/jellyfin-ffmpeg_8.1.3-2_portable_macarm64-gpl.tar.xz",
        "d898cc819e7c4e9219d6410ddbdaada0838f14bec6ff89e283639915394cb43f",
    ),
}


# Keep the Linux ELF layout: $ORIGIN/../lib, with two top-level links for Tools.
LIBS = {"avcodec", "avdevice", "avfilter", "avformat", "avutil", "swresample", "swscale"}


def extract(archive, folder, rid):
    windows = rid == "win-x64"
    linux = rid.startswith("linux-")
    suffix = ".exe" if windows else ""
    commands = {"ffmpeg" + suffix, "ffprobe" + suffix}
    libs = set()

    def destination(path):
        name = Path(path).name
        if name in commands:
            return (folder / "bin" if linux else folder) / name
        # Use only the known DLLs or ELF sonames. Never extract supplied links.
        if windows:
            match = re.fullmatch(r"([a-z]+)-[0-9]+[.]dll", name)
        elif linux:
            match = re.fullmatch(r"lib([a-z]+)[.]so[.]([0-9]+)[.][0-9]+[.][0-9]+", name)
        else:
            return None
        if match and match[1] in LIBS:
            libs.add(match[1])
            return folder / name if windows else folder / "lib" / f"lib{match[1]}.so.{match[2]}"
        return None

    def copy(path, source):
        path.parent.mkdir(exist_ok=True)
        with source, path.open("xb") as dest:
            shutil.copyfileobj(source, dest)
        path.chmod(0o755)

    if windows:
        with zipfile.ZipFile(archive) as package:
            for member in package.infolist():
                if not member.is_dir() and (path := destination(member.filename)):
                    copy(path, package.open(member))
    else:
        with tarfile.open(archive, "r|xz") as package:
            for member in package:
                if member.isfile() and (path := destination(member.name)):
                    copy(path, package.extractfile(member))
    if (windows or linux) and libs != LIBS:
        raise RuntimeError(f"Missing FFmpeg shared libraries: {LIBS - libs}")
    for name in commands:
        if linux:
            (folder / name).symlink_to("bin/" + name)
        if not (folder / name).is_file():
            raise RuntimeError(f"Missing {name}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("rid", choices=PACKAGES)
    parser.add_argument("output", type=Path)
    parser.add_argument("--sources", type=Path, default=Path("artifacts/sources"))
    args = parser.parse_args()
    url, digest = PACKAGES[args.rid]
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
        extract(archive, folder, args.rid)
        describe(folder, args.rid, url, digest, args.sources)
        folder.rename(target)


if __name__ == "__main__":
    main()
