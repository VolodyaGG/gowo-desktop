#!/usr/bin/env bash
set -euo pipefail

project="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
output="${1:-$project/dist}"
target="${CARGO_TARGET_DIR:-$project/target}"

if [[ "$(uname -s)" != Darwin ]]; then
  printf '%s\n' 'Build Gowo Desktop on macOS.' >&2
  exit 1
fi

mkdir -p "$output" "$target"
output="$(cd "$output" && pwd)"
target="$(cd "$target" && pwd)"
destination="$output/Gowo Desktop.app"
if [[ -e "$destination" ]]; then
  printf 'Choose an empty output directory. Already exists: %s\n' "$destination" >&2
  exit 1
fi

cargo build --release --locked --manifest-path "$project/Cargo.toml" --target-dir "$target"

staging="$(mktemp -d "$output/.packaging.XXXXXX")"
trap 'rm -rf "$staging"' EXIT
bundle="$staging/Gowo Desktop.app"
contents="$bundle/Contents"
install -d "$contents/MacOS" "$contents/Resources" "$staging/app.iconset"
install -m 0755 "$target/release/gowo-desktop" "$contents/MacOS/gowo-desktop"

for size in 16 32 128 256 512; do
  sips -z "$size" "$size" "$project/icons/icon.png" \
    --out "$staging/app.iconset/icon_${size}x${size}.png" >/dev/null
  retina="$((size * 2))"
  sips -z "$retina" "$retina" "$project/icons/icon.png" \
    --out "$staging/app.iconset/icon_${size}x${size}@2x.png" >/dev/null
done
iconutil -c icns -o "$contents/Resources/icon.icns" "$staging/app.iconset"

python3 - "$project/tauri.conf.json" "$contents/Info.plist" <<'PY'
import json
import plistlib
import sys
from pathlib import Path

config_path, plist_path = map(Path, sys.argv[1:])
config = json.loads(config_path.read_text())
with plist_path.open("wb") as file:
    plistlib.dump(
        dict(
            CFBundleExecutable="gowo-desktop",
            CFBundleIconFile="icon.icns",
            CFBundleName=config["productName"],
            CFBundleDisplayName=config["productName"],
            CFBundleIdentifier=config["identifier"],
            CFBundlePackageType="APPL",
            CFBundleInfoDictionaryVersion="6.0",
            CFBundleShortVersionString=config["version"],
            CFBundleVersion=config["version"],
            LSMinimumSystemVersion=config["bundle"]["macOS"]["minimumSystemVersion"],
            NSHighResolutionCapable=True,
        ),
        file,
    )
PY

if [[ -n "${GOWO_ADBLOCK_RESOURCES:-}" ]]; then
  python3 "$project/import-adblock.py" "$GOWO_ADBLOCK_RESOURCES" \
    "$project/src/gowo-blocklist.json" "$contents/Resources/AdBlock-WebKit.json"
  install -m 0644 "$GOWO_ADBLOCK_RESOURCES/COPYING" "$contents/Resources/AdBlock-COPYING"
  install -m 0644 "$GOWO_ADBLOCK_RESOURCES/LICENSE-THIRD-PARTY" \
    "$contents/Resources/AdBlock-LICENSE-THIRD-PARTY"
fi

codesign --sign - "$bundle"
codesign --verify --strict "$bundle"
mv "$bundle" "$destination"
printf '%s\n' "$destination"
