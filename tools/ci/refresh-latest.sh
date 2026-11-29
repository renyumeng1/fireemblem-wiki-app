#!/usr/bin/env bash
# Refresh the rolling latest alias using the highest published stable release.
set -euo pipefail
REPO="${GITHUB_REPOSITORY:?}"
# Do not use GitHub's current latest flag to select the version: a rerun of a
# historical workflow can change that flag without publishing a newer version.
highest_published_version() {
  gh api --paginate "repos/$REPO/releases?per_page=100" \
    --jq '.[] | select(.draft == false and .prerelease == false) | .tag_name | select(test("^v(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)\\.(0|[1-9][0-9]*)$"))' |
    LC_ALL=C sort -V | tail -n 1
}
TAG="$(highest_published_version)"
[[ "$TAG" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "::error::No published stable version found"; exit 1; }
if [[ -n "${1:-}" && "$1" != "$TAG" ]]; then
  echo "::notice::Requested $1; reconciling to highest published stable release $TAG instead."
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
# Restore the canonical flag immediately after verifying the selected APK.
gh release edit "$TAG" --repo "$REPO" --latest
gh release view "$TAG" --repo "$REPO" --json body --jq .body > "$NOTES"
cp "$NOTES" "$WORK/original-notes.md"
python3 tools/ci/release-changelog.py "$TAG" "$NOTES"
if ! cmp -s "$NOTES" "$WORK/original-notes.md"; then
  gh release edit "$TAG" --repo "$REPO" --notes-file "$NOTES" --latest
fi

# A historical v0.2.0 workflow was inadvertently run after its original APK
# was archived. Restore its canonical original checksum and notes if that exact
# known rebuild is present, without overwriting or deleting the original binary.
restore_legacy_metadata() {
  local old_tag=v0.2.0
  local original=fireemblem-companion-0.2.0-da7f551-release.apk
  local rebuilt=fireemblem-companion-0.2.0-release.apk
  local original_sha=5fe7e93a36155db6936e41e67321ef93bf3c37a95895717431b2f4c95e3ae1e7
  local rebuilt_sha=bc04d708102945ff436c1adb8075c6ef17456eb160354eab3d870d5f4ebb5f08
  local actual_original actual_rebuilt current_sum wanted_sum
  if ! gh release view "$old_tag" --repo "$REPO" >/dev/null 2>&1; then
    return 0
  fi
  actual_rebuilt="$(gh api "repos/$REPO/releases/tags/$old_tag" --jq ".assets[] | select(.name == \"$rebuilt\") | .digest // empty")"
  [[ "$actual_rebuilt" == "sha256:$rebuilt_sha" ]] || return 0
  [[ "$(git rev-parse "refs/tags/$old_tag^{commit}")" == da7f551fcf89a2c599c12747f6627dcae9ec1e58 ]] || {
    echo "::error::Unexpected source tag for archived $old_tag"; return 1;
  }
  actual_original="$(gh api "repos/$REPO/releases/tags/$old_tag" --jq ".assets[] | select(.name == \"$original\") | .digest // empty")"
  [[ "$actual_original" == "sha256:$original_sha" ]] || {
    echo "::error::Original v0.2.0 binary does not match the historical checksum"; return 1;
  }
  # Both binaries are distinct; retain the later rebuild explicitly as an
  # additional historical file rather than silently deleting it.
  mkdir -p "$WORK/restore-v020"
  printf '%s  %s\n%s  %s\n' "$original_sha" "$original" "$rebuilt_sha" "$rebuilt" > "$WORK/restore-v020/SHA256SUMS.txt"
  wanted_sum="sha256:$(sha256sum "$WORK/restore-v020/SHA256SUMS.txt" | cut -d ' ' -f 1)"
  current_sum="$(gh api "repos/$REPO/releases/tags/$old_tag" --jq '.assets[] | select(.name == "SHA256SUMS.txt") | .digest // empty')"
  if [[ "$current_sum" != "$wanted_sum" ]]; then
    gh release upload "$old_tag" "$WORK/restore-v020/SHA256SUMS.txt" --repo "$REPO" --clobber
  fi
  python3 - "$WORK/restore-v020/notes.md" "$WORK/restore-v020/SHA256SUMS.txt" <<'PY'
import re
import sys
from pathlib import Path
notes, sums = map(Path, sys.argv[1:])
changelog = Path("CHANGELOG.md").read_text(encoding="utf-8")
m = re.search(r"^##\s+\[?v?0\.2\.0\]?[^\n]*\n(.*?)(?=^##\s+|\Z)", changelog, re.M | re.S)
changes = m.group(1).strip() if m else ""
notes.write_text(
    "## Fire Emblem Companion v0.2.0\n\n"
    "- **原始发布**：0.2.0-da7f551（commit da7f551），正式签名 APK，原始文件完整保留。\n"
    "- **推荐下载**：fireemblem-companion-0.2.0-da7f551-release.apk。\n"
    "- **补充文件**：fireemblem-companion-0.2.0-release.apk 为历史 Tag 恢复时自动触发的额外构建，并非新功能版本。\n"
    "- **自动化校验**：核心单元测试与 Android Lint 通过。\n"
    "- **离线资料**：《万缕千丝》、《风花雪月》、《Engage》SQLite、世界地图与 WebP 立绘。\n\n"
    "### 本版更新\n\n" + changes + "\n\n"
    "### 安装包 SHA-256 校验\n\n" + chr(96)*3 + "text\n"
    + sums.read_text(encoding="utf-8").strip() + "\n" + chr(96)*3 + "\n",
    encoding="utf-8",
)
PY
  gh release view "$old_tag" --repo "$REPO" --json body --jq .body > "$WORK/restore-v020/previous-notes.md"
  if ! cmp -s "$WORK/restore-v020/notes.md" "$WORK/restore-v020/previous-notes.md"; then
    gh release edit "$old_tag" --repo "$REPO" --notes-file "$WORK/restore-v020/notes.md" --latest=false
  fi
  echo "Verified original v0.2.0 APK and restored historical release metadata."
}

if [[ "$TAG" != v0.2.0 ]]; then
  restore_legacy_metadata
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
  # Do not re-upload already identical files on every reconciliation.
  for file in "$APK" "$SUM"; do
    filename="$(basename "$file")"
    local_digest="sha256:$(sha256sum "$file" | cut -d ' ' -f 1)"
    remote_digest="$(gh api "repos/$REPO/releases/tags/latest" --jq ".assets[] | select(.name == \"$filename\") | .digest // empty")"
    if [[ "$local_digest" != "$remote_digest" ]]; then
      gh release upload latest "$file" --repo "$REPO" --clobber
    fi
  done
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
# Recheck the highest published version before changing the canonical flag.
CURRENT_HIGHEST="$(highest_published_version)"
if [[ "$CURRENT_HIGHEST" != "$TAG" ]]; then
  echo "::error::A newer release ($CURRENT_HIGHEST) appeared; refusing to mark $TAG latest."
  exit 1
fi
gh release edit "$TAG" --repo "$REPO" --latest
OFFICIAL_LATEST="$(gh api "repos/$REPO/releases/latest" --jq .tag_name)"
[[ "$OFFICIAL_LATEST" == "$TAG" ]] || { echo "::error::Latest flag verification failed"; exit 1; }
if [[ "$KEEP_LEGACY" == true || "$TAG_SYNC_FAILED" == true ]]; then
  echo "::error::Latest APK is available, but historical archive or tag synchronization is incomplete."
  exit 1
fi
echo "latest now mirrors $TAG; historical APK archives verified."
