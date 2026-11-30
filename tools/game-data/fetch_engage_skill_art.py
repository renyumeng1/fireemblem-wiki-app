from __future__ import annotations

import argparse
from concurrent.futures import ThreadPoolExecutor
from contextlib import closing
import csv
import hashlib
import io
import json
from pathlib import Path
import re
import sqlite3
import urllib.parse
import urllib.request

from PIL import Image

USER_AGENT = "FireEmblemCompanionResearch/1.0 (original skill sprite attribution)"
WIKI_API = "https://fireemblemwiki.org/w/api.php"


def download(url: str) -> bytes:
    request = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(request, timeout=45) as response:
        return response.read()


def sha256(raw: bytes) -> str:
    return hashlib.sha256(raw).hexdigest()


def fetch_native_skill_art(game_root: Path, mapping_path: Path) -> dict:
    mapping_bytes = mapping_path.read_bytes()
    mapping = json.loads(mapping_bytes)
    if mapping.get("schema_version") != 1 or mapping.get("game_id") != "engage":
        raise ValueError("Unsupported exact Engage skill icon mapping")
    skills = mapping["skills"]
    if len({row["entry_id"] for row in skills}) != len(skills):
        raise ValueError("Duplicate exact skill entry identity")
    evidence_dir = game_root / "sources" / "native-skill-art"
    evidence_dir.mkdir(parents=True, exist_ok=True)
    translation_rows = {}
    revision = mapping["translation_revision"]
    for language, source_path in {
        "zh-CN": "cn/cnch/csv/Skill.csv", "en-US": "us/usen/csv/Skill.csv",
    }.items():
        url = f"https://raw.githubusercontent.com/{mapping['translation_repository']}/{revision}/fe_assets_message/{source_path}"
        raw = download(url)
        if sha256(raw) != mapping["translation_sha256"][language]:
            raise ValueError(f"Pinned official skill translation hash changed: {language}")
        (evidence_dir / f"Skill-{language}.csv").write_bytes(raw)
        translation_rows[language] = {
            row["key"]: row["text"].strip("[]")
            for row in csv.DictReader(io.StringIO(raw.decode("utf-8-sig")))
        }

    wiki_query = urllib.parse.urlencode({
        "action": "query", "prop": "revisions", "rvprop": "ids|content", "rvslots": "main",
        "revids": mapping["source_wiki_revision"], "format": "json", "formatversion": "2",
    })
    wiki_raw = download(f"{WIKI_API}?{wiki_query}")
    (evidence_dir / "skill-index.json").write_bytes(wiki_raw)
    wiki_page = json.loads(wiki_raw)["query"]["pages"][0]
    wiki_revision = wiki_page["revisions"][0]
    if (wiki_revision["revid"] != mapping["source_wiki_revision"]
            or wiki_page["title"] != mapping["source_wiki_page"]):
        raise ValueError("Pinned original-skill index identity changed")
    wiki_text = wiki_revision["slots"]["main"]["content"]
    wiki_blocks = re.split(r"\n\|-", wiki_text)
    with closing(sqlite3.connect(
        f"{(game_root / 'database' / 'content.db').resolve().as_uri()}?mode=ro", uri=True,
    )) as connection:
        for skill in skills:
            actual = connection.execute(
                "SELECT title FROM content_entries WHERE id=? AND category_id='skills'", (skill["entry_id"],),
            ).fetchall()
            if actual != [(skill["name_zh"],)]:
                raise ValueError(f"Exact game skill identity changed: {skill['entry_id']}")
            source_key = skill.get("translation_key")
            if source_key:
                if (translation_rows["zh-CN"].get(source_key) != skill["name_zh"]
                        or translation_rows["en-US"].get(source_key) != skill["name_en"]):
                    raise ValueError(f"Official localized skill identity differs: {skill['name_zh']}")
            file_markup = "File:" + skill["wiki_file"].replace("_", " ")
            evidence_blocks = [block for block in wiki_blocks if file_markup.casefold() in block.casefold()]
            if len(evidence_blocks) != 1 or skill["wiki_title"] not in evidence_blocks[0]:
                raise ValueError(f"Wiki sprite is not uniquely bound to its skill: {skill['name_en']}")
            owner = skill.get("wiki_owner")
            if owner and owner.split(" (")[0] not in evidence_blocks[0]:
                raise ValueError(f"DLC source sprite owner differs: {skill['name_en']}")

    image_info = {}
    for offset in range(0, len(skills), 40):
        query = urllib.parse.urlencode({
            "action": "query", "prop": "imageinfo", "iiprop": "url|size|sha1|timestamp",
            "titles": "|".join("File:" + item["wiki_file"] for item in skills[offset:offset + 40]),
            "format": "json", "formatversion": "2",
        })
        raw = download(f"{WIKI_API}?{query}")
        (evidence_dir / f"image-info-{offset // 40 + 1}.json").write_bytes(raw)
        for page in json.loads(raw)["query"]["pages"]:
            info = page.get("imageinfo", [])
            if len(info) != 1:
                raise ValueError(f"Original skill sprite is unavailable: {page['title']}")
            image_info[page["title"].removeprefix("File:").replace(" ", "_")] = info[0]

    def acquire(skill: dict) -> dict:
        info = image_info[skill["wiki_file"]]
        filename = re.sub(r"[^A-Za-z0-9._+-]+", "_", skill["wiki_file"])
        relative_file = f"assets/original/native-skills/{filename}"
        path = game_root / relative_file
        raw = path.read_bytes() if path.is_file() else b""
        if hashlib.sha1(raw).hexdigest() != info["sha1"]:
            raw = download(info["url"])
        if hashlib.sha1(raw).hexdigest() != info["sha1"]:
            raise ValueError(f"Wiki original sprite integrity check failed: {skill['name_en']}")
        with Image.open(io.BytesIO(raw)) as image:
            width, height = image.size
            image.verify()
        if (width, height) != (info["width"], info["height"]):
            raise ValueError(f"Original sprite dimensions differ: {skill['name_en']}")
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(raw)
        return {
            **skill, "original_file": relative_file, "sha256": sha256(raw), "bytes": len(raw),
            "width": width, "height": height, "source_url": info["url"],
            "source_page": info["descriptionurl"], "source_file_sha1": info["sha1"],
            "source_file_timestamp": info["timestamp"], "rights_status": "personal_use_only",
        }

    with ThreadPoolExecutor(max_workers=4) as executor:
        artwork = list(executor.map(acquire, skills))
    manifest = {
        "schema_version": 1, "game_id": "engage", "mapping_sha256": sha256(mapping_bytes),
        "source_wiki_page": mapping["source_wiki_page"],
        "source_wiki_revision": mapping["source_wiki_revision"], "source_wiki_sha256": sha256(wiki_raw),
        "translation_revision": revision, "translation_sha256": mapping["translation_sha256"],
        "artwork": artwork,
    }
    destination = game_root / "sources" / "extracts" / "native-skill-art.json"
    destination.parent.mkdir(parents=True, exist_ok=True)
    destination.write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return manifest


def main() -> None:
    parser = argparse.ArgumentParser(description="Acquire exact original Engage character skill sprites")
    parser.add_argument("--game-root", type=Path, default=Path("data/games/engage"))
    parser.add_argument("--mapping", type=Path, default=Path(__file__).with_name("engage-character-skill-icons.json"))
    args = parser.parse_args()
    result = fetch_native_skill_art(args.game_root, args.mapping)
    print(f"Verified {len(result['artwork'])} exact native character skill sprites")


if __name__ == "__main__":
    main()
