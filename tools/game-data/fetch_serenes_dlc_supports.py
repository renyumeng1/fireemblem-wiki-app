#!/usr/bin/env python3
"""Rebuild the verified Engage DLC transcript cache from pinned Serenes pages."""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
import re
import time

from bs4 import BeautifulSoup, NavigableString, Tag
import requests

SOURCE_REVISION = "serenesforest-pages-2026-11-30"
RANK = re.compile(r"^([CBAS])\s+Support$", re.I)


def utterances(paragraph: Tag) -> list[dict[str, str]]:
    rows: list[dict[str, str]] = []
    speaker = ""
    pieces: list[str] = []

    def flush() -> None:
        text = "".join(pieces)
        text = re.sub(r"[ \t]+\n", "\n", text)
        text = re.sub(r"\n[ \t]+", "\n", text).strip()
        if text:
            rows.append({"speaker": speaker, "text": text})
        pieces.clear()

    for element in paragraph.descendants:
        if isinstance(element, NavigableString):
            is_speaker_label = any(
                parent.name in ("strong", "b") and parent.get_text(" ", strip=True).endswith(":")
                for parent in element.parents if parent is not paragraph
            )
            if not is_speaker_label:
                pieces.append(str(element))
        elif isinstance(element, Tag):
            label = element.get_text(" ", strip=True)
            if element.name in ("strong", "b") and label.endswith(":"):
                flush()
                speaker = label[:-1].strip()
            elif element.name == "br":
                pieces.append("\n")
    flush()
    marker_count = sum(
        element.get_text(" ", strip=True).endswith(":")
        for element in paragraph.find_all(["strong", "b"])
    )
    if marker_count != len(rows):
        raise ValueError(f"Speaker/text coverage mismatch: {marker_count} source markers vs {len(rows)} utterances")
    return rows


def parse_page(html: bytes, url: str) -> dict:
    soup = BeautifulSoup(html, "html.parser")
    entry = soup.select_one("#content .entry")
    if entry is None:
        raise ValueError("Missing verified Serenes Forest content selector")
    title_node = soup.select_one("#content h2")
    title = title_node.get_text(" ", strip=True) if title_node else ""
    names = title.split(" x ")
    if len(names) != 2:
        raise ValueError(f"Unexpected support pair title: {title}")
    ranks = []
    for heading in entry.find_all(["h2", "h3", "h4"], recursive=False):
        heading_text = heading.get_text(" ", strip=True)
        match = RANK.fullmatch(heading_text)
        if match:
            rank = match.group(1).upper()
        elif heading_text.lower() == "ring support":
            rank = "S"
        else:
            continue
        lines = []
        notes = []
        for sibling in heading.next_siblings:
            if isinstance(sibling, Tag) and sibling.name in ("h2", "h3", "h4"):
                break
            if not isinstance(sibling, Tag):
                continue
            if sibling.name == "p":
                lines.extend(utterances(sibling))
            elif sibling.get_text(" ", strip=True):
                notes.append(sibling.get_text("\n", strip=True))
        if not lines:
            raise ValueError(f"No spoken text for {title} rank {rank}")
        ranks.append({"rank": rank, "source_heading": heading_text, "lines": lines, "notes": notes})
    rank_keys = [rank["rank"] for rank in ranks]
    if not {"C", "B", "A"}.issubset(rank_keys) or len(rank_keys) != len(set(rank_keys)):
        raise ValueError(f"Missing/duplicate ranks for {title}: {rank_keys}")
    return {"source_url": url, "language": "en-US", "pair_names": names, "title": title, "ranks": ranks}


def fetch_or_read(url: str, expected_sha256: str, cache_file: Path) -> bytes:
    if cache_file.is_file():
        raw = cache_file.read_bytes()
    else:
        response = None
        error = None
        for attempt in range(3):
            try:
                response = requests.get(url, timeout=30)
                response.raise_for_status()
                break
            except Exception as exc:
                error = exc
                time.sleep(1 + attempt)
        if response is None:
            raise RuntimeError(f"Could not acquire pinned Serenes Forest page {url}: {error}")
        raw = response.content
    actual = hashlib.sha256(raw).hexdigest()
    if actual != expected_sha256:
        raise ValueError(f"Pinned source SHA-256 mismatch for {url}: {actual} != {expected_sha256}")
    if not cache_file.exists():
        cache_file.parent.mkdir(parents=True, exist_ok=True)
        cache_file.write_bytes(raw)
    return raw


def build(index_path: Path, manifest_path: Path, cache: Path, output: Path) -> dict:
    index = json.loads(index_path.read_text(encoding="utf-8"))
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    urls = index.get("dlc_pair_urls", [])
    pages = manifest.get("pages", [])
    if manifest.get("schema_version") != 1 or len(urls) != 23 or len(pages) != len(urls):
        raise ValueError("Expected the pinned 23-page Serenes Forest DLC source index")
    page_by_url = {page["source_url"]: page for page in pages}
    if set(page_by_url) != set(urls):
        raise ValueError("Serenes Forest source index does not match the cached provenance manifest")
    metadata = []
    pairs = []
    for url in urls:
        page = page_by_url[url]
        if not re.fullmatch(r"[0-9a-f]{64}", page.get("sha256", "")):
            raise ValueError(f"Missing pinned page hash for {url}")
        raw_file = page.get("raw_file", "")
        if Path(raw_file).name != raw_file or not raw_file.endswith(".html"):
            raise ValueError(f"Unsafe source cache filename: {raw_file}")
        raw = fetch_or_read(url, page["sha256"], cache / raw_file)
        parsed = parse_page(raw, url)
        if parsed["pair_names"] != page.get("pair_names") or [r["rank"] for r in parsed["ranks"]] != page.get("ranks"):
            raise ValueError(f"Parsed source identity/rank mismatch for {url}")
        parsed["source_sha256"] = page["sha256"]
        pairs.append(parsed)
        metadata.append({**page, "bytes": len(raw), "http_status": 200})
    result = {
        "schema_version": 1,
        "source": "Serenes Forest original Engage game-script transcripts",
        "source_revision": SOURCE_REVISION,
        "source_index": index.get("index_url", ""),
        "language": "en-US",
        "pairs": pairs,
    }
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(json.dumps(result, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    manifest_path.write_text(json.dumps({**manifest, "pages": metadata}, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return {
        "pairs": len(pairs),
        "ranks": sum(len(pair["ranks"]) for pair in pairs),
        "utterances": sum(len(rank["lines"]) for pair in pairs for rank in pair["ranks"]),
        "source_revision": SOURCE_REVISION,
    }


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--index", type=Path, required=True)
    parser.add_argument("--manifest", type=Path, required=True)
    parser.add_argument("--cache", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    print(json.dumps(build(args.index, args.manifest, args.cache, args.output), ensure_ascii=False))


if __name__ == "__main__":
    main()
