#!/usr/bin/env python3
"""Fetch Official Simplified Chinese Three Houses Dining Hall & Gift quotes from Fedatamine."""
from __future__ import annotations

from concurrent.futures import ThreadPoolExecutor
import json
from pathlib import Path
import re
from typing import Any

from bs4 import BeautifulSoup, Tag

from fetch_three_houses_academy_social_zh import (
    CHARACTER_SPECS,
    REPO_ROOT,
    active_pane,
    clean_ws,
    http_get,
)

OUT_PATH = (
    REPO_ROOT
    / "data"
    / "games"
    / "three-houses"
    / "sources"
    / "extracts"
    / "three-houses-dining-gift-quotes-zh.json"
)


def _strip_li_text(li: Tag) -> str:
    clone = BeautifulSoup(str(li), "lxml").li
    if clone is None:
        return ""
    for div in clone.select("div.listen"):
        div.decompose()
    return clean_ws(clone.get_text(" ", strip=True))


def parse_foods_page(soup: BeautifulSoup, self_short_zh: str) -> tuple[list[dict], list[dict]]:
    pane = active_pane(soup)
    solo_quotes: list[dict] = []
    pair_dialogues: list[dict] = []

    default_div = pane.select_one("#multiCollapseExampleDefault")
    if default_div is not None:
        for p_tag in default_div.select("p"):
            strong = p_tag.find("strong")
            if strong is None:
                continue
            label_raw = clean_ws(strong.get_text()).rstrip(":：")
            rkey, rlabel = {
                "Neutral": ("neutral", "普通料理"),
                "喜欢的东西": ("liked", "喜欢料理"),
                "讨厌的东西": ("disliked", "讨厌料理"),
            }.get(label_raw, ("dining", label_raw))
            ul = p_tag.find_next_sibling("ul")
            if ul is None:
                continue
            for li in ul.select("li"):
                txt = _strip_li_text(li)
                if txt:
                    solo_quotes.append({
                        "kind": "dining",
                        "reaction_key": rkey,
                        "label": rlabel,
                        "speaker": self_short_zh,
                        "text": txt,
                    })

    for trigger in pane.select("a.accordion-trigger"):
        title_el = trigger.select_one(".accordion-title")
        if title_el is None:
            continue
        partner_name = clean_ws(title_el.get_text())
        if not partner_name or partner_name == "Default":
            continue
        target_sel = trigger.get("href", "").strip()
        if not target_sel.startswith("#"):
            continue
        collapse = pane.select_one(target_sel)
        if collapse is None:
            continue
        for h5 in collapse.select("h5"):
            rank_label = clean_ws(h5.get_text())
            lines: list[dict[str, str]] = []
            # Fedatamine HTML places <p><div class="listen">...</div><strong>Speaker: </strong> text...</p>,
            # which lxml splits so <p></p><div class="listen"></div><strong>Speaker:</strong> NavigableString sit at sibling level!
            sib = h5.next_sibling
            while sib is not None:
                if isinstance(sib, Tag) and sib.name == "h5":
                    break
                if isinstance(sib, Tag) and sib.name == "strong":
                    spk = clean_ws(sib.get_text()).rstrip(":：")
                    parts: list[str] = []
                    txt_node = sib.next_sibling
                    while txt_node is not None:
                        if isinstance(txt_node, Tag):
                            if txt_node.name in ("p", "h5", "br", "strong", "div"):
                                break
                            parts.append(txt_node.get_text(" ", strip=True))
                        else:
                            parts.append(str(txt_node))
                        txt_node = txt_node.next_sibling
                    txt = clean_ws(" ".join(parts))
                    if txt:
                        lines.append({"s": spk or self_short_zh, "t": txt})
                elif isinstance(sib, Tag) and sib.name == "p":
                    strong_in_p = sib.find("strong")
                    if strong_in_p is not None:
                        clone = BeautifulSoup(str(sib), "lxml").p
                        if clone is not None:
                            for d in clone.select("div.listen"):
                                d.decompose()
                            spk_el = clone.find("strong")
                            spk = clean_ws(spk_el.get_text()).rstrip(":：") if spk_el else self_short_zh
                            if spk_el is not None:
                                spk_el.decompose()
                            txt = clean_ws(clone.get_text(" ", strip=True))
                            if txt:
                                lines.append({"s": spk, "t": txt})
                sib = sib.next_sibling
            if lines:
                pair_dialogues.append({
                    "kind": "dining_pair",
                    "reaction_key": f"pair_{rank_label}",
                    "label": f"与{partner_name}共餐（{rank_label}）",
                    "partner_name": partner_name,
                    "lines": lines,
                })

    return solo_quotes, pair_dialogues


def parse_gifts_page(soup: BeautifulSoup, self_short_zh: str) -> list[dict]:
    pane = active_pane(soup)
    quotes: list[dict] = []
    seen: set[tuple[str, str]] = set()
    label_map = {
        "预设": ("gift", "neutral", "普通礼物"),
        "喜欢的东西": ("gift", "liked", "喜欢礼物"),
        "讨厌的东西": ("gift", "disliked", "讨厌礼物"),
        "Owned": ("lost_item", "owned", "归还失物（本人）"),
        "Other": ("lost_item", "other", "归还失物（非本人）"),
    }
    for strong in pane.select("p > strong"):
        key_raw = clean_ws(strong.get_text()).rstrip(":：")
        if key_raw not in label_map:
            continue
        kind, rkey, rlabel = label_map[key_raw]
        p_tag = strong.parent
        ul = p_tag.find_next_sibling("ul") if p_tag else None
        if ul is None:
            continue
        for li in ul.select("li"):
            txt = _strip_li_text(li)
            if txt and (rkey, txt) not in seen:
                seen.add((rkey, txt))
                quotes.append({
                    "kind": kind,
                    "reaction_key": rkey,
                    "label": rlabel,
                    "speaker": self_short_zh,
                    "text": txt,
                })
    return quotes


def _fetch_one(spec: tuple[int, str, str, str, str, str, bool]) -> dict[str, Any]:
    cid, slug, sf_slug, short_zh, db_title, _, _ = spec
    base_zh = f"https://houses.fedatamine.com/zh-cn/characters/{cid}/{slug}"
    foods_soup = BeautifulSoup(http_get(f"{base_zh}/activities/foods", min_interval=0.05), "lxml")
    gifts_soup = BeautifulSoup(http_get(f"{base_zh}/activities/gifts", min_interval=0.05), "lxml")
    solo_dining, pair_dining = parse_foods_page(foods_soup, short_zh)
    gift_quotes = parse_gifts_page(gifts_soup, short_zh)
    return {
        "cid": cid,
        "slug": slug,
        "sf_slug": sf_slug,
        "short_name_zh": short_zh,
        "db_title": db_title,
        "dining_quotes": solo_dining,
        "dining_pair_dialogues": pair_dining,
        "gift_quotes": gift_quotes,
    }


def main() -> None:
    print(f"Fetching Fedatamine TH dining/gift quotes for {len(CHARACTER_SPECS)} characters...", flush=True)
    with ThreadPoolExecutor(max_workers=4) as executor:
        items = list(executor.map(_fetch_one, CHARACTER_SPECS))
    payload = {
        "schema_version": 1,
        "game_id": "three-houses",
        "source_title": "《风花雪月》简体中文官方对话（Fedatamine 数据档案）",
        "source_url": "https://houses.fedatamine.com/zh-cn/",
        "coverage": {
            "characters": len(items),
            "dining_quotes": sum(len(x["dining_quotes"]) for x in items),
            "dining_pair_dialogues": sum(len(x["dining_pair_dialogues"]) for x in items),
            "gift_quotes": sum(len(x["gift_quotes"]) for x in items),
        },
        "characters": items,
    }
    OUT_PATH.parent.mkdir(parents=True, exist_ok=True)
    OUT_PATH.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(payload["coverage"], ensure_ascii=False))


if __name__ == "__main__":
    main()
