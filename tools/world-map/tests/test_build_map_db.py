from __future__ import annotations

from contextlib import closing
import hashlib
import json
from pathlib import Path
import sqlite3
import sys
import tempfile
import unittest


ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / "tools" / "world-map"))

from build_map_db import APPLICATION_ID, build_map_database


class MapDatabaseBuilderTests(unittest.TestCase):
    def setUp(self) -> None:
        self.temporary = tempfile.TemporaryDirectory()
        self.root = Path(self.temporary.name)
        self.source = self.root / "source"
        self.bundle = self.source / "downloaded-bundle"
        self.bundle.mkdir(parents=True)
        self.output = self.root / "derived" / "maps.db"
        slugs = ["kai", "dietrich", "theodora", "leda", "salvation"]
        terrain = b"validated image bytes"
        terrain_name = "world-terrain-watermarked-4608-20261029.webp"
        (self.bundle / terrain_name).write_bytes(terrain)
        (self.bundle / "manifest.json").write_text(json.dumps({
            "assets": [{"file": terrain_name, "sha256": hashlib.sha256(terrain).hexdigest()}],
            "chapterSlugs": slugs,
        }), encoding="utf8")
        maps = []
        for index, slug in enumerate(slugs):
            first_key = f"{slug}|start"
            second_key = f"{slug}|missing-route"
            maps.append({
                "slug": slug,
                "zh": slug,
                "file": "/wiki/world-map/world-terrain-watermarked-4608-20261029.webp",
                "pins": [
                    {"k": first_key, "n": f"地点{index}", "j": "場所", "t": "base", "x": 1, "y": 2, "d": ""},
                    {"k": second_key, "n": f"地点{index}未接路", "j": "場所", "t": "base", "x": 3, "y": 4, "d": ""},
                ],
            })
            route = {
                "chapter": slug,
                "coordinateSpace": "image",
                "nodes": [[1.0, 2.0], [3.0, 4.0]],
                "edges": [[0, 1, 2.0]],
                "edgeRules": [{"need": None, "directed": True, "discoveryAny": ["起点"]}],
                "pin2node": {first_key: 0},
                "start": 0,
                "cellpx": 10,
                "cellsPerTurn": 2,
                "hoursPerTurn": 12,
            }
            (self.bundle / f"{slug}-native-routing.json").write_text(json.dumps(route), encoding="utf8")
        data = {
            "img": {"W": 20, "H": 10},
            "maps": maps,
            "types": [{"jp": "base", "zh": "据点", "c": "#123456"}],
            "mats": [{"jp": "item-1", "zh": "草药", "cat": "材料", "eff": "恢复", "at": ["kai|start"]}],
        }
        self._write_live_data(data)

    def tearDown(self) -> None:
        self.temporary.cleanup()

    def _write_live_data(self, data: dict) -> None:
        payload = json.dumps(data, ensure_ascii=False, separators=(",", ":")).encode("utf8")
        (self.source / "live-world-map.json").write_bytes(payload)
        (self.source / "live-world-map.source.json").write_text(json.dumps({
            "url": "https://example.invalid/api/world-map",
            "sha256": hashlib.sha256(payload).hexdigest(),
        }), encoding="utf8")

    def test_builds_valid_semantic_database_and_reports_unrouted_points(self) -> None:
        report = build_map_database(self.source, self.output)

        self.assertEqual(2, report["schema_version"])
        self.assertEqual(
            {
                "chapters": 5,
                "points": 10,
                "nodes": 10,
                "edges": 5,
                "road_shapes": 0,
                "materials": 1,
                "place_exploration_items": 0,
                "place_dungeons": 0,
                "place_chests": 0,
                "place_recruitment": 0,
                "quests": 0,
                "stations": 0,
                "city_points": 0,
                "wiki_link_index": 0,
            },
            report["counts"],
        )
        self.assertEqual(5, len(report["unrouted_points"]))
        with closing(sqlite3.connect(self.output)) as database:
            self.assertEqual(APPLICATION_ID, database.execute("PRAGMA application_id").fetchone()[0])
            self.assertEqual(2, database.execute("PRAGMA user_version").fetchone()[0])
            self.assertEqual("ok", database.execute("PRAGMA quick_check").fetchone()[0])
            self.assertEqual([], database.execute("PRAGMA foreign_key_check").fetchall())
            self.assertEqual(0, database.execute("SELECT need FROM edges WHERE chapter='kai'").fetchone()[0])
            self.assertEqual("草药", database.execute("SELECT title FROM materials").fetchone()[0])
            self.assertEqual(1, database.execute("SELECT COUNT(*) FROM point_materials").fetchone()[0])
            self.assertIsNone(database.execute("SELECT node FROM points WHERE id='kai|missing-route'").fetchone()[0])
        self.assertTrue(self.output.with_suffix(".sha256").is_file())
        self.assertTrue(self.output.with_suffix(".report.json").is_file())

    def test_ingests_v2_shapes_centers_supplements_activities_rules_city_and_wiki_links(self) -> None:
        cloud_bytes = b"cloud terrain bytes"
        cloud_name = "world-terrain-clouds-20261030.webp"
        (self.bundle / cloud_name).write_bytes(cloud_bytes)
        (self.bundle / "interiors").mkdir()
        city_bytes = b"capital minimap bytes"
        (self.bundle / "interiors" / "capital.webp").write_bytes(city_bytes)
        (self.bundle / "type-0.png").write_bytes(b"png-bytes")

        manifest = json.loads((self.bundle / "manifest.json").read_text(encoding="utf8"))
        manifest["assets"].extend([
            {"file": cloud_name, "sha256": hashlib.sha256(cloud_bytes).hexdigest()},
            {"file": "interiors/capital.webp", "sha256": hashlib.sha256(city_bytes).hexdigest()},
            {"file": "type-0.png", "sha256": hashlib.sha256(b"png-bytes").hexdigest()},
        ])
        (self.bundle / "manifest.json").write_text(json.dumps(manifest), encoding="utf8")

        kai_route_path = self.bundle / "kai-native-routing.json"
        kai_route = json.loads(kai_route_path.read_text(encoding="utf8"))
        kai_route["shapes"] = [{"kind": "path", "d": "M1,2 C1.5,2.5 2.5,3.5 3,4", "need": 2}]
        kai_route["circles"] = [{"x": 1.0, "y": 2.0, "r": 8}]
        kai_route["native"] = {"segments": [{"linked": True, "visible": True, "displayDirection": 1, "boundaryPlaces": ["関所A"], "review": {"status": "reviewed", "note": "主干道", "discoveryAny": ["起点"]}}]}
        kai_route_path.write_text(json.dumps(kai_route, ensure_ascii=False), encoding="utf8")

        (self.bundle / "kai-native-centers.json").write_text(json.dumps({"pins": {"kai|start": {"x": 1.25, "y": 2.75}}}), encoding="utf8")
        (self.bundle / "kai-fame-access.json").write_text(json.dumps({"pins": {"kai|start": 3}, "japanese": {}}), encoding="utf8")
        (self.bundle / "point-supplements.json").write_text(json.dumps({
            "pins": {"kai|start": "Place_Start"},
            "places": {
                "Place_Start": {
                    "description": "补充生态说明",
                    "groups": [{"id": "g1", "entries": [{"id": "I1", "name": "草药", "weight": 80, "rare": False, "first": True}, {"id": "I2", "name": "同名歧义物", "weight": 20, "rare": True, "first": False}]}],
                    "extras": {"shops": [{"title": "商店", "rows": [{"name": "草药", "price": 100}], "note": "常驻"}]},
                }
            },
        }, ensure_ascii=False), encoding="utf8")
        (self.bundle / "map-activities.json").write_text(json.dumps({
            "fields": {"Place_Start": "Hub_000"},
            "dungeonLinks": {"Place_Start": {"config": "Dng_Start"}},
            "dungeons": {"Dng_Start": {"conditions": ["c1"], "pools": [[{"id": "item-1", "name": "草药", "count": 2, "weight": 60}]]}},
            "chests": {"Dng_Start": [{"id": "c-1", "items": ["草药×1"], "itemIds": ["item-1"], "conditions": []}]},
            "recruitment": {"Place_Start": [{"stage": 1, "legionIds": ["L_A"], "legions": ["近卫团"], "effects": [["弓"]]}]},
            "forces": [{"id": "F1", "scope": "all", "name": "盗贼", "start": "Place_Start", "path": ["Place_Start"]}],
            "production": [{"id": "cmd1", "name": "派兵_探索", "character": "C1", "turns": 2, "types": [1], "fame": [0], "quantities": [3], "salvationQuantity": 1}],
            "stations": [{"id": "S1", "from": "Place_Start", "to": "Place_End", "via": ["Place_Mid"], "fare": 500, "cycle": 2, "kaiForbidden": False, "flags": ["F"], "quest": None}],
            "city": {"width": 4096, "height": 4096, "points": [{"name": "广场", "locator": "loc_1", "x": 100.0, "y": 200.0, "world": [1.0, 2.0, 3.0]}]},
        }, ensure_ascii=False), encoding="utf8")
        (self.bundle / "map-rules.json").write_text(json.dumps({
            "pins": {"kai|start": "Place_Start"},
            "places": {"Place_Start": {"name": "起点村", "kaiForbidden": False, "forbidden": False, "flags": ["F_S"], "gateFlags": [], "gateFlagGroups": [], "unlocks": [{"from": "Place_Pre", "name": "前站", "kind": "path"}]}},
            "quests": [{"id": "Q1", "name": "新手委托", "description": "desc", "goal": "goal", "chapter": "kai", "routeValue": 1, "places": ["Place_Start"], "fame": 1, "gold": 300, "renown": 2}],
        }, ensure_ascii=False), encoding="utf8")
        (self.bundle / "story-openings.json").write_text(json.dumps({
            "events": [{"id": "EV1", "chapter": "kai", "timeline": "t1", "kind": "open", "places": ["Place_Start"], "names": ["开篇"], "range": False, "anchor": {"chapter": 1}, "conditions": [], "sectionFlags": []}]
        }, ensure_ascii=False), encoding="utf8")

        data = json.loads((self.source / "live-world-map.json").read_text(encoding="utf8"))
        data["img"]["rect"] = [1.0, 1.0, 18.0, 8.0]
        data["groups"] = [{"zh": "设施", "types": ["base"]}]
        data["types"][0]["icon"] = "/wiki/world-map/type-0.png"
        data["mats"].append({"jp": "missing-item", "zh": "无Wiki物品", "cat": "材料", "eff": "无", "at": ["kai|start"]})
        self._write_live_data(data)

        wiki_db = self.root / "wiki.db"
        with closing(sqlite3.connect(wiki_db)) as wcon:
            wcon.executescript("""
                CREATE TABLE content_metadata(key TEXT PRIMARY KEY, value TEXT NOT NULL);
                CREATE TABLE wiki_entries(id TEXT PRIMARY KEY, category_id TEXT NOT NULL, title TEXT NOT NULL, image_asset TEXT);
            """)
            wcon.execute("INSERT INTO content_metadata VALUES('content_version', 'v-test')")
            wcon.execute("INSERT INTO wiki_entries VALUES('items:herb', 'items', '草\u836f', 'images/herb.webp')")
            wcon.execute("INSERT INTO wiki_entries VALUES('items:dup1', 'items', '同名歧义物', NULL)")
            wcon.execute("INSERT INTO wiki_entries VALUES('weapons:dup2', 'weapons', '同名歧义物', NULL)")
            wcon.execute("INSERT INTO wiki_entries VALUES('battalions:guard', 'battalions', '近卫团', NULL)")
            wcon.execute("INSERT INTO wiki_entries VALUES('side-quests:q1', 'side-quests', '新手委托', NULL)")
            wcon.commit()

        report = build_map_database(self.source, self.output, wiki_db=wiki_db)

        self.assertEqual(["无Wiki物品"], report["unmatched_materials"])
        self.assertEqual(1, report["counts"]["road_shapes"])
        self.assertEqual(2, report["counts"]["place_exploration_items"])
        self.assertEqual(1, report["counts"]["place_dungeons"])
        self.assertEqual(1, report["counts"]["place_chests"])
        self.assertEqual(1, report["counts"]["place_recruitment"])
        self.assertEqual(1, report["counts"]["quests"])
        self.assertEqual(1, report["counts"]["stations"])
        self.assertEqual(1, report["counts"]["city_points"])
        self.assertGreaterEqual(report["counts"]["wiki_link_index"], 5)

        with closing(sqlite3.connect(self.output)) as database:
            meta = dict(database.execute("SELECT key, value FROM metadata").fetchall())
            self.assertEqual(hashlib.sha256(cloud_bytes).hexdigest(), meta["terrain_sha256"])
            self.assertEqual("18.0", meta["rect_w"])
            self.assertEqual("interiors/capital.webp", meta["city_image"])
            self.assertEqual("v-test", meta["wiki_content_version"])
            pt = database.execute("SELECT icon, group_title FROM point_types WHERE id='base'").fetchone()
            self.assertEqual(("icons/type-0.png", "设施"), pt)
            p = database.execute("SELECT x, y, fame_need, has_city_map, supplement_description FROM points WHERE id='kai|start'").fetchone()
            self.assertEqual((1.25, 2.75, 3, 1, "补充生态说明"), p)
            ambig = database.execute("SELECT wiki_entry_id FROM place_exploration_items WHERE item_name='同名歧义物'").fetchone()[0]
            self.assertIsNone(ambig)
            herb = database.execute("SELECT wiki_entry_id, wiki_image_asset FROM materials WHERE id='item-1'").fetchone()
            self.assertEqual(("items:herb", "images/herb.webp"), herb)

    def test_rejects_changed_coordinates_without_replacing_previous_database(self) -> None:
        build_map_database(self.source, self.output)
        original_database = self.output.read_bytes()
        original_checksum = self.output.with_suffix(".sha256").read_bytes()
        data = json.loads((self.source / "live-world-map.json").read_text(encoding="utf8"))
        data["maps"][0]["pins"][0]["x"] = 21
        self._write_live_data(data)

        with self.assertRaisesRegex(ValueError, "地点坐标"):
            build_map_database(self.source, self.output)

        self.assertEqual(original_database, self.output.read_bytes())
        self.assertEqual(original_checksum, self.output.with_suffix(".sha256").read_bytes())

    def test_generates_repeatable_database_bytes(self) -> None:
        build_map_database(self.source, self.output)
        first = self.output.read_bytes()
        build_map_database(self.source, self.output)

        self.assertEqual(first, self.output.read_bytes())

    def test_rejects_invalid_start_node_without_publishing_output(self) -> None:
        route_path = self.bundle / "kai-native-routing.json"
        route = json.loads(route_path.read_text(encoding="utf8"))
        route["start"] = 9
        route_path.write_text(json.dumps(route), encoding="utf8")

        with self.assertRaisesRegex(ValueError, "起点"):
            build_map_database(self.source, self.output)

        self.assertFalse(self.output.exists())

    def test_rejects_untrusted_source_hash_and_asset_traversal(self) -> None:
        source_evidence = self.source / "live-world-map.source.json"
        evidence = json.loads(source_evidence.read_text(encoding="utf8"))
        evidence["sha256"] = "0" * 64
        source_evidence.write_text(json.dumps(evidence), encoding="utf8")
        with self.assertRaisesRegex(ValueError, "点位来源校验失败"):
            build_map_database(self.source, self.output)

        manifest_path = self.bundle / "manifest.json"
        manifest = json.loads(manifest_path.read_text(encoding="utf8"))
        manifest["assets"][0]["file"] = "../outside.bin"
        manifest_path.write_text(json.dumps(manifest), encoding="utf8")
        with self.assertRaisesRegex(ValueError, "地图来源文件校验失败"):
            build_map_database(self.source, self.output)


if __name__ == "__main__":
    unittest.main()
