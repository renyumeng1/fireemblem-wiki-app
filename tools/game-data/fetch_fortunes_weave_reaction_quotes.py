#!/usr/bin/env python3
"""Extract official JP + official_en Meal & Gift reaction lines for Fortune's Weave from pinned Unburger."""
from __future__ import annotations

import hashlib
import json
from pathlib import Path
import urllib.request

from prepare_support_transcripts import _clean_text, _buddy_people

REPO_ROOT = Path(__file__).resolve().parents[2]
FW_REPO = "rsc-pl/Fire-Emblem-Fortune-Weave-Unburger"
FW_REV = "994d45603c056ca8a9a883827f51092382e87f3c"
BUDDY_RULES = REPO_ROOT / "core-domain" / "src" / "main" / "resources" / "buddy" / "rules-v1.json"
OUT_PATH = REPO_ROOT / "data" / "games" / "fortunes-weave" / "sources" / "extracts" / "reaction-quotes.json"
USER_AGENT = "FireEmblemCompanionDataBuilder/1.0 (+offline-companion-app)"

GIFT_KIND_LABELS: dict[str, tuple[str, str]] = {
    "MORE": ("liked", "喜欢礼物"),
    "NORMAL": ("neutral", "普通礼物"),
    "LESS": ("disliked", "不太喜欢"),
    "BIRTHDAY": ("birthday", "生日赠礼"),
}


def _download_bytes(rel_path: str) -> bytes:
    url = f"https://raw.githubusercontent.com/{FW_REPO}/{FW_REV}/{rel_path}"
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=30) as resp:
        return resp.read()


def extract_fw_reaction_quotes(buddy_rules_path: Path = BUDDY_RULES) -> dict:
    people_by_source_id, _ = _buddy_people(buddy_rules_path)
    meal_rel = "translations/other/system-voice/Meal.json"
    gift_rel = "translations/other/gift-reaction/GiftReaction.json"
    meal_raw = _download_bytes(meal_rel)
    gift_raw = _download_bytes(gift_rel)

    meal_records = json.loads(meal_raw.decode("utf-8")).get("records", [])
    gift_records = json.loads(gift_raw.decode("utf-8")).get("records", [])

    quotes: list[dict] = []
    for rec in meal_records:
        sp_id = rec.get("context", {}).get("speaker", {}).get("entity_id") or ""
        if not sp_id:
            continue
        jp = _clean_text(rec.get("text", {}).get("jp") or "")
        en = _clean_text(rec.get("text", {}).get("official_en") or "")
        if not jp and not en:
            continue
        speaker_name = people_by_source_id.get(sp_id, sp_id)
        quotes.append({
            "kind": "dining",
            "reaction_key": "meal_voice",
            "label": "共餐感想",
            "speaker": speaker_name,
            "speaker_source_id": sp_id,
            "text_jp": jp,
            "text_en": en,
            "source_key": rec.get("source", {}).get("label", ""),
        })

    for rec in gift_records:
        sp_id = rec.get("context", {}).get("speaker", {}).get("entity_id") or ""
        if not sp_id:
            continue
        raw_jp = rec.get("text", {}).get("jp") or ""
        if "<#CTRL:" in raw_jp:
            continue
        jp = _clean_text(raw_jp)
        en = _clean_text(rec.get("text", {}).get("official_en") or "")
        if not jp and not en:
            continue
        lbl = rec.get("source", {}).get("label", "")
        rkey, rlabel = next(
            (v for tag, v in GIFT_KIND_LABELS.items() if f"_{tag}_" in lbl),
            ("gift_voice", "赠礼感言"),
        )
        speaker_name = people_by_source_id.get(sp_id, sp_id)
        quotes.append({
            "kind": "gift",
            "reaction_key": rkey,
            "label": rlabel,
            "speaker": speaker_name,
            "speaker_source_id": sp_id,
            "text_jp": jp,
            "text_en": en,
            "source_key": lbl,
        })

    return {
        "schema_version": 1,
        "game_id": "fortunes-weave",
        "source_title": "《万缕千丝》日文 / 官方英文语音文本（Unburger档案）",
        "source_url": f"https://github.com/{FW_REPO}/tree/{FW_REV}/translations/other",
        "source_revision": FW_REV,
        "source_sha256": {
            "Meal.json": hashlib.sha256(meal_raw).hexdigest(),
            "GiftReaction.json": hashlib.sha256(gift_raw).hexdigest(),
        },
        "coverage": {
            "total": len(quotes),
            "dining": sum(1 for q in quotes if q["kind"] == "dining"),
            "gift": sum(1 for q in quotes if q["kind"] == "gift"),
            "resolved_speakers": len({q["speaker"] for q in quotes if q["speaker"] in set(people_by_source_id.values())}),
        },
        "quotes": quotes,
    }


def main() -> None:
    if not BUDDY_RULES.is_file():
        # Fallback if moved or generated from data/prebuilt-assets
        fallback = REPO_ROOT / "data" / "prebuilt-assets" / "wiki" / "buddy_rules.json"
        if not fallback.is_file():
            # Read people directly from data/prebuilt-assets/wiki/content.db or prepare_support_transcripts path
            import sqlite3
            db = REPO_ROOT / "data" / "prebuilt-assets" / "wiki" / "content.db"
            raise FileNotFoundError(f"Missing buddy_rules.json at {BUDDY_RULES}")
    payload = extract_fw_reaction_quotes(BUDDY_RULES)
    OUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OUT_PATH.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(payload["coverage"], ensure_ascii=False))


if __name__ == "__main__":
    main()
