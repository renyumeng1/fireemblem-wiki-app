import hashlib
import json
from pathlib import Path
import sqlite3
import sys
import tempfile
import unittest

from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from prepare_android_pack import _register_engage_native_skill_icons


class EngageNativeSkillArtworkTests(unittest.TestCase):
    def setUp(self):
        self.temporary = tempfile.TemporaryDirectory()
        self.game = Path(self.temporary.name)
        mapping_path = Path(__file__).resolve().parents[1] / "engage-character-skill-icons.json"
        mapping_bytes = mapping_path.read_bytes()
        mapping = json.loads(mapping_bytes)
        self.connection = sqlite3.connect(":memory:")
        self.connection.executescript("""
            CREATE TABLE content_entries(id TEXT PRIMARY KEY,category_id TEXT,title TEXT,description TEXT);
            CREATE TABLE content_assets(asset_id TEXT PRIMARY KEY,app_file TEXT);
            CREATE TABLE entry_assets(entry_id TEXT,asset_id TEXT,role TEXT,locator TEXT);
        """)
        self.items = mapping["skills"]
        self.connection.executemany(
            "INSERT INTO content_entries VALUES(?,'skills',?,'{}')",
            [(item["entry_id"], item["name_zh"]) for item in self.items],
        )
        profile = {"wiki_profile": {"skill_tracks": [{"items": [
            {"kind": "个人特技", "target_id": self.items[0]["entry_id"], "name": self.items[0]["name_zh"]},
        ]}]}}
        self.connection.execute(
            "INSERT INTO content_entries VALUES('characters:one','characters','角色',?)",
            (json.dumps(profile),),
        )
        self.original = self.game / "assets/original/native-skills/skill.png"
        self.original.parent.mkdir(parents=True)
        Image.new("RGBA", (40, 40), (220, 164, 35, 255)).save(self.original)
        self.manifest = {
            "schema_version": 1, "game_id": "engage", "source_wiki_revision": 792930,
            "mapping_sha256": hashlib.sha256(mapping_bytes).hexdigest(),
            "artwork": [
                {**item, "original_file": "assets/original/native-skills/skill.png",
                 "sha256": hashlib.sha256(self.original.read_bytes()).hexdigest(),
                 "width": 40, "height": 40, "source_url": "https://example.test/skill.png",
                 "rights_status": "personal_use_only"}
                for item in self.items
            ],
        }
        self.manifest_path = self.game / "sources/extracts/native-skill-art.json"
        self.manifest_path.parent.mkdir(parents=True)
        self.write_manifest()

    def tearDown(self):
        self.connection.close()
        self.temporary.cleanup()

    def write_manifest(self):
        self.manifest_path.write_text(json.dumps(self.manifest, ensure_ascii=False), encoding="utf-8")

    def test_every_mapped_skill_has_its_exact_primary_skill_role(self):
        self.connection.execute(
            "INSERT INTO entry_assets VALUES(?, 'old-portrait', 'dlc_character_portrait_candidate', '')",
            (self.items[0]["entry_id"],),
        )
        files = _register_engage_native_skill_icons(self.connection, self.game)
        self.assertEqual(70, len(files))
        rows = self.connection.execute(
            "SELECT ea.entry_id,ca.asset_id,ca.app_file FROM entry_assets ea "
            "JOIN content_assets ca ON ca.asset_id=ea.asset_id WHERE ea.role='skill_icon_candidate'"
        ).fetchall()
        self.assertEqual({item["entry_id"] for item in self.items}, {row[0] for row in rows})
        self.assertTrue(all(asset_id == f"fe17_native_skill:{entry_id}" for entry_id, asset_id, _ in rows))
        self.assertTrue(all(path.startswith("assets/app/native-skills/") for _, _, path in rows))

    def test_corrupted_original_or_missing_identity_is_rejected(self):
        self.original.write_bytes(b"corrupt image bytes")
        with self.assertRaisesRegex(ValueError, "SHA-256"):
            _register_engage_native_skill_icons(self.connection, self.game)
        self.manifest["artwork"].pop()
        self.write_manifest()
        with self.assertRaisesRegex(ValueError, "身份缺失或重复"):
            _register_engage_native_skill_icons(self.connection, self.game)

    def test_same_named_other_identity_cannot_replace_the_exact_skill_entry(self):
        entry_id = self.items[0]["entry_id"]
        self.connection.execute("UPDATE content_entries SET title='另一个技能' WHERE id=?", (entry_id,))
        with self.assertRaisesRegex(ValueError, "条目身份无效"):
            _register_engage_native_skill_icons(self.connection, self.game)


if __name__ == "__main__":
    unittest.main()
