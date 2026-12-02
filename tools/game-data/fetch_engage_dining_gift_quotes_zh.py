#!/usr/bin/env python3
"""Extract official Simplified Chinese Engage Dining & Gift reaction quotes from pinned FE17-DOC."""
from __future__ import annotations

import csv
import hashlib
import io
import json
from pathlib import Path
import re
import urllib.request

REPO_ROOT = Path(__file__).resolve().parents[2]
FE17_DOC_REPO = "laqieer/FE17-DOC"
FE17_DOC_REV = "99677e4cad22b636bee4af5a3052003bed17c443"
OUT_PATH = REPO_ROOT / "data" / "games" / "engage" / "sources" / "extracts" / "engage-dining-gift-quotes-zh.json"
USER_AGENT = "FireEmblemCompanionDataBuilder/1.0 (+offline-companion-app)"

# FE17-DOC CSV filename prefixes -> official character English display matching Engage pack `title_en`
FE17_ACTOR_CODES: dict[str, tuple[str, str]] = {
    "Alfred": ("A", "阿尔弗雷德"),
    "Anna": ("Anna", "安娜"),
    "Bonet": ("Bonet", "波聂"),
    "Boucheron": ("Boucheron", "布修隆"),
    "Celine": ("Celine", "锡莉奴"),
    "Chloe": ("Chloe", "克萝艾"),
    "Citrinica": ("Citrinica", "希特丽妮卡"),
    "Clan": ("Clan", "柯岚"),
    "Diamand": ("Diamand", "帝亚曼德"),
    "Etie": ("Etie", "艾媞耶"),
    "Fogato": ("Fogato", "佛贾特"),
    "Fram": ("Fram", "芙岚"),
    "Goldmary": ("Goldmary", "戈尔德玛莉"),
    "Hortensia": ("Hortensia", "奥尔坦希亚"),
    "Ivy": ("Ivy", "艾比"),
    "Jade": ("Jade", "洁德"),
    "Jean": ("Jean", "贾恩"),
    "Kagetsu": ("Kagetsu", "花月"),
    "Lapis": ("Lapis", "菈琵思"),
    "Linden": ("Linden", "霖丹"),
    "Louis": ("Louis", "路易"),
    "Mauve": ("Mauve", "莫布"),
    "Merin": ("Merin", "玫琳"),
    "Misutira": ("Misutira", "蜜丝提拉"),
    "Pandoro": ("Pandoro", "庞德罗"),
    "Panetone": ("Panetone", "帕涅托涅"),
    "Rosado": ("Rosado", "罗萨德"),
    "Saphir": ("Saphir", "札菲亚"),
    "Seadas": ("Seadas", "赛安达斯"),
    "Staluke": ("Staluke", "史塔卢克"),
    "Umber": ("Umber", "安巴"),
    "Vandre": ("Vandre", "凡德雷"),
    "Veyre": ("Veyre", "贝珥"),
    "Yunaka": ("Yunaka", "尤娜卡"),
    "Zelkova": ("Zelkova", "杰尔科巴"),
}

GIFT_SUFFIX_LABELS: dict[str, tuple[str, str]] = {
    "Gift_Good": ("liked", "喜欢礼物"),
    "Gift_Normal": ("neutral", "普通礼物"),
    "Gift_Bad": ("disliked", "不喜欢礼物"),
    "Gift_Bad_2": ("disliked_manure", "收到马粪"),
    "Gift_RelianceS": ("birthday", "生日礼物"),
    "Cook": ("cook_duty", "担任主厨"),
}

DINNER_SUFFIX_LABELS: dict[str, tuple[str, str]] = {
    "A": ("great", "非常美味（S/A）"),
    "B": ("alright", "味道不错"),
    "C": ("awful", "翻车难吃"),
    "Before": ("before", "开饭闲聊"),
    "After": ("after", "饭后感言"),
}

_META_LINE = re.compile(
    r"^(?:\[[^\]]+\](?:\s+[A-Za-z0-9_]+)?|"
    r"Smile|Relax|Pain|Shy|Surprise|Angry|Sad|Serious|Think|Default|Normal|Laugh|Wink|Damage|Cry|Close|Status|StandBy)$"
)


def _download_raw(rel_path: str) -> bytes:
    url = f"https://raw.githubusercontent.com/{FE17_DOC_REPO}/{FE17_DOC_REV}/{rel_path}"
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=30) as resp:
        return resp.read()


def clean_fe17_dialogue(raw_text: str) -> str:
    kept: list[str] = []
    for line in raw_text.replace("\r\n", "\n").splitlines():
        stripped = line.strip()
        if not stripped or _META_LINE.match(stripped):
            continue
        # Remove control placeholders left for hero name before comma
        cleaned = re.sub(r"^\s*[，,]\s*", "", stripped).strip()
        if cleaned:
            kept.append(cleaned)
    return "\n".join(kept).strip()


def extract_engage_quotes() -> dict:
    hub_common_rel = "fe_assets_message/cn/cnch/csv/HubCommon.csv"
    hub_dinner_rel = "fe_assets_message/cn/cnch/csv/HubDinner.csv"
    common_bytes = _download_raw(hub_common_rel)
    dinner_bytes = _download_raw(hub_dinner_rel)

    by_actor: dict[str, dict] = {
        zh: {"name_zh": zh, "code": code, "dining_quotes": [], "gift_quotes": []}
        for code, (_, zh) in sorted(FE17_ACTOR_CODES.items())
    }

    for row in csv.DictReader(io.StringIO(common_bytes.decode("utf-8-sig"))):
        key = row.get("key", "")
        if not key.startswith("MID_HUB_"):
            continue
        rest = key.removeprefix("MID_HUB_")
        code, _, suffix = rest.partition("_")
        if code not in FE17_ACTOR_CODES or suffix not in GIFT_SUFFIX_LABELS:
            continue
        text = clean_fe17_dialogue(row.get("text", ""))
        if not text:
            continue
        rkey, label = GIFT_SUFFIX_LABELS[suffix]
        zh_name = FE17_ACTOR_CODES[code][1]
        kind = "cooking" if rkey == "cook_duty" else "gift"
        by_actor[zh_name]["gift_quotes"].append({
            "kind": kind,
            "reaction_key": rkey,
            "label": label,
            "speaker": zh_name,
            "text": text,
            "source_key": key,
        })

    for row in csv.DictReader(io.StringIO(dinner_bytes.decode("utf-8-sig"))):
        key = row.get("key", "")
        if not key.startswith("MID_HUB_Dinner_"):
            continue
        rest = key.removeprefix("MID_HUB_Dinner_")
        code, _, suffix = rest.partition("_")
        if code not in FE17_ACTOR_CODES or suffix not in DINNER_SUFFIX_LABELS:
            continue
        text = clean_fe17_dialogue(row.get("text", ""))
        if not text:
            continue
        rkey, label = DINNER_SUFFIX_LABELS[suffix]
        zh_name = FE17_ACTOR_CODES[code][1]
        by_actor[zh_name]["dining_quotes"].append({
            "kind": "dining",
            "reaction_key": rkey,
            "label": label,
            "speaker": zh_name,
            "text": text,
            "source_key": key,
        })

    actors = sorted(by_actor.values(), key=lambda x: x["code"])
    return {
        "schema_version": 1,
        "game_id": "engage",
        "source_title": "《Engage》简体中文原文（FE17-DOC 索拉涅尔档案）",
        "source_url": f"https://github.com/{FE17_DOC_REPO}/tree/{FE17_DOC_REV}/fe_assets_message/cn/cnch/csv",
        "source_revision": FE17_DOC_REV,
        "source_sha256": {
            "HubCommon.csv": hashlib.sha256(common_bytes).hexdigest(),
            "HubDinner.csv": hashlib.sha256(dinner_bytes).hexdigest(),
        },
        "coverage": {
            "characters": len(actors),
            "dining_quotes": sum(len(a["dining_quotes"]) for a in actors),
            "gift_quotes": sum(len(a["gift_quotes"]) for a in actors),
        },
        "characters": actors,
    }


def main() -> None:
    payload = extract_engage_quotes()
    OUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OUT_PATH.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(payload["coverage"], ensure_ascii=False))


if __name__ == "__main__":
    main()
