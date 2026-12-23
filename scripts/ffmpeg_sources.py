#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Collect the two FFmpeg trees, builders, patches and pinned dependency sources.

Only read the upstream archives. Do not run any shell code from the builders.
"""
import argparse
import hashlib
import re
import shutil
import subprocess
import tarfile
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
import tempfile

ROOT = Path(__file__).resolve().parents[1]
LOCK = ROOT / "scripts/ffmpeg-sources.lock"
LICENSES = ROOT / "licenses"
BUNDLED = {
    "ffmpeg": ("FFmpeg/FFmpeg", "945159fc5ba05803b630b64bfe62ace6d50b85ad"),
    "btb-build": ("FFmpeg-Builds/FFmpeg-Builds", "c749f2e6531ef8ff4b83c5babe7af739d5243aa6"),
    "jellyfin": ("jellyfin/jellyfin-ffmpeg", "7250de8375a4959ac1c25c139ce9789fdac199fb"),
}


def sha256(path):
    with path.open("rb") as file:
        return hashlib.file_digest(file, "sha256").hexdigest()


def pins():
    entries = {}
    for line in LOCK.read_text(encoding="utf-8").splitlines():
        if not line or line.startswith("#"):
            continue
        name, ref, checksum, url = line.split()
        if name in entries or not re.fullmatch(r"[a-z0-9-]+", name):
            raise ValueError(f"Invalid source name {name}")
        if not re.fullmatch("[0-9a-f]{40}", ref) or not re.fullmatch("[0-9a-f]{64}", checksum):
            raise ValueError(f"Invalid source pin for {name}")
        entries[name] = (ref, checksum, url)
    for name, (repo, rev) in BUNDLED.items():
        if entries[name][0] != rev or entries[name][2] != source_url(name):
            raise ValueError(f"Wrong repository or commit: {repo}")
    return entries


def source_url(name):
    repo, rev = BUNDLED[name]
    return f"https://codeload.github.com/{repo}/tar.gz/{rev}"


def collect(path, pin):
    ref, checksum, url = pin
    if not path.exists():
        subprocess.run(["curl", "--proto", "=https", "-fsSL", "--retry", "3", "--retry-all-errors",
                        "--connect-timeout", "20", "--max-time", "240", "-o", path, url], check=True)
    if sha256(path) != checksum:
        raise ValueError(f"Source archive checksum mismatch: {path.name}")
    with tarfile.open(path, "r:gz") as archive:
        if archive.pax_headers.get("comment") != ref:
            raise ValueError(f"Unexpected source revision in {path.name}")
    print("Verified", path.name, ref, flush=True)


def read_metadata(path, name):
    """Read the original notices and source locators; no untrusted paths are extracted."""
    info = {}
    with tarfile.open(path, "r|gz") as archive:
        for member in archive:
            if not member.isfile():
                continue
            rel = member.name.partition("/")[2]
            root_notice = "/" not in rel and rel.upper().startswith(
                ("COPYING", "COPYRIGHT", "LICENSE", "LICENCE", "NOTICE", "PATENTS", "AUTHORS"))
            if root_notice or rel in {"CREDITS", "configure", "fftools/ffmpeg.c", "fftools/ffprobe.c",
                                      "debian/patches/series", "distrib/docs/english/source/avisynthdoc/license.rst"} or (
                name in {"btb-build", "jellyfin"} and rel.endswith(".sh")
            ):
                info[rel] = archive.extractfile(member).read()
    return info


def dependency_index(metadata, entries):
    # This is a superset of builder inputs, not a claim that every target links all of them.
    mirrors = {rev: name + ".tar.gz" for name, (rev, _, _) in entries.items()}
    rows = set()
    for family in ("btb-build", "jellyfin"):
        prefix = "builder/" if family == "jellyfin" else ""
        for path, data in metadata[family].items():
            if not path.startswith(prefix + "scripts.d/") or "fdk-aac" in path:
                continue
            script = data.decode("utf-8")
            fields = dict(re.findall(r'^SCRIPT_(REPO\d*|COMMIT\d*|REV\d*)="([^"]+)"', script, re.M))
            for key, url in fields.items():
                if not key.startswith("REPO"):
                    continue
                idx = key[4:]
                svn = "REV" + idx in fields
                rev = fields[("REV" if svn else "COMMIT") + idx]
                if not url.startswith("https://") or not re.fullmatch(r"[\w.-]+", rev):
                    raise ValueError(f"Unexpected source locator in {path}")
                local = mirrors.get(rev, "")
                if not local:
                    local = next((n + ".tar.gz" for n, (_, _, src) in entries.items()
                                  if src.endswith("/" + rev)), "")
                if svn:
                    local = f"{family}-{Path(path).stem}-{rev}.tar.gz"
                rows.add((family, path, "svn" if svn else "git", url, rev, local or "-"))
    rows.update([
        ("jellyfin", "builder/images/macos/01-gettext.sh", "tar", "https://ftpmirror.gnu.org/gnu/gettext/gettext-1.0.tar.gz", "1.0", "-"),
        ("jellyfin", "builder/images/macos/04-brotli.sh", "git", "https://github.com/google/brotli.git", "v1.2.0", "-"),
        ("jellyfin", "builder/images/macos/05-libpng.sh", "git", "https://github.com/glennrp/libpng.git", "v1.6.58", "-"),
    ])
    unexpected = set(mirrors.values()) - {n + ".tar.gz" for n in BUNDLED} - {r[-1] for r in rows}
    if unexpected:
        raise ValueError(f"Source revisions not found in the locked recipes: {unexpected}")
    return "builder\trecipe\tprotocol\trepository\trevision\tlocal_archive\n" + "".join(
        "\t".join(row) + "\n" for row in sorted(rows))


def render_notices(cache):
    entries = pins()
    metadata = {}
    notices = []
    for name, pin in entries.items():
        info = read_metadata(cache / (name + ".tar.gz"), name)
        if name in BUNDLED:
            metadata[name] = info
        if name in {"ffmpeg", "jellyfin"}:
            for file in ("configure", "fftools/ffmpeg.c", "fftools/ffprobe.c"):
                if not info.get(file):
                    raise ValueError(f"Source missing {name}/{file}")
            for file, notice in (("COPYING.GPLv3", "GPL-3.0.txt"), ("LICENSE.md", "FFmpeg-LICENSE.md"),
                                 ("CREDITS", "FFmpeg-CREDITS.txt")):
                if info[file] != (LICENSES / notice).read_bytes():
                    raise ValueError(f"Stale upstream notice: {notice} in {name}")
            continue
        for file, data in sorted(info.items()):
            if file.endswith(".sh") or file == "configure":
                continue
            text = data.decode("utf-8-sig").strip()
            notices.append(f"==== {name} / {file} ({pin[0]}) ====\n{pin[2]}\n\n{text}\n")
    for name, required in [("btb-build", ["build.sh", "makeimage.sh", "download.sh"]),
                           ("jellyfin", ["builder/buildmac.sh", "debian/patches/series"])]:
        for file in required:
            if not metadata[name].get(file):
                raise ValueError(f"Missing build instructions: {name}/{file}")
    return {"FFmpeg-dependencies.tsv": dependency_index(metadata, entries),
            "FFmpeg-notices.txt": "\n".join(notices)}


def svn_notice(recipe, file, data):
    # The original AUTHORS file in Xvid r2204 uses Latin-1. Only transcode
    # the readable aggregate; the tarball preserves the upstream file.
    encoding = "latin-1" if recipe.endswith("/50-xvid.sh") and file == "AUTHORS" else "utf-8-sig"
    return data.decode(encoding).encode("utf-8")


def export_svn(dest, index):
    # Unlike Git archives, Xvid and LAME are identified by SVN revision.
    for row in index.splitlines()[1:]:
        builder, recipe, protocol, url, rev, filename = row.split("\t")
        if protocol != "svn":
            continue
        with tempfile.TemporaryDirectory() as tmp:
            tree = Path(tmp) / Path(recipe).stem
            subprocess.run(["python3", dest / "get-source.py", builder, recipe, tree,
                            "--revision", rev], check=True, timeout=300)
            if not any((tree / f).is_file() for f in ("COPYING", "LICENSE")):
                raise ValueError(f"Missing license in {url}@{rev}")
            with tarfile.open(dest / filename, "w:gz") as out:
                out.add(tree, arcname=tree.name)
            with (dest / "notices/FFmpeg-notices.txt").open("ab") as out:
                for file in ("COPYING", "LICENSE", "AUTHORS"):
                    if (tree / file).is_file():
                        out.write(f"\n==== {url}@{rev} / {file} ====\n".encode())
                        out.write(svn_notice(recipe, file, (tree / file).read_bytes()))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cache", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    args.cache.mkdir(exist_ok=True, parents=True)
    entries = pins()
    with ThreadPoolExecutor(max_workers=5) as pool:
        list(pool.map(lambda item: collect(args.cache / (item[0] + ".tar.gz"), item[1]), entries.items()))
    info = render_notices(args.cache)
    dest = args.output
    dest.mkdir(parents=True, exist_ok=False)
    (dest / "notices").mkdir()
    for name, content in info.items():
        (dest / "notices" / name).write_bytes(content.encode("utf-8"))
    for name in entries:
        shutil.copyfile(args.cache / (name + ".tar.gz"), dest / (name + ".tar.gz"))
    subprocess.run(["git", "archive", "--format=tar.gz", "--prefix=AwaMaru/",
                    "-o", (dest / "AwaMaru.tar.gz").resolve(), "HEAD"], cwd=ROOT, check=True)
    shutil.copyfile(LOCK, dest / LOCK.name)
    shutil.copyfile(ROOT / "docs/ffmpeg-sources.md", dest / "README.md")
    shutil.copyfile(ROOT / "scripts/get-source.py", dest / "get-source.py")
    if (LICENSES / "FFmpeg-dependencies.tsv").read_text(encoding="utf-8") != info["FFmpeg-dependencies.tsv"]:
        raise ValueError("Update the dependency index to match the locked recipes")
    export_svn(dest, info["FFmpeg-dependencies.tsv"])
    files = sorted(f for f in dest.rglob("*") if f.is_file())
    (dest / "SHA256SUMS").write_text("".join(
        f"{sha256(f)}  {f.relative_to(dest).as_posix()}\n" for f in files), encoding="utf-8")
    print(f"Source bundle ready: {len(files)} checked files")


if __name__ == "__main__":
    main()
