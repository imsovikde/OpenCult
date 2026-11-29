#!/usr/bin/env python3
"""Generate verified, human-readable Markdown release notes and SHA-256 digests for OpenCult."""

from __future__ import annotations

import argparse
import datetime as dt
import hashlib
import re
import subprocess
from pathlib import Path

BANNED_PUNCT = ("\u2014", "\u2013", "\u201c", "\u201d", "\u2018", "\u2019")
VCODE_RE = re.compile(r"versionCode\s*=\s*(\d+)")
VNAME_RE = re.compile(r'versionName\s*=\s*"([^"]+)"')
MIN_SDK_RE = re.compile(r"minSdk\s*=\s*(\d+)")
TARGET_SDK_RE = re.compile(r"targetSdk\s*=\s*(\d+)")


def sanitize_prose(text: str) -> str:
    cleaned = text.strip()
    for ch in BANNED_PUNCT:
        replacement = '"' if ch in ("\u201c", "\u201d") else ("'" if ch in ("\u2018", "\u2019") else "-")
        cleaned = cleaned.replace(ch, replacement)
    return cleaned


def git_commits(since_tag: str | None, cwd: Path) -> list[tuple[str, str]]:
    rev = f"{since_tag}..HEAD" if since_tag else "HEAD"
    res = subprocess.run(
        ["git", "log", rev, "--no-merges", "--format=%h%x09%s"],
        cwd=cwd,
        text=True,
        capture_output=True,
        check=False,
    )
    if res.returncode != 0:
        return []
    rows: list[tuple[str, str]] = []
    for line in res.stdout.splitlines():
        if "\t" not in line:
            continue
        sha, subject = line.split("\t", 1)
        rows.append((sha.strip(), sanitize_prose(subject)))
    return rows


def read_gradle_meta(cwd: Path) -> dict[str, str]:
    gradle_path = cwd / "app" / "build.gradle.kts"
    if not gradle_path.exists():
        return {}
    text = gradle_path.read_text(encoding="utf-8")
    meta: dict[str, str] = {}
    for key, regex in (
        ("versionCode", VCODE_RE),
        ("versionName", VNAME_RE),
        ("minSdk", MIN_SDK_RE),
        ("targetSdk", TARGET_SDK_RE),
    ):
        match = regex.search(text)
        if match:
            meta[key] = match.group(1)
    return meta


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as fh:
        for chunk in iter(lambda: fh.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def bucket_commits(commits: list[tuple[str, str]]) -> list[tuple[str, list[str]]]:
    buckets: dict[str, list[str]] = {
        "BLE protocol and BIA math": [],
        "Authentication, permissions, and Health Connect": [],
        "Cloud sync and database": [],
        "UI screens, motion, and navigation": [],
        "Bug fixes and regression checks": [],
        "Security, CI, and documentation": [],
        "Other changes": [],
    }
    for sha, msg in commits:
        lower = msg.lower()
        entry = f"- {msg} (`{sha}`)"
        if any(k in lower for k in ("ble", "bia", "cole", "compartment", "packet", "0xbe", "0xcf", "0xffb0", "cs-bf01", "receiver")):
            buckets["BLE protocol and BIA math"].append(entry)
        elif any(k in lower for k in ("auth", "turnstile", "email", "otp", "permission", "health connect", "healthconnect")):
            buckets["Authentication, permissions, and Health Connect"].append(entry)
        elif any(k in lower for k in ("supabase", "rls", "outbox", "sync", "room", "migration")):
            buckets["Cloud sync and database"].append(entry)
        elif any(k in lower for k in ("ui", "screen", "chart", "bodymap", "detail", "report", "filter", "dock", "onboarding", "weighin", "motion")):
            buckets["UI screens, motion, and navigation"].append(entry)
        elif re.match(r"^fix(\([^)]+\))?:", lower) or "shame-" in lower:
            buckets["Bug fixes and regression checks"].append(entry)
        elif re.match(r"^(sec|security|ci|build|chore|docs|release)(\([^)]+\))?:", lower):
            buckets["Security, CI, and documentation"].append(entry)
        else:
            buckets["Other changes"].append(entry)
    return [(title, items) for title, items in buckets.items() if items]


def render_notes(
    version: str,
    commits: list[tuple[str, str]],
    gradle_meta: dict[str, str],
    artifact_rows: list[tuple[str, int, str]],
    since_tag: str | None,
) -> str:
    vcode = gradle_meta.get("versionCode", "unknown")
    vname = gradle_meta.get("versionName", version.lstrip("v"))
    min_sdk = gradle_meta.get("minSdk", "31")
    target_sdk = gradle_meta.get("targetSdk", "36")
    built_utc = dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%d %H:%M UTC")
    range_label = f"`{since_tag}..{version}`" if since_tag else f"`initial..{version}` ({len(commits)} commits)"

    lines: list[str] = [
        f"# OpenCult {version}",
        "",
        f"Android open-source companion release for Cult.fit smart scales, version `{vname}` (build `{vcode}`), compiled for Android {min_sdk}+ (target SDK {target_sdk}) at {built_utc}.",
        "",
        "## Hardware and metric coverage",
        "",
        "| Scale Tier | Captured BLE Frames | Biometric Output | External Health Writes (Primary Member Only) |",
        "|---|---|---|---|",
        "| Cult Smart Scale Pro (8E handles) | `0xCF`, dual-band `0xBE` Sets A+B (10 ch at 20/100 kHz), `4 x 0xDF` | All 75 cataloged parameters (`M-01..M-75`), Cole-Cole bisection `R0`/`Rinf`, De Lorenzo Eq. B2 ECW/ICW, 5-part segmental muscle/fat masses & shares, control targets, daily calories, standard weight, waist-to-hip ratio, & health grade | Google Health Connect (8 record types) & Samsung Health Data SDK (`BodyComposition` 11 fields + `HeartRate`) |",
        "| Cult Smart Body Fat Scale (CS-BF01, 4E) | `FD 37 -> F1 -> F2 00` handshake, `0xCF` HR + 50 kHz LE impedance | Core weight, heart rate, 50 kHz BIA body composition (25 active standard parameters), segmental cards hidden | Google Health Connect & Samsung Health Body Composition + Heart Rate |",
        "| Pro Feet-Only (No handles) | `0xCF` weight-only lock | Weight, BMI, and anthropometric estimates only; BIA compartments suppressed | Weight, Height (and Heart Rate when present) |",
        "",
        "## Changes in this release",
        "",
        "- Native Samsung Health Data SDK (`v1.1.0`) module (`:core:samsunghealth`): compiles cleanly with `sdkStub` when proprietary `.aar` binaries are omitted, swaps cleanly to `SdkEnabledPlatformBridge` when `samsung-health-data-api*.aar` is present in `core/samsunghealth/libs/`, registers scale accessories under `DeviceGroup.ACCESSORY` + `AccessoryType.WEIGHT_SCALE`, writes Body Composition and Heart Rate separately, translates all 21 SDK error codes (`1000..9007`), and retries transient errors (`9004..9007`) via WorkManager.",
        "- Strict Single-Primary-Member Isolation: enforces atomic singleton `is_primary_hc_user` ownership across Room, `MIGRATION_1_2`, and Supabase remote pulls (`PrimaryOwnershipPolicy`); blocks all Google Health Connect and Samsung Health reads, imports, recovery merges, and writes for Secondary Members (`Private Scale Profile` notice); and purges orphaned external records automatically via `ExternalHealthIsolationAuditor`.",
        "- Complete `M-01..M-75` parameter expansion (`25` standard / `56+` Pro): adds overall health grade, daily calorie intake target, standard weight, waist-to-hip balance, and per-segment fat/muscle share percentages wired into Body Map `" + '"Open Share Trend"' + "` shortcuts while keeping Pro options hidden on `Cult Smart Scale`.",
        "- Consent-driven Onboarding & recovery merge: adds Samsung Health consent/recovery cards and optional `" + '"Fill from Samsung Health"' + "` profile seeding alongside Health Connect, grants Primary status only on explicit consent, and merges wearable steps, sleep stages, workouts, `SpO2`, and Energy Score via `RecoverySignalMerger`.",
        "",
        f"## Commits included ({range_label})",
        "",
    ]

    for title, items in bucket_commits(commits):
        lines.append(f"### {title}")
        lines.extend(items)
        lines.append("")

    if artifact_rows:
        lines.extend([
            "## Release artifacts and SHA-256 verification",
            "",
            "| File | Size | SHA-256 |",
            "|---|---|---|",
        ])
        for name, size_bytes, digest in artifact_rows:
            size_mb = size_bytes / (1024.0 * 1024.0)
            lines.append(f"| `{name}` | {size_mb:.2f} MB ({size_bytes} bytes) | `{digest}` |")
        lines.extend([
            "",
            "Verify the downloaded APK before installing:",
            "",
            "```bash",
            "sha256sum -c SHA256SUMS.txt",
            "```",
            "",
        ])

    lines.extend([
        "## Installation notes",
        "",
        "1. Download `opencult-" + version + "-release.apk` from the Assets section below (recommended for direct Android sideload).",
        "2. Enable installation from unknown sources on Android 12+ and confirm the SHA-256 digest above matches the release signature.",
        "3. `app-release.aab` is included alongside the APK for Play App Bundle verification.",
        "",
        "OpenCult is an independent GPL-3.0-or-later project and is not affiliated with Curefit Healthcare Pvt. Ltd., Cult.fit, or Cultsport.",
    ])

    return sanitize_prose("\n".join(lines)).rstrip() + "\n"


def main() -> int:
    parser = argparse.ArgumentParser(description="Generate release notes and checksums for OpenCult.")
    parser.add_argument("--version", required=True, help="Release version label (e.g. v0.2.0)")
    parser.add_argument("--since-tag", default=None, help="Previous git tag boundary")
    parser.add_argument("--output", default=None, help="Optional Markdown file output path")
    parser.add_argument("--artifacts", nargs="*", default=[], help="Release artifact files to hash")
    parser.add_argument("--sha256-out", default=None, help="Optional SHA256SUMS.txt output path")
    args = parser.parse_args()

    cwd = Path.cwd()
    since = args.since_tag
    if not since:
        res = subprocess.run(["git", "describe", "--tags", "--abbrev=0"], cwd=cwd, text=True, capture_output=True, check=False)
        if res.returncode == 0:
            candidate = res.stdout.strip()
            if candidate != args.version:
                since = candidate

    artifact_rows: list[tuple[str, int, str]] = []
    sha_lines: list[str] = []
    for raw_path in args.artifacts:
        p = Path(raw_path)
        if p.is_file():
            digest = sha256_file(p)
            artifact_rows.append((p.name, p.stat().st_size, digest))
            sha_lines.append(f"{digest}  {p.name}")

    if args.sha256_out and sha_lines:
        Path(args.sha256_out).write_text("\n".join(sha_lines) + "\n", encoding="utf-8")

    notes = render_notes(
        version=args.version,
        commits=git_commits(since, cwd),
        gradle_meta=read_gradle_meta(cwd),
        artifact_rows=artifact_rows,
        since_tag=since,
    )
    if args.output:
        Path(args.output).write_text(notes, encoding="utf-8")
    else:
        print(notes, end="")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
