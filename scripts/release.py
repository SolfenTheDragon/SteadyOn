"""Works out a release's version and writes its notes. Used by .github/workflows/release.yml.

  release.py plan [--tag vX.Y.Z] [--bump patch|minor|major] [--test]   prints tag, name, code and prerelease
  release.py notes TAG PREVIOUS_TAG_OR_EMPTY COMMIT                    prints the release notes
"""
import argparse, re, subprocess

PATTERN = re.compile(r"v(0|[1-9]\d?\d?)\.(0|[1-9]\d?\d?)\.(0|[1-9]\d?\d?)(?:-rc([1-9]\d?))?")
FINAL = 99


def parse(tag):
    """(major, minor, patch, test number). A finished version counts as later than all its test versions."""
    m = PATTERN.fullmatch(tag)
    if not m or m[4] == str(FINAL): return None
    return int(m[1]), int(m[2]), int(m[3]), int(m[4] or FINAL)


def tag_of(v): return f"v{v[0]}.{v[1]}.{v[2]}" + ("" if v[3] == FINAL else f"-rc{v[3]}")


def code_of(v):
    """Android refuses an update whose code isn't higher, so the code follows from the version: v0.1.2 is 100299, v0.1.2-rc1 is 100201."""
    return ((v[0] * 1000 + v[1]) * 1000 + v[2]) * 100 + v[3]


def next_version(tags, bump="patch", test=False):
    versions = [v for v in map(parse, tags) if v]
    major, minor, patch, _ = max((v for v in versions if v[3] == FINAL), default=(0, 0, 0, FINAL))
    base = {"patch": (major, minor, patch + 1), "minor": (major, minor + 1, 0), "major": (major + 1, 0, 0)}[bump]
    # After test versions of 0.2.0, the next one is 0.2.0, whatever was chosen, unless that is higher still.
    base = max([base] + [v[:3] for v in versions if v[3] != FINAL])
    if not test: return (*base, FINAL)
    number = max((v[3] for v in versions if v[:3] == base), default=0) + 1
    if number >= FINAL: raise SystemExit(f"Too many test versions of {tag_of((*base, FINAL))}")
    return (*base, number)


def plan(tags, tag=None, bump="patch", test=False):
    if tag:
        version = parse(tag)
        if not version: raise SystemExit(f"{tag} is not a version such as v0.1.2 or v0.1.2-rc1")
        later = [t for t in tags if t != tag and parse(t) and parse(t) > version]
        if later: raise SystemExit(f"{tag} is lower than {later[0]}. Android would refuse it as an update")
    else: version = next_version(tags, bump, test)
    return {"tag": tag_of(version), "name": tag_of(version)[1:], "code": code_of(version), "prerelease": str(version[3] != FINAL).lower()}


def notes(tag, changes, previous, repository="https://github.com/SolfenTheDragon/SteadyOn"):
    text = "**This is a test version.** Save a copy of your data in Settings before you install it.\n\n" if "-rc" in tag else ""
    if previous:
        text += "## Changes\n\n" + ("\n".join(f"- {c}" for c in changes) or "Nothing changed in the apps.")
        text += f"\n\n[Everything that changed]({repository}/compare/{previous}...{tag})\n\n"
    else: text += f"The first release. [What SteadyOn does]({repository}#readme)\n\n"
    return text + f"""## Downloads

- **Android phone:** `SteadyOn-phone.apk`
- **Wear OS watch:** `SteadyOn-watch.apk`, only if you have one. Use the same version on both.

[How to install them]({repository}/blob/{tag}/docs/ANDROID_INSTALL.md)

**Updating? Install the new version over the old one. Uninstalling deletes your history.**

`SHA256SUMS.txt` has the checksums.
"""


def git(*words): return subprocess.check_output(["git", *words], text=True, encoding="utf-8").splitlines()


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(dest="command", required=True)
    p = commands.add_parser("plan")
    p.add_argument("--tag"); p.add_argument("--bump", choices=["patch", "minor", "major"], default="patch"); p.add_argument("--test", action="store_true")
    n = commands.add_parser("notes")
    n.add_argument("tag"); n.add_argument("previous"); n.add_argument("commit")
    a = parser.parse_args()
    if a.command == "plan":
        for key, value in plan(git("tag", "--list", "v*"), a.tag, a.bump, a.test).items(): print(f"{key}={value}")
    else:
        changes = git("log", "--no-merges", "--format=%s", f"{a.previous}..{a.commit}") if a.previous else []
        print(notes(a.tag, changes, a.previous), end="")
