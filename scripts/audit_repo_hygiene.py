#!/usr/bin/env python3
"""
Automated Public Repository Sanitization & Prose Hygiene Gate (`INV-62`).

Checks all git-tracked files for:
  1. Forbidden internal directories/artifacts (`prompts/`, `Both/`, `.aar`, keystores, `.env.local`).
  2. Personal hardware identifiers, LAN IPs, maintainer Supabase project refs, or private keys.
  3. Em dashes, en dashes, curly quotes, and banned AI cliché words across public documentation.
"""

from __future__ import annotations

import pathlib
import re
import subprocess
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent

FORBIDDEN_PATHS = (
    re.compile(r"^prompts(/|$)"),
    re.compile(r"^Both(/|$)"),
    re.compile(r"\.(jks|keystore|p12|aar)$", re.IGNORECASE),
    re.compile(r"^\.env\.local$"),
    re.compile(r"^local\.properties$"),
    re.compile(r"^keystore\.properties$"),
)

DISALLOWED_PATTERN_RULES = [
    ("lan_ip", re.compile(r"\b192\.168\.\d{1,3}\.\d{1,3}(:\d+)?\b")),
    ("handset_model_id", re.compile(r"\bSM_S721B\b")),
    ("personal_scale_mac", re.compile(r"CF:EA:06:10:52:42", re.IGNORECASE)),
    ("maintainer_supabase_ref", re.compile(r"stncjszqfiijnthwtqwb", re.IGNORECASE)),
    ("maintainer_region", re.compile(r"\bap-south-1\b")),
    ("pem_key_header", re.compile(r"-----BEGIN [A-Z0-9 ]*PRIVATE KEY-----")),
    (
        "live_supabase_url",
        re.compile(r"https://(?!mock\.supabase\.co\b|your-project\.supabase\.co\b|example\.supabase\.co\b)[a-z0-9]{15,}\.supabase\.co\b", re.IGNORECASE),
    ),
    (
        "bearer_jwt_pattern",
        re.compile(r"eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9\.[A-Za-z0-9_-]{30,}\.[A-Za-z0-9_-]{20,}"),
    ),
]

PUBLIC_PROSE_FILES = {
    "README.md",
    "CONTRIBUTING.md",
    "CODE_OF_CONDUCT.md",
    "SECURITY.md",
    "SUPPORT.md",
    "CHANGELOG.md",
    "llms.txt",
    "llms-full.txt",
    "docs/llms.txt",
    "docs/llms-full.txt",
    "docs/BYOD_ARCHITECTURE.md",
    ".github/PULL_REQUEST_TEMPLATE.md",
    ".github/copilot-instructions.md",
}

PUBLIC_PROSE_PREFIXES = (
    "docs/wiki/",
    "docs/index.html",
    ".github/ISSUE_TEMPLATE/",
    ".github/DISCUSSION_TEMPLATE/",
    ".github/instructions/",
    ".github/agents/",
)

FORBIDDEN_TYPOGRAPHY = [
    ("em_dash", "\u2014"),
    ("en_dash", "\u2013"),
    ("left_curly_double_quote", "\u201c"),
    ("right_curly_double_quote", "\u201d"),
    ("left_curly_single_quote", "\u2018"),
    ("right_curly_single_quote", "\u2019"),
]

# Whole-word prose clichés banned by OpenCult governance (`AGENTS.md §0.7`).
BANNED_SLOP_WORDS = re.compile(
    r"\b("
    r"delve|tapestry|testament|underscore|pivotal|crucial|vital|paramount|"
    r"meticulous|intricate|multifaceted|comprehensive|holistic|synergy|"
    r"paradigm|landscape|realm|beacon|catalyst|nuanced|robust|seamless|"
    r"bespoke|unwavering|unleash|unlock|harness|showcase|garner|bolster|"
    r"foster|cultivate|elevate|embark|navigate|resonate|vibrant|profound|"
    r"enduring|indelible|utilize|leverage|facilitate|elucidate|spearhead|"
    r"moreover|furthermore|additionally|notably|importantly|arguably|"
    r"fundamentally|essentially|verdict|boasts"
    r")\b",
    re.IGNORECASE,
)

# Personal name only permitted in ownership/attribution/author files.
PERSONAL_NAME_ALLOWLIST = {
    "AGENTS.md",
    "LICENSE",
    "CITATION.cff",
    "CODE_OF_CONDUCT.md",
    "CONTRIBUTING.md",
    "SECURITY.md",
    "README.md",
}


def tracked_files() -> list[str]:
    out = subprocess.check_output(
        ["git", "ls-files", "--cached", "--others", "--exclude-standard"],
        cwd=ROOT,
        text=True,
        encoding="utf-8",
    )
    return [line.strip() for line in out.splitlines() if line.strip()]


def is_text_file(path: pathlib.Path) -> bool:
    if path.suffix.lower() in {".png", ".jpg", ".jpeg", ".webp", ".ico", ".ttf", ".otf", ".jar", ".zip"}:
        return False
    return path.is_file()


def is_public_prose(rel_path: str) -> bool:
    return rel_path in PUBLIC_PROSE_FILES or any(rel_path.startswith(p) for p in PUBLIC_PROSE_PREFIXES)


def main() -> int:
    errors: list[str] = []
    files = tracked_files()

    for rel in files:
        norm = rel.replace("\\", "/")
        if norm == "scripts/audit_repo_hygiene.py":
            continue

        for pat in FORBIDDEN_PATHS:
            if pat.search(norm):
                errors.append(f"[FORBIDDEN_PATH] {norm} matches {pat.pattern}")

        full = ROOT / norm
        if not is_text_file(full):
            continue

        try:
            content = full.read_text(encoding="utf-8")
        except UnicodeDecodeError:
            continue

        for label, _rx in DISALLOWED_PATTERN_RULES:
            for idx, line in enumerate(content.splitlines(), start=1):
                if _rx.search(line):
                    errors.append(f"[{label.upper()}] {norm}:{idx}: prohibited pattern matched")

        if norm not in PERSONAL_NAME_ALLOWLIST and not norm.startswith("docs/wiki/"):
            for idx, line in enumerate(content.splitlines(), start=1):
                if re.search(r"\bSouvik\b", line):
                    errors.append(f"[PERSONAL_TEST_FIXTURE] {norm}:{idx}: personal name fixture matched")

        if is_public_prose(norm):
            for idx, line in enumerate(content.splitlines(), start=1):
                for char_label, ch in FORBIDDEN_TYPOGRAPHY:
                    if ch in line:
                        errors.append(f"[{char_label.upper()}] {norm}:{idx}: forbidden punctuation")
                if BANNED_SLOP_WORDS.search(line):
                    errors.append(f"[PROSE_CLICHE] {norm}:{idx}: banned prose cliché matched")

    if errors:
        print(f"Repository hygiene audit FAILED with {len(errors)} violation(s):", file=sys.stderr)
        for err in errors:
            print(f"  - {err}", file=sys.stderr)
        return 1

    print(f"Repository hygiene audit PASSED across {len(files)} tracked files.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
