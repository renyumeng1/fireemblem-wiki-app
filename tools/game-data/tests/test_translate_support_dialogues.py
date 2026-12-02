from copy import deepcopy
import hashlib
import json
from pathlib import Path
import sqlite3
import sys
import tempfile
from types import SimpleNamespace
import unittest
from unittest.mock import Mock, patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from translate_support_dialogues import (
    LocalHunyuanTranslator, SourceLine, cache_key, canonical, corpus_lines, digest, protect_names,
    render_translated_corpus, restore_names, split_marked_translation, translate_corpus, unwrap_formatted_translation,
)
from prepare_support_transcripts import (
    prepared_source_sha256_variants,
    store_support_translation_metadata,
    validate_prepared_chinese_source_binding,
    validate_chinese_support_body,
    validate_translation_line,
)


class ChineseSupportTranslationTests(unittest.TestCase):
    def test_chinese_body_rejects_single_letter_pronouns_and_short_english_fragments(self):
        original = "I lost the Mage Dragons."
        for text in ("I失去了法师龙。", "请手下留情，'K？", "Hm，那匹马来了。"):
            translated = {
                "t": text, "original_text": original, "source_line_id": "exact/rank/line",
                "source_text_sha256": digest(original), "translation_sha256": digest(text),
            }
            with self.subTest(text=text):
                with self.assertRaisesRegex(ValueError, "untranslated foreign letters"):
                    validate_translation_line(original, translated)

        for symbol in ("……", "♪"):
            validate_translation_line(symbol, {
                "t": symbol, "original_text": symbol, "source_line_id": "exact/rank/line",
                "source_text_sha256": digest(symbol), "translation_sha256": digest(symbol),
            })

    def test_chinese_body_rejects_mixed_scripts_and_context_echoes(self):
        original = "I didn't want them to feel, you know...alone."
        targets = (
            "我เองもその魅力を理解するのが難しい。",
            "我的学生들과你的年龄差不多。",
            "罗蕾塔：我不想让他们孤单。\n路人：我们来帮忙。\n罗蕾塔：谢谢你们。",
            "这是一整段不属于当前单句的上下文。" * 50,
        )
        for text in targets:
            with self.subTest(text=text):
                with self.assertRaisesRegex(ValueError, "untranslated foreign letters|leaked conversation context"):
                    validate_translation_line(original, {
                        "t": text, "original_text": original, "source_line_id": "exact/rank/line",
                        "source_text_sha256": digest(original), "translation_sha256": digest(text),
                    })

    def test_chinese_body_rejects_format_and_speaker_labels_but_preserves_normal_colons(self):
        for text in ("简体中文：我明白了。", "乌修拉：我明白了。", "这段文字描述了两人如何和好。"):
            with self.subTest(text=text):
                with self.assertRaisesRegex(ValueError, "format label|speaker label|conversation summary"):
                    validate_chinese_support_body("I understand.", text, ["乌修拉"])
        validate_chinese_support_body("Here's what I say: I understand.", "我的回答是：我明白了。", ["乌修拉"])

    def test_prepared_chinese_source_binding_accepts_exact_lf_crlf_and_rejects_edits(self):
        conversation = {"rank": "C", "source_path": "SE_A_B_C.json", "source_group": "MID_SE_A_B_C",
                        "lines": [{"s": "甲", "t": "Original line", "source_key": "MID_001"}]}
        source = {
            "pairs": [{
                "pair_names": ["甲", "乙"],
                "languages": [
                    {"language_tag": "en", "conversations": [conversation]},
                    {"language_tag": "ja", "conversations": [conversation]},
                ],
            }],
        }
        serialized = json.dumps(source, ensure_ascii=False, indent=2)
        lf_sha = hashlib.sha256((serialized + "\n").encode("utf-8")).hexdigest()
        crlf_sha = hashlib.sha256((serialized.replace("\n", "\r\n") + "\r\n").encode("utf-8")).hexdigest()
        self.assertEqual({lf_sha, crlf_sha}, prepared_source_sha256_variants(source))
        self.assertNotIn(
            hashlib.sha256(json.dumps(source, ensure_ascii=False, separators=(",", ":")).encode("utf-8")).hexdigest(),
            prepared_source_sha256_variants(source),
        )

        translated = deepcopy(source)
        translated["pairs"][0]["languages"].append(
            {"language_tag": "zh-Hans", "conversations": [conversation]}
        )
        translated["translation"] = {"source_sha256": lf_sha}
        validate_prepared_chinese_source_binding(source, translated)
        translated["translation"]["source_sha256"] = crlf_sha
        validate_prepared_chinese_source_binding(source, translated)

        changed_source = deepcopy(source)
        changed_source["pairs"][0]["languages"][0]["conversations"][0]["lines"][0]["t"] = "Edited source line"
        with self.assertRaisesRegex(ValueError, "exact original source"):
            validate_prepared_chinese_source_binding(changed_source, translated)

        changed_pair = deepcopy(translated)
        changed_pair["pairs"][0]["pair_names"][0] = "丙"
        with self.assertRaisesRegex(ValueError, "pair identity or text"):
            validate_prepared_chinese_source_binding(source, changed_pair)

    def test_marker_alignment_rejects_missing_reordered_and_empty_rows(self):
        self.assertEqual(["甲", "乙"], split_marked_translation("ZXQ000000QXZ\n甲\nZXQ000001QXZ\n乙", 2))
        for value in ("ZXQ000001QXZ\n甲\nZXQ000000QXZ\n乙", "ZXQ000000QXZ\n甲", "ZXQ000000QXZ\n\nZXQ000001QXZ\n乙",
                      "ZXQ000000QXZ\n甲\nZXQ000000QXZ\n乙"):
            with self.assertRaises(ValueError):
                split_marked_translation(value, 2)

    def test_exact_dummy_format_echo_does_not_discard_or_reassign_marked_lines(self):
        body = "<target>str</target>\n<sn>ZXQ000000QXZ\n甲。</sn><sn>ZXQ000001QXZ\n乙。</sn></target>"
        self.assertEqual(["甲。", "乙。"], split_marked_translation(unwrap_formatted_translation(body), 2))
        self.assertEqual(["str"], split_marked_translation(unwrap_formatted_translation("<target><sn>ZXQ000000QXZ\nstr</sn></target>"), 1))
        self.assertEqual(["甲。"], split_marked_translation(unwrap_formatted_translation("<target>str</target>\n<source><sn>ZXQ000000QXZ\n甲。</sn></target>"), 1))
        with self.assertRaises(ValueError):
            split_marked_translation(unwrap_formatted_translation("Unmarked invented preface\n" + body), 2)

    def test_verified_glossary_protects_whole_names_and_rejects_missing_tokens(self):
        protected, names = protect_names("Dante and Eshmel. Not Danteson.", {"Dante": "丹提", "Eshmel": "伊修玛尔"})
        self.assertIn("Not Danteson", protected)
        self.assertNotIn("Dante and", protected)
        tokens = {name: token for token, name in names.items()}
        self.assertEqual("丹提和伊修玛尔。", restore_names(tokens["丹提"] + "和" + tokens["伊修玛尔"] + "。", names))
        with self.assertRaises(ValueError):
            restore_names("ZXN000000NXZ。", names)

    def test_bounded_terminology_repair_never_accepts_the_wrong_character(self):
        translator = object.__new__(LocalHunyuanTranslator)
        translator.endpoint = "http://127.0.0.1:18084"
        translator.failures = {}
        row = SourceLine("exact-source-line", "Greetings, Seteth.", "Dante is speaking to Seteth.")

        def response(text):
            return SimpleNamespace(raise_for_status=lambda: None,
                                   json=lambda: {"choices": [{"message": {"content": text}}]})

        with patch.dict(sys.modules, {"requests": SimpleNamespace(post=Mock(
                side_effect=[response("<target><sn>ZXQ000000QXZ\n你好，丹提。</sn></target>"), response("你好，西提司。")]))}):
            self.assertEqual(["你好，西提司。"], translator([row], {"Seteth": "西提司"}))
        with patch.dict(sys.modules, {"requests": SimpleNamespace(post=Mock(
                side_effect=[response("<target><sn>ZXQ000000QXZ\n你好，丹提。</sn></target>"), response("你好，丹提。"), response("你好，丹提。")]))}):
            self.assertEqual([None], translator([row], {"Seteth": "西提司"}))
            self.assertIn("exact-source-line", translator.failures)

    def test_cache_identity_changes_when_source_or_glossary_changes(self):
        row = SourceLine("bank/rank/key", "Original line")
        self.assertNotEqual(cache_key(row, "a" * 64), cache_key(SourceLine(row.line_id, "Edited line"), "a" * 64))
        self.assertNotEqual(cache_key(row, "a" * 64), cache_key(row, "b" * 64))
        self.assertNotEqual(cache_key(row, "a" * 64), cache_key(SourceLine("other-bank/rank/key", row.text), "a" * 64))

    def test_provider_failure_preserves_successful_checkpoint_and_closes_cache(self):
        def fake_translate(rows, glossary):
            if rows[0].text == "Fail":
                raise RuntimeError("Simulated provider error")
            return ["有效译文。"]

        with tempfile.TemporaryDirectory() as temporary:
            cache = Path(temporary) / "translations.db"
            rows = [SourceLine("one", "Good"), SourceLine("two", "Fail")]
            with patch("translate_support_dialogues.translate_batch", side_effect=fake_translate):
                with self.assertRaisesRegex(RuntimeError, "1 source lines"):
                    translate_corpus(rows, {"sha256": "a" * 64, "entries": {}}, cache, workers=2, batch_chars=1)
            with sqlite3.connect(cache) as connection:
                saved = connection.execute("SELECT source_line_id,translated_text FROM translations").fetchall()
                self.assertEqual([("one", "有效译文。")], saved)
            connection.close()
            self.assertEqual("two", json.loads(cache.with_suffix(".failed.json").read_text(encoding="utf-8"))["failed_lines"][0]["source_line_id"])
            cache.unlink()  # Windows catches leaked SQLite handles here.

    def test_cache_only_rejects_missing_rows_without_contacting_provider(self):
        with tempfile.TemporaryDirectory() as temporary:
            cache = Path(temporary) / "translations.db"
            row = SourceLine("uncached-line", "Original line")
            with patch("translate_support_dialogues.translate_batch") as provider:
                with self.assertRaisesRegex(RuntimeError, "Cache-only translation has 1 missing source lines"):
                    translate_corpus([row], {"sha256": "a" * 64, "entries": {}}, cache,
                                     workers=1, batch_chars=100, cache_only=True)
            provider.assert_not_called()

    def test_foreign_fragment_from_any_provider_never_enters_translation_cache(self):
        with tempfile.TemporaryDirectory() as temporary:
            cache = Path(temporary) / "translations.db"
            row = SourceLine("exact-engage-source-line", "I lost the Mage Dragons.")
            with patch("translate_support_dialogues.translate_batch", return_value=["I失去了法师龙。"]):
                with self.assertRaisesRegex(RuntimeError, "1 source lines"):
                    translate_corpus([row], {"sha256": "a" * 64, "entries": {}}, cache, workers=1, batch_chars=2500)
            with sqlite3.connect(cache) as connection:
                self.assertEqual(0, connection.execute("SELECT COUNT(*) FROM translations").fetchone()[0])
            connection.close()

    def test_chinese_overlay_preserves_originals_rank_variants_choices_and_branches(self):
        english = {"language_tag": "en", "language_label": "官方英语", "source_sha256": "a" * 64,
                   "conversations": [{"rank": "A", "source_group": "MID_SE_A_B_A", "source_path": "SE_A_B_A.json",
                                      "variant_label": "版本 2", "lines": [
                       {"s": "", "t": "A choice.", "kind": "choice", "source_key": "MID_1", "source_sequence": 1,
                        "branch_tag": "NCA", "branch_option": "A", "branch_phase": "PROMPT"},
                       {"s": "丹提", "t": "A reply.", "kind": "speech", "source_key": "MID_2", "source_sequence": 2,
                        "branch_tag": "ACA", "branch_option": "A", "branch_phase": "REPLY"},
                   ]}]}
        source = {"schema_version": 1, "coverage": {}, "pairs": [{"pair_names": ["丹提", "伊修玛尔"], "languages": [english]}]}
        untouched = deepcopy(source)
        rows = corpus_lines(source, "fortunes-weave")
        translations = {rows[0].line_id: "一个选项。", rows[1].line_id: "一句回答。"}
        glossary = {"sha256": digest("glossary"), "entries": {}}
        result = render_translated_corpus(source, "fortunes-weave", rows, translations, digest("source"), glossary)
        self.assertEqual(untouched, source)
        self.assertEqual(english, result["pairs"][0]["languages"][0])
        chinese = result["pairs"][0]["languages"][1]
        self.assertEqual("中文译文", chinese["language_label"])
        self.assertEqual("machine", chinese["translation"]["kind"])
        translated_conversation = chinese["conversations"][0]
        self.assertEqual("版本 2", translated_conversation["variant_label"])
        for original_line, translated_line in zip(english["conversations"][0]["lines"], translated_conversation["lines"]):
            validate_translation_line(original_line["t"], translated_line)
            for key in ("s", "kind", "source_key", "source_sequence", "branch_tag", "branch_option", "branch_phase"):
                self.assertEqual(original_line[key], translated_line[key])
        translated_line["t"] = "tampered"
        with self.assertRaisesRegex(ValueError, "SHA-256"):
            validate_translation_line("A reply.", translated_line)

    def test_translation_provenance_has_foreign_key_and_hash_validation(self):
        metadata = {"kind": "machine", "provider_name": "本地翻译", "provider_url": "https://example.org/model",
                    "provider_revision": "pinned", "source_language_tag": "en", "source_sha256": "a" * 64,
                    "cache_sha256": "b" * 64, "glossary_sha256": "c" * 64}
        with sqlite3.connect(":memory:") as connection:
            connection.execute("PRAGMA foreign_keys=ON")
            connection.execute("CREATE TABLE support_transcripts(pair_key TEXT,language_tag TEXT,PRIMARY KEY(pair_key,language_tag))")
            connection.execute("INSERT INTO support_transcripts VALUES('pair:exact','zh-Hans')")
            store_support_translation_metadata(connection, "pair:exact", "zh-Hans", metadata)
            row = connection.execute("SELECT provider_name,source_language_tag,cache_sha256 FROM support_transcript_translations").fetchone()
            self.assertEqual(("本地翻译", "en", "b" * 64), row)
            with self.assertRaises(sqlite3.IntegrityError):
                store_support_translation_metadata(connection, "pair:missing", "zh-Hans", metadata)
            with self.assertRaises(ValueError):
                store_support_translation_metadata(connection, "pair:exact", "zh-Hans", {**metadata, "source_sha256": "bad"})

    def test_wiki_builder_rejects_wrong_original_bank_line_identity(self):
        sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "tencent-sheet"))
        from build_content_db import _build_support_transcripts, ContentDatabaseError
        english = {"language_tag": "en", "language_label": "英语原文", "source_sha256": "a" * 64,
                   "conversations": [{"rank": "C", "source_group": "MID_A_B_C", "source_path": "bank.json",
                                      "lines": [{"s": "甲", "t": "Original.", "source_key": "MID_001"}]}]}
        source = {"schema_version": 1, "game_id": "fortunes-weave", "source_title": "原文", "source_url": "https://example.org/source",
                  "source_revision": "pinned", "coverage": {}, "pairs": [{"pair_names": ["甲", "乙"], "languages": [english]}]}
        rows = corpus_lines(source, "fortunes-weave")
        translated = render_translated_corpus(source, "fortunes-weave", rows, {rows[0].line_id: "中文。"}, digest("source"),
                                              {"sha256": "b" * 64, "entries": {}})
        bad = deepcopy(translated)
        bad["pairs"][0]["languages"][1]["conversations"][0]["lines"][0]["source_line_id"] = "wrong-bank\x1fwrong-rank\x1fwrong-label"
        with sqlite3.connect(":memory:") as connection:
            connection.execute("CREATE TABLE support_pairs(pair_id TEXT,first_person_name TEXT,second_person_name TEXT)")
            connection.execute("INSERT INTO support_pairs VALUES('exact:pair','甲','乙')")
            connection.execute("CREATE TABLE support_transcripts(pair_key TEXT,language_tag TEXT,language_label TEXT,conversations_json TEXT,source_title TEXT,source_url TEXT,source_revision TEXT,source_sha256 TEXT,PRIMARY KEY(pair_key,language_tag))")
            self.assertEqual(2, _build_support_transcripts(connection, translated)["transcripts"])
            with self.assertRaisesRegex(ContentDatabaseError, "台词身份"):
                _build_support_transcripts(connection, bad)


if __name__ == "__main__":
    unittest.main()
