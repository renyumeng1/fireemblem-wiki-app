#!/usr/bin/env python3
"""Cache original JP/official EN support-bank text, excluding fan rewrites."""
from __future__ import annotations

import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
from pathlib import Path
import re

from fetch_engage_supports_zh import download, git_blob_sha

REPOSITORY = "rsc-pl/Fire-Emblem-Fortune-Weave-Unburger"
REVISION = "994d45603c056ca8a9a883827f51092382e87f3c"
LANGUAGES = (("jp", "ja", "日语原文"), ("official_en", "en", "官方英语"))
DISPLAY_ROLES = {"SPOKEN": "speech", "CHOICE": "choice"}


def parse_bank(raw: bytes) -> dict:
    data = json.loads(raw.decode("utf-8-sig"))
    if data.get("schema_version") != 1 or not isinstance(data.get("records"), list):
        raise ValueError("Unsupported original support-bank schema")
    records = sorted(data["records"], key=lambda r: r["context"]["source_sequence"])
    displayable = [record for record in records if record["context"]["dialogue_role"] in DISPLAY_ROLES]
    spoken = [record for record in displayable if record["context"]["dialogue_role"] == "SPOKEN"]
    identities = sorted({
        record["context"]["speaker"]["entity_id"] for record in spoken
        if record["context"]["speaker"]["entity_id"]
    })
    transcripts = []
    for field, tag, label in LANGUAGES:
        groups: dict[str, dict] = {}
        for record in displayable:
            text = record["text"].get(field)
            if not text or not text.strip():
                continue
            context = record["context"]
            group = context["authored_group"]
            match = re.search(r"_([CBAS])$", group or "")
            if not match:
                raise ValueError(f"Unsupported original support group: {group}")
            conversation = groups.setdefault(group, {"rank": match.group(1), "source_group": group, "lines": []})
            conversation["lines"].append({
                "kind": DISPLAY_ROLES[context["dialogue_role"]],
                "speaker_source_id": context["speaker"]["entity_id"],
                "t": text.strip(),
                "source_key": record["source"]["label"],
                "source_sequence": context["source_sequence"],
                "branch_tag": context.get("branch_tag"),
                "branch_option": context.get("branch_option"),
                "branch_phase": context.get("branch_phase"),
                "original_bank_sha256": record["source"].get(
                    "jp_source_sha256" if field == "jp" else "official_en_source_sha256",
                ),
            })
        if groups:
            transcripts.append({
                "language_tag": tag,
                "language_label": label,
                "conversations": list(groups.values()),
            })
    return {
        "speaker_source_ids": identities,
        "source_role_counts": {
            role: sum(record["context"]["dialogue_role"] == role for record in records)
            for role in DISPLAY_ROLES
        },
        "transcripts": transcripts,
    }


def fetch(output: Path, cache: Path, revision: str = REVISION, workers: int = 4) -> dict:
    cache.mkdir(parents=True, exist_ok=True)
    tree_file = cache / f"tree-{revision}.json"
    if not tree_file.exists():
        tree_file.write_bytes(download(
            f"https://api.github.com/repos/{REPOSITORY}/git/trees/{revision}?recursive=1",
        ))
    tree = json.loads(tree_file.read_text(encoding="utf-8"))
    if tree.get("truncated"):
        raise ValueError("Truncated source tree")
    files = [entry for entry in tree["tree"] if entry["type"] == "blob"
             and entry["path"].startswith("translations/supports/") and entry["path"].endswith(".json")]
    if revision == REVISION and len(files) != 239:
        raise ValueError(f"Pinned source must contain 239 support banks, got {len(files)}")

    def get(entry: dict) -> dict:
        local = cache / entry["path"]
        raw = local.read_bytes() if local.exists() else b""
        if git_blob_sha(raw) != entry["sha"]:
            raw = download(f"https://raw.githubusercontent.com/{REPOSITORY}/{revision}/{entry['path']}")
            if git_blob_sha(raw) != entry["sha"]:
                raise ValueError(f"Original support Git blob hash mismatch: {entry['path']}")
            local.parent.mkdir(parents=True, exist_ok=True)
            local.write_bytes(raw)
        return {
            "source_path": entry["path"],
            "source_sha256": hashlib.sha256(raw).hexdigest(),
            "source_url": f"https://github.com/{REPOSITORY}/blob/{revision}/{entry['path']}",
            "source_title": "Fortune's Weave original game text / Unburger source comparison",
            "source_revision": revision,
            **parse_bank(raw),
        }

    with ThreadPoolExecutor(max_workers=max(1, min(workers, 8))) as pool:
        banks = list(pool.map(get, files))
    payload = {
        "schema_version": 1,
        "source_repository": f"https://github.com/{REPOSITORY}",
        "source_revision": revision,
        "coverage": {
            "support_banks": len(banks),
            "speaker_counts": sorted({len(bank["speaker_source_ids"]) for bank in banks}),
            "transcript_languages": ["ja", "en"],
            "rank_conversations": sum(len(t["conversations"]) for bank in banks for t in bank["transcripts"]),
            "dialogue_lines": sum(len(c["lines"]) for bank in banks for t in bank["transcripts"] for c in t["conversations"]),
            "speech_lines": sum(
                line.get("kind") == "speech"
                for bank in banks for t in bank["transcripts"] for c in t["conversations"] for line in c["lines"]
            ),
            "choice_lines": sum(
                line.get("kind") == "choice"
                for bank in banks for t in bank["transcripts"] for c in t["conversations"] for line in c["lines"]
            ),
            "source_role_counts": {
                role: sum(bank["source_role_counts"][role] for bank in banks)
                for role in DISPLAY_ROLES
            },
        },
        "banks": sorted(banks, key=lambda bank: bank["source_path"]),
    }
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return payload


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=Path("data/games/fortunes-weave/sources/extracts/support-transcripts.json"))
    parser.add_argument("--cache", type=Path, default=Path("data/games/fortunes-weave/sources/cache/support-transcripts"))
    parser.add_argument("--revision", default=REVISION)
    parser.add_argument("--workers", type=int, default=4)
    args = parser.parse_args()
    result = fetch(args.output, args.cache, args.revision, args.workers)
    print(json.dumps(result["coverage"], ensure_ascii=False))


if __name__ == "__main__":
    main()
