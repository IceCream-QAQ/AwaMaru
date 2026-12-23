#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Fetch an upstream builder input by exact recipe and revision. No build steps are run."""
import argparse
import csv
from pathlib import Path
import subprocess


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("builder", choices=["btb-build", "jellyfin"])
    parser.add_argument("component", help="e.g. x264 or libmp3lame")
    parser.add_argument("destination", type=Path, nargs="?")
    parser.add_argument("--revision", help="select a specific revision when several are listed")
    here = Path(__file__).resolve().parent
    index = here / "notices/FFmpeg-dependencies.tsv"
    if not index.exists():
        index = here.parent / "licenses/FFmpeg-dependencies.tsv"
    args = parser.parse_args()
    with index.open(encoding="utf-8") as f:
        rows = [r for r in csv.DictReader(f, delimiter="\t")
                if r["builder"] == args.builder and args.component in r["recipe"]
                and (not args.revision or args.revision == r["revision"])]
    if not rows:
        parser.error("No matching recipe. Check FFmpeg-dependencies.tsv.")
    for row in rows:
        print(row["recipe"], row["repository"], row["revision"], row["local_archive"])
    if args.destination is None:
        return
    if len(rows) != 1:
        parser.error("Use a more specific recipe name or --revision.")
    row, dest = rows[0], args.destination.resolve()
    if dest.exists():
        parser.error("Use an empty destination path that does not yet exist.")
    url, rev = row["repository"], row["revision"]
    if not url.startswith("https://") or not rev[0].isalnum():
        parser.error("Invalid source location")
    if row["protocol"] == "svn":
        opts = ["--username", "anonymous", "--password", ""] if url.startswith("https://svn.xvid.org/") else []
        subprocess.run(["svn", "export", "--non-interactive", "--no-auth-cache", *opts,
                        "-r", rev, f"{url}@{rev}", dest], check=True)
    elif row["protocol"] == "tar":
        subprocess.run(["curl", "-fsSL", "--proto", "=https", "-o", dest, url], check=True)
    else:
        subprocess.run(["git", "init", "--quiet", dest], check=True)
        def git(*args):
            subprocess.run(["git", "-C", dest, *args], check=True)
        git("remote", "add", "origin", url)
        git("fetch", "--depth=1", "origin", rev)
        git("checkout", "--detach", "FETCH_HEAD")
        print("For submodules, follow the pinned upstream recipe printed above.")


if __name__ == "__main__":
    main()
