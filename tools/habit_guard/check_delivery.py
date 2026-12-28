#!/usr/bin/env python3
"""Delivery gate CLI — run before claiming any task is complete.

Usage:
  python3 tools/habit_guard/check_delivery.py --manifest delivery_manifest.json --repo .
  python3 tools/habit_guard/check_delivery.py --init delivery_manifest.json
  python3 tools/habit_guard/check_delivery.py --against-git HEAD --repo .
  python3 tools/habit_guard/check_delivery.py --self-test

Exit codes: 0 = COMPLETE allowed, 2 = BLOCKED (see printed reasons), 1 = usage/io error.
The gate encodes AGENTS.md: no unapproved official-asset removal, read-before-edit,
measurable criteria, real visual evidence per UI surface, prototype render comparison.
Build success alone never passes.
"""
from __future__ import annotations

import argparse
import json
import pathlib
import subprocess
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
from habit_guard import (  # noqa: E402
    Manifest, evaluate, manifest_from_dict, render_verdict,
    self_test, template_manifest_dict,
)


def git_manifest(repo: pathlib.Path, ref: str) -> Manifest:
    out = subprocess.run(
        ["git", "-C", str(repo), "diff", "--name-status", ref],
        capture_output=True, text=True, check=True,
    ).stdout
    edited, deleted = [], []
    for line in out.splitlines():
        parts = line.split("\t")
        if len(parts) < 2:
            continue
        status = parts[0][0]
        for path in parts[1:]:
            edited.append(path)
            if status == "D":
                deleted.append(path)
    # Reviewing the diff now = the edited files have been read for this check.
    return Manifest(task=f"git diff vs {ref}", files_read=list(edited),
                    files_edited=list(edited), deleted_files=deleted)


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description="HabitGuard delivery gate (see AGENTS.md)")
    parser.add_argument("--manifest", help="path to delivery_manifest.json")
    parser.add_argument("--repo", default=".", help="repo root for evidence-file checks (default: .)")
    parser.add_argument("--against-git", metavar="REF",
                        help="build a manifest from git diff against REF and evaluate it")
    parser.add_argument("--init", metavar="PATH", help="write a starter manifest template to PATH")
    parser.add_argument("--self-test", action="store_true",
                        help="verify the gate blocks the old superficial pattern and passes a proper one")
    args = parser.parse_args(argv)

    if args.self_test:
        ok, lines = self_test()
        print("\n".join(lines))
        return 0 if ok else 2

    if args.init:
        target = pathlib.Path(args.init)
        target.write_text(json.dumps(template_manifest_dict(), ensure_ascii=False, indent=2) + "\n")
        print(f"Wrote starter manifest to {target} — fill it BEFORE coding; the gate blocks until complete.")
        return 0

    repo = pathlib.Path(args.repo)
    try:
        if args.manifest:
            manifest = manifest_from_dict(json.loads(pathlib.Path(args.manifest).read_text()))
        elif args.against_git:
            manifest = git_manifest(repo, args.against_git)
        else:
            parser.error("give one of --manifest, --against-git, --init, or --self-test")
    except (OSError, ValueError, subprocess.CalledProcessError) as exc:
        print(f"ERROR: {exc}")
        return 1

    result = evaluate(manifest, repo_root=repo)
    print(render_verdict(result, manifest))
    return 0 if result.ok else 2


if __name__ == "__main__":
    raise SystemExit(main())
