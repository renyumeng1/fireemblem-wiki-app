#!/usr/bin/env python3
"""Resolve and package verified original support scripts for offline databases."""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
import re
import sqlite3
from typing import Any

FW_REPOSITORY = "rsc-pl/Fire-Emblem-Fortune-Weave-Unburger"
FW_REVISION = "994d45603c056ca8a9a883827f51092382e87f3c"
ENGAGE_MALE_ALEAR_ID = "characters:193219b9-b170-54d0-84b2-e6c19e6c0db7"
ENGAGE_FEMALE_ALEAR_ID = "characters:63a33c75-ace0-59b1-9737-4fd3c0b8d3ee"
ENGAGE_DLC_ENGLISH_ALIASES = {"Fogado": "Fogato"}
CONTROL_TAG = re.compile(r"<(?:ACA|ACB|NCA|NCB|RSDS)>|<#TAG:[^>]+>", re.IGNORECASE)
FW_BANK_NAME = re.compile(r"^SE_([A-Za-z]+)_([A-Za-z]+)_([CBAS0-9]+)$")


def _sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def prepared_source_sha256_variants(source: dict[str, Any]) -> set[str]:
    """Hash only the exact pretty-printed UTF-8 source with LF or CRLF endings."""
    payload = json.dumps(source, ensure_ascii=False, indent=2)
    lf_bytes = (payload + "\n").encode("utf-8")
    crlf_bytes = (payload.replace("\n", "\r\n") + "\r\n").encode("utf-8")
    return {_sha256(lf_bytes), _sha256(crlf_bytes)}


def validate_prepared_chinese_source_binding(source: dict[str, Any], translated: dict[str, Any]) -> None:
    source_sha256 = translated.get("translation", {}).get("source_sha256")
    if source_sha256 not in prepared_source_sha256_variants(source):
        raise ValueError("Prepared Chinese translation is not bound to the exact original source (UTF-8 LF or CRLF)")
    translated_pairs = translated.get("pairs", [])
    if len(translated_pairs) != len(source.get("pairs", [])):
        raise ValueError("Prepared Chinese translation pair coverage does not match original source")
    for original_pair, translated_pair in zip(source["pairs"], translated_pairs):
        original_languages = [
            item for item in translated_pair.get("languages", [])
            if item.get("language_tag") != "zh-Hans"
        ]
        chinese = [
            item for item in translated_pair.get("languages", [])
            if item.get("language_tag") == "zh-Hans"
        ]
        if (original_pair["pair_names"] != translated_pair.get("pair_names") or
                original_pair["languages"] != original_languages or len(chinese) != 1):
            raise ValueError("Prepared Chinese translation changed the original pair identity or text")


def _read_json(path: Path) -> dict[str, Any]:
    return json.loads(path.read_text(encoding="utf-8"))


def validate_chinese_support_body(original: str, text: str, known_speakers: list[str] | tuple[str, ...] = ()) -> None:
    if any(character.isalpha() and not (
            "\u3400" <= character <= "\u9fff" or "\uf900" <= character <= "\ufaff"
    ) for character in text):
        raise ValueError("Chinese translation contains untranslated foreign letters")
    if re.match(r"^\s*(?:简体中文|中文译文|中文翻译|译文|翻译结果|翻译如下)\s*[:：]", text):
        raise ValueError("Chinese translation contains an output-format label")
    if re.match(r"^\s*(?:这段文字描述了|该段对话中[，,]?|该段对话描述了)", text):
        raise ValueError("Chinese translation contains a conversation summary")
    if any(re.match(r"^\s*" + re.escape(name) + r"\s*[:：]", text) for name in known_speakers if name):
        raise ValueError("Chinese translation contains an echoed speaker label")
    speaker_pattern = r"(?:^|\n)\s*[^\n:：]{1,15}[:：]"
    if (len(re.findall(speaker_pattern, text)) >
            max(1, len(re.findall(speaker_pattern, original))) or
            len(text) > max(120, len(original) * 1.5)):
        raise ValueError("Chinese translation contains leaked conversation context")


def store_support_translation_metadata(connection: sqlite3.Connection, pair_key: str,
                                       language_tag: str, metadata: dict[str, Any]) -> None:
    if language_tag != "zh-Hans" or metadata.get("kind") != "machine":
        raise ValueError("A Chinese machine translation must be explicitly identified")
    for name in ("provider_name", "provider_url", "provider_revision", "source_language_tag"):
        if not isinstance(metadata.get(name), str) or not metadata[name].strip():
            raise ValueError(f"Translation provenance is missing {name}")
    for name in ("source_sha256", "cache_sha256", "glossary_sha256"):
        if not re.fullmatch(r"[0-9a-f]{64}", metadata.get(name, "")):
            raise ValueError(f"Translation provenance has an invalid {name}")
    connection.execute("""CREATE TABLE IF NOT EXISTS support_transcript_translations(
        pair_key TEXT NOT NULL,language_tag TEXT NOT NULL,provider_name TEXT NOT NULL,
        provider_url TEXT NOT NULL,provider_revision TEXT NOT NULL,source_language_tag TEXT NOT NULL,
        source_sha256 TEXT NOT NULL,cache_sha256 TEXT NOT NULL,glossary_sha256 TEXT NOT NULL,
        PRIMARY KEY(pair_key,language_tag),
        FOREIGN KEY(pair_key,language_tag) REFERENCES support_transcripts(pair_key,language_tag))""")
    connection.execute("INSERT OR REPLACE INTO support_transcript_translations VALUES(?,?,?,?,?,?,?,?,?)", (
        pair_key, language_tag, metadata["provider_name"], metadata["provider_url"], metadata["provider_revision"],
        metadata["source_language_tag"], metadata["source_sha256"], metadata["cache_sha256"], metadata["glossary_sha256"],
    ))


def validate_translation_line(original: str, translated: dict[str, Any], text_key: str = "t") -> None:
    text = translated.get(text_key)
    if not isinstance(text, str) or not text.strip():
        raise ValueError("Chinese translation contains an empty line")
    if translated.get("original_text") != original:
        raise ValueError("Chinese translation is not bound to the exact original line")
    if translated.get("source_text_sha256") != _sha256(original.encode("utf-8")):
        raise ValueError("Chinese translation original-text SHA-256 is invalid")
    if translated.get("translation_sha256") != _sha256(text.encode("utf-8")):
        raise ValueError("Chinese translated-text SHA-256 is invalid")
    if not translated.get("source_line_id"):
        raise ValueError("Chinese translation is missing its stable source-line identity")
    speaker = translated.get("s", translated.get("speaker"))
    validate_chinese_support_body(original, text, [speaker] if isinstance(speaker, str) else [])
    if re.search(r"[A-Za-z]{2,}", original) and not re.search(r"[\u3400-\u9fff]", text):
        raise ValueError("Chinese translation contains no Chinese body text")


def _buddy_people(path: Path) -> tuple[dict[str, str], list[str]]:
    data = _read_json(path)
    if data.get("schemaVersion") != 1 or not isinstance(data.get("people"), list):
        raise ValueError("Unsupported pinned Buddy person map")
    source_ids: dict[str, str] = {}
    names: set[str] = set()
    for person in data["people"]:
        person_id, name = person.get("personId"), person.get("name")
        if isinstance(person_id, str) and person_id.startswith("PID_") and isinstance(name, str) and name.strip():
            key = person_id.removeprefix("PID_")
            previous = source_ids.setdefault(key, name.strip())
            if previous != name.strip():
                raise ValueError(f"Conflicting Buddy name for original person ID {key}")
            names.add(name.strip())
    if not source_ids:
        raise ValueError("Pinned Buddy person map has no source IDs")
    return source_ids, sorted(names)


def _bank_codes(source_path: str) -> tuple[str, str]:
    match = FW_BANK_NAME.fullmatch(PurePosixPath(source_path).stem)
    if match is None:
        raise ValueError(f"Unrecognized original support bank name: {source_path}")
    return match.group(1), match.group(2)


def solve_pair_code_map(banks: list[dict[str, Any]], people_by_source_id: dict[str, str]) -> tuple[dict[str, str], dict[str, list[str]]]:
    """Solve filename abbreviations only from cross-bank exact roster-speaker evidence."""
    roster_names = set(people_by_source_id.values())
    observations: dict[str, list[tuple[frozenset[str], str]]] = {}
    constraints: list[tuple[str, str, frozenset[str], str]] = []
    codes_seen: set[str] = set()
    for bank in banks:
        code_a, code_b = _bank_codes(bank["source_path"])
        if code_a == code_b:
            raise ValueError(f"Support bank repeats the same pair code: {bank['source_path']}")
        codes_seen.update((code_a, code_b))
        actors = frozenset(
            people_by_source_id[source_id]
            for source_id in bank.get("speaker_source_ids", [])
            if source_id in people_by_source_id
        )
        if len(actors) == 2:
            for code in (code_a, code_b):
                observations.setdefault(code, []).append((actors, bank["source_path"]))
            constraints.append((code_a, code_b, actors, bank["source_path"]))

    domains = {code: set(roster_names) for code in codes_seen}
    for code, evidence in observations.items():
        for actor_set, _ in evidence:
            domains[code].intersection_update(actor_set)

    # Each exact two-person bank provides an unordered pair. Arc consistency
    # propagates an identified code to the other source-backed participant.
    changed = True
    while changed:
        changed = False
        for code_a, code_b, actor_set, _ in constraints:
            domain_a, domain_b = domains[code_a], domains[code_b]
            supported_a = {
                actor for actor in domain_a & actor_set
                if any(other in domain_b & actor_set and other != actor for other in actor_set)
            }
            supported_b = {
                actor for actor in domain_b & actor_set
                if any(other in domain_a & actor_set and other != actor for other in actor_set)
            }
            if supported_a != domain_a:
                domains[code_a] = supported_a
                changed = True
            if supported_b != domain_b:
                domains[code_b] = supported_b
                changed = True

    unresolved = {code: sorted(domain) for code, domain in domains.items() if len(domain) != 1}
    if unresolved:
        raise ValueError(f"Support pair-code mapping is not uniquely determined: {unresolved}")
    result = {code: next(iter(domain)) for code, domain in domains.items()}
    reverse: dict[str, list[str]] = {}
    for code, name in result.items():
        reverse.setdefault(name, []).append(code)
    aliases = {name: codes for name, codes in reverse.items() if len(codes) != 1}
    if aliases:
        raise ValueError(f"Multiple source codes map to the same roster person: {aliases}")
    evidence = {
        code: sorted(path for _, path in rows)
        for code, rows in observations.items()
    }
    for code in result:
        evidence.setdefault(code, [])
    return result, evidence


def _clean_text(value: str) -> str:
    return CONTROL_TAG.sub("", value).strip()


def prepare_fortunes_weave(
    source: dict[str, Any],
    buddy_rules_path: Path,
    *,
    validate_coverage: bool = True,
) -> dict[str, Any]:
    if source.get("schema_version") != 1 or source.get("source_revision") != FW_REVISION:
        raise ValueError("Fortune's Weave source must match the pinned original-text revision")
    banks = source.get("banks")
    if not isinstance(banks, list) or (validate_coverage and len(banks) != 239) or not banks:
        raise ValueError("Pinned Fortune's Weave source must contain all 239 support banks")
    coverage = source.get("coverage", {})
    if validate_coverage and (
            coverage.get("dialogue_lines"), coverage.get("speech_lines"), coverage.get("choice_lines")) != (26830, 25888, 942):
        raise ValueError(f"Fortune's Weave source dialogue coverage differs from the pinned cache: {coverage}")
    people_by_source_id, roster_names = _buddy_people(buddy_rules_path)
    code_map, mapping_evidence = solve_pair_code_map(banks, people_by_source_id)

    pairs: dict[tuple[str, str], dict[str, Any]] = {}
    unmapped_banks: list[dict[str, str]] = []
    source_line_count = 0
    for bank in banks:
        if validate_coverage and not re.fullmatch(r"[0-9a-f]{64}", bank.get("source_sha256", "")):
            raise ValueError(f"Missing source hash for original support bank {bank.get('source_path')}")
        code_a, code_b = _bank_codes(bank["source_path"])
        names = tuple(sorted((code_map[code_a], code_map[code_b])))
        if names[0] == names[1]:
            raise ValueError(f"Support bank resolves to the same character twice: {bank['source_path']}")
        pair = pairs.setdefault(names, {"pair_names": list(names), "banks": {}, "source_paths": []})
        pair["source_paths"].append(bank["source_path"])
        pair["banks"][bank["source_path"]] = bank.get("source_sha256", "")
        for language in bank.get("transcripts", []):
            language_tag = language.get("language_tag")
            if language_tag not in {"ja", "en"}:
                raise ValueError(f"Unexpected original transcript language: {language_tag}")
            conversations = pair.setdefault("languages", {}).setdefault(language_tag, {
                "language_tag": language_tag,
                "language_label": language.get("language_label", ""),
                "conversations": [],
                "source_sha256s": set(),
                "source_paths": set(),
            })
            if language.get("language_label") != conversations["language_label"]:
                raise ValueError(f"Conflicting language label for {language_tag}")
            if bank.get("source_sha256"):
                conversations["source_sha256s"].add(bank["source_sha256"])
            conversations["source_paths"].add(bank["source_path"])
            for conversation in language.get("conversations", []):
                group = conversation.get("source_group", "")
                rank = conversation.get("rank", "")
                if rank not in {"C", "B", "A", "S"}:
                    raise ValueError(f"Unsupported support rank in {bank['source_path']}: {rank}")
                lines = []
                for source_line in conversation.get("lines", []):
                    text = _clean_text(source_line.get("t", ""))
                    if not text:
                        continue
                    kind = source_line.get("kind", "speech")
                    if kind not in {"speech", "choice"}:
                        raise ValueError(f"Unexpected rendered line kind: {kind}")
                    source_speaker = source_line.get("speaker_source_id") or ""
                    speaker = people_by_source_id.get(source_speaker, source_speaker)
                    option = source_line.get("branch_option")
                    if kind == "choice":
                        speaker = ""
                    lines.append({
                        "s": speaker,
                        "t": text,
                        "kind": kind,
                        "branch_tag": source_line.get("branch_tag"),
                        "branch_option": option,
                        "branch_phase": source_line.get("branch_phase"),
                        "source_key": source_line.get("source_key", ""),
                        "source_sequence": source_line.get("source_sequence"),
                        "original_bank_sha256": source_line.get("original_bank_sha256", bank.get("source_sha256", "")),
                    })
                if lines:
                    source_line_count += len(lines)
                    conversations["conversations"].append({
                        "rank": rank,
                        "source_group": group,
                        "source_path": bank["source_path"],
                        "lines": lines,
                    })

    prepared_pairs = []
    for pair_key in sorted(pairs):
        pair = pairs[pair_key]
        language_rows = []
        for language_tag, raw_language in sorted(pair.get("languages", {}).items()):
            conversations = sorted(
                raw_language["conversations"],
                key=lambda item: ("CBAS".index(item["rank"]), item.get("source_group", ""), item["source_path"]),
            )
            rank_counts: dict[str, int] = {}
            for conversation in conversations:
                rank_counts[conversation["rank"]] = rank_counts.get(conversation["rank"], 0) + 1
            ordinals: dict[str, int] = {}
            for conversation in conversations:
                if rank_counts[conversation["rank"]] > 1:
                    ordinals[conversation["rank"]] = ordinals.get(conversation["rank"], 0) + 1
                    conversation["variant_label"] = f"版本 {ordinals[conversation['rank']]}"
            digest_input = "\n".join(sorted(raw_language["source_sha256s"])).encode("ascii")
            language_rows.append({
                "language_tag": language_tag,
                "language_label": raw_language["language_label"],
                "conversations": conversations,
                "source_sha256": _sha256(digest_input),
                "source_paths": sorted(raw_language["source_paths"]),
            })
        pair_rows = {"pair_names": pair["pair_names"], "languages": language_rows,
                     "source_paths": sorted(set(pair["source_paths"]))}
        prepared_pairs.append(pair_rows)

    branch_lines = sum(
        line.get("kind") == "speech" and line.get("branch_tag") is not None
        for pair in prepared_pairs for language in pair["languages"]
        for conversation in language["conversations"] for line in conversation["lines"]
    )
    source_branch_records = {
        (line.get("source_path", conversation.get("source_path", "")), line.get("source_key", ""))
        for pair in prepared_pairs for language in pair["languages"]
        for conversation in language["conversations"] for line in conversation["lines"]
        if line.get("kind") == "speech" and line.get("branch_tag") is not None
    }
    source_choice_records = {
        (conversation.get("source_path", ""), line.get("source_key", ""))
        for pair in prepared_pairs for language in pair["languages"]
        for conversation in language["conversations"] for line in conversation["lines"]
        if line["kind"] == "choice"
    }
    choice_lines = sum(
        line["kind"] == "choice"
        for pair in prepared_pairs for language in pair["languages"]
        for conversation in language["conversations"] for line in conversation["lines"]
    )
    result = {
        "schema_version": 1,
        "game_id": "fortunes-weave",
        "source_title": "Fortune's Weave original Japanese and official English game text",
        "source_url": f"https://github.com/{FW_REPOSITORY}/tree/{FW_REVISION}/translations/supports",
        "source_revision": FW_REVISION,
        "source_repository": f"https://github.com/{FW_REPOSITORY}",
        "mapping": {
            "method": "unique code assignment by intersection and arc consistency over exact two-roster-speaker source banks",
            "source_code_count": len(code_map),
            "roster_name_count": len(roster_names),
            "code_identities": [
                {"code": code, "name": name, "evidence_banks": mapping_evidence[code]}
                for code, name in sorted(code_map.items())
            ],
        },
        "coverage": {
            "source_banks": len(banks),
            "mapped_pairs": len(prepared_pairs),
            "rank_conversations": sum(len(language["conversations"]) for pair in prepared_pairs for language in pair["languages"]),
            "language_lines": source_line_count,
            "branch_tagged_speech_lines": branch_lines,
            "source_branch_records": len(source_branch_records),
            "choice_lines": choice_lines,
            "source_choice_records": len(source_choice_records),
            "unmapped_banks": len(unmapped_banks),
        },
        "unmapped_banks": unmapped_banks,
        "pairs": prepared_pairs,
    }
    if validate_coverage:
        actual = result["coverage"]
        observed = (
            actual["source_banks"], actual["mapped_pairs"], actual["rank_conversations"], actual["language_lines"],
            actual["branch_tagged_speech_lines"], actual["source_branch_records"], actual["choice_lines"],
            actual["source_choice_records"], result["mapping"]["source_code_count"], actual["unmapped_banks"],
        )
        expected = (239, 238, 1012, 26830, 486, 243, 942, 471, 61, 0)
        if observed != expected:
            raise ValueError(f"Prepared Fortune's Weave transcript coverage differs from validated source counts: {observed}")
    return result


def attach_engage_support_transcripts(
    connection: sqlite3.Connection,
    game_root: Path,
    *,
    validate_coverage: bool = True,
) -> dict[str, Any]:
    """Add verified Simplified Chinese base and Serenes Forest DLC scripts to an Engage pack DB."""
    zh_path = game_root / "sources" / "extracts" / "engage-supports-zh.json"
    dlc_path = game_root / "sources" / "extracts" / "engage-dlc-supports-en.json"
    dlc_manifest_path = game_root / "sources" / "extracts" / "engage-dlc-supports-manifest.json"
    if not zh_path.is_file():
        raise FileNotFoundError(f"Missing pinned Engage original Chinese support extract: {zh_path}")
    zh_data = _read_json(zh_path)
    if zh_data.get("schema_version") != 1 or zh_data.get("source_revision") != "99677e4cad22b636bee4af5a3052003bed17c443":
        raise ValueError("Engage Simplified Chinese support extract is not the pinned verified revision")
    zh_coverage = zh_data.get("coverage", {})
    if validate_coverage and (
            zh_coverage.get("source_pairs"), zh_coverage.get("rank_conversations"), zh_coverage.get("spoken_lines"),
            zh_coverage.get("includes_dlc")) != (208, 659, 15017, False):
        raise ValueError(f"Engage base support coverage differs from the pinned extract: {zh_coverage}")
    if not dlc_path.is_file() or not dlc_manifest_path.is_file():
        raise FileNotFoundError("Pinned Serenes Forest Engage DLC transcripts and provenance manifest are required")

    def entry_id_map(column: str) -> dict[str, list[str]]:
        if column not in {"title", "title_en"}:
            raise ValueError("Invalid character identity column")
        result: dict[str, list[str]] = {}
        for entry_id, name in connection.execute(
            f"SELECT e.id,e.{column} FROM content_entries e WHERE e.category_id='characters' AND e.{column} IS NOT NULL",
        ):
            result.setdefault(str(name).strip(), []).append(entry_id)
        return result

    zh_names = entry_id_map("title")
    by_english_name = entry_id_map("title_en")
    for name, ids in (zh_names.items()):
        zh_names[name] = sorted(set(ids))
    for name, ids in (by_english_name.items()):
        by_english_name[name] = sorted(set(ids))
    if ENGAGE_MALE_ALEAR_ID not in {item for values in zh_names.values() for item in values} or \
            ENGAGE_FEMALE_ALEAR_ID not in {item for values in zh_names.values() for item in values}:
        raise ValueError("Engage Alear male/female stable IDs are absent from the prepared pack")

    connection.execute("""
        CREATE TABLE IF NOT EXISTS support_transcripts(
            pair_key TEXT NOT NULL, language_tag TEXT NOT NULL, language_label TEXT NOT NULL,
            conversations_json TEXT NOT NULL, source_title TEXT NOT NULL, source_url TEXT NOT NULL,
            source_revision TEXT NOT NULL, source_sha256 TEXT NOT NULL,
            PRIMARY KEY(pair_key,language_tag)
        )
    """)
    if connection.execute("SELECT 1 FROM sqlite_master WHERE type='table' AND name='support_transcript_translations'").fetchone():
        connection.execute("DELETE FROM support_transcript_translations")
    connection.execute("DELETE FROM support_transcripts")
    inserted = 0
    rank_count = 0
    line_count = 0

    def exact_zh_id(name: str, pair_id: str, female: bool) -> str:
        if name == "琉尔":
            return ENGAGE_FEMALE_ALEAR_ID if female else ENGAGE_MALE_ALEAR_ID
        matches = zh_names.get(name, [])
        if len(matches) != 1:
            raise ValueError(f"Engage source actor {name!r} in {pair_id} has {len(matches)} exact character IDs")
        return matches[0]

    def resolve_line_actor_id(speaker_name: str, female: bool, language_tag: str) -> str | None:
        clean = speaker_name.strip()
        if not clean:
            return None
        if language_tag == "en-US":
            if clean == "Alear":
                return ENGAGE_FEMALE_ALEAR_ID if female else ENGAGE_MALE_ALEAR_ID
            matches = by_english_name.get(ENGAGE_DLC_ENGLISH_ALIASES.get(clean, clean), [])
            return matches[0] if len(matches) == 1 else None
        if clean == "琉尔":
            return ENGAGE_FEMALE_ALEAR_ID if female else ENGAGE_MALE_ALEAR_ID
        matches = zh_names.get(clean, [])
        return matches[0] if len(matches) == 1 else None

    def enrich_conversations(conversations: list[dict[str, Any]], female: bool, language_tag: str) -> list[dict[str, Any]]:
        enriched: list[dict[str, Any]] = []
        for conv in conversations:
            new_lines = []
            for ln in conv.get("lines", []):
                copy_ln = dict(ln)
                aid = resolve_line_actor_id(str(copy_ln.get("s", "")), female, language_tag)
                if aid:
                    copy_ln["aid"] = aid
                new_lines.append(copy_ln)
            copy_conv = dict(conv)
            copy_conv["lines"] = new_lines
            enriched.append(copy_conv)
        return enriched

    def insert_pair(first: str, second: str, conversations: list[dict[str, Any]], *, language_tag: str,
                    language_label: str, source_title: str, source_url: str, revision: str,
                    source_sha256: str, female: bool = False) -> None:
        nonlocal inserted, rank_count, line_count
        first_id, second_id = exact_zh_id(first, "support transcript", female), exact_zh_id(second, "support transcript", female)
        if first_id == second_id:
            raise ValueError("Engage support transcript resolved both actors to the same ID")
        pair_key = "\x1f".join(sorted((first_id, second_id)))
        enriched_convs = enrich_conversations(conversations, female, language_tag)
        payload = json.dumps(enriched_convs, ensure_ascii=False, separators=(",", ":"))
        connection.execute(
            "INSERT OR REPLACE INTO support_transcripts VALUES(?,?,?,?,?,?,?,?)",
            (pair_key, language_tag, language_label, payload, source_title, source_url, revision, source_sha256),
        )
        inserted += 1
        rank_count += len(enriched_convs)
        line_count += sum(len(item.get("lines", [])) for item in enriched_convs)

    for pair in zh_data.get("pairs", []):
        actors = pair.get("actors", [])
        if len(actors) != 2:
            raise ValueError(f"Engage support pair must have two exact actors: {pair.get('source_pair_id')}")
        actor_names = [item.get("name_zh", "").strip() for item in actors]
        if not all(actor_names):
            raise ValueError(f"Engage source actor name is missing: {pair.get('source_pair_id')}")
        conversations = pair.get("conversations", [])
        insert_pair(*actor_names, conversations, language_tag="zh-CN", language_label="简体中文",
                    source_title="《Engage》简体中文原文（FE17-DOC文本档案）", source_url=pair["source_url"],
                    revision=pair["source_revision"], source_sha256=pair["source_sha256"])
        if "琉尔" in actor_names and pair.get("female_conversations"):
            insert_pair(*actor_names, pair["female_conversations"], language_tag="zh-CN", language_label="简体中文",
                        source_title="《Engage》简体中文原文（FE17-DOC文本档案）", source_url=pair["source_url"],
                        revision=pair["source_revision"], source_sha256=pair["source_sha256"], female=True)

    if dlc_path.is_file():
        dlc_data = _read_json(dlc_path)
        manifest = _read_json(dlc_manifest_path)
        page_by_url = {item["source_url"]: item for item in manifest.get("pages", [])}
        if dlc_data.get("schema_version") != 1 or not isinstance(dlc_data.get("pairs"), list):
            raise ValueError("Invalid pinned Serenes Forest DLC support extract")
        if validate_coverage and (len(dlc_data["pairs"]) != 23 or len(manifest.get("pages", [])) != 23):
            raise ValueError("Pinned Serenes Forest DLC source must contain all 23 verified support pages")
        dlc_rank_count = sum(len(pair.get("ranks", [])) for pair in dlc_data["pairs"])
        dlc_line_count = sum(len(rank.get("lines", [])) for pair in dlc_data["pairs"] for rank in pair.get("ranks", []))
        if validate_coverage and (dlc_rank_count, dlc_line_count) != (74, 1879):
            raise ValueError(f"Serenes Forest DLC support coverage differs from the verified cache: ranks={dlc_rank_count}, lines={dlc_line_count}")
        for pair in dlc_data["pairs"]:
            names = pair.get("pair_names", [])
            if len(names) != 2:
                raise ValueError(f"Serenes Forest page must have two named actors: {pair.get('source_url')}")
            first_ids = [ENGAGE_MALE_ALEAR_ID, ENGAGE_FEMALE_ALEAR_ID] if names[0] == "Alear" else by_english_name.get(ENGAGE_DLC_ENGLISH_ALIASES.get(names[0], names[0]), [])
            second_ids = [ENGAGE_MALE_ALEAR_ID, ENGAGE_FEMALE_ALEAR_ID] if names[1] == "Alear" else by_english_name.get(ENGAGE_DLC_ENGLISH_ALIASES.get(names[1], names[1]), [])
            if len(first_ids) != 1 and names[0] != "Alear":
                raise ValueError(f"Serenes actor {names[0]!r} has {len(first_ids)} exact character IDs")
            if len(second_ids) != 1 and names[1] != "Alear":
                raise ValueError(f"Serenes actor {names[1]!r} has {len(second_ids)} exact character IDs")
            page_meta = page_by_url.get(pair["source_url"], {})
            source_sha = page_meta.get("sha256", "")
            if not re.fullmatch(r"[0-9a-f]{64}", source_sha):
                raise ValueError(f"Missing verified source SHA-256 for {pair['source_url']}")
            source_title = "《Engage》英文原文（Serenes Forest）"
            source_conversations = []
            for rank in pair.get("ranks", []):
                lines = [{"s": line.get("speaker", ""), "t": line.get("text", "").strip()}
                         for line in rank.get("lines", []) if line.get("text", "").strip()]
                if lines:
                    conversation = {"rank": rank["rank"], "lines": lines,
                                    "source_heading": rank.get("source_heading", "")}
                    if rank.get("notes"):
                        conversation["source_notes"] = rank["notes"]
                    source_conversations.append(conversation)
            for first_id in first_ids:
                for second_id in second_ids:
                    if first_id == second_id:
                        raise ValueError("Serenes DLC support resolved both actors to the same Engage ID")
                    pair_key = "\x1f".join(sorted((first_id, second_id)))
                    is_female_route = first_id == ENGAGE_FEMALE_ALEAR_ID or second_id == ENGAGE_FEMALE_ALEAR_ID
                    enriched_src = enrich_conversations(source_conversations, is_female_route, "en-US")
                    connection.execute(
                        "INSERT OR REPLACE INTO support_transcripts VALUES(?,?,?,?,?,?,?,?)",
                        (pair_key, "en-US", "英语原文", json.dumps(enriched_src, ensure_ascii=False, separators=(",", ":")),
                         source_title, pair["source_url"], dlc_data.get("source_revision", "Serenes Forest"), source_sha),
                    )
                    inserted += 1
                    rank_count += len(enriched_src)
                    line_count += sum(len(item["lines"]) for item in enriched_src)
        translated_path = game_root / "sources/extracts/engage-dlc-supports-zh.json"
        if translated_path.is_file():
            translated = _read_json(translated_path)
            metadata = translated.get("translation", {})
            if metadata.get("source_sha256") != _sha256(dlc_path.read_bytes()):
                raise ValueError("Engage DLC Chinese translation is not bound to the current exact original source")
            translated_pairs = translated.get("pairs", [])
            if len(translated_pairs) != len(dlc_data["pairs"]):
                raise ValueError("Engage DLC Chinese translation pair coverage differs from the original source")
            for original_pair, translated_pair in zip(dlc_data["pairs"], translated_pairs):
                if (original_pair["source_url"] != translated_pair.get("source_url") or
                        original_pair["pair_names"] != translated_pair.get("pair_names") or
                        len(original_pair["ranks"]) != len(translated_pair.get("ranks", []))):
                    raise ValueError("Engage DLC Chinese translation changed the source pair/rank identity")
                conversations = []
                for original_rank, translated_rank in zip(original_pair["ranks"], translated_pair["ranks"]):
                    if original_rank["rank"] != translated_rank.get("rank") or len(original_rank["lines"]) != len(translated_rank.get("lines", [])):
                        raise ValueError("Engage DLC Chinese translation changed the rank or line count")
                    lines = []
                    for index, (original_line, line) in enumerate(zip(original_rank["lines"], translated_rank["lines"])):
                        validate_translation_line(original_line["text"], line, text_key="text")
                        expected_id = "\x1f".join(("engage", original_pair["source_url"], original_rank["rank"], str(index)))
                        if line["source_line_id"] != expected_id:
                            raise ValueError("Engage DLC Chinese translation stable line ID differs from the original source")
                        lines.append({"s": line["speaker"], "t": line["text"],
                                      **{key: line[key] for key in ("original_text", "source_line_id", "source_text_sha256", "translation_sha256")}})
                    conversations.append({"rank": original_rank["rank"], "lines": lines})
                original_rows = connection.execute(
                    "SELECT pair_key,source_sha256 FROM support_transcripts WHERE language_tag='en-US' AND source_url=?",
                    (original_pair["source_url"],),
                ).fetchall()
                if not original_rows:
                    raise ValueError("Engage DLC Chinese translation has no exact English transcript identity")
                for pair_key, original_sha in original_rows:
                    is_female_route = ENGAGE_FEMALE_ALEAR_ID in pair_key.split("\x1f")
                    enriched_zh = enrich_conversations(conversations, is_female_route, "zh-Hans")
                    connection.execute("INSERT INTO support_transcripts VALUES(?,?,?,?,?,?,?,?)", (
                        pair_key, "zh-Hans", "中文译文", json.dumps(enriched_zh, ensure_ascii=False, separators=(",", ":")),
                        f"中文译文（{metadata['provider_name']}）；《Engage》英文原文（Serenes Forest）",
                        original_pair["source_url"], dlc_data["source_revision"], original_sha,
                    ))
                    store_support_translation_metadata(connection, pair_key, "zh-Hans", metadata)
                    inserted += 1
                    rank_count += len(conversations)
                    line_count += sum(len(conversation["lines"]) for conversation in conversations)
        elif validate_coverage:
            raise FileNotFoundError("Engage DLC Chinese translation extract is required for the Chinese dialogue pack")
    return {"transcripts": inserted, "rank_conversations": rank_count, "utterances": line_count}


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source", type=Path, required=True, help="Parsed pinned Fortune's Weave bank corpus")
    parser.add_argument("--buddy-rules", type=Path, required=True, help="Pinned local Buddy identity roster")
    parser.add_argument("--output", type=Path, required=True, help="Normalized exact-pair transcript record source")
    parser.add_argument("--chinese", type=Path, help="Hash-bound prepared source with Chinese translations and unchanged originals")
    args = parser.parse_args()
    result = prepare_fortunes_weave(_read_json(args.source), args.buddy_rules)
    if args.chinese is not None:
        translated = _read_json(args.chinese)
        validate_prepared_chinese_source_binding(result, translated)
        result = translated
    args.output.parent.mkdir(parents=True, exist_ok=True)
    payload = json.dumps(result, ensure_ascii=False, indent=2) + "\n"
    args.output.write_text(payload, encoding="utf-8")
    print(json.dumps(result["coverage"], ensure_ascii=False))


if __name__ == "__main__":
    main()
