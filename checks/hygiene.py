#!/usr/bin/env python3
import os
from pathlib import Path
import subprocess
import sys

ALLOWED_ROOT_FILES = {
    ".gitignore",
    "CHANGELOG.md",
    ".markdownlint.json",
    "LICENSE",
    "README.md",
    "THIRD_PARTY_NOTICES.md",
    "build.gradle.kts",
    "gradle.properties",
    "gradlew",
    "gradlew.bat",
    "settings.gradle.kts",
}
ALLOWED_ROOT_DIRS = {".githooks", "LICENSES", "app", "checks", "gradle"}
ALLOWED_TOOL_FILES = {
    ".githooks/commit-msg",
    ".githooks/pre-commit",
    "checks/commit/run.sh",
    "checks/commit/validate.sh",
    "checks/docs/lint.py",
    "checks/docs/run.sh",
    "checks/hygiene.py",
    "checks/product/run.sh",
    "checks/run.sh",
    "gradle/wrapper/gradle-wrapper.jar",
    "gradle/wrapper/gradle-wrapper.properties",
}
ALLOWED_DOCUMENTS = {"CHANGELOG.md", "README.md", "THIRD_PARTY_NOTICES.md"}
DENIED_DIRS = {".audit", ".gradle", ".idea", "__pycache__", "build"}
DENIED_NAMES = {".DS_Store", "Thumbs.db", "local.properties"}
DENIED_SUFFIXES = {
    ".a", ".aab", ".apk", ".apks", ".bak", ".class", ".dex", ".iml",
    ".jar", ".log", ".markdown", ".md", ".o", ".orig", ".pyc", ".rej",
    ".so", ".swp", ".temp", ".tmp", "~",
}
WRAPPER_JAR = "gradle/wrapper/gradle-wrapper.jar"


def problems(paths):
    errors = []
    for raw in sorted(set(paths)):
        path = raw.strip("/")
        if not path or path.startswith("../") or os.path.isabs(raw):
            errors.append(f"{raw}: path must stay inside the repository")
            continue
        parts = Path(path).parts
        root = parts[0]
        suffix = Path(path).suffix
        if root not in ALLOWED_ROOT_FILES and root not in ALLOWED_ROOT_DIRS:
            errors.append(f"{path}: non-product top-level entry")
        if root in ALLOWED_ROOT_FILES and len(parts) != 1:
            errors.append(f"{path}: root file cannot be a directory")
        if root in {".githooks", "checks", "gradle"} and path not in ALLOWED_TOOL_FILES:
            errors.append(f"{path}: unapproved repository tooling")
        if any(part in DENIED_DIRS for part in parts):
            errors.append(f"{path}: generated or temporary directory")
        if any(part in DENIED_NAMES for part in parts):
            errors.append(f"{path}: local or temporary file")
        if (suffix in DENIED_SUFFIXES or path.endswith("~")) and path != WRAPPER_JAR:
            if suffix in {".md", ".markdown"}:
                if path not in ALLOWED_DOCUMENTS:
                    errors.append(f"{path}: only the README and legal notices are documented")
            else:
                errors.append(f"{path}: generated, log, or temporary file")
    return errors


def repository_paths():
    indexed = subprocess.run(
        ["git", "ls-files", "--cached", "--others", "--exclude-standard", "-z"],
        check=True,
        stdout=subprocess.PIPE,
    ).stdout.decode().split("\0")
    present = subprocess.run(
        ["git", "ls-files", "--deleted", "-z"],
        check=True,
        stdout=subprocess.PIPE,
    ).stdout.decode().split("\0")
    deleted = set(present)
    return [path for path in indexed if path and path not in deleted]


def main():
    paths = sys.argv[1:] or repository_paths()
    errors = problems(path for path in paths if path)
    for error in errors:
        print(f"FAIL {error}")
    print(f"# summary pass={0 if errors else 1} fail={len(errors)}")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
