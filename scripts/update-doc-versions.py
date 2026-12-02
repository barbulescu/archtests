#!/usr/bin/env python3
"""Sets the library version the docs show to the given release: update-doc-versions.py 0.2.0

The release workflow runs it after publishing, so the docs always show the latest release.
Only version numbers next to the libraries' coordinates change. Examples of a future release,
such as `git tag v0.1.0` in "Releasing to Maven Central", are left alone.
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DOCS = ["README.md", "java-arch-tests/README.md", "kotlin-arch-tests/README.md", "coupling-scanner/README.md",
        # The example that uses the published rules builds against the latest release.
        "examples/minimal-gradle/build.gradle.kts", "examples/minimal-gradle/README.md"]
VERSION = r"\d+\.\d+\.\d+"
PATTERNS = [
    # <artifactId>archtests-archunit</artifactId> followed by <version>
    rf"(<artifactId>archtests-(?:archunit|konsist|coupling-scanner)</artifactId>\s*<version>){VERSION}(</version>)",
    # ch.barbulescu.archtests:archtests-archunit:0.1.0
    rf"(ch\.barbulescu\.archtests:archtests-(?:archunit|konsist|coupling-scanner):){VERSION}()",
]

if len(sys.argv) != 2 or not re.fullmatch(VERSION, sys.argv[1]):
    sys.exit("usage: update-doc-versions.py X.Y.Z")
version = sys.argv[1]

for doc in DOCS:
    path = ROOT / doc
    text = path.read_text(encoding="utf-8")
    updated = text
    for pattern in PATTERNS:
        updated = re.sub(pattern, lambda m: m.group(1) + version + m.group(2), updated)
    if updated != text:
        path.write_text(updated, encoding="utf-8")
        print(f"{doc}: now shows {version}")
    else:
        print(f"{doc}: already shows {version}")
