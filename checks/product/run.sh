#!/usr/bin/env bash
set -u
ROOT=$(CDPATH='' cd -- "$(dirname -- "$0")/../.." && pwd)
cd "$ROOT" || exit 1
export PYTHONDONTWRITEBYTECODE=1

python3 - <<'PY'
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

sys.path.insert(0, "checks")
import hygiene

passes = 0
fails = 0


def ok(message):
    global passes
    passes += 1
    print(f"ok: {message}")


def bad(message, detail=""):
    global fails
    fails += 1
    print(f"FAIL: {message}")
    for line in detail.splitlines():
        if line and not line.startswith("# summary"):
            print(f"  {line}")


errors = hygiene.problems(hygiene.repository_paths())
if errors:
    bad("仓库文件清单合规", "\n".join(errors))
else:
    ok("仓库文件清单合规")

accepted = [
    "README.md",
    "app/src/main/java/com/eefung/rootleap/MainActivity.java",
    "gradle/wrapper/gradle-wrapper.jar",
    ".githooks/commit-msg",
    "checks/docs/lint.py",
    "checks/product/run.sh",
]
rejected = [
    "docs/architecture.md",
    "app/build/outputs/apk/debug/app-debug.apk",
    ".gradle/buildOutputCleanup/cache.lock",
    "debug.log",
    "notes.tmp",
    "tools/debugger.sh",
    "checks/dead.py",
    ".githooks/old-hook",
    "local.properties",
    "app/src/main/java/com/eefung/rootleap/MainActivity.class",
]

wrong = []
for path in accepted:
    if hygiene.problems([path]):
        wrong.append(f"accepted path rejected: {path}")
for path in rejected:
    if not hygiene.problems([path]):
        wrong.append(f"forbidden path accepted: {path}")
if wrong:
    bad("清单的放行与拒绝样例", "\n".join(wrong))
else:
    ok(f"{len(accepted)} 条放行与 {len(rejected)} 条拒绝样例")

source = "\n".join(
    path.read_text()
    for path in Path("app/src/main").rglob("*")
    if path.suffix in {".java", ".xml", ".c", ".h"}
)
unused = []
for strings in Path("app/src/main/res").glob("values*/strings.xml"):
    for element in ET.parse(strings).getroot().findall("string"):
        name = element.attrib["name"]
        if not re.search(rf"R\.string\.{re.escape(name)}\b|@string/{re.escape(name)}\b", source):
            unused.append(f"{strings}:{name}")
if unused:
    bad("每个字符串资源都有引用", "\n".join(unused))
else:
    ok("每个字符串资源都有引用")

core = Path("app/src/main/java/com/eefung/rootleap/rooting")
violations = []
for path in core.rglob("*.java"):
    if path.relative_to(core).parts[0] == "android":
        continue
    for line_number, line in enumerate(path.read_text().splitlines(), 1):
        if re.match(
                r"\s*import\s+(?:static\s+)?"
                r"(?:android|androidx|moe|rikka|com\.eefung\.rootleap\.rooting\.android)\.",
                line):
            violations.append(f"{path}:{line_number}: {line}")
if violations:
    bad("业务包只依赖纯 Java", "\n".join(violations))
else:
    ok("业务包只依赖纯 Java")

print(f"# summary pass={passes} fail={fails}")
sys.exit(1 if fails else 0)
PY
