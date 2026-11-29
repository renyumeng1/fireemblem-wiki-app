#!/usr/bin/env bash
# Refresh the rolling latest alias using an already-published signed APK.
set -euo pipefail
REPO="${GITHUB_REPOSITORY:?}"
TAG="${1:-$(gh release view --repo "$REPO" --json tagName --jq .tagName)}"
[[ "$TAG" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "::error::Invalid release version $TAG"; exit 1; }
LATEST="$(gh release view --repo "$REPO" --json tagName --jq .tagName)"
if [[ "$TAG" != "$LATEST" ]]; then
  echo "Skipping alias update: $TAG is not GitHub's latest release ($LATEST)."
  exit 0
fi
git fetch origin --tags --force
TARGET="$(git rev-parse "refs/tags/$TAG^{commit}")"
WORK="$(mktemp -d "${RUNNER_TEMP}/latest-repair.XXXXXX")"
trap 'rm -rf "$WORK"' EXIT
mkdir "$WORK/current" "$WORK/legacy"
gh release download "$TAG" --repo "$REPO" --dir "$WORK/current" --pattern '*.apk' --pattern SHA256SUMS.txt
mapfile -t APKS < <(find "$WORK/current" -maxdepth 1 -type f -name '*.apk')
[[ "${#APKS[@]}" -eq 1 ]]
APK="${APKS[0]}"
SUM="$WORK/current/SHA256SUMS.txt"
NOTES="$WORK/notes.md"
(cd "$WORK/current" && sha256sum -c SHA256SUMS.txt)
gh release view "$TAG" --repo "$REPO" --json body --jq .body > "$NOTES"
cp "$NOTES" "$WORK/original-notes.md"
python3 tools/ci/release-changelog.py "$TAG" "$NOTES"
if ! cmp -s "$NOTES" "$WORK/original-notes.md"; then
  gh release edit "$TAG" --repo "$REPO" --notes-file "$NOTES" --latest
fi

git config user.name 'github-actions[bot]'
git config user.email 'github-actions[bot]@users.noreply.github.com'
ALIAS_EXISTS=false
KEEP_LEGACY=false
TAG_SYNC_FAILED=false

# Use the elevated token only for historical tag creation and the mutable
# latest ref. The default workflow token still handles ordinary releases,
# downloads, uploads and metadata edits. Do not install the PAT into git config.
if [[ -z "${RELEASE_PAT:-}" ]]; then
  echo "::warning::RELEASE_PAT is not configured; historical tag operations may be denied."
fi
tag_api() {
  GH_TOKEN="${RELEASE_PAT:-$GH_TOKEN}" gh api "$@"
}
tag_release_create() {
  GH_TOKEN="${RELEASE_PAT:-$GH_TOKEN}" gh release create "$@"
}

if gh release view latest --repo "$REPO" >/dev/null 2>&1; then
  ALIAS_EXISTS=true
  OLD_ASSETS="$(gh release view latest --repo "$REPO" --json assets --jq '.assets[].name')"
  if grep -Fxq 'fireemblem-companion-0.2.0-da7f551-release.apk' <<< "$OLD_ASSETS"; then
    # Never remove the only known copy of a historical APK. Verify the exact
    # archived bytes, checksum and source tag before removing it from latest.
    OLD_TAG=v0.2.0
    OLD_COMMIT=da7f551fcf89a2c599c12747f6627dcae9ec1e58
    OLD_APK=fireemblem-companion-0.2.0-da7f551-release.apk
    OLD_SHA=5fe7e93a36155db6936e41e67321ef93bf3c37a95895717431b2f4c95e3ae1e7
    KEEP_LEGACY=true

    archive_legacy() {
      gh release download latest --repo "$REPO" --dir "$WORK/legacy" --pattern "$OLD_APK" || return 1
      printf '%s  %s\n' "$OLD_SHA" "$OLD_APK" > "$WORK/legacy/SHA256SUMS.txt"
      (cd "$WORK/legacy" && sha256sum -c SHA256SUMS.txt) || return 1
      local -a tag_args
      if git rev-parse -q --verify "refs/tags/$OLD_TAG" >/dev/null; then
        [[ "$(git rev-parse "refs/tags/$OLD_TAG^{commit}")" == "$OLD_COMMIT" ]] || return 1
        tag_args=(--verify-tag)
      else
        # Let the release API create the old tag, rather than issuing a PAT
        # git push that could execute the historical tag's old workflow.
        tag_args=(--target "$OLD_COMMIT")
      fi

      if ! gh release view "$OLD_TAG" --repo "$REPO" >/dev/null 2>&1; then
        python3 - "$WORK/legacy-notes.md" "$OLD_SHA" "$OLD_APK" <<'PY' || return 1
import re
import sys
from pathlib import Path
path, digest, apk = sys.argv[1:]
changelog = Path("CHANGELOG.md").read_text(encoding="utf-8")
match = re.search(r"^##\s+\[?v?0\.2\.0\]?[^\n]*\n(.*?)(?=^##\s+|\Z)", changelog, re.M | re.S)
changes = match.group(1).strip() if match else ""
body = (
    "## Fire Emblem Companion v0.2.0\n\n"
    "- **原始构建**：0.2.0-da7f551（commit `da7f551`），release 签名。\n"
    "- **说明**：从原 latest 归档，保留原始 APK，未重新编译。\n"
    "- **自动化校验**：核心单元测试与 Android Lint 通过。\n"
    "- **离线资料**：《万缕千丝》、《风花雪月》、《Engage》SQLite、世界地图与 WebP 立绘。\n\n"
    "### 本版更新\n\n" + changes + "\n\n"
    "### 安装包 SHA-256 校验\n\n```text\n" + digest + "  " + apk + "\n```\n"
)
Path(path).write_text(body, encoding="utf-8")
PY
        tag_release_create "$OLD_TAG" "$WORK/legacy/$OLD_APK" "$WORK/legacy/SHA256SUMS.txt" \
          --repo "$REPO" "${tag_args[@]}" --latest=false \
          --title 'Fire Emblem Companion v0.2.0' --notes-file "$WORK/legacy-notes.md" || return 1
      else
        # An existing release may have been created manually without assets.
        # Upload missing assets, never overwrite an existing numbered release.
        local names
        names="$(gh release view "$OLD_TAG" --repo "$REPO" --json assets --jq '.assets[].name')" || return 1
        if ! grep -Fxq "$OLD_APK" <<< "$names"; then
          gh release upload "$OLD_TAG" "$WORK/legacy/$OLD_APK" --repo "$REPO" || return 1
        fi
        if ! grep -Fxq SHA256SUMS.txt <<< "$names"; then
          gh release upload "$OLD_TAG" "$WORK/legacy/SHA256SUMS.txt" --repo "$REPO" || return 1
        fi
      fi
      # The tag must really point to the original commit, not main.
      git fetch origin "refs/tags/$OLD_TAG:refs/tags/$OLD_TAG" || return 1
      [[ "$(git rev-parse "refs/tags/$OLD_TAG^{commit}")" == "$OLD_COMMIT" ]] || return 1
      mkdir -p "$WORK/archived"
      gh release download "$OLD_TAG" --repo "$REPO" --dir "$WORK/archived" \
        --pattern "$OLD_APK" --pattern SHA256SUMS.txt || return 1
      cmp -s "$WORK/legacy/$OLD_APK" "$WORK/archived/$OLD_APK" || return 1
      (cd "$WORK/archived" && sha256sum -c SHA256SUMS.txt) || return 1
      gh release edit "$OLD_TAG" --repo "$REPO" --latest=false || return 1
      # Explicitly preserve the newest release as the official /releases/latest.
      gh release edit "$TAG" --repo "$REPO" --latest || return 1
    }

    if archive_legacy; then
      KEEP_LEGACY=false
      echo "Verified historical archive $OLD_TAG; its duplicate assets can be removed from latest."
    else
      echo "::warning::Historical $OLD_TAG is not safely archived; keeping original APK and checksum in latest."
      printf '%s  %s\n' "$OLD_SHA" "$OLD_APK" > "$WORK/legacy/SHA256SUMS-v0.2.0.txt"
      gh release upload latest "$WORK/legacy/SHA256SUMS-v0.2.0.txt" --repo "$REPO" --clobber
      printf '\n> 历史 v0.2.0 APK 暂时保留；当前版本请下载 %s。\n' "$(basename "$APK")" >> "$NOTES"
    fi
  fi
fi

if [[ "$ALIAS_EXISTS" == true ]]; then
  gh release upload latest "$APK" "$SUM" --repo "$REPO" --clobber
  gh release edit latest --repo "$REPO" --title "Fire Emblem Companion Latest ($TAG)" --notes-file "$NOTES" --latest=false
else
  # If the compatibility alias ever needs to be recreated, use a ref API
  # call rather than persisting an elevated credential in the checkout.
  if ! git rev-parse -q --verify refs/tags/latest >/dev/null; then
    tag_api --method POST "repos/$REPO/git/refs" -f ref=refs/tags/latest -f sha="$TARGET" --silent
  fi
  gh release create latest "$APK" "$SUM" --repo "$REPO" --verify-tag \
    --title "Fire Emblem Companion Latest ($TAG)" --notes-file "$NOTES" --latest=false
fi

# Only latest is mutable. Use the PAT-backed ref API and verify remotely.
REMOTE_TARGET="$(gh api "repos/$REPO/git/ref/tags/latest" --jq .object.sha)"
if [[ "$REMOTE_TARGET" != "$TARGET" ]]; then
  if ! tag_api --method PATCH "repos/$REPO/git/refs/tags/latest" -f sha="$TARGET" -F force=true --silent; then
    TAG_SYNC_FAILED=true
    echo "::warning::GitHub denied moving latest; the latest release page and APK were updated."
  fi
fi
REMOTE_TARGET="$(gh api "repos/$REPO/git/ref/tags/latest" --jq .object.sha)"
if [[ "$REMOTE_TARGET" != "$TARGET" ]]; then
  TAG_SYNC_FAILED=true
  echo "::warning::Remote latest tag does not match $TAG."
fi

# Remove stale APKs only after the current APK is safely uploaded. If the
# historical archive failed, do not delete the sole copy of the old binary.
while IFS= read -r asset; do
  if [[ "$asset" == *.apk && "$asset" != "$(basename "$APK")" ]]; then
    if [[ "$KEEP_LEGACY" == true && "$asset" =~ ^fireemblem-companion-0\.2\.0(-.*)?\.apk$ ]]; then
      continue
    fi
    # A numbered release must contain an identical copy before removing
    # any duplicate from the legacy rolling release.
    if [[ "$asset" == fireemblem-companion-0.2.0-da7f551-release.apk ]]; then
      [[ "$KEEP_LEGACY" == false ]] || continue
    elif [[ "$asset" =~ ^fireemblem-companion-([0-9]+\.[0-9]+\.[0-9]+)-(release|debug)\.apk$ ]]; then
      asset_tag="v$(sed -E 's/^fireemblem-companion-([0-9]+\.[0-9]+\.[0-9]+)-(release|debug)\.apk$/\1/' <<< "$asset")"
      alias_digest="$(gh api "repos/$REPO/releases/tags/latest" --jq ".assets[] | select(.name == \"$asset\") | .digest // empty")"
      archive_digest="$(gh api "repos/$REPO/releases/tags/$asset_tag" --jq ".assets[] | select(.name == \"$asset\") | .digest // empty" 2>/dev/null || true)"
      if [[ -z "$alias_digest" || "$alias_digest" != "$archive_digest" ]]; then
        echo "::warning::Cannot verify archived copy of $asset; keeping it."
        continue
      fi
    else
      echo "::warning::Unrecognized historical APK $asset; keeping it."
      continue
    fi
    gh release delete-asset latest "$asset" --repo "$REPO" --yes
  fi
done < <(gh release view latest --repo "$REPO" --json assets --jq '.assets[].name')
# The legacy checksum belongs with the archived APK, not the latest APK.
if [[ "$KEEP_LEGACY" == false ]] &&
   gh release view latest --repo "$REPO" --json assets --jq '.assets[].name' | grep -Fxq SHA256SUMS-v0.2.0.txt; then
  gh release delete-asset latest SHA256SUMS-v0.2.0.txt --repo "$REPO" --yes
fi
# Keep the official latest route pinned to the numbered release.
gh release edit "$TAG" --repo "$REPO" --latest
if [[ "$KEEP_LEGACY" == true || "$TAG_SYNC_FAILED" == true ]]; then
  echo "::error::Latest APK is available, but historical archive or tag synchronization is incomplete."
  exit 1
fi
echo "latest now mirrors $TAG; historical APK archives verified."
