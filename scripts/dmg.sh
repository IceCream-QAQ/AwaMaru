#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
set -euo pipefail
app="${1:?Provide an application bundle}"
image="${2:?Provide the destination .dmg file}"
stage="$(mktemp -d "${TMPDIR:-/tmp}/awamaru-dmg.XXXXXXXX")"
ditto "$app" "$stage/AwA丸子头.app"
ln -s /Applications "$stage/Applications"
hdiutil create -quiet -volname 'AwA丸子头' -srcfolder "$stage" -fs HFS+ -format UDZO -imagekey zlib-level=9 "$image"
hdiutil verify "$image"
