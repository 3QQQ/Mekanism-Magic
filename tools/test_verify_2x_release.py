"""Run against the checked-in version's complete local JAR after Gradle check."""
import io
import json
import unittest
from zipfile import ZipFile

import verify_2x_release as release


class ReleaseChecks(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.version = release.source_version()
        cls.jar = release.ROOT / f"build/libs/mekanism_magic-{cls.version}-neoforge-1.21.1.jar"
        cls.entries = json.loads((release.ROOT / "config/machine-contracts.json").read_bytes())["entries"]

    def verify_mutation(self, replacements, reason):
        # The reviewed JAR is never opened for writing.
        sample = io.BytesIO()
        sample.name = self.jar.name
        with ZipFile(self.jar) as original, ZipFile(sample, "w") as modified:
            for name in original.namelist():
                if name not in replacements:
                    modified.writestr(name, original.read(name))
            for name, value in replacements.items():
                if value is not None:
                    modified.writestr(name, value)
        with self.assertRaisesRegex((ValueError, KeyError), reason):
            release.verify_jar(sample, self.version, self.entries)

    def test_archive_and_notes(self):
        self.assertEqual((26, 80), release.verify_jar(self.jar, self.version, self.entries))
        release.verify_notes((release.ROOT / "docs/RELEASE_NOTES_2.0_CF_DRAFT.md").read_text(encoding="utf-8"))

    def test_versions(self):
        for version in ("2.0", "2.0.1", "2.10.12"):
            release.verify_tag(version, f"v{version}-neoforge-1.21.1")
        release.verify_tag("2.0.0.3", None)
        for version, tag in (("2.0.0.3", "v2.0.0.3-neoforge-1.21.1"), ("2.0.1", "v2.0-neoforge-1.21.1"),
                             ("2.0.1", "v2.0.1-forge-1.20.1"), ("2.0.1", ""), ("2.1", "v2.1-neoforge-1.21.1")):
            with self.subTest(tag=tag), self.assertRaises(ValueError):
                release.verify_tag(version, tag)

    def test_english_precedes_chinese(self):
        for notes in ("## 中文\n内容\n## English\nNotes", "## English\n## 中文\n内容",
                      "## English\nNotes\n## 中文\n", "## English\nNotes\n## 中文\n内容\n## 中文\n内容"):
            with self.subTest(notes=notes), self.assertRaises(ValueError):
                release.verify_notes(notes)

    def test_hidden_matrix_under_another_recipe_id(self):
        self.verify_mutation({"data/mekanism_magic/recipe/another_id.json":
                              b'{"result":{"id":"mekanism_magic:universal_magic_matrix"}}'}, "Retired crafting")

    def test_legacy_drops_are_required(self):
        self.verify_mutation({"data/mekanism_magic/loot_table/blocks/universal_magic_matrix.json": None},
                             "Missing legacy drop")

    def test_missing_preview(self):
        self.verify_mutation({release.CODE + "ae2/Ae2InstalledMediaPreview.class": None}, "Missing runtime classes")

    def test_broken_abi(self):
        self.verify_mutation({"META-INF/mekanism_magic/compatibility-abi.json":
                              b'{"schemaVersion":1,"integrations":{}}'}, "Missing compatibility metadata")

    def test_missing_factory(self):
        self.verify_mutation({"data/mekanism_magic/recipe/infinite_universal_conversion_factory.json": None},
                             "Missing or wrong crafting output")

    def test_test_content(self):
        self.verify_mutation({"data/mekanism_magic/recipe/stage23_medium_a.json": b'{}'}, "Development content")


if __name__ == "__main__":
    unittest.main()
