#!/usr/bin/env python3
"""Create resumable, hash-bound Chinese machine translations of verified support text."""
from __future__ import annotations

import argparse
import ast
from concurrent.futures import ThreadPoolExecutor, as_completed
from contextlib import closing
from copy import deepcopy
from dataclasses import dataclass
from email.utils import parsedate_to_datetime
import hashlib
import json
import os
from pathlib import Path
import re
import sqlite3
import time
from typing import Any
from prepare_support_transcripts import validate_chinese_support_body

PROVIDER_REVISION = "google-gtx-en-zh-CN-v1"
PROVIDER_NAME = "Google翻译"
PROVIDER_URL = "https://translate.google.com/"
ENDPOINT = "https://translate.googleapis.com/translate_a/single"
MARKER = re.compile(r"ZXQ(\d{6})QXZ")
NAME_TOKEN = re.compile(r"ZXN(\d{6})NXZ")


def unwrap_formatted_translation(text: str) -> str:
    # The model can echo the exact format example before the actual marked body.
    # Only this known dummy wrapper is ignored; arbitrary unmarked prose fails.
    text = re.sub(r"^\s*<target>str</target>\s*", "", text, count=1)
    return re.sub(r"</?(?:target|source|sn)>", "", text).strip()


class LocalHunyuanTranslator:
    def __init__(self, endpoint: str, manifest_path: Path):
        global PROVIDER_NAME, PROVIDER_REVISION, PROVIDER_URL
        import requests
        if not endpoint.startswith(("http://127.0.0.1:", "http://localhost:")):
            raise ValueError("The offline translation server must be bound to localhost")
        manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
        if manifest.get("revision") != "265b2e615a7dc9b06c435dc878829ad99a512ba2":
            raise ValueError("Local Hunyuan model revision is not pinned")
        model = next(item for item in manifest["files"] if item["file"].endswith("Q8_0.gguf"))
        if model["sha256"] != "6789b06d0902f2f5312c0e1703d56ccbddfcfb6c653d22519b7c720f7db9a98e":
            raise ValueError("Local Hunyuan model SHA-256 is not pinned")
        if digest((manifest_path.parent / model["file"]).read_bytes()) != model["sha256"]:
            raise ValueError("Local Hunyuan model file failed SHA-256 verification")
        self.endpoint = endpoint.rstrip("/")
        response = requests.get(self.endpoint + "/props", timeout=10)
        response.raise_for_status()
        properties = response.json()
        if (properties.get("model_alias") != "hy-mt-support-zh-pinned" or properties.get("model_ftype") != "Q8_0"
                or not properties.get("build_info", "").startswith("b12858-")
                or Path(properties.get("model_path", "")).resolve() != (manifest_path.parent / model["file"]).resolve()):
            raise ValueError("The local translation server is not running the pinned model/runtime")
        self.failures: dict[str, str] = {}
        PROVIDER_NAME = "混元本地翻译"
        PROVIDER_REVISION = "HY-MT1.5-1.8B-Q8_0@265b2e615a7dc9b06c435dc878829ad99a512ba2;llama-b12858;rank-context-format-v4"
        PROVIDER_URL = "https://huggingface.co/tencent/HY-MT1.5-1.8B-GGUF"

    def __call__(self, rows: list[SourceLine], glossary: dict[str, str]) -> list[str]:
        import requests
        protected = [protect_names(row.text, glossary) for row in rows]
        body = "\n".join(f"<sn>ZXQ{index:06d}QXZ\n{text}</sn>" for index, (text, _) in enumerate(protected))
        terms = dict(item for _, names in protected for item in names.items())
        terminology = "\n".join(f"{token}指代{name}，译文中原样保留{token}。" for token, name in sorted(terms.items()))
        context = rows[0].context
        prompt = (
            "以下是该段角色对话的完整原文上下文，仅供理解称呼、指代和场景，不要翻译这一参考区域：\n"
            "<context>\n" + context + "\n</context>\n\n"
            "参考上面的信息，将以下<source></source>之间的游戏角色对话翻译为简体中文，"
            "注意只需要输出翻译后的结果，不要额外解释，不要翻译上文参考区域。"
            "忠实保留原文的全部意思、感叹、否定、疑问和未说完的话；不要概括，不要增写剧情。"
            "原文中的<sn></sn>标签表示分段信息，需在译文中保留每个sn标签以及全部ZXQ数字QXZ标识，逐段对应不能增删。"
            "ZXN数字NXZ是受保护的人名或术语，也必须原样保留。除此之外请完整翻译所有英语，不要保留未译英文。"
            "输出格式为：<target>str</target>\n" + terminology + "\n\n<source>" + body + "</source>"
        )
        response = requests.post(self.endpoint + "/v1/chat/completions", json={
            "messages": [{"role": "user", "content": prompt}], "temperature": 0, "seed": 42,
            "top_p": 1, "max_tokens": 4096, "repeat_penalty": 1.05,
        }, timeout=(10, 180))
        response.raise_for_status()
        text = response.json()["choices"][0]["message"]["content"].strip()
        text = unwrap_formatted_translation(text)
        try:
            # A single-input RPC already has an unambiguous identity even if the
            # model drops its decorative marker. Multi-line batches stay strict.
            translated = [text] if len(rows) == 1 and not MARKER.search(text) else split_marked_translation(text, len(rows))
            result = []
            for source, target, (protected_text, names) in zip(rows, translated, protected):
                for token, term in sorted(names.items(), key=lambda item: -len(item[1])):
                    target = target.replace(term, token)
                if any(protected_text.count(token) != target.count(token) for token in names):
                    # Full-scene context can cause a model to substitute a nearby
                    # speaker for an explicit addressee. Repair just this one
                    # source sentence with the official terminology template.
                    source_terms = [(name, term) for name, term in glossary.items()
                                    if re.search(r"(?<![\w])" + re.escape(name) + r"(?![\w])", source.text)]
                    term_prompt = "参考下面的翻译：\n" + "\n".join(f"{name} 翻译成 {term}" for name, term in source_terms)
                    repair = requests.post(self.endpoint + "/v1/chat/completions", json={
                        "messages": [{"role": "user", "content": term_prompt +
                            "\n\n将以下文本翻译为简体中文，注意只需要输出翻译后的结果，不要额外解释。"
                            "完整保留每一个人名、称呼和句子，不要用上下文中其他人的名字替换它们：\n" + source.text}],
                        "temperature": 0, "seed": 42, "max_tokens": 1024,
                    }, timeout=(10, 90))
                    repair.raise_for_status()
                    target = repair.json()["choices"][0]["message"]["content"].strip()
                    for token, term in sorted(names.items(), key=lambda item: -len(item[1])):
                        target = target.replace(term, token)
                    if any(protected_text.count(token) != target.count(token) for token in names):
                        raise ValueError("The local translation changed a protected name count after bounded terminology repair")
                target = restore_names(target, names)
                if not target or (re.search(r"[A-Za-z]{2}", source.text) and not re.search(r"[\u3400-\u9fff]", target)):
                    raise ValueError(f"The local translation contains no Chinese for {source.line_id}")
                if re.search(r"[A-Za-z]", target):
                    remaining = ", ".join(sorted(set(re.findall(r"[A-Za-z]+", target))))
                    refinement = requests.post(self.endpoint + "/v1/chat/completions", json={
                        "messages": [{"role": "user", "content":
                            "参考原文上下文：\n" + source.context + "\n原文：" + source.text +
                            "\n请校正下面的中文译文，完整保留原意，只输出校正后的中文，不要解释。"
                            "其中仍未翻译的英文词为：" + remaining +
                            "。这些词必须译成中文；英文专有名称请用中文音译，不能保留英文字母。"
                            "现有中文人名和术语必须原样保留。\n" + target}],
                        "temperature": 0, "seed": 42, "max_tokens": 1024,
                    }, timeout=(10, 90))
                    refinement.raise_for_status()
                    corrected = refinement.json()["choices"][0]["message"]["content"].strip()
                    if re.search(r"[A-Za-z]", corrected) or not corrected:
                        raise ValueError(f"The local translation retained an untranslated English word for {source.line_id}: {corrected}")
                    for term in names.values():
                        if target.count(term) != corrected.count(term):
                            raise ValueError("The English-word correction changed a verified character name or term")
                    target = corrected
                validate_chinese_support_body(source.text, target, list(glossary.values()))
                result.append(target)
            return result
        except ValueError as error:
            if len(rows) == 1:
                # Independent single-source RPC: its identity is fixed by the
                # request, so format-example echoes cannot misalign other lines.
                source = rows[0]
                _, names = protected[0]
                references = "\n".join(f"{name} 翻译成 {term}" for name, term in glossary.items()
                    if re.search(r"(?<![\w])" + re.escape(name) + r"(?![\w])", source.text))
                fallback = requests.post(self.endpoint + "/v1/chat/completions", json={
                    "messages": [{"role": "user", "content": source.context +
                        "\n参考上面的信息，把下面的文本翻译成简体中文，注意不需要翻译上文，也不要额外解释。"
                        "只输出当前这一句的完整中文译文，原文专名必须按下表译出：\n" + references +
                        "\n\n" + source.text}], "temperature": 0, "seed": 42, "max_tokens": 1024,
                }, timeout=(10, 90))
                fallback.raise_for_status()
                target = fallback.json()["choices"][0]["message"]["content"].strip()
                try:
                    for token, term in sorted(names.items(), key=lambda item: -len(item[1])):
                        target = target.replace(term, token)
                    if any(protected[0][0].count(token) != target.count(token) for token in names):
                        raise ValueError("Single-source translation changed a verified character name or term")
                    target = restore_names(target, names)
                    if (not target or MARKER.search(target) or re.search(r"[A-Za-z]", target)
                            or re.search(r"[A-Za-z]{2,}", source.text) and not re.search(r"[\u3400-\u9fff]", target)):
                        raise ValueError("Single-source translation contains invalid or untranslated content")
                    validate_chinese_support_body(source.text, target, list(glossary.values()))
                    return [target]
                except ValueError as fallback_error:
                    self.failures[source.line_id] = f"{error}; {fallback_error}"
                    return [None]
            middle = len(rows) // 2
            return self(rows[:middle], glossary) + self(rows[middle:], glossary)


class LocalNllbTranslator:
    def __init__(self, model: Path, device: str = "cuda"):
        global PROVIDER_NAME, PROVIDER_REVISION, PROVIDER_URL
        import ctranslate2
        import sentencepiece
        import sys
        manifest = json.loads((model / "source-manifest.json").read_text(encoding="utf-8"))
        models = {
            "302d78f00e6fdb50a1064059df7c392b735e9d05": "600M",
            "30c36268408177b0fce2bfcfa205d877accd327d": "1.3B",
        }
        revision = manifest.get("revision")
        if revision not in models:
            raise ValueError("Local NLLB model revision is not pinned")
        for entry in manifest["files"]:
            if digest((model / entry["file"]).read_bytes()) != entry["sha256"]:
                raise ValueError(f"Local NLLB model file hash mismatch: {entry['file']}")
        dll_path = Path(sys.prefix) / "Lib/site-packages/nvidia/cublas/bin"
        self.dll_handle = None
        if os.name == "nt" and dll_path.is_dir():
            self.dll_handle = os.add_dll_directory(str(dll_path))
            os.environ["PATH"] = str(dll_path) + os.pathsep + os.environ["PATH"]
        self.sp = sentencepiece.SentencePieceProcessor(model_file=str(model / "sentencepiece.bpe.model"))
        self.translator = ctranslate2.Translator(
            str(model), device=device, compute_type="int8_float16" if device == "cuda" else "int8",
            intra_threads=4, inter_threads=1,
        )
        PROVIDER_NAME = "NLLB 本地翻译"
        PROVIDER_REVISION = f"nllb-200-distilled-{models[revision]}-ct2-int8-sentence-v2@{revision}"
        PROVIDER_URL = f"https://huggingface.co/facebook/nllb-200-distilled-{models[revision]}"

    def decode(self, texts: list[str]) -> list[str]:
        sentences = [
            [part.strip() for part in re.split(r"(?<=[.!?…])\s+", text.replace("\n", " ")) if part.strip()]
            for text in texts
        ]
        flat = [sentence for group in sentences for sentence in group]
        inputs = [["eng_Latn"] + self.sp.encode(text, out_type=str) + ["</s>"] for text in flat]
        if any(len(tokens) > 1000 for tokens in inputs):
            raise ValueError("A support line exceeds the local model token limit; split explicitly before translating")
        results = self.translator.translate_batch(
            inputs, target_prefix=[["zho_Hans"]] * len(inputs), beam_size=4, disable_unk=True,
            max_batch_size=16, max_input_length=1024, max_decoding_length=512,
        )
        translated = iter(self.sp.decode(result.hypotheses[0][1:]).strip() for result in results)
        return [" ".join(next(translated) for _ in group) for group in sentences]

    def __call__(self, rows: list[SourceLine], glossary: dict[str, str]) -> list[str]:
        protected = [protect_names(row.text, glossary) for row in rows]
        texts = self.decode([text for text, _ in protected])
        output = []
        for row, translated, (protected_text, selected) in zip(rows, texts, protected):
            try:
                restored = restore_names(translated, selected)
                for token in selected:
                    if translated.count(token) != protected_text.count(token):
                        raise ValueError("Local translation duplicated or omitted a protected name")
            except ValueError:
                # A broken name token never enters the cache. Retry only the text
                # spans between verified names, then reinsert their exact labels.
                parts = re.split(r"(ZXN\d{6}NXZ)", protected_text)
                spans = [part for part in parts if part and part not in selected and re.search(r"[A-Za-z]", part)]
                translated_spans = iter(self.decode(spans)) if spans else iter([])
                restored = "".join(
                    selected[part] if part in selected else
                    next(translated_spans) if re.search(r"[A-Za-z]", part) else part
                    for part in parts
                ).strip()
            if not restored or NAME_TOKEN.search(restored):
                raise ValueError(f"Local model returned invalid translated content for {row.line_id}")
            if re.search(r"[A-Za-z]{2}", row.text) and not re.search(r"[\u3400-\u9fff]", restored):
                # Short noises are occasionally copied verbatim by translation models.
                sounds = {"hm": "嗯", "hmm": "嗯", "huh": "嗯？", "oh": "哦", "ah": "啊", "aah": "啊", "ugh": "唔", "heehee": "嘿嘿"}
                normalized = re.sub(r"[^A-Za-z]", "", restored).lower()
                if normalized in sounds:
                    restored = sounds[normalized]
                else:
                    noises = {"oomph": "唔", "hrah": "哈", "ha": "哈", "hah": "哈", "hya": "嘿", "yah": "呀",
                              "ngh": "唔", "argh": "啊", "aargh": "啊", "ahh": "啊", "aah": "啊", "aagh": "啊",
                              "hmm": "嗯", "hm": "嗯", "huh": "嗯", "ugh": "唔", "oh": "哦", "ah": "啊"}
                    source_words = re.findall(r"[A-Za-z]+", row.text)
                    if source_words and all(word.lower() in noises for word in source_words):
                        restored = re.sub(r"[A-Za-z]+", lambda match: noises[match.group(0).lower()], row.text)
                    else:
                        raise ValueError(f"Local model returned no Chinese for {row.line_id}: {restored!r}")
            validate_chinese_support_body(row.text, restored, list(glossary.values()))
            output.append(restored)
        return output


def digest(value: str | bytes) -> str:
    return hashlib.sha256(value.encode("utf-8") if isinstance(value, str) else value).hexdigest()


def canonical(value: Any) -> str:
    return json.dumps(value, ensure_ascii=False, sort_keys=True, separators=(",", ":"))


def build_glossary(game: str, rules_path: Path, source_root: Path) -> dict[str, Any]:
    entries: dict[str, str] = {}
    evidence: list[dict[str, str]] = []
    if game == "fortunes-weave":
        rules = json.loads(rules_path.read_text(encoding="utf-8"))
        people = {person["personId"].removeprefix("PID_"): person["name"] for person in rules["people"]}
        person_file = source_root / "sources/cache/support-transcripts/translations/characters/profiles/Person.json"
        person = json.loads(person_file.read_text(encoding="utf-8"))
        for record in person["records"]:
            source_jp = record["text"].get("jp", "").strip()
            official_en = record["text"].get("official_en", "").strip()
            if source_jp in people and official_en and official_en != "?":
                previous = entries.setdefault(official_en, people[source_jp])
                if previous != people[source_jp]:
                    raise ValueError(f"Ambiguous source character name in glossary: {official_en}")
        evidence = [{"path": str(person_file), "sha256": digest(person_file.read_bytes())},
                    {"path": str(rules_path), "sha256": digest(rules_path.read_bytes())}]
    elif game == "engage":
        # This existing project dictionary has the exact official game labels used
        # by the prepared Engage roster, including the five Fell Xenologue people.
        packer = Path(__file__).with_name("prepare_android_pack.py")
        tree = ast.parse(packer.read_text(encoding="utf-8"))
        for node in tree.body:
            if isinstance(node, ast.AnnAssign) and isinstance(node.target, ast.Name) and node.target.id == "_ENGAGE_BOSS_ZH":
                entries = ast.literal_eval(node.value)
                break
        if not entries:
            raise ValueError("Existing Engage character-name glossary was not found")
        evidence = [{"path": str(packer), "dictionary": "_ENGAGE_BOSS_ZH", "sha256": digest(canonical(entries))}]
    else:
        raise ValueError(f"Unsupported game: {game}")
    terms_path = Path(__file__).with_name("support_translation_terms.json")
    terms = json.loads(terms_path.read_text(encoding="utf-8"))
    if terms.get("schema_version") != 1:
        raise ValueError("Unsupported support translation terminology schema")
    for entry in terms.get(game, []):
        previous = entries.setdefault(entry["source"], entry["target"])
        if previous != entry["target"] or not entry.get("evidence"):
            raise ValueError(f"Conflicting or unverified support translation term: {entry['source']}")
    evidence.append({"path": str(terms_path), "sha256": digest(terms_path.read_bytes())})
    entries = dict(sorted(entries.items()))
    return {"schema_version": 1, "game_id": game, "entries": entries,
            "sha256": digest(canonical(entries)), "evidence": evidence}


@dataclass(frozen=True)
class SourceLine:
    line_id: str
    text: str
    context: str = ""


def corpus_lines(source: dict[str, Any], game: str) -> list[SourceLine]:
    rows: list[SourceLine] = []
    if game == "fortunes-weave":
        for pair in source["pairs"]:
            english = next((item for item in pair["languages"] if item["language_tag"] == "en"), None)
            if english is None:
                raise ValueError(f"Pair lacks verified official English: {pair['pair_names']}")
            for conversation in english["conversations"]:
                context = "\n".join(line.get("s", "") + ": " + line["t"] for line in conversation["lines"])
                for line in conversation["lines"]:
                    source_key = line.get("source_key")
                    if not source_key:
                        raise ValueError("Original FW line lacks a stable source label")
                    line_id = "\x1f".join((game, conversation["source_path"], conversation["source_group"], source_key))
                    rows.append(SourceLine(line_id, line["t"], context))
    elif game == "engage":
        for pair in source["pairs"]:
            for conversation in pair["ranks"]:
                context = "\n".join(line["speaker"] + ": " + line["text"] for line in conversation["lines"])
                for index, line in enumerate(conversation["lines"]):
                    line_id = "\x1f".join((game, pair["source_url"], conversation["rank"], str(index)))
                    rows.append(SourceLine(line_id, line["text"], context))
    else:
        raise ValueError(f"Unsupported game: {game}")
    seen: dict[str, str] = {}
    for row in rows:
        if row.line_id in seen:
            raise ValueError(f"Duplicate stable source line ID: {row.line_id}")
        if not row.text.strip():
            raise ValueError(f"Empty source line: {row.line_id}")
        seen[row.line_id] = row.text
    return rows


def protect_names(text: str, glossary: dict[str, str]) -> tuple[str, dict[str, str]]:
    selected: dict[str, str] = {}
    names = sorted(glossary, key=lambda name: (-len(name), name))
    if not names:
        return text, selected
    pattern = re.compile(r"(?<![\w])(?:" + "|".join(re.escape(name) for name in names) + r")(?![\w])")

    def replace(match: re.Match[str]) -> str:
        name = match.group(0)
        token = f"ZXN{names.index(name):06d}NXZ"
        selected[token] = glossary[name]
        return token

    return pattern.sub(replace, text), selected


def restore_names(text: str, selected: dict[str, str]) -> str:
    found = set(NAME_TOKEN.findall(text))
    expected = {NAME_TOKEN.fullmatch(token).group(1) for token in selected}
    if found != expected:
        raise ValueError(f"Translation changed the protected character-name token set: {found} != {expected}")
    for token, name in selected.items():
        text = text.replace(token, name)
    return text.strip()


def split_marked_translation(text: str, expected_count: int) -> list[str]:
    matches = list(MARKER.finditer(text))
    indices = [int(match.group(1)) for match in matches]
    if indices != list(range(expected_count)):
        raise ValueError(f"Translated batch marker order/count mismatch: {indices}")
    if text[:matches[0].start()].strip():
        raise ValueError("Unexpected translated content before the first line marker")
    rows = []
    for index, match in enumerate(matches):
        stop = matches[index + 1].start() if index + 1 < len(matches) else len(text)
        row = text[match.end():stop].strip()
        if not row:
            raise ValueError(f"Empty translated text for batch line {index}")
        rows.append(row)
    return rows


def retry_after_seconds(value: str | None) -> float:
    if not value:
        return 0.0
    try:
        return max(0.0, float(value))
    except ValueError:
        try:
            return max(0.0, parsedate_to_datetime(value).timestamp() - time.time())
        except (ValueError, TypeError, OverflowError):
            return 0.0


def translate_request(text: str) -> str:
    import requests
    error: Exception | None = None
    for attempt in range(4):
        try:
            response = requests.get(ENDPOINT, params={
                "client": "gtx", "sl": "en", "tl": "zh-CN", "dt": "t", "q": text,
            }, timeout=(15, 45), headers={"User-Agent": "FireEmblemCompanionData/0.3.3"})
            if response.status_code == 429:
                delay = retry_after_seconds(response.headers.get("Retry-After"))
                if delay > 60:
                    raise RuntimeError(f"Provider requested a {delay:.0f}s cooldown; rerun later using the saved checkpoint")
                time.sleep(max(delay, 2 ** attempt))
                error = RuntimeError("Translation provider rate limited the request")
                continue
            if response.status_code >= 500:
                response.raise_for_status()
            response.raise_for_status()
            payload = response.json()
            result = "".join(segment[0] for segment in payload[0] if segment and isinstance(segment[0], str))
            if not result.strip():
                raise ValueError("Translation provider returned an empty body")
            return result
        except (requests.RequestException, ValueError, TypeError, IndexError) as caught:
            error = caught
            if attempt < 3:
                time.sleep(2 ** attempt)
    raise RuntimeError(f"Translation failed after four bounded attempts: {error}")


def translate_batch(rows: list[SourceLine], glossary: dict[str, str]) -> list[str]:
    protected = [protect_names(row.text, glossary) for row in rows]
    query = "\n\n".join(f"ZXQ{index:06d}QXZ\n{text}" for index, (text, _) in enumerate(protected))
    try:
        translated = split_marked_translation(translate_request(query), len(rows))
        return [restore_names(text, selected) for text, (_, selected) in zip(translated, protected)]
    except ValueError:
        # A batch is never published after lost/reordered separators. Halving the
        # batch retains context where possible and gives a safe one-line fallback.
        if len(rows) == 1:
            source_text, selected = protected[0]
            result = translate_request(source_text)
            return [restore_names(result, selected)]
        midpoint = len(rows) // 2
        return translate_batch(rows[:midpoint], glossary) + translate_batch(rows[midpoint:], glossary)


def cache_key(row: SourceLine, glossary_sha256: str) -> str:
    return digest(canonical([row.line_id, digest(row.text), digest(row.context), "en", "zh-Hans", PROVIDER_REVISION, glossary_sha256]))


def cached_translation(connection: sqlite3.Connection, row: SourceLine, glossary_sha256: str) -> str | None:
    value = connection.execute(
        "SELECT source_text,source_sha256,translated_text,translation_sha256,source_line_id,source_language,target_language,provider_revision,glossary_sha256 "
        "FROM translations WHERE cache_key=?",
        (cache_key(row, glossary_sha256),),
    ).fetchone()
    if value is None:
        return None
    if (value[0] != row.text or value[1] != digest(row.text) or value[3] != digest(value[2]) or not value[2].strip()
            or value[4:] != (row.line_id, "en", "zh-Hans", PROVIDER_REVISION, glossary_sha256)):
        raise ValueError(f"Corrupt/mismatched translation cache entry for {row.line_id}")
    return value[2]


def translate_corpus(rows: list[SourceLine], glossary: dict[str, Any], cache: Path, workers: int, batch_chars: int,
                     local_translator: LocalNllbTranslator | LocalHunyuanTranslator | None = None,
                     cache_only: bool = False) -> dict[str, str]:
    cache.parent.mkdir(parents=True, exist_ok=True)
    with closing(sqlite3.connect(cache)) as connection:
        connection.execute("""CREATE TABLE IF NOT EXISTS translations(
            cache_key TEXT PRIMARY KEY,source_line_id TEXT NOT NULL,source_text TEXT NOT NULL,
            source_sha256 TEXT NOT NULL,source_language TEXT NOT NULL,target_language TEXT NOT NULL,
            provider_revision TEXT NOT NULL,glossary_sha256 TEXT NOT NULL,
            translated_text TEXT NOT NULL,translation_sha256 TEXT NOT NULL)""")
        connection.commit()
        result = {}
        missing = []
        corrections_path = Path(__file__).with_name("support_translation_corrections.json")
        corrections = json.loads(corrections_path.read_text(encoding="utf-8")) if corrections_path.is_file() else {}
        reviewed = {entry["source_line_id"]: entry for entry in corrections.get("corrections", [])}
        for row in rows:
            if row.line_id in reviewed:
                entry = reviewed[row.line_id]
                if entry.get("source_sha256") != digest(row.text) or not entry.get("reason"):
                    raise ValueError(f"Reviewed Chinese correction no longer matches the original line: {row.line_id}")
                if not entry.get("text", "").strip() or re.search(r"[A-Za-z]", entry["text"]):
                    raise ValueError(f"Reviewed Chinese correction is invalid: {row.line_id}")
                result[row.line_id] = entry["text"]
                continue
            previous = cached_translation(connection, row, glossary["sha256"])
            if previous is None:
                missing.append(row)
            else:
                result[row.line_id] = previous
        print(f"Chinese translation checkpoint: {len(result)} cached or source-reviewed, {len(missing)} pending", flush=True)
        if cache_only and missing:
            raise RuntimeError(f"Cache-only translation has {len(missing)} missing source lines; no provider was contacted")
        batches: list[list[SourceLine]] = []
        batch: list[SourceLine] = []
        size = 0
        for row in missing:
            extra = len(row.text) + 30
            if batch and (size + extra > batch_chars or
                          isinstance(local_translator, LocalHunyuanTranslator) and
                          batch[-1].line_id.rsplit("\x1f", 1)[0] != row.line_id.rsplit("\x1f", 1)[0]):
                batches.append(batch)
                batch, size = [], 0
            batch.append(row)
            size += extra
        if batch:
            batches.append(batch)
        batch_errors: dict[str, str] = {}
        max_workers = 6 if isinstance(local_translator, LocalHunyuanTranslator) else 3
        with ThreadPoolExecutor(max_workers=max(1, min(workers, max_workers))) as pool:
            translate = local_translator if local_translator is not None else translate_batch
            futures = {pool.submit(translate, batch, glossary["entries"]): batch for batch in batches}
            for ordinal, future in enumerate(as_completed(futures), start=1):
                source_rows = futures[future]
                try:
                    translated_rows = future.result()
                except Exception as error:
                    batch_errors.update({row.line_id: f"{type(error).__name__}: {error}" for row in source_rows})
                    translated_rows = [None] * len(source_rows)
                if len(source_rows) != len(translated_rows):
                    raise ValueError("Translation batch did not return one result per source line")
                with connection:
                    for row, translated in zip(source_rows, translated_rows):
                        if translated is None:
                            continue
                        try:
                            validate_chinese_support_body(row.text, translated, list(glossary["entries"].values()))
                        except ValueError as error:
                            batch_errors[row.line_id] = str(error)
                            continue
                        connection.execute("INSERT OR REPLACE INTO translations VALUES(?,?,?,?,?,?,?,?,?,?)", (
                            cache_key(row, glossary["sha256"]), row.line_id, row.text, digest(row.text), "en", "zh-Hans",
                            PROVIDER_REVISION, glossary["sha256"], translated, digest(translated),
                        ))
                        result[row.line_id] = translated
                print(f"Chinese translation checkpoint: {len(result)}/{len(rows)} lines ({ordinal}/{len(batches)} batches)", flush=True)
        if len(result) != len(rows):
            failed_path = cache.with_suffix(".failed.json")
            failures = getattr(local_translator, "failures", {})
            failed_path.write_text(json.dumps({"provider_revision": PROVIDER_REVISION,
                "failed_lines": [{"source_line_id": row.line_id, "source_sha256": digest(row.text),
                                  "reason": failures.get(row.line_id, batch_errors.get(row.line_id, "No valid translation returned"))}
                                 for row in rows if row.line_id not in result]}, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
            raise RuntimeError(f"{len(rows) - len(result)} source lines failed translation validation; valid checkpoints saved, inspect {failed_path}")
        return result


def render_translated_corpus(source: dict[str, Any], game: str, rows: list[SourceLine], translations: dict[str, str],
                             source_sha256: str, glossary: dict[str, Any]) -> dict[str, Any]:
    corrections_path = Path(__file__).with_name("support_translation_corrections.json")
    if corrections_path.is_file():
        corrections = json.loads(corrections_path.read_text(encoding="utf-8"))
        source_by_id = {row.line_id: row for row in rows}
        translations = dict(translations)
        applied = 0
        for correction in corrections.get("corrections", []):
            if correction["game_id"] != game or correction["source_line_id"] not in source_by_id:
                continue
            row = source_by_id[correction["source_line_id"]]
            if digest(row.text) != correction["source_sha256"]:
                raise ValueError(f"Reviewed translation correction is stale: {row.line_id}")
            if not correction.get("reason") or not correction.get("text", "").strip():
                raise ValueError("Reviewed translation correction lacks its source-comparison rationale")
            translations[row.line_id] = correction["text"]
            applied += 1
    else:
        applied = 0
    terminology_path = Path(__file__).with_name("support_translation_terms.json")
    terminology = json.loads(terminology_path.read_text(encoding="utf-8"))
    normalized_terms = 0
    translations = dict(translations)
    for row in rows:
        for entry in terminology.get("postprocess", {}).get(game, []):
            if entry["source"] not in row.text:
                continue
            for variant in entry["variants"]:
                if variant in translations[row.line_id]:
                    translations[row.line_id] = translations[row.line_id].replace(variant, entry["target"])
                    normalized_terms += 1
    for row in rows:
        try:
            validate_chinese_support_body(row.text, translations[row.line_id], list(glossary["entries"].values()))
        except ValueError as error:
            raise ValueError(f"{error} for {row.line_id}") from error
    cache_records = [[row.line_id, digest(row.text), digest(translations[row.line_id])] for row in rows]
    metadata = {
        "kind": "machine", "provider_name": PROVIDER_NAME, "provider_url": PROVIDER_URL,
        "provider_revision": PROVIDER_REVISION, "source_language_tag": "en" if game == "fortunes-weave" else "en-US",
        "target_language_tag": "zh-Hans", "source_sha256": source_sha256,
        "glossary_sha256": glossary["sha256"], "cache_sha256": digest(canonical(cache_records)),
        "translated_lines": len(rows),
        "reviewed_corrections": applied,
        "corrections_sha256": digest(corrections_path.read_bytes()) if corrections_path.is_file() else digest(""),
        "terminology_sha256": digest(terminology_path.read_bytes()),
        "term_normalizations": normalized_terms,
    }
    result = deepcopy(source)
    index = 0
    if game == "fortunes-weave":
        for pair in result["pairs"]:
            english = next(language for language in pair["languages"] if language["language_tag"] == "en")
            chinese = deepcopy(english)
            chinese.update(language_tag="zh-Hans", language_label="中文译文", translation=metadata,
                           source_title=f"中文译文（{PROVIDER_NAME}）；《万缕千丝》英文原文档案")
            for conversation in chinese["conversations"]:
                for line in conversation["lines"]:
                    row = rows[index]
                    if line["t"] != row.text:
                        raise ValueError("Translation overlay does not match the source-line sequence")
                    line.update(t=translations[row.line_id], original_text=row.text,
                                source_line_id=row.line_id, source_text_sha256=digest(row.text),
                                translation_sha256=digest(translations[row.line_id]))
                    if re.fullmatch(r"モブ\d+", line.get("s", "")):
                        line["s"] = "路人" + line["s"].removeprefix("モブ")
                    index += 1
            pair["languages"] = [language for language in pair["languages"] if language["language_tag"] != "zh-Hans"] + [chinese]
        result["source_title"] = "《万缕千丝》支援对话原文与中文译文"
        result["coverage"]["rank_conversations"] = sum(len(language["conversations"]) for pair in result["pairs"] for language in pair["languages"])
        result["coverage"]["language_lines"] = sum(len(conversation["lines"]) for pair in result["pairs"] for language in pair["languages"] for conversation in language["conversations"])
        all_lines = [line for pair in result["pairs"] for language in pair["languages"]
                     for conversation in language["conversations"] for line in conversation["lines"]]
        result["coverage"]["choice_lines"] = sum(line.get("kind") == "choice" for line in all_lines)
        result["coverage"]["branch_tagged_speech_lines"] = sum(
            line.get("kind", "speech") == "speech" and bool(line.get("branch_tag")) for line in all_lines
        )
        result["coverage"]["chinese_translation_lines"] = len(rows)
    elif game == "engage":
        result["language"] = "zh-Hans"
        result["translation"] = metadata
        for pair in result["pairs"]:
            for rank in pair["ranks"]:
                for line in rank["lines"]:
                    row = rows[index]
                    if line["text"] != row.text:
                        raise ValueError("DLC translation overlay does not match the source-line sequence")
                    line.update(text=translations[row.line_id], original_text=row.text,
                                source_line_id=row.line_id, source_text_sha256=digest(row.text),
                                translation_sha256=digest(translations[row.line_id]))
                    line["speaker"] = glossary["entries"].get(line["speaker"], line["speaker"])
                    index += 1
    if index != len(rows):
        raise ValueError("Translation overlay did not consume every source line")
    result["translation"] = metadata
    return result


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--game", choices=("fortunes-weave", "engage"), required=True)
    parser.add_argument("--source", type=Path, required=True)
    parser.add_argument("--game-root", type=Path, required=True)
    parser.add_argument("--buddy-rules", type=Path, default=Path(__file__).resolve().parents[2] / "core-domain/src/main/resources/buddy/rules-v1.json")
    parser.add_argument("--cache", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    parser.add_argument("--workers", type=int, default=3)
    parser.add_argument("--batch-chars", type=int, default=2500)
    parser.add_argument("--sample-conversations", type=int, default=0)
    parser.add_argument("--sample-source", help="Select the exact FW bank/path substring or DLC page substring for sample review")
    parser.add_argument("--local-model", type=Path, help="Pinned CTranslate2 NLLB model; no network requests are made")
    parser.add_argument("--device", choices=("cuda", "cpu"), default="cuda")
    parser.add_argument("--local-endpoint", help="Local llama.cpp server endpoint for pinned Hunyuan translation")
    parser.add_argument("--hy-model-manifest", type=Path, help="Pinned Hunyuan model/runtime provenance manifest")
    parser.add_argument("--cache-only", action="store_true", help="Regenerate from verified cached translations and reviewed corrections without a model server")
    args = parser.parse_args()
    source_bytes = args.source.read_bytes()
    source = json.loads(source_bytes)
    glossary = build_glossary(args.game, args.buddy_rules, args.game_root)
    if args.sample_conversations:
        source = deepcopy(source)
        if args.sample_source:
            source["pairs"] = [pair for pair in source["pairs"] if args.sample_source in
                               (" ".join(pair.get("source_paths", [])) if args.game == "fortunes-weave" else pair["source_url"])]
        source["pairs"] = source["pairs"][:1]
        if args.game == "fortunes-weave":
            for language in source["pairs"][0]["languages"]:
                language["conversations"] = language["conversations"][:args.sample_conversations]
        else:
            source["pairs"][0]["ranks"] = source["pairs"][0]["ranks"][:args.sample_conversations]
    rows = corpus_lines(source, args.game)
    if args.cache_only:
        if args.local_endpoint or args.local_model:
            parser.error("--cache-only cannot start a translation model")
        previous = json.loads(args.output.read_text(encoding="utf-8"))
        provenance = previous["translation"]
        global PROVIDER_NAME, PROVIDER_URL, PROVIDER_REVISION
        PROVIDER_NAME = provenance["provider_name"]
        PROVIDER_URL = provenance["provider_url"]
        PROVIDER_REVISION = provenance["provider_revision"]
        local_translator = None
    elif args.local_endpoint:
        if args.hy_model_manifest is None:
            parser.error("--local-endpoint requires --hy-model-manifest")
        local_translator = LocalHunyuanTranslator(args.local_endpoint, args.hy_model_manifest)
    else:
        local_translator = LocalNllbTranslator(args.local_model, args.device) if args.local_model else None
    worker_count = 1 if isinstance(local_translator, LocalNllbTranslator) else args.workers
    translations = translate_corpus(rows, glossary, args.cache, worker_count, args.batch_chars, local_translator,
                                    cache_only=args.cache_only)
    result = render_translated_corpus(source, args.game, rows, translations, digest(source_bytes), glossary)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    args.output.with_suffix(".glossary.json").write_text(json.dumps(glossary, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(canonical(result["translation"]), flush=True)


if __name__ == "__main__":
    main()
