#!/usr/bin/env python3
"""Retain the current minor series' earlier changelog sections in release notes."""
from __future__ import annotations

import re
import sys
from pathlib import Path

HEADER = re.compile(r"^##\s+\[?v?(\d+)\.(\d+)\.(\d+)\]?(?=\s|$)[^\n]*\n", re.M)
BEGIN = "<!-- series-changelog:start -->"
END = "<!-- series-changelog:end -->"


def previous_sections(version: str, changelog: str) -> list[tuple[str, str]]:
    current = tuple(map(int, version.removeprefix("v").split(".")))
    if len(current) != 3:
        raise ValueError(f"Expected X.Y.Z, got {version}")
    matches = list(HEADER.finditer(changelog))
    sections = []
    for i, match in enumerate(matches):
        parsed = tuple(map(int, match.groups()))
        if parsed[:2] != current[:2] or parsed >= current:
            continue
        end = matches[i + 1].start() if i + 1 < len(matches) else len(changelog)
        section = changelog[match.end():end].strip()
        # Omit historical screenshot galleries so each Release shows only its own images.
        section = re.sub(r"\n?###\s+实机界面预览\s*\n.*?(?=\n###\s+|\Z)", "", section, flags=re.S).strip()
        section = re.sub(r"<table>.*?</table>", "", section, flags=re.S)
        section = re.sub(r"^!\[[^\]]*\]\([^\n)]+\)\s*$", "", section, flags=re.M).strip()
        if section:
            sections.append((parsed, section))
    return [(".".join(map(str, v)), section) for v, section in sorted(sections, reverse=True)]


def add_series_notes(body: str, version: str, changelog: str) -> str:
    # Replace our own generated block, rather than accumulating duplicate text.
    body = re.sub(
        re.escape(BEGIN) + r".*?" + re.escape(END) + r"\n*",
        "",
        body,
        flags=re.S,
    )
    sections = previous_sections(version, changelog)
    if not sections:
        return body
    block = [BEGIN, "### 本系列累计功能更新", "",
             "以下为同一版本系列之前已发布的更新内容，供从旧版直接升级的用户参考，并非本次补丁新增功能。", ""]
    for ver, section in sections:
        block.extend([f"#### v{ver}", "",
                      re.sub(r"^(#{3,5})(?=\s)", r"\1##", section, flags=re.M), ""])
    block.extend([END, ""])
    marker = re.search(r"^### 安装包 SHA-256 校验\s*$", body, re.M)
    index = marker.start() if marker else len(body)
    return body[:index].rstrip() + "\n\n" + "\n".join(block) + "\n" + body[index:].lstrip()


def main() -> None:
    if len(sys.argv) != 3:
        raise SystemExit("Usage: release-changelog.py VERSION NOTES_FILE")
    version, file = sys.argv[1:]
    path = Path(file)
    changelog = Path("CHANGELOG.md")
    if changelog.is_file():
        original = path.read_text(encoding="utf-8")
        updated = add_series_notes(original, version, changelog.read_text(encoding="utf-8"))
        if updated != original:
            path.write_text(updated, encoding="utf-8")


if __name__ == "__main__":
    main()
