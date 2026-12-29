#!/usr/bin/env python3
"""What check-localization.py finds, and what it leaves alone."""

import importlib.util
import sys
import tempfile
import unittest
from pathlib import Path

SCRIPTS = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(SCRIPTS))
spec = importlib.util.spec_from_file_location("check_localization", SCRIPTS / "check-localization.py")
check = importlib.util.module_from_spec(spec)
spec.loader.exec_module(check)

RUSSIAN = "".join(map(chr, (0x0414, 0x0430)))


class CheckLocalizationTest(unittest.TestCase):

    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.addCleanup(setattr, check, "ROOT", check.ROOT)
        check.ROOT = Path(folder.name)

    def faults(self, name, files):
        module = check.ROOT / name
        for path, text in files.items():
            (module / path).parent.mkdir(parents=True, exist_ok=True)
            (module / path).write_text(text, encoding="utf-8")
        return [message.split(":")[0] for _, _, message in check.faults(module)]

    def test_a_key_the_module_does_not_ship_is_found_in_both_kinds_of_module(self):
        for sources in ("main", "jvmSharedMain"):
            found = self.faults(f"modules/{sources}", {
                f"src/{sources}/resources/i18n/a/en.properties": "known=Known\n",
                f"src/{sources}/kotlin/A.kt": 'val a = s.text("known")\nval b = s.text("gone")\n// s.text("comment")\n',
            })
            self.assertEqual(["reads the key 'gone', which en.properties does not have"], found, sources)

    def test_cyrillic_is_found_in_shipped_code_and_not_in_tests_comments_or_annotations(self):
        found = self.faults("modules/a", {
            "src/main/kotlin/A.kt": f'val a = "{RUSSIAN}"\n// "{RUSSIAN}"\n@PropLabel("{RUSSIAN}") val b = 1\n',
            "src/test/kotlin/B.kt": f'val a = "{RUSSIAN}"\n',
        })
        self.assertEqual(["Cyrillic text in code"], found)

    def test_only_the_host_reads_the_launchers_own_strings(self):
        files = {"build.gradle.kts": 'implementation(project(":engine:client-i18n"))\n', "src/main/kotlin/A.kt": "val a = nexiraStrings()\n"}
        self.assertEqual(["depends on client-i18n", "reads the launcher's own strings"], self.faults("modules/a", files))
        self.assertEqual([], self.faults("apps/legacy-app", files))

    def test_an_api_ships_no_localization(self):
        self.assertEqual(["an API module ships localization"], self.faults("modules/a-api", {"src/main/resources/i18n/a/en.properties": "a=A\n"}))


if __name__ == "__main__":
    unittest.main()
