#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Regression tests for distribution failures, independent of any desktop runtime."""
import os
from pathlib import Path
import shutil
import sys
import tempfile
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "scripts"))
import ffmpeg_compliance as fc
from ffmpeg_sources import collect, svn_notice


class DistributionTests(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.tools = self.root / "tools"
        self.tools.mkdir()
        self.licenses = self.root / "licenses"
        shutil.copytree(fc.LICENSES, self.licenses)
        (self.licenses / fc.THIRD_PARTY).write_text("Third-party license fixture")
        for name in ["ffmpeg.exe", "ffprobe.exe", "avcodec-62.dll"]:
            (self.tools / name).write_bytes(name.encode())
        env = patch.dict(os.environ, {
            "GITHUB_ACTIONS": "true", "GITHUB_SHA": "a" * 40,
            "FFMPEG_SOURCE_URL": "https://github.com/IceCream-QAQ/AwaMaru/actions/runs/1/artifacts/2",
        })
        env.start()
        self.addCleanup(env.stop)
        (self.licenses / fc.REPORT).write_text(
            "ffmpeg -version ffprobe -version ffmpeg -L ffprobe -L GNU General Public License "
            "Independent JPEG Group " + os.environ["FFMPEG_SOURCE_URL"] + " " + os.environ["GITHUB_SHA"])
        (self.licenses / fc.HASHES).write_text(fc.media_files(self.tools))

    def verify(self):
        fc.verify(self.tools, self.licenses)

    def test_missing_or_changed_license(self):
        self.verify()
        (self.licenses / "GPL-3.0.txt").write_text("truncated")
        with self.assertRaises(ValueError):
            self.verify()

    def test_changed_shared_library(self):
        (self.tools / "avcodec-62.dll").write_bytes(b"different code")
        with self.assertRaises(ValueError):
            self.verify()

    def test_unlisted_library(self):
        (self.tools / "extra.dll").write_bytes(b"unlisted")
        with self.assertRaises(ValueError):
            self.verify()

    def test_wrong_source_artifact(self):
        os.environ["FFMPEG_SOURCE_URL"] += "/invalid"
        with self.assertRaises(ValueError):
            self.verify()

    def test_damaged_source_cache(self):
        archive = self.root / "source.tar.gz"
        archive.write_bytes(b"partial")
        with self.assertRaises(ValueError):
            collect(archive, ("f" * 40, "0" * 64, "https://invalid.example"))

    def test_legacy_attribution(self):
        name = svn_notice("scripts.d/50-xvid.sh", "AUTHORS", b"Christoph N\xe4geli")
        self.assertEqual(name.decode("utf-8"), "Christoph Nägeli")
        (self.licenses / fc.THIRD_PARTY).write_bytes(b"broken \xe4")
        with self.assertRaises(UnicodeDecodeError):
            self.verify()


if __name__ == "__main__":
    unittest.main()
