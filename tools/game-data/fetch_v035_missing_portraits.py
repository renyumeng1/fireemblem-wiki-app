#!/usr/bin/env python3
"""Acquire pinned official portrait artwork for missing Engage DLC & Three Houses speakers."""
from __future__ import annotations

import hashlib
import io
import json
from pathlib import Path
import urllib.parse
import urllib.request

from PIL import Image

REPO_ROOT = Path(__file__).resolve().parents[2]
USER_AGENT = "FireEmblemCompanionResearch/1.0 (character portrait verification)"
WIKI_API = "https://fireemblemwiki.org/w/api.php"


def _download(url: str) -> bytes:
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(request, timeout=45) as response:
        return response.read()


def _sha256(raw: bytes) -> str:
    return hashlib.sha256(raw).hexdigest()


def _query_image_info(wiki_files: list[str]) -> dict[str, dict]:
    params = urllib.parse.urlencode({
        "action": "query",
        "prop": "imageinfo",
        "iiprop": "url|size|sha1|timestamp",
        "titles": "|".join(f"File:{name}" for name in wiki_files),
        "format": "json",
        "formatversion": "2",
    })
    payload = json.loads(_download(f"{WIKI_API}?{params}").decode("utf-8"))
    result: dict[str, dict] = {}
    for page in payload.get("query", {}).get("pages", []):
        infos = page.get("imageinfo", [])
        if len(infos) != 1:
            raise ValueError(f"Wiki portrait missing or unavailable: {page.get('title')}")
        key = page["title"].removeprefix("File:").replace(" ", "_")
        result[key] = infos[0]
    return result


def _fetch_verified_file(wiki_file: str, info: dict, dest_path: Path) -> dict:
    raw = dest_path.read_bytes() if dest_path.is_file() else b""
    if hashlib.sha1(raw).hexdigest() != info["sha1"]:
        raw = _download(info["url"])
    if hashlib.sha1(raw).hexdigest() != info["sha1"]:
        raise ValueError(f"Wiki portrait SHA-1 verification failed: {wiki_file}")
    with Image.open(io.BytesIO(raw)) as img:
        width, height = img.size
        img.verify()
    if (width, height) != (info["width"], info["height"]):
        raise ValueError(f"Wiki portrait dimensions differ for {wiki_file}: {(width, height)} != {(info['width'], info['height'])}")
    dest_path.parent.mkdir(parents=True, exist_ok=True)
    dest_path.write_bytes(raw)
    return {
        "sha256": _sha256(raw),
        "bytes": len(raw),
        "width": width,
        "height": height,
        "source_url": info["url"],
        "source_page": info["descriptionurl"],
        "source_file_sha1": info["sha1"],
        "source_file_timestamp": info["timestamp"],
        "rights_status": "personal_use_only",
    }


def fetch_engage_dlc_portraits(game_root: Path) -> dict:
    targets = [
        {
            "entry_id": "characters:9a4e7560-f938-58ac-8d3e-ed3e996bfa58",
            "name_zh": "拉法尔",
            "name_en": "Rafal",
            "wiki_file": "FEE_Rafal_portrait.png",
        },
        {
            "entry_id": "characters:f0691b5e-f76e-5985-b98a-a5ea595de6d9",
            "name_zh": "爱尔",
            "name_en": "Nel",
            "wiki_file": "FEE_Nel_portrait.png",
        },
    ]
    infos = _query_image_info([t["wiki_file"] for t in targets])
    records = []
    for item in targets:
        rel_path = f"assets/original/wiki-portraits/{item['wiki_file']}"
        meta = _fetch_verified_file(item["wiki_file"], infos[item["wiki_file"]], game_root / rel_path)
        records.append({**item, "original_file": rel_path, **meta})
    manifest = {"schema_version": 1, "game_id": "engage", "artwork": records}
    out_path = game_root / "sources" / "extracts" / "native-portrait-art.json"
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return manifest


def fetch_three_houses_non_playable_portraits(game_root: Path) -> dict:
    wiki_file = "Portrait_gatekeeper_fe16a_cyl.png"
    infos = _query_image_info([wiki_file])
    gatekeeper_rel = f"assets/original/portraits/{wiki_file}"
    gatekeeper_meta = _fetch_verified_file(wiki_file, infos[wiki_file], game_root / gatekeeper_rel)

    local_specs = [
        ("actor:th:byleth-m", "贝雷特", "贝雷特（男）", "assets/original/portraits/78618_Byleth-M.png", "characters:fda81c8a-5965-574d-a6eb-7d8774d80e8e", "male"),
        ("actor:th:byleth-f", "贝雷丝", "贝雷丝（女）", "assets/original/portraits/78617_Byleth-F.png", "characters:fda81c8a-5965-574d-a6eb-7d8774d80e8e", "female"),
        ("actor:th:rhea", "蕾雅", "蕾雅", "assets/original/portraits/80396_Rhea Portrait.png", None, ""),
        ("actor:th:sothis", "苏谛斯", "苏谛斯", "assets/original/portraits/80257_Sothis portrait.png", None, ""),
        ("actor:th:death-knight", "死神骑士", "死神骑士", "assets/original/portraits/80872_Reaper Knight Portrait.png", "characters:765505fe-6ba2-54d6-b926-d8464ee37f94", "masked"),
        ("actor:th:flame-emperor", "炎帝", "炎帝", "assets/original/portraits/80870_Flame Emperor Portrait.png", None, ""),
    ]
    actors = []
    for actor_key, speaker_name, display_name, rel_path, entry_id, variant in local_specs:
        fp = game_root / rel_path
        if not fp.is_file():
            raise FileNotFoundError(f"Missing Three Houses portrait file: {fp}")
        with Image.open(fp) as img:
            w, h = img.size
        actors.append({
            "actor_key": actor_key,
            "speaker_name": speaker_name,
            "display_name": display_name,
            "entry_id": entry_id,
            "variant": variant,
            "original_file": rel_path,
            "sha256": _sha256(fp.read_bytes()),
            "width": w,
            "height": h,
            "source_url": "local-manifest:fire-emblem-fandom-images",
            "rights_status": "personal_use_only",
        })
    actors.append({
        "actor_key": "actor:th:gatekeeper",
        "speaker_name": "门卫",
        "display_name": "门卫",
        "entry_id": None,
        "variant": "",
        "original_file": gatekeeper_rel,
        **gatekeeper_meta,
    })
    manifest = {"schema_version": 1, "game_id": "three-houses", "actors": actors}
    out_path = game_root / "sources" / "extracts" / "non-playable-portraits.json"
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return manifest


def main() -> None:
    eg = fetch_engage_dlc_portraits(REPO_ROOT / "data" / "games" / "engage")
    th = fetch_three_houses_non_playable_portraits(REPO_ROOT / "data" / "games" / "three-houses")
    print(f"Verified Engage DLC portraits: {len(eg['artwork'])}; TH actor portraits: {len(th['actors'])}")


if __name__ == "__main__":
    main()
