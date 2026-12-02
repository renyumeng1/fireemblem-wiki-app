import importlib.util
from pathlib import Path
import sys
import unittest


MODULE_PATH = Path(__file__).resolve().parents[2] / "ci" / "release-changelog.py"
SPEC = importlib.util.spec_from_file_location("release_changelog", MODULE_PATH)
release_changelog = importlib.util.module_from_spec(SPEC)
assert SPEC and SPEC.loader
sys.modules["release_changelog"] = release_changelog
SPEC.loader.exec_module(release_changelog)


class ReleaseChangelogTests(unittest.TestCase):
    def test_four_part_hotfix_version_includes_earlier_series_sections(self) -> None:
        changelog = """# Changelog

## [0.3.6] - 2026-12-10
- Future release

## [0.3.5.1] - 2026-12-03
- Hotfix dialogue polish

## [0.3.5] - 2026-12-02
- Character avatars and updater
<table><tr><td>gallery</td></tr></table>

## [0.3.4] - 2026-11-30
- Comparison ledger

## [0.2.0] - 2026-11-20
- Initial release
"""
        sections = release_changelog.previous_sections("0.3.5.1", changelog)
        self.assertEqual(["0.3.5", "0.3.4"], [ver for ver, _ in sections])
        self.assertNotIn("<table", sections[0][1])

        sections_36 = release_changelog.previous_sections("0.3.6", changelog)
        self.assertEqual(["0.3.5.1", "0.3.5", "0.3.4"], [ver for ver, _ in sections_36])


if __name__ == "__main__":
    unittest.main()
