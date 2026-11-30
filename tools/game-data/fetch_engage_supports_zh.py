#!/usr/bin/env python3
"""Cache and parse pinned original Simplified Chinese Engage support scripts."""
from __future__ import annotations

import argparse
from concurrent.futures import ThreadPoolExecutor
import csv
import hashlib
import io
import json
from pathlib import Path
import re
import time
import urllib.request

REVISION = "99677e4cad22b636bee4af5a3052003bed17c443"
REPOSITORY = "laqieer/FE17-DOC"
MESSAGE_DIRECTORY = "fe_assets_message/cn/cnch/csv/"
USER_AGENT = "FireEmblemCompanionData/0.3.3"
RANK_ORDER = {"C": 0, "B": 1, "A": 2, "S": 3}


def download(url: str) -> bytes:
    for attempt in range(3):
        try:
            request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
            with urllib.request.urlopen(request, timeout=40) as response:
                return response.read()
        except OSError:
            if attempt == 2:
                raise
            time.sleep(0.5 * (attempt + 1))
    raise AssertionError("unreachable")


def git_blob_sha(data: bytes) -> str:
    return hashlib.sha1(b"blob " + str(len(data)).encode() + b"\0" + data).hexdigest()


def parse_person_names(raw: bytes) -> dict[str, str]:
    rows = csv.DictReader(io.StringIO(raw.decode("utf-8-sig")))
    return {
        row["key"].removeprefix("MPID_"): row["text"].strip()
        for row in rows
        if re.fullmatch(r"MPID_[A-Za-z]+", row["key"])
    }


def parse_conversations(raw: bytes, *, female_protagonist: bool = False) -> list[dict]:
    rows = csv.DictReader(io.StringIO(raw.decode("utf-8-sig")))
    if rows.fieldnames != ["key", "text"]:
        raise ValueError(f"Unexpected support CSV columns: {rows.fieldnames}")
    grouped: dict[str, dict[int, dict]] = {}
    for row in rows:
        match = re.fullmatch(r"MID_RELIANCE_([CBAS])_#(\d+)(?:_(F))?", row["key"])
        if not match:
            raise ValueError(f"Unknown support message label: {row['key']}")
        if match.group(3) == "F" and not female_protagonist:
            continue
        speaker = ""
        speech: list[str] = []
        for line in row["text"].splitlines():
            line = line.strip()
            if not line or re.fullmatch(r"\[[^\]]+\].*\s+\d+", line):
                continue  # cast declarations are not spoken dialogue
            name = re.match(r"^\[([^\]]+)\](?:\s+兜あり)?$", line)
            if name:
                speaker = name.group(1)
            else:
                speech.append(line)
        if not speech:
            continue  # empty/actor-only slots contain no spoken text
        grouped.setdefault(match.group(1), {})[int(match.group(2))] = {
            "s": speaker, "t": "\n".join(speech), "source_key": row["key"],
        }
    return [
        {"rank": rank, "lines": [line for _, line in sorted(grouped[rank].items())]}
        for rank in sorted(grouped, key=RANK_ORDER.__getitem__)
    ]


def fetch(output: Path, cache: Path, revision: str = REVISION, workers: int = 4) -> dict:
    cache.mkdir(parents=True, exist_ok=True)
    tree_path = cache / f"tree-{revision}.json"
    if not tree_path.exists():
        tree_path.write_bytes(download(
            f"https://api.github.com/repos/{REPOSITORY}/git/trees/{revision}?recursive=1",
        ))
    tree = json.loads(tree_path.read_text(encoding="utf-8"))
    if tree.get("truncated"):
        raise ValueError("GitHub source tree was truncated")
    files = [
        item for item in tree["tree"]
        if item["type"] == "blob" and item["path"].startswith(MESSAGE_DIRECTORY)
        and (re.fullmatch(r"R_[A-Za-z]+_[A-Za-z]+\.csv", Path(item["path"]).name)
             or Path(item["path"]).name == "Person.csv")
    ]
    if revision == REVISION and len(files) != 209:
        raise ValueError(f"Pinned source must contain 208 support banks plus Person.csv, got {len(files)}")

    def get(item: dict) -> dict:
        file = cache / Path(item["path"]).name
        data = file.read_bytes() if file.exists() else b""
        if git_blob_sha(data) != item["sha"]:
            data = download(f"https://raw.githubusercontent.com/{REPOSITORY}/{revision}/{item['path']}")
            if git_blob_sha(data) != item["sha"]:
                raise ValueError(f"Source Git blob hash mismatch: {item['path']}")
            file.write_bytes(data)
        return {**item, "sha256": hashlib.sha256(data).hexdigest(), "local_file": file.name}

    with ThreadPoolExecutor(max_workers=max(1, min(workers, 8))) as pool:
        manifest = list(pool.map(get, files))
    names = parse_person_names((cache / "Person.csv").read_bytes())
    pairs = []
    for item in manifest:
        name = item["local_file"]
        if name == "Person.csv":
            continue
        first, second = Path(name).stem.removeprefix("R_").split("_")
        if first not in names or second not in names:
            raise ValueError(f"Unmapped original person identifier: {name}")
        pair = {
            "source_pair_id": Path(name).stem,
            "actors": [{"source_id": actor, "name_zh": names[actor]} for actor in (first, second)],
            "language_tag": "zh-CN",
            "language_label": "简体中文",
            "source_title": "Fire Emblem Engage original game text / FE17-DOC",
            "source_url": f"https://github.com/{REPOSITORY}/blob/{revision}/{item['path']}",
            "source_revision": revision,
            "source_sha256": item["sha256"],
            "conversations": parse_conversations((cache / name).read_bytes()),
        }
        if "Lueur" in (first, second):
            pair["female_conversations"] = parse_conversations((cache / name).read_bytes(), female_protagonist=True)
        pairs.append(pair)
    payload = {
        "schema_version": 1,
        "source_repository": f"https://github.com/{REPOSITORY}",
        "source_revision": revision,
        "language_tag": "zh-CN",
        "coverage": {
            "source_pairs": len(pairs),
            "rank_conversations": sum(len(pair["conversations"]) for pair in pairs),
            "spoken_lines": sum(len(conv["lines"]) for pair in pairs for conv in pair["conversations"]),
            "includes_dlc": False,
        },
        "pairs": sorted(pairs, key=lambda pair: pair["source_pair_id"]),
        "source_files": manifest,
    }
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return payload


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=Path("data/games/engage/sources/extracts/engage-supports-zh.json"))
    parser.add_argument("--cache", type=Path, default=Path("data/games/engage/sources/extracts/fe17-supports"))
    parser.add_argument("--revision", default=REVISION)
    parser.add_argument("--workers", type=int, default=4)
    args = parser.parse_args()
    result = fetch(args.output, args.cache, args.revision, args.workers)
    print(json.dumps(result["coverage"], ensure_ascii=False))


if __name__ == "__main__":
    main()
