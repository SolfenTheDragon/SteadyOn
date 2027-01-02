"""Writes the open-source notices shown in the phone app and packed into both Android apps.

Run it after adding, removing or updating a library:
  ./gradlew :androidApp:dependencies --configuration releaseRuntimeClasspath > phone.txt
  ./gradlew :wearApp:dependencies --configuration releaseRuntimeClasspath > watch.txt
  python scripts/licenses.py phone.txt watch.txt
It reads the libraries from Gradle's cache, so build both apps first. It stops at a library whose license it doesn't know.
Texts that a library doesn't carry itself are in scripts/licenses, copied from each project.
"""
import glob, io, json, os, pathlib, re, sys, urllib.error, urllib.request, zipfile

root = pathlib.Path(__file__).resolve().parent
target = root.parent / "shared/ui/src/commonMain/composeResources/files/licenses.txt"
cache = pathlib.Path(os.environ.get("GRADLE_USER_HOME", pathlib.Path.home() / ".gradle")) / "caches/modules-2/files-2.1"
APACHE = {"The Apache Software License, Version 2.0", "The Apache License, Version 2.0", "Apache-2.0"}
# Libraries with their own section below. SLF4J and Guava's one class name no license in their own file.
OWN = {"com.goterl:resource-loader", "org.slf4j:slf4j-api", "androidx.wear.protolayout:protolayout-external-protobuf"}
APACHE_UNNAMED = {"com.google.guava:listenablefuture"}


def text(name): return (root / "licenses" / f"{name}.txt").read_text(encoding="utf-8")


def flat(value): return re.sub(r"[\s=*]+", " ", value).strip()


def tidy(value):
    """Joins lines broken for a wide screen, and drops ruler lines. The words stay the same."""
    lines = []
    for line in value.replace("\r", "").split("\n"):
        line = re.sub(r"^\s*/?\*+(?=\s|$)/?|^\s*\*/$", "", line) if "ISC License" in value else line
        line = re.sub(r"\s+", " ", line).strip()
        if line and re.fullmatch(r"[=\-*#_/ ]+", line): line = ""
        line = re.sub(r"^==\s*|\s*==$", "", line)
        starts = re.match(r"([*\-•]|\(?[0-9a-z]{1,2}[.)]|Copyright|\([cC]\)|Files?:|Licen[cs]e:|https?:)", line)
        if line and lines and lines[-1] and not starts: lines[-1] += " " + line
        else: lines.append(line)
    return re.sub(r"\n{3,}", "\n\n", "\n".join(lines)).strip()


def libraries(files):
    found = {}
    for file in files:
        # PowerShell may save UTF-16.
        raw = pathlib.Path(file).read_bytes()
        for line in raw.decode("utf-16" if raw[:2] in (b"\xff\xfe", b"\xfe\xff") else "utf-8", "replace").splitlines():
            m = re.search(r"--- ([\w.\-]+):([\w.\-]+)(?::([\w.\-]+))?(?: -> ([\w.\-]+))?", line)
            if m and (m[4] or m[3]): found.setdefault(f"{m[1]}:{m[2]}", set()).add(m[4] or m[3])
    if not found: sys.exit("No libraries in those files")
    return found


def files_of(name, version, ending):
    group, artifact = name.split(":")
    return [f for f in glob.glob(str(cache / group / artifact / version / "*" / f"*{ending}")) if not f.endswith("-sources.jar")]


def pom(name, version):
    """Gradle doesn't always keep this file, so fetch it from where the library came from."""
    saved = files_of(name, version, ".pom")
    if saved: return pathlib.Path(saved[0]).read_text(encoding="utf-8")
    group, artifact = name.split(":")
    for host in ("https://dl.google.com/dl/android/maven2", "https://repo.maven.apache.org/maven2"):
        try:
            with urllib.request.urlopen(f"{host}/{group.replace('.', '/')}/{artifact}/{version}/{artifact}-{version}.pom", timeout=20) as answer:
                return answer.read().decode("utf-8")
        except urllib.error.HTTPError: pass
    sys.exit(f"No description found for {name}:{version}")


def inside(name, versions, path):
    for version in sorted(versions, reverse=True):
        for file in files_of(name, version, ".aar") + files_of(name, version, ".jar"):
            with zipfile.ZipFile(file) as z:
                if path in z.namelist(): return z.read(path)
    sys.exit(f"{path} not found in {name}")


found = libraries(sys.argv[1:])
apache, google = set(), []
for name, versions in sorted(found.items()):
    if name in OWN: continue
    if name in APACHE_UNNAMED: apache.add(name.split(":")[0]); continue
    if name.startswith("com.google.android.gms:"): google.append(name); continue
    for version in versions:
        names = set(re.findall(r"<license>.*?<name>(.*?)</name>", pom(name, version), re.S))
        if not names & APACHE: sys.exit(f"{name}:{version} has a license this script doesn't know: {names or 'none named'}")
    apache.add(name.split(":")[0])

full = text("apache")
terms = lambda value: flat(re.split(r"END OF TERMS AND CONDITIONS", value)[0]).lower()
# Whole families, because long package names can't be read on a small screen with large text.
FAMILIES = {"androidx": "Android Jetpack", "com.google.guava": "Guava", "com.ionspin.kotlin": "Libsodium bindings for Kotlin", "net.java.dev.jna": "Java Native Access (JNA)",
    "org.jetbrains.compose": "Compose Multiplatform", "org.jetbrains.androidx": "Compose Multiplatform", "org.jetbrains.kotlinx": "Kotlin extensions (kotlinx)",
    "org.jetbrains.kotlin": "Kotlin", "org.jetbrains": "JetBrains annotations", "org.jspecify": "JSpecify"}
names = set()
for group in apache:
    family = next((f for f in sorted(FAMILIES, key=len, reverse=True) if group == f or group.startswith(f + ".")), None)
    names.add(FAMILIES[family] if family else sys.exit(f"Give {group} a name in FAMILIES"))
sections = [("Apache License 2.0", "Used by these libraries:\n\n" + "\n".join(sorted(names)) + """

Android and Jetpack libraries: Copyright The Android Open Source Project
Compose Multiplatform: Copyright JetBrains s.r.o. and contributors
Kotlin: Copyright 2010-2024 JetBrains s.r.o and respective authors and developers. Parts are derived from GWT, (C) 2007-08 Google Inc., and Guava, (C) 2011 The Guava Authors
kotlinx.coroutines library: Copyright 2016-2025 JetBrains s.r.o and contributors
Java Native Access (JNA): used under the Apache License 2.0

""" + tidy(full))]
if "com.ionspin.kotlin:multiplatform-crypto-libsodium-bindings" in found: sections.append(("libsodium", tidy(text("libsodium"))))
if "net.java.dev.jna:jna" in found: sections.append(("libffi, part of JNA", tidy(text("libffi"))))
if "com.goterl:resource-loader" in found: sections.append(("Resource Loader", tidy(text("resource-loader"))))
if "org.slf4j:slf4j-api" in found: sections.append(("SLF4J", tidy(text("slf4j"))))
if "androidx.sqlite:sqlite-bundled" in found: sections.append(("SQLite", "SQLite is in the public domain.\n\nhttps://www.sqlite.org/copyright.html"))
sections.append(("Figtree, the typeface", tidy(text("figtree"))))
sections.append(("ThreeTen, part of Kotlin", tidy(text("threetenbp"))))
sections.append(("Boost, part of Kotlin", "Derived from boost special math functions, Copyright Eric Ford & Hubert Holin 2001.\n\n" + tidy(text("boost"))))
protobuf = "androidx.wear.protolayout:protolayout-external-protobuf"
if protobuf in found:
    path = "META-INF/androidx/wear/protolayout/protolayout-external-protobuf/LICENSE.txt"
    sections.append(("Protocol Buffers", "Copyright 2008 Google Inc. All rights reserved.\n\n" + tidy(inside(protobuf, found[protobuf], path).decode())))

# Play services list the software inside them, with the place of each text in one long file.
parts = {}
for name in google:
    index = json.loads(inside(name, found[name], "third_party_licenses.json"))
    raw = inside(name, found[name], "third_party_licenses.txt")
    for part, at in index.items():
        # "java_annotations" is too long a word for a small screen.
        part = part.replace("_", " ")
        part = part[0].upper() + part[1:] if part.startswith("java") else part
        value = raw[at["start"]:at["start"] + at["length"]].decode("utf-8")
        if value not in parts.setdefault(part, []): parts[part].append(value)
plain, extra = [], []
for part, values in sorted(parts.items()):
    # Text that is only the Apache License is already above.
    if all(terms(v).endswith(terms(full)) and len(flat(v)) < len(flat(full)) + 200 for v in values): plain.append(part); continue
    blocks = []
    for value in sorted(values, key=len, reverse=True):
        for block in tidy(value).split("\n\n"):
            if block not in blocks or len(values) == 1: blocks.append(block)
    extra.append((f"{part}, in Google Play services", "\n\n".join(blocks)))
if google:
    sections.append(("Google Play services", "These connect the phone and watch. They are not open source. Google's terms: https://developer.android.com/studio/terms\n\n"
        "They contain open-source software. These parts use the Apache License 2.0:\n\n" + "\n".join(plain) + "\n\nThe others are listed separately."))
sections += extra

target.parent.mkdir(parents=True, exist_ok=True)
target.write_text("\n".join(f"#### {title}\n{body}" for title, body in sections) + "\n", encoding="utf-8", newline="\n")
print(f"{len(found)} libraries, {len(sections)} sections, {target.stat().st_size // 1024} KB")
for title, body in sections: print(f"  {title}: {len(body)}")
