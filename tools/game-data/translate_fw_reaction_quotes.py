#!/usr/bin/env python3
"""Create resumable, hash-bound Chinese translations of Fortune's Weave Dining & Gift reaction quotes."""
from __future__ import annotations

import argparse
import json
from pathlib import Path
from typing import Any

from prepare_support_transcripts import validate_chinese_support_body
import translate_support_dialogues as tsd


REPO_ROOT = Path(__file__).resolve().parents[2]
DEFAULT_SOURCE = REPO_ROOT / "data" / "games" / "fortunes-weave" / "sources" / "extracts" / "reaction-quotes.json"
DEFAULT_OUTPUT = REPO_ROOT / "data" / "games" / "fortunes-weave" / "sources" / "extracts" / "reaction-quotes-zh.json"
DEFAULT_BUDDY_RULES = REPO_ROOT / "core-domain" / "src" / "main" / "resources" / "buddy" / "rules-v1.json"
DEFAULT_CACHE = REPO_ROOT / "data" / "translation-tools" / "fw-reaction-quotes-zh.cache.db"
DEFAULT_MANIFEST = REPO_ROOT / "data" / "translation-tools" / "hy-mt-source-manifest.json"


def build_reaction_rows(source: dict[str, Any]) -> tuple[list[tsd.SourceLine], list[dict[str, Any]]]:
    quotes = source.get("quotes", [])
    by_group: dict[tuple[str, str], list[str]] = {}
    for q in quotes:
        key = (str(q.get("kind", "")), str(q.get("speaker", "")))
        en = str(q.get("text_en") or "").strip()
        jp = str(q.get("text_jp") or "").strip()
        lbl = str(q.get("label") or "").strip()
        by_group.setdefault(key, []).append(f"[{lbl}] {en}" + (f" / {jp}" if jp else ""))

    rows: list[tsd.SourceLine] = []
    aligned_meta: list[dict[str, Any]] = []
    seen_ids: set[str] = set()
    for pos, q in enumerate(quotes):
        en = str(q.get("text_en") or "").strip()
        if not en:
            raise ValueError(f"Reaction quote #{pos} lacks official English source_en text")
        kind = str(q.get("kind", "dining"))
        speaker = str(q.get("speaker", "")).strip()
        label = str(q.get("label", "")).strip()
        source_key = str(q.get("source_key") or f"quote_{pos}")
        jp = str(q.get("text_jp") or "").strip()
        line_id = "\x1f".join(("fortunes-weave", "reaction", kind, speaker, f"{pos}:{source_key}"))
        if line_id in seen_ids:
            raise ValueError(f"Duplicate reaction quote ID: {line_id}")
        seen_ids.add(line_id)
        group_lines = "\n".join(by_group[(kind, speaker)])
        scene_desc = "学院/据点食堂共餐评价台词" if kind == "dining" else f"角色收到礼物时的反应台词（档位：{label}）"
        context = (
            f"游戏：《火焰纹章 万缕千丝》\n说话人：{speaker}\n场景：{scene_desc}\n"
            + (f"当前句日文原音：{speaker}: {jp}\n" if jp else "")
            + f"该角色同场景其余台词对照：\n{group_lines}"
        )
        rows.append(tsd.SourceLine(line_id=line_id, text=en, context=context))
        aligned_meta.append({
            "pos": pos,
            "kind": kind,
            "reaction_key": str(q.get("reaction_key", "")),
            "label": label,
            "speaker": speaker,
            "source_key": source_key,
            "text_en": en,
        })
    return rows, aligned_meta


def render_reaction_quotes_zh(
    source_bytes: bytes,
    source: dict[str, Any],
    rows: list[tsd.SourceLine],
    aligned_meta: list[dict[str, Any]],
    translations: dict[str, str],
    glossary: dict[str, Any],
) -> dict[str, Any]:
    terminology_path = Path(__file__).with_name("support_translation_terms.json")
    corrections_path = Path(__file__).with_name("support_translation_corrections.json")
    corrections_bytes = corrections_path.read_bytes() if corrections_path.is_file() else b""
    reviewed_ids = {
        entry["source_line_id"]
        for entry in json.loads(corrections_bytes).get("corrections", [])
        if entry["game_id"] == "fortunes-weave"
        and entry["source_line_id"].startswith("fortunes-weave\x1freaction\x1f")
    } if corrections_bytes else set()
    terminology = json.loads(terminology_path.read_text(encoding="utf-8"))
    translations = dict(translations)
    normalized_terms = 0
    for row in rows:
        for entry in terminology.get("postprocess", {}).get("fortunes-weave", []):
            if entry["source"] not in row.text:
                continue
            for variant in entry["variants"]:
                if variant in translations[row.line_id]:
                    translations[row.line_id] = translations[row.line_id].replace(variant, entry["target"])
                    normalized_terms += 1

    out_quotes: list[dict[str, Any]] = []
    cache_records: list[list[str]] = []
    for row, meta in zip(rows, aligned_meta):
        zh_text = translations[row.line_id].strip()
        validate_chinese_support_body(row.text, zh_text, list(glossary["entries"].values()))
        en_sha = tsd.digest(row.text)
        zh_sha = tsd.digest(zh_text)
        cache_records.append([row.line_id, en_sha, zh_sha])
        out_quotes.append({
            **meta,
            "text_en_sha256": en_sha,
            "text_zh": zh_text,
            "text_zh_sha256": zh_sha,
        })

    provenance = {
        "kind": "machine",
        "provider_name": tsd.PROVIDER_NAME,
        "provider_url": tsd.PROVIDER_URL,
        "provider_revision": tsd.PROVIDER_REVISION,
        "source_language_tag": "en",
        "target_language_tag": "zh-Hans",
        "source_sha256": tsd.digest(source_bytes),
        "glossary_sha256": glossary["sha256"],
        "terminology_sha256": tsd.digest(terminology_path.read_bytes()),
        "cache_sha256": tsd.digest(tsd.canonical(cache_records)),
        "translated_lines": len(out_quotes),
        "reviewed_corrections": sum(row.line_id in reviewed_ids for row in rows),
        "corrections_sha256": tsd.digest(corrections_bytes),
        "term_normalizations": normalized_terms,
    }
    return {
        "schema_version": 1,
        "game_id": "fortunes-weave",
        "language_tag": "zh-Hans",
        "language_label": "中文译文",
        "source_title": f"中文译文（{tsd.PROVIDER_NAME}）；《万缕千丝》日/英官方语音",
        "source_url": source.get("source_url", ""),
        "source_revision": source.get("source_revision", ""),
        "translation": provenance,
        "coverage": {
            "total": len(out_quotes),
            "dining": sum(1 for q in out_quotes if q["kind"] == "dining"),
            "gift": sum(1 for q in out_quotes if q["kind"] == "gift"),
        },
        "quotes": out_quotes,
    }


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, default=DEFAULT_SOURCE)
    parser.add_argument("--output", type=Path, default=DEFAULT_OUTPUT)
    parser.add_argument("--buddy-rules", type=Path, default=DEFAULT_BUDDY_RULES)
    parser.add_argument("--cache", type=Path, default=DEFAULT_CACHE)
    parser.add_argument("--workers", type=int, default=6)
    parser.add_argument("--batch-chars", type=int, default=1400)
    parser.add_argument("--local-endpoint", default="http://127.0.0.1:18084")
    parser.add_argument("--hy-model-manifest", type=Path, default=DEFAULT_MANIFEST)
    parser.add_argument("--cache-only", action="store_true", help="Read all translations strictly from SQLite checkpoint + reviewed corrections without starting llama-server")
    args = parser.parse_args()

    source_bytes = args.source.read_bytes()
    source = json.loads(source_bytes)
    glossary = tsd.build_glossary("fortunes-weave", args.buddy_rules, REPO_ROOT / "data" / "games" / "fortunes-weave")
    rows, aligned_meta = build_reaction_rows(source)
    if args.cache_only:
        tsd.PROVIDER_NAME = "混元本地翻译"
        tsd.PROVIDER_REVISION = "HY-MT1.5-1.8B-Q8_0@265b2e615a7dc9b06c435dc878829ad99a512ba2;llama-b12858;rank-context-format-v4"
        tsd.PROVIDER_URL = "https://huggingface.co/tencent/HY-MT1.5-1.8B-GGUF"
        translator = None
    else:
        translator = tsd.LocalHunyuanTranslator(args.local_endpoint, args.hy_model_manifest)
    translations = tsd.translate_corpus(rows, glossary, args.cache, args.workers, args.batch_chars, translator,
                                        cache_only=args.cache_only)
    result = render_reaction_quotes_zh(source_bytes, source, rows, aligned_meta, translations, glossary)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(json.dumps({"coverage": result["coverage"], "provider": result["translation"]["provider_name"]}, ensure_ascii=False))


if __name__ == "__main__":
    main()
