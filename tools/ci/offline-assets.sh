#!/usr/bin/env bash
# read: consume a pack without modifying GitHub; auto: consume/sync pending transport branch;
# sync: update assets-v1 from a transport branch or configured external URL.
set -euo pipefail
MODE="${1:?usage: offline-assets.sh read|auto|sync}"
case "$MODE" in read|auto|sync) ;; *) exit 2 ;; esac
PACK_DIR="$(mktemp -d "${RUNNER_TEMP}/assets-download.XXXXXX")"
EXTRACT_DIR="$(mktemp -d "${RUNNER_TEMP}/prebuilt-assets.XXXXXX")"
ZIP="$PACK_DIR/offline-assets-pack.zip"
SUM="$PACK_DIR/offline-assets-pack.sha256"
BRANCH_SHA=""
PUBLISH=false

verify_manifest() {
  [[ -f "$ZIP" && -f "$SUM" ]] &&
    [[ "$(wc -l < "$SUM")" -eq 1 ]] &&
    tr -d '\r' < "$SUM" | grep -Eq '^[0-9a-fA-F]{64}  offline-assets-pack\.zip$' &&
    (cd "$PACK_DIR" && tr -d '\r' < offline-assets-pack.sha256 | sha256sum -c -)
}

if [[ -n "${ASSETS_PACK_URL:-}" ]]; then
  echo "Downloading offline assets from configured URL"
  curl -fL --retry 3 --retry-delay 5 -o "$ZIP" "$ASSETS_PACK_URL"
  if [[ -n "${ASSETS_PACK_SHA256:-}" ]]; then
    printf '%s  offline-assets-pack.zip\n' "$ASSETS_PACK_SHA256" > "$SUM"
  else
    echo "::warning::ASSETS_PACK_SHA256 is not configured; only archive checks will be performed."
    (cd "$PACK_DIR" && sha256sum offline-assets-pack.zip > offline-assets-pack.sha256)
  fi
  [[ "$MODE" != sync ]] || PUBLISH=true
elif [[ "$MODE" != read ]] && git ls-remote --exit-code --heads origin assets-pack >/dev/null 2>&1; then
  git fetch --no-tags --depth=1 origin refs/heads/assets-pack
  BRANCH_SHA="$(git rev-parse FETCH_HEAD)"
  git show "$BRANCH_SHA:offline-assets-pack.zip" > "$ZIP"
  git show "$BRANCH_SHA:offline-assets-pack.sha256" > "$SUM"
  PUBLISH=true
elif [[ "$MODE" == sync ]]; then
  # A queued release may already have consumed the transport branch.
  echo "No pending assets-pack branch or external URL; nothing to sync."
  if [[ -n "${GITHUB_OUTPUT:-}" ]]; then echo "changed=false" >> "$GITHUB_OUTPUT"; fi
  exit 0
else
  echo "Downloading offline assets from assets-v1"
  for attempt in 1 2 3; do
    rm -f "$ZIP" "$SUM"
    if gh release download assets-v1 --repo "$GITHUB_REPOSITORY" --dir "$PACK_DIR" --pattern 'offline-assets-pack.*' &&
       verify_manifest; then
      break
    fi
    if [[ "$attempt" == 3 ]]; then echo "::error::Unable to download a consistent assets-v1 pack"; exit 1; fi
    sleep 5
  done
fi

# Accept only the expected manifest, not arbitrary checksum paths.
tr -d '\r' < "$SUM" > "$SUM.normalized"
mv "$SUM.normalized" "$SUM"
verify_manifest
DIGEST="$(sha256sum "$ZIP" | cut -d ' ' -f 1)"
unzip -q "$ZIP" -d "$EXTRACT_DIR"
python3 - "$EXTRACT_DIR" <<'PY'
import sqlite3
import sys
from pathlib import Path
root = Path(sys.argv[1])
for rel in ("wiki/content.db", "wiki/buddy/index.json", "world-map/maps.db",
            "world-map/terrain.webp", "games/three-houses/pack.db", "games/engage/pack.db"):
    p = root / rel
    if not p.is_file() or p.stat().st_size == 0:
        raise SystemExit(f"Missing/empty offline asset: {rel}")
    if p.suffix == ".db":
        with sqlite3.connect(p.resolve().as_uri() + "?mode=ro", uri=True) as db:
            if db.execute("PRAGMA quick_check").fetchone()[0] != "ok":
                raise SystemExit(f"Invalid SQLite database: {rel}")
PY

CHANGED=false
if [[ "$PUBLISH" == true ]]; then
  OLD_DIR="$(mktemp -d "${RUNNER_TEMP}/old-assets.XXXXXX")"
  if gh release view assets-v1 --repo "$GITHUB_REPOSITORY" >/dev/null 2>&1; then
    if gh release download assets-v1 --repo "$GITHUB_REPOSITORY" --dir "$OLD_DIR" --pattern 'offline-assets-pack.sha256' &&
       [[ "$(awk 'NR==1 {print tolower($1)}' "$OLD_DIR/offline-assets-pack.sha256")" == "$DIGEST" ]]; then
      echo "Asset checksum unchanged; re-uploading validated pack to keep the published pair consistent."
    else
      CHANGED=true
    fi
    gh release upload assets-v1 "$ZIP" "$SUM" --repo "$GITHUB_REPOSITORY" --clobber
  else
    gh release create assets-v1 "$ZIP" "$SUM" --repo "$GITHUB_REPOSITORY" \
      --target main --prerelease --title 'Offline Assets Pack (v1)' \
      --notes 'Prebuilt offline SQLite databases, world map, and WebP assets for CI APK builds.'
    CHANGED=true
  fi
  if [[ -n "$BRANCH_SHA" ]]; then
    # Do not delete a new upload that arrived while this one was being processed.
    git push --force-with-lease="refs/heads/assets-pack:$BRANCH_SHA" origin :refs/heads/assets-pack ||
      echo "::warning::Transport branch changed or could not be deleted; leaving it intact."
  fi
fi

if [[ -n "${GITHUB_ENV:-}" ]]; then
  printf 'PREBUILT_ASSETS_DIR=%s\nASSET_PACK_SHA256=%s\n' "$EXTRACT_DIR" "$DIGEST" >> "$GITHUB_ENV"
fi
if [[ -n "${GITHUB_OUTPUT:-}" ]]; then
  echo "changed=$CHANGED" >> "$GITHUB_OUTPUT"
fi
echo "Offline pack ready: $DIGEST"
