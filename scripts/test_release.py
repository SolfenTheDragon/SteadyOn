import unittest
from release import code_of, notes, parse, plan


class Versions(unittest.TestCase):
    def next(self, tags, *rest): return plan(tags, None, *rest)["tag"]

    def test_the_next_version_follows_the_highest_not_the_newest_tag(self):
        self.assertEqual("v0.0.1", self.next([]))
        self.assertEqual("v0.1.10", self.next(["v0.1.9", "v0.1.2", "nonsense", "v1", "v0.2"]))
        self.assertEqual("v0.2.0", self.next(["v0.1.9"], "minor"))
        self.assertEqual("v1.0.0", self.next(["v0.1.9"], "major"))

    def test_test_versions_count_up_and_then_become_the_real_one(self):
        self.assertEqual("v0.2.0-rc1", self.next(["v0.1.1"], "minor", True))
        self.assertEqual("v0.2.0-rc2", self.next(["v0.1.1", "v0.2.0-rc1"], "patch", True))
        self.assertEqual("v0.2.0-rc11", self.next(["v0.1.1", "v0.2.0-rc9", "v0.2.0-rc10"], "patch", True))
        self.assertEqual("v0.2.0", self.next(["v0.1.1", "v0.2.0-rc2"]))
        self.assertEqual("v1.0.0", self.next(["v0.1.1", "v0.2.0-rc2"], "major"))
        self.assertEqual("v0.2.1", self.next(["v0.2.0", "v0.2.0-rc2"]))

    def test_every_release_can_update_the_one_before(self):
        tags = ["v0.1.0", "v0.1.1"]
        last = 2  # The code of the build made before codes followed from versions.
        for step in [("patch", True), ("patch", True), ("patch", False), ("patch", False), ("minor", True), ("patch", False), ("major", False)] * 5:
            made = plan(tags, None, *step)
            self.assertGreater(made["code"], last)
            self.assertEqual("true" if step[1] else "false", made["prerelease"])
            last = made["code"]
            tags.append(made["tag"])
        self.assertLess(code_of(parse("v20.999.999")), 2_100_000_000)  # Android's limit

    def test_a_chosen_tag_must_be_a_higher_version(self):
        self.assertEqual({"tag": "v0.1.2", "name": "0.1.2", "code": 100299, "prerelease": "false"}, plan(["v0.1.1", "v0.1.2"], "v0.1.2"))
        self.assertEqual("true", plan(["v0.1.1"], "v0.1.2-rc1")["prerelease"])
        for bad in ("v0.1.0", "v0.1.1-rc1", "0.1.2", "v0.1", "v0.1.2-beta", "v0.1.02", "v0.1.2-rc99", "v0.1.2\nx=y"):
            with self.assertRaises(SystemExit, msg=bad): plan(["v0.1.1"], bad)


class Notes(unittest.TestCase):
    def test_changes_are_listed_since_the_last_release(self):
        text = notes("v0.1.3", ["Fix the timer"], "v0.1.2")
        self.assertIn("- Fix the timer\n", text)
        self.assertIn("compare/v0.1.2...v0.1.3", text)
        self.assertNotIn("test version", text)

    def test_the_first_release_and_test_versions_say_so(self):
        self.assertTrue(notes("v0.1.2", [], "").startswith("The first release."))
        self.assertTrue(notes("v0.1.2-rc1", [], "").startswith("**This is a test version.**"))


if __name__ == "__main__": unittest.main()
