#!/usr/bin/env python3
"""Fail on hard-coded design literals in the Compose UI layer.

The design system lives in ``app/src/main/java/app/claudroid/ui/theme`` and the
glass material parameters in ``ui/glass/GlassTokens.kt``. Every other UI file
must read shapes, spacing, sizes and colours from ``ClaudroidTheme`` instead of
writing pixel values inline. This keeps light/dark, density and later refinements
in one place.

Rules (matching the review checklist in docs/DESIGN_SYSTEM.md):
  * ``Color(0x...)``
  * ``<number>.dp`` / ``<number>.sp``
  * ``RoundedCornerShape(<number>...)``

Exemptions:
  * ``ui/theme/**`` — the token definitions themselves.
  * ``ui/glass/GlassTokens.kt`` — material intensities, not layout values.
  * ``tools/design-literals-allowlist.txt`` — burn-down list of files that have
    not been migrated yet. Add a file there only while it is genuinely pending;
    new UI must not be added to the list.

Usage:
    python3 tools/check-design-literals.py

Exit status: 0 when clean, 1 when a non-allowlisted literal is found.
"""

from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
UI_ROOT = ROOT / "app" / "src" / "main" / "java" / "app" / "claudroid" / "ui"
ALLOWLIST = ROOT / "tools" / "design-literals-allowlist.txt"

EXEMPT_PREFIXES = ("app/src/main/java/app/claudroid/ui/theme/",)
EXEMPT_FILES = {"app/src/main/java/app/claudroid/ui/glass/GlassTokens.kt"}

PATTERNS = (
    ("Color(0x", re.compile(r"Color\(\s*0x")),
    (".dp", re.compile(r"(?<![\w.])[0-9]+(?:\.[0-9]+)?\.dp\b")),
    (".sp", re.compile(r"(?<![\w.])[0-9]+(?:\.[0-9]+)?\.sp\b")),
    ("RoundedCornerShape(<number>", re.compile(r"RoundedCornerShape\(\s*[0-9]")),
)

COMMENT_PREFIXES = ("//", "*", "/*", "*/")


def load_allowlist() -> set[str]:
    if not ALLOWLIST.is_file():
        print(f"缺少 allowlist：{ALLOWLIST.relative_to(ROOT)}", file=sys.stderr)
        sys.exit(2)
    allowed: set[str] = set()
    for raw in ALLOWLIST.read_text(encoding="utf-8").splitlines():
        line = raw.split("#", 1)[0].strip()
        if line:
            allowed.add(line.replace("\\", "/"))
    return allowed


def scan() -> tuple[list[str], int, set[str]]:
    allowlist = load_allowlist()
    violations: list[str] = []
    allowed_hits = 0
    allowed_files_with_hits: set[str] = set()

    for path in sorted(UI_ROOT.rglob("*.kt")):
        rel = path.relative_to(ROOT).as_posix()
        if rel.startswith(EXEMPT_PREFIXES) or rel in EXEMPT_FILES:
            continue
        in_allowlist = rel in allowlist
        for lineno, line in enumerate(
            path.read_text(encoding="utf-8", errors="replace").splitlines(), 1
        ):
            stripped = line.lstrip()
            if stripped.startswith(COMMENT_PREFIXES):
                continue
            for _name, pattern in PATTERNS:
                if pattern.search(line):
                    if in_allowlist:
                        allowed_hits += 1
                        allowed_files_with_hits.add(rel)
                    else:
                        violations.append(f"{rel}:{lineno}: {line.strip()}")
                    break
    return violations, allowed_hits, allowed_files_with_hits


def main() -> int:
    violations, allowed_hits, allowed_files = scan()
    if violations:
        print("设计字面量检查失败：以下位置必须改用 ClaudroidTheme 令牌（或补 allowlist）：")
        for item in violations:
            print(f"  {item}")
        print(
            f"\n共 {len(violations)} 处新增字面量。规则见 docs/DESIGN_SYSTEM.md；"
            "存量 burn-down 见 tools/design-literals-allowlist.txt。"
        )
        return 1

    suffix = f"allowlist 存量 {allowed_hits} 处 / {len(allowed_files)} 个文件"
    print(f"设计字面量检查通过：ui/** 无新增设计字面量（{suffix}）。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
