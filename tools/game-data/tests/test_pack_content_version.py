from contextlib import closing
from pathlib import Path
import sqlite3
import sys
import unittest

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from prepare_android_pack import _refresh_game_pack_content_version


class CharacterPackContentVersionTests(unittest.TestCase):
    def version(self, provider_revision="model-v1", glossary_sha256="b" * 64):
        with closing(sqlite3.connect(":memory:")) as connection:
            connection.executescript("""
                CREATE TABLE content_metadata(key TEXT PRIMARY KEY,value TEXT);
                INSERT INTO content_metadata VALUES('content_version','original-source-revision');
                CREATE TABLE support_transcripts(pair_key TEXT,language_tag TEXT,language_label TEXT,
                    conversations_json TEXT,source_title TEXT,source_url TEXT,source_revision TEXT,source_sha256 TEXT);
                CREATE TABLE support_transcript_translations(pair_key TEXT,language_tag TEXT,provider_name TEXT,
                    provider_url TEXT,provider_revision TEXT,source_language_tag TEXT,source_sha256 TEXT,
                    cache_sha256 TEXT,glossary_sha256 TEXT);
            """)
            connection.execute("INSERT INTO support_transcripts VALUES(?,?,?,?,?,?,?,?)", (
                "exact-pair", "zh-Hans", "中文译文", '[{"rank":"C","lines":[{"t":"你好"}]}]',
                "Original game script", "https://example.test/original", "source-v1", "a" * 64,
            ))
            connection.execute("INSERT INTO support_transcript_translations VALUES(?,?,?,?,?,?,?,?,?)", (
                "exact-pair", "zh-Hans", "Translation provider", "https://example.test/model", provider_revision,
                "en-US", "a" * 64, "c" * 64, glossary_sha256,
            ))
            _refresh_game_pack_content_version(connection, "engage")
            return connection.execute("SELECT value FROM content_metadata WHERE key='content_version'").fetchone()[0]

    def test_translation_provenance_changes_version_without_changing_dialogue_text(self):
        version = self.version()
        self.assertEqual(version, self.version())
        self.assertNotEqual(version, self.version(provider_revision="model-v2"))
        self.assertNotEqual(version, self.version(glossary_sha256="d" * 64))


if __name__ == "__main__":
    unittest.main()
