from pathlib import Path
import json
import sqlite3
import sys
import tempfile
import unittest


sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from prepare_support_transcripts import (  # noqa: E402
    ENGAGE_FEMALE_ALEAR_ID,
    ENGAGE_MALE_ALEAR_ID,
    attach_engage_support_transcripts,
    prepare_fortunes_weave,
    solve_pair_code_map,
)


def buddy_rules() -> dict:
    return {
        "schemaVersion": 1,
        "revision": "test-revision",
        "people": [
            {"personId": "PID_JP_A", "name": "甲"},
            {"personId": "PID_JP_B", "name": "乙"},
            {"personId": "PID_JP_C", "name": "丙"},
        ],
    }


def make_bank(name: str, ids: list[str], rank: str = "C", lines: list[dict] | None = None) -> dict:
    return {
        "source_path": f"translations/supports/test/{name}",
        "source_sha256": "a" * 64,
        "speaker_source_ids": ids,
        "transcripts": [{
            "language_tag": "en", "language_label": "官方英语",
            "conversations": [{
                "rank": rank, "source_group": f"MID_SE_{name[:-5]}_{rank}",
                "lines": lines or [{
                    "kind": "speech", "speaker_source_id": ids[0], "t": "Hello.",
                    "source_key": f"MID_SE_{name[:-5]}_{rank}_001", "source_sequence": 1,
                    "branch_tag": None, "branch_option": None, "branch_phase": None,
                    "original_bank_sha256": "a" * 64,
                }],
            }],
        }],
    }


class SupportTranscriptPreparationTests(unittest.TestCase):
    def test_pair_code_map_requires_unique_source_backed_assignment(self):
        banks = [
            make_bank("SE_A_B_C.json", ["JP_A", "JP_B"]),
            make_bank("SE_A_C_C.json", ["JP_A", "JP_C"]),
            make_bank("SE_B_C_C.json", ["JP_B", "JP_C"]),
        ]
        code_map, evidence = solve_pair_code_map(banks, {"JP_A": "甲", "JP_B": "乙", "JP_C": "丙"})
        self.assertEqual({"A": "甲", "B": "乙", "C": "丙"}, code_map)
        self.assertEqual(2, len(evidence["A"]))

        ambiguous = [make_bank("SE_X_Y_C.json", ["JP_A", "JP_B"])]
        with self.assertRaisesRegex(ValueError, "not uniquely determined"):
            solve_pair_code_map(ambiguous, {"JP_A": "甲", "JP_B": "乙"})

    def test_preparation_preserves_choices_branch_metadata_and_source_variant(self):
        with tempfile.TemporaryDirectory() as temporary:
            rules = Path(temporary) / "buddy-rules.json"
            rules.write_text(json.dumps(buddy_rules(), ensure_ascii=False), encoding="utf-8")
            bank_a = make_bank("SE_A_B_C.json", ["JP_A", "JP_B"], lines=[
                {
                    "kind": "choice", "speaker_source_id": None, "t": "<NCA>Choice text",
                    "source_key": "choice-001", "source_sequence": 1,
                    "branch_tag": "NCA", "branch_option": "A", "branch_phase": "PROMPT",
                    "original_bank_sha256": "a" * 64,
                },
                {
                    "kind": "speech", "speaker_source_id": "JP_B", "t": "<ACA>Reply <#TAG:0000:0003:0002:FF00>now.",
                    "source_key": "reply-002", "source_sequence": 2,
                    "branch_tag": "ACA", "branch_option": "A", "branch_phase": "REPLY",
                    "original_bank_sha256": "a" * 64,
                },
            ])
            source = {"schema_version": 1, "source_revision": "994d45603c056ca8a9a883827f51092382e87f3c",
                      "coverage": {"dialogue_lines": 26830, "speech_lines": 25888, "choice_lines": 942},
                      "banks": [bank_a, make_bank("SE_A_B_B.json", ["JP_A", "JP_B"], rank="C"),
                                make_bank("SE_A_C_B.json", ["JP_A", "JP_C"]),
                                make_bank("SE_B_C_C.json", ["JP_B", "JP_C"])]}
            prepared = prepare_fortunes_weave(source, rules, validate_coverage=False)
            self.assertEqual(3, prepared["coverage"]["mapped_pairs"])
            self.assertEqual(4, prepared["coverage"]["rank_conversations"])
            pair = next(row for row in prepared["pairs"] if set(row["pair_names"]) == {"甲", "乙"})
            self.assertEqual({"版本 1", "版本 2"}, {
                conversation.get("variant_label") for conversation in pair["languages"][0]["conversations"]
            })
            conversation = next(
                conv for conv in pair["languages"][0]["conversations"]
                if any(line["kind"] == "choice" for line in conv["lines"])
            )
            self.assertEqual("版本 2", conversation["variant_label"])
            lines = conversation["lines"]
            self.assertEqual(("", "Choice text", "choice", "NCA", "A", "PROMPT"),
                             (lines[0]["s"], lines[0]["t"], lines[0]["kind"], lines[0]["branch_tag"],
                              lines[0]["branch_option"], lines[0]["branch_phase"]))
            self.assertEqual(("乙", "Reply now.", "ACA", "A", "REPLY"),
                             (lines[1]["s"], lines[1]["t"], lines[1]["branch_tag"],
                              lines[1]["branch_option"], lines[1]["branch_phase"]))

    def test_engage_attachment_keeps_exact_aLear_variants_and_dlc_source_hashes(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = Path(temporary)
            extract_dir = root / "sources" / "extracts"
            extract_dir.mkdir(parents=True)
            zh = {
                "schema_version": 1,
                "source_revision": "99677e4cad22b636bee4af5a3052003bed17c443",
                "coverage": {"source_pairs": 208, "rank_conversations": 659, "spoken_lines": 15017, "includes_dlc": False},
                "pairs": [{
                    "source_pair_id": "R_Lueur_Alfred",
                    "actors": [{"source_id": "Lueur", "name_zh": "琉尔"},
                               {"source_id": "Alfred", "name_zh": "阿尔弗雷德"}],
                    "conversations": [{"rank": "C", "lines": [{"s": "阿尔弗雷德", "t": "base"}]}],
                    "female_conversations": [{"rank": "C", "lines": [{"s": "阿尔弗雷德", "t": "female"}]}],
                    "source_title": "Engage original game text",
                    "source_url": "https://github.com/example/base.csv",
                    "source_revision": "99677e4cad22b636bee4af5a3052003bed17c443",
                    "source_sha256": "b" * 64,
                }],
            }
            (extract_dir / "engage-supports-zh.json").write_text(json.dumps(zh, ensure_ascii=False), encoding="utf-8")
            dlc_url = "https://serenesforest.net/engage/script/support-conversations/test-alear-x-gregory/"
            dlc = {"schema_version": 1, "source_revision": "test-pinned-page", "pairs": [{
                "source_url": dlc_url, "pair_names": ["Alear", "Gregory"],
                "ranks": [{"rank": "C", "lines": [{"speaker": "Alear", "text": "DLC text"}]}],
            }]}
            manifest = {"pages": [{"source_url": dlc_url, "sha256": "c" * 64}]}
            (extract_dir / "engage-dlc-supports-en.json").write_text(json.dumps(dlc), encoding="utf-8")
            (extract_dir / "engage-dlc-supports-manifest.json").write_text(json.dumps(manifest), encoding="utf-8")

            with sqlite3.connect(":memory:") as connection:
                connection.execute("CREATE TABLE content_entries(id TEXT,category_id TEXT,title TEXT,title_en TEXT)")
                connection.executemany("INSERT INTO content_entries VALUES(?,?,?,?)", [
                    (ENGAGE_MALE_ALEAR_ID, "characters", "琉尔", "Alear"),
                    (ENGAGE_FEMALE_ALEAR_ID, "characters", "琉尔", "Alear"),
                    ("characters:alfred", "characters", "阿尔弗雷德", "Alfred"),
                    ("characters:gregory", "characters", "孤雷葛里", "Gregory"),
                ])
                summary = attach_engage_support_transcripts(connection, root, validate_coverage=False)
                rows = connection.execute(
                    "SELECT pair_key,language_tag,conversations_json,source_sha256 FROM support_transcripts ORDER BY language_tag,pair_key"
                ).fetchall()
                self.assertEqual(4, summary["transcripts"])
                self.assertEqual(4, len(rows))
                zh_rows = [row for row in rows if row[1] == "zh-CN"]
                self.assertEqual(2, len(zh_rows))
                texts = {json.loads(row[2])[0]["lines"][0]["t"] for row in zh_rows}
                self.assertEqual({"base", "female"}, texts)
                en_rows = [row for row in rows if row[1] == "en-US"]
                self.assertEqual(2, len(en_rows))
                self.assertEqual({"c" * 64}, {row[3] for row in en_rows})

                from translate_support_dialogues import corpus_lines, render_translated_corpus, digest
                original_bytes = (extract_dir / "engage-dlc-supports-en.json").read_bytes()
                source_lines = corpus_lines(dlc, "engage")
                chinese = render_translated_corpus(dlc, "engage", source_lines,
                    {source_lines[0].line_id: "中文支援对话。"}, digest(original_bytes),
                    {"entries": {"Alear": "琉尔", "Gregory": "孤雷葛里"}, "sha256": "d" * 64})
                chinese_file = extract_dir / "engage-dlc-supports-zh.json"
                chinese_file.write_text(json.dumps(chinese, ensure_ascii=False), encoding="utf-8")
                summary = attach_engage_support_transcripts(connection, root, validate_coverage=False)
                self.assertEqual(6, summary["transcripts"])
                self.assertEqual(2, connection.execute("SELECT COUNT(*) FROM support_transcript_translations").fetchone()[0])
                payload = connection.execute("SELECT conversations_json FROM support_transcripts WHERE language_tag='zh-Hans' LIMIT 1").fetchone()[0]
                translated_line = json.loads(payload)[0]["lines"][0]
                self.assertEqual(("中文支援对话。", "DLC text"), (translated_line["t"], translated_line["original_text"]))
                chinese["pairs"][0]["ranks"][0]["lines"][0]["source_line_id"] = "wrong-page"
                chinese_file.write_text(json.dumps(chinese, ensure_ascii=False), encoding="utf-8")
                with self.assertRaisesRegex(ValueError, "stable line ID"):
                    attach_engage_support_transcripts(connection, root, validate_coverage=False)


if __name__ == "__main__":
    unittest.main()
