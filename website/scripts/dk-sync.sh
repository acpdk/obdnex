#!/bin/sh
set -eu

src="${1:?usage: scripts/dk-sync.sh <path to diseno-base checkout>}"
dest="$(cd "$(dirname "$0")/.." && pwd)/src/dk"

cp "$src/tokens/tokens.css" "$src/tokens/tokens.json" "$dest/"
cp "$src/web/kit/kit.css" "$dest/kit/"
cp "$src/web/fonts/hanken-grotesk.woff2" "$src/web/fonts/ibm-plex-mono-500.woff2" "$src/web/fonts/LICENSE.txt" "$dest/fonts/"

commit="$(git -C "$src" rev-parse HEAD)"
cd "$dest"
{
  echo "# diseno-base $commit"
  sha256sum tokens.css tokens.json kit/kit.css fonts/hanken-grotesk.woff2 fonts/ibm-plex-mono-500.woff2 fonts/LICENSE.txt
} > dk.lock
echo "src/dk synced with diseno-base $commit"
