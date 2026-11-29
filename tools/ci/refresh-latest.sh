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

if gh release view latest --repo "$REPO" >/dev/null 2>&1; then
  ALIAS_EXISTS=true
  OLD_ASSETS="$(gh release view latest --repo "$REPO" --json assets --jq '.assets[].name')"
  if grep -Eq '^fireemblem-companion-0\.2\.0(-.*)?\.apk$' <<< "$OLD_ASSETS" &&
     ! gh release view v0.2.0 --repo "$REPO" >/dev/null 2>&1; then
    # Archive the old binary before replacing the rolling alias. Create the
    # historical Git tag explicitly; the release API cannot always create a
    # tag at an old commit using GITHUB_TOKEN.
    gh release download latest --repo "$REPO" --dir "$WORK/legacy" --pattern 'fireemblem-companion-0.2.0*.apk' --pattern 'SHA256SUMS*.txt'
    OLD_COMMIT=da7f551fcf89a2c599c12747f6627dcae9ec1e58
    if [[ -f "$WORK/legacy/SHA256SUMS-v0.2.0.txt" ]]; then
      cp "$WORK/legacy/SHA256SUMS-v0.2.0.txt" "$WORK/legacy/SHA256SUMS.txt"
    fi
    (cd "$WORK/legacy" && sha256sum -c SHA256SUMS.txt)
    if [[ "$(git rev-parse 'refs/tags/latest^{commit}')" == "$OLD_COMMIT" ]]; then
      gh release view latest --repo "$REPO" --json body --jq .body > "$WORK/legacy-notes.md"
    else
      printf 'Archived Fire Emblem Companion v0.2.0 (commit %s).\n' "$OLD_COMMIT" > "$WORK/legacy-notes.md"
    fi
    mapfile -t LEGACY_FILES < <(find "$WORK/legacy" -maxdepth 1 -type f \( -name '*.apk' -o -name 'SHA256SUMS.txt' \))
    archive_legacy() {
      if git rev-parse -q --verify refs/tags/v0.2.0 >/dev/null; then
        [[ "$(git rev-parse 'refs/tags/v0.2.0^{commit}')" == "$OLD_COMMIT" ]] || return 1
      else
        git tag v0.2.0 "$OLD_COMMIT" || return 1
        git push origin refs/tags/v0.2.0 || return 1
      fi
      gh release create v0.2.0 "${LEGACY_FILES[@]}" \
        --repo "$REPO" --verify-tag --latest=false \
        --title 'Fire Emblem Companion v0.2.0' --notes-file "$WORK/legacy-notes.md"
    }
    if ! archive_legacy; then
      # Historical archive failure must not block latest. Keep the old binary
      # and its checksum available if a separate version could not be created.
      KEEP_LEGACY=true
      echo "::warning::Could not create historical v0.2.0 release; keeping its APK in latest."
      if [[ -f "$WORK/legacy/SHA256SUMS.txt" && ! -f "$WORK/legacy/SHA256SUMS-v0.2.0.txt" ]]; then
        cp "$WORK/legacy/SHA256SUMS.txt" "$WORK/legacy/SHA256SUMS-v0.2.0.txt"
        gh release upload latest "$WORK/legacy/SHA256SUMS-v0.2.0.txt" --repo "$REPO" --clobber
      fi
      printf '\n> 历史 v0.2.0 APK 暂时保留；当前版本请下载 %s。\n' "$(basename "$APK")" >> "$NOTES"
    fi
  fi
fi

if [[ "$ALIAS_EXISTS" == true ]]; then
  gh release upload latest "$APK" "$SUM" --repo "$REPO" --clobber
  gh release edit latest --repo "$REPO" --title "Fire Emblem Companion Latest ($TAG)" --notes-file "$NOTES" --latest=false
else
  # Create the tag through Git before asking the release API to use it.
  if ! git rev-parse -q --verify refs/tags/latest >/dev/null; then
    git tag latest "$TARGET"
    git push origin refs/tags/latest
  fi
  gh release create latest "$APK" "$SUM" --repo "$REPO" --verify-tag \
    --title "Fire Emblem Companion Latest ($TAG)" --notes-file "$NOTES" --latest=false
fi

# Only latest is a mutable tag; all numbered releases remain unchanged.
git tag -f latest "$TARGET"
if ! git push -f origin refs/tags/latest; then
  echo "::warning::GitHub denied moving the legacy latest Git tag; the release title, notes and APK are already updated. Use /releases/latest for the canonical version."
fi

# Remove stale APKs only after the current APK is safely uploaded. If the
# historical archive failed, do not delete the sole copy of the old binary.
while IFS= read -r asset; do
  if [[ "$asset" == *.apk && "$asset" != "$(basename "$APK")" ]]; then
    if [[ "$KEEP_LEGACY" == true && "$asset" =~ ^fireemblem-companion-0\.2\.0(-.*)?\.apk$ ]]; then
      continue
    fi
    gh release delete-asset latest "$asset" --repo "$REPO" --yes
  fi
done < <(gh release view latest --repo "$REPO" --json assets --jq '.assets[].name')
echo "latest now mirrors $TAG"
