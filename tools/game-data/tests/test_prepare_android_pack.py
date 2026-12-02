from contextlib import closing
from pathlib import Path
import sqlite3
import sys
import tempfile
import unittest


sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from fetch_engage_dining_gift_quotes_zh import clean_fe17_dialogue
from prepare_android_pack import APPLICATION_ID, SCHEMA_VERSION, prepare_single_game_pack
from zh_localization import normalize_th_support_line


class PrepareAndroidPackTests(unittest.TestCase):
    def test_strips_workbook_cells_creates_indexes_and_passes_checks(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            src_db = root / "src.db"
            with closing(sqlite3.connect(src_db)) as conn:
                schema = Path(__file__).resolve().parents[1] / "schema" / "game-data-v1.sql"
                conn.executescript(schema.read_text(encoding="utf-8"))
                self.assertEqual(APPLICATION_ID, conn.execute("PRAGMA application_id").fetchone()[0])
                self.assertEqual(SCHEMA_VERSION, conn.execute("PRAGMA user_version").fetchone()[0])
                conn.executescript("""
                INSERT INTO sources(source_id, source_type, title, retrieved_at, access_status, rights_status)
                 VALUES('test-source', 'fixture', '测试数据', '2026-01-01', 'local_file', 'unknown');
                INSERT INTO categories VALUES('characters', '角色', '角色列表', 0, 1, 'partial', 1, 1);
                INSERT INTO content_entries VALUES('characters:1', 'characters', '1', '琉尔', NULL, 'Alear', '神龙', '{}', '琉尔 神龙', 'source_only');
                INSERT INTO workbook_sheets(sheet_id, source_id, sheet_number, name, visibility,
                 explicit_cell_count, formula_count, merge_count, json_file, json_sha256, csv_file, csv_sha256)
                 VALUES('sheet1', 'test-source', 1, '测试表', 'visible', 1, 0, 0, 'sheet.json', '', 'sheet.csv', '');
                INSERT INTO workbook_cells(sheet_id, address, row_number, column_number, cell_type, raw_value)
                 VALUES('sheet1', 'A1', 1, 1, 'string', '原始单元格');
                """)
            out_dir = root / "out" / "engage"
            summary = prepare_single_game_pack("engage", src_db, None, out_dir)
            self.assertEqual(1, summary["entries"])
            with closing(sqlite3.connect(out_dir / "pack.db")) as conn:
                self.assertEqual(0, conn.execute("SELECT COUNT(*) FROM workbook_cells").fetchone()[0])
                self.assertEqual(0, conn.execute("SELECT COUNT(*) FROM workbook_sheets").fetchone()[0])
                self.assertEqual(("ok",), conn.execute("PRAGMA quick_check").fetchone())

    def test_real_game_packs_strip_cells_and_compress_cleanly(self):
        repo_root = Path(__file__).resolve().parents[3]
        games_root = repo_root / "data" / "games"
        if not (games_root / "engage" / "database" / "content.db").is_file():
            self.skipTest("Local engage database not present")
        with tempfile.TemporaryDirectory() as tmp:
            out_dir = Path(tmp) / "games" / "three-houses"
            summary = prepare_single_game_pack(
                "three-houses",
                games_root / "three-houses" / "database" / "content.db",
                games_root / "three-houses",
                out_dir,
            )
            self.assertGreater(summary["entries"], 1000)
            self.assertGreater(summary["relations"], 1000)
            self.assertGreater(summary["assets_count"], 80)
            with closing(sqlite3.connect(out_dir / "pack.db")) as conn:
                self.assertEqual(0, conn.execute("SELECT COUNT(*) FROM workbook_cells").fetchone()[0])
                char_total = conn.execute("SELECT COUNT(*) FROM content_entries WHERE category_id='characters'").fetchone()[0]
                char_with_img = conn.execute(
                    "SELECT COUNT(DISTINCT e.id) FROM content_entries e JOIN entry_assets ea ON ea.entry_id=e.id WHERE e.category_id='characters'"
                ).fetchone()[0]
                self.assertEqual(char_total, char_with_img)
                self.assertEqual(0, conn.execute(
                    "SELECT COUNT(*) FROM content_entries WHERE category_id='characters' AND title IN ('Anna', 'Flayn')"
                ).fetchone()[0])
                self.assertEqual(char_total, conn.execute(
                    "SELECT COUNT(*) FROM character_details cd JOIN content_entries e ON e.id=cd.entry_id "
                    "WHERE e.category_id='characters' AND cd.base_stats_json IS NOT NULL AND cd.growths_json IS NOT NULL"
                ).fetchone()[0])
                self.assertEqual(char_total, conn.execute(
                    "SELECT COUNT(*) FROM content_entries WHERE category_id='characters' AND description LIKE '%初始武器与道具%'"
                ).fetchone()[0])
                self.assertEqual(0, conn.execute(
                    "SELECT COUNT(*) FROM content_entries WHERE category_id='characters' AND description LIKE '%PersonalLink:%'"
                ).fetchone()[0])
                self.assertEqual(char_total, conn.execute(
                    "SELECT COUNT(*) FROM content_entries WHERE category_id='characters' AND description LIKE '%\"skill_tracks\"%'"
                ).fetchone()[0])
                houses = {
                    r[0] for r in conn.execute(
                        "SELECT DISTINCT cd.affiliation FROM character_details cd JOIN content_entries e ON e.id=cd.entry_id WHERE e.category_id='characters'"
                    ).fetchall()
                }
                self.assertTrue({"黑鹫学级", "青狮子学级", "金鹿学级", "灰狼学级", "赛罗司圣教会", "主角与独立"}.issubset(houses))
                self.assertEqual(0, conn.execute(
                    "SELECT COUNT(*) FROM content_entries WHERE category_id='classes' AND title NOT GLOB '*[一-龥]*'"
                ).fetchone()[0])
                self.assertEqual(0, conn.execute(
                    "SELECT COUNT(*) FROM content_entries WHERE category_id='chapters' AND title NOT GLOB '*[一-龥]*'"
                ).fetchone()[0])
                recruit_with_img = conn.execute(
                    "SELECT COUNT(DISTINCT e.id) FROM content_entries e JOIN entry_assets ea ON ea.entry_id=e.id WHERE e.category_id='recruitment'"
                ).fetchone()[0]
                self.assertEqual(char_total, recruit_with_img)
                cls_with_img = conn.execute(
                    "SELECT COUNT(DISTINCT e.id) FROM content_entries e JOIN entry_assets ea ON ea.entry_id=e.id WHERE e.category_id='classes'"
                ).fetchone()[0]
                self.assertGreaterEqual(cls_with_img, 60)
                # Ensure Three Houses skill_details has zero raw arrays/source_row dumps
                raw_skill_arrays = conn.execute(
                    "SELECT COUNT(*) FROM skill_details WHERE effect_json LIKE '%source_row%' OR effect_json LIKE '%source_sections%' OR effect_json LIKE '%[%'"
                ).fetchone()[0]
                self.assertEqual(0, raw_skill_arrays)
                # Ensure Three Houses activity_details & mechanic_details are cleanly localized (no snake_case types or English boilerplate)
                raw_act = conn.execute(
                    "SELECT COUNT(*) FROM activity_details WHERE instr(activity_type, '_') > 0 OR options_json LIKE '%source_reward_cells%' OR effects_json LIKE '%liked_by%'"
                ).fetchone()[0]
                self.assertEqual(0, raw_act)
                raw_mech = conn.execute(
                    "SELECT COUNT(*) FROM mechanic_details WHERE instr(mechanic_type, '_') > 0 OR rule_description LIKE 'Source-listed%' OR rule_description LIKE 'A named battalion%'"
                ).fetchone()[0]
                self.assertEqual(0, raw_mech)
                # Ensure redundant growth & battles categories are removed completely and zero boilerplate remains
                self.assertEqual(0, conn.execute(
                    "SELECT COUNT(*) FROM categories WHERE id IN ('growth', 'battles')"
                ).fetchone()[0])
                self.assertEqual(0, conn.execute(
                    "SELECT COUNT(*) FROM categories WHERE description LIKE '%收录%' OR description LIKE '%尚未覆盖%'"
                ).fetchone()[0])
                self.assertEqual(char_total, conn.execute(
                    "SELECT COUNT(*) FROM content_entries WHERE category_id='recruitment'"
                ).fetchone()[0])
                self.assertEqual(0, conn.execute(
                    "SELECT COUNT(*) FROM mechanic_details md JOIN content_entries e ON e.id=md.entry_id "
                    "WHERE e.category_id='recruitment' AND md.rule_description LIKE '%Exact join-condition%'"
                ).fetchone()[0])
                self.assertEqual(92, conn.execute(
                    "SELECT COUNT(*) FROM content_entries WHERE category_id='classes'"
                ).fetchone()[0])
                self.assertGreaterEqual(conn.execute(
                    "SELECT COUNT(*) FROM content_entries WHERE category_id='battalions'"
                ).fetchone()[0], 180)
                self.assertEqual(304, conn.execute(
                    "SELECT COUNT(*) FROM support_details WHERE dialogue_summary LIKE '%\"lines\"%'"
                ).fetchone()[0])
                # Zero raw English condition labels (If battle / Else / Unknown / is alive & recruited / support level) in TH support_details
                raw_cond_rows = conn.execute(
                    "SELECT COUNT(*) FROM support_details WHERE "
                    "dialogue_summary LIKE '%If battle %' OR "
                    "dialogue_summary LIKE '%is alive & recruited%' OR "
                    "dialogue_summary LIKE '%is recruited%' OR "
                    "dialogue_summary LIKE '%support level %' OR "
                    "dialogue_summary LIKE '%\"t\":\"Else\"%' OR "
                    "dialogue_summary LIKE '%\"t\":\"Unknown\"%' OR "
                    "dialogue_summary LIKE '%Condition met%'"
                ).fetchone()[0]
                self.assertEqual(0, raw_cond_rows)
                ashe_dimitri = conn.execute(
                    "SELECT s.dialogue_summary FROM content_entries e JOIN support_details s ON s.entry_id=e.id "
                    "WHERE e.category_id='supports' AND e.title_en LIKE '%Ashe%' AND e.title_en LIKE '%Dimitri%'"
                ).fetchone()
                self.assertIsNotNone(ashe_dimitri)
                self.assertIn("条件分支：尚未完成战役「马格德雷多奇袭战」", ashe_dimitri[0])
                self.assertIn('"kind":"stage_direction"', ashe_dimitri[0])

    def test_engage_propagates_bond_ring_portraits_across_ranks(self):
        repo_root = Path(__file__).resolve().parents[3]
        games_root = repo_root / "data" / "games"
        if not (games_root / "engage" / "database" / "content.db").is_file():
            self.skipTest("Local engage database not present")
        with tempfile.TemporaryDirectory() as tmp:
            out_dir = Path(tmp) / "games" / "engage"
            summary = prepare_single_game_pack(
                "engage",
                games_root / "engage" / "database" / "content.db",
                games_root / "engage",
                out_dir,
            )
            self.assertGreater(summary["assets_count"], 800)
            with closing(sqlite3.connect(out_dir / "pack.db")) as conn:
                bond_with_img = conn.execute(
                    "SELECT COUNT(DISTINCT e.id) FROM content_entries e JOIN entry_assets ea ON ea.entry_id=e.id WHERE e.category_id='bond-rings'"
                ).fetchone()[0]
                self.assertGreaterEqual(bond_with_img, 480)
                char_total = conn.execute("SELECT COUNT(*) FROM content_entries WHERE category_id='characters'").fetchone()[0]
                self.assertLessEqual(char_total, 45)
                regions = {
                    r[0] for r in conn.execute(
                        "SELECT DISTINCT cd.affiliation FROM character_details cd JOIN content_entries e ON e.id=cd.entry_id WHERE e.category_id='characters'"
                    ).fetchall()
                }
                self.assertTrue({"里特司", "费列聂", "布罗帝亚", "伊尔席翁", "索尔姆", "邪龙之章·其他"}.issubset(regions))
                with_wiki = conn.execute(
                    "SELECT COUNT(*) FROM content_entries WHERE category_id='characters' AND description LIKE '%\"skill_tracks\"%' AND description LIKE '%\"support_partners\"%'"
                ).fetchone()[0]
                self.assertEqual(char_total, with_wiki)
                self.assertEqual(0, conn.execute(
                    "SELECT COUNT(*) FROM content_entries WHERE category_id IN ('chapters','paralogues','dlc-chapters') AND title NOT GLOB '*[一-龥]*'"
                ).fetchone()[0])
                # Emblems consolidated to 20 illustrated entries with plain-text profile (no raw JSON dict!)
                emblem_total = conn.execute("SELECT COUNT(*) FROM content_entries WHERE category_id='emblems'").fetchone()[0]
                emblem_with_img = conn.execute(
                    "SELECT COUNT(DISTINCT e.id) FROM content_entries e JOIN entry_assets ea ON ea.entry_id=e.id WHERE e.category_id='emblems'"
                ).fetchone()[0]
                self.assertEqual(20, emblem_total)
                self.assertEqual(20, emblem_with_img)
                self.assertEqual(0, conn.execute(
                    "SELECT COUNT(*) FROM emblem_details WHERE profile LIKE '{%'"
                ).fetchone()[0])
                # Classes consolidated from 224 -> <= 75 unified classes
                class_total = conn.execute("SELECT COUNT(*) FROM content_entries WHERE category_id='classes'").fetchone()[0]
                self.assertLessEqual(class_total, 75)
                self.assertGreaterEqual(class_total, 55)
                # Country investment consolidated to 4 nations with ZERO workbook_image Switch screenshots
                nation_total = conn.execute("SELECT COUNT(*) FROM content_entries WHERE category_id='country-investment'").fetchone()[0]
                self.assertEqual(4, nation_total)
                self.assertEqual(0, conn.execute(
                    "SELECT COUNT(*) FROM entry_assets WHERE role IN ('workbook_image','community_skill_rating_chart','support_matrix_visual_candidate')"
                ).fetchone()[0])
                # Growth mechanics replaced with 3 readable Chinese guides (zero 列K / 100.0 junk)
                growth_total = conn.execute("SELECT COUNT(*) FROM content_entries WHERE category_id='growth-mechanics'").fetchone()[0]
                self.assertEqual(3, growth_total)
                self.assertEqual(0, conn.execute(
                    "SELECT COUNT(*) FROM content_entries WHERE category_id='growth-mechanics' AND (title LIKE '%.0' OR description LIKE '%列K%')"
                ).fetchone()[0])
                # Weapon proficiency consolidated to 8 entries & Paralogues to 21 entries
                self.assertEqual(8, conn.execute("SELECT COUNT(*) FROM content_entries WHERE category_id='weapon-proficiency'").fetchone()[0])
                self.assertEqual(21, conn.execute("SELECT COUNT(*) FROM content_entries WHERE category_id='paralogues'").fetchone()[0])
                # Zero Excel hyperlink JSON in chapter_details or raw JSON dicts in mechanic_details
                self.assertEqual(0, conn.execute("SELECT COUNT(*) FROM chapter_details WHERE objective LIKE '{%'").fetchone()[0])
                self.assertEqual(0, conn.execute("SELECT COUNT(*) FROM mechanic_details WHERE rule_description LIKE '{%' OR formula_text LIKE '{%'").fetchone()[0])
                self.assertEqual(0, conn.execute("SELECT COUNT(*) FROM content_entries WHERE description LIKE '%\"source_sheet\"%'").fetchone()[0])

    def test_clean_fe17_dialogue_strips_inline_speaker_emotion_cues(self):
        raw = "[佛贾特] Pain\n对这道菜……\nStandBy\n下次一起吃吧。\n[庞德罗] Status\n[安娜] Normal"
        self.assertEqual("对这道菜……\n下次一起吃吧。", clean_fe17_dialogue(raw))
        extract_path = (
            Path(__file__).resolve().parents[3]
            / "data" / "games" / "engage" / "sources" / "extracts" / "engage-dining-gift-quotes-zh.json"
        )
        if extract_path.is_file():
            text = extract_path.read_text(encoding="utf-8")
            self.assertNotRegex(text, r"\[[^\]]+\]\s+(?:Pain|Shy|Sad|Normal|Surprise|Status|StandBy)")

    def test_normalize_th_support_line_classifies_conditions_and_rejects_raw_english(self):
        self.assertEqual(
            ("剧情条件", "条件分支：尚未完成战役「马格德雷多奇袭战」", "stage_direction"),
            normalize_th_support_line("选项", "If battle 马格德雷多奇袭战 not completed"),
        )
        self.assertEqual(
            ("剧情条件", "条件分支：不满足上述条件时", "stage_direction"),
            normalize_th_support_line("选项", "Else"),
        )
        self.assertEqual(
            ("剧情条件", "条件分支：其他未明条件分支", "stage_direction"),
            normalize_th_support_line("选项", "Unknown"),
        )
        self.assertEqual(
            ("剧情条件", "条件分支：英谷莉特、帝弥托利存活且已加入", "stage_direction"),
            normalize_th_support_line("选项", "Ingrid, Dimitri is alive & recruited"),
        )
        self.assertEqual(
            ("剧情条件", "条件分支：贝雷特与蕾雅尚未达成支援等级 A", "stage_direction"),
            normalize_th_support_line("选项", "贝雷特 & 蕾雅 support level A not reached"),
        )
        self.assertEqual(
            ("剧情条件", "剧情阶段：第一部", "stage_direction"),
            normalize_th_support_line("选项", "第一部"),
        )
        self.assertEqual(
            ("剧情条件", "路线分支：红花之章", "stage_direction"),
            normalize_th_support_line("选项", "红花之章"),
        )
        self.assertEqual(
            ("剧情条件", "主角性别：贝雷丝（女）", "stage_direction"),
            normalize_th_support_line("选项", "贝雷丝"),
        )
        self.assertEqual(
            ("选项", "询问帝国的未来。", "choice"),
            normalize_th_support_line("选项", "询问帝国的未来。"),
        )
        with self.assertRaises(ValueError):
            normalize_th_support_line("选项", "Some unexpected English condition")


if __name__ == "__main__":
    unittest.main()
